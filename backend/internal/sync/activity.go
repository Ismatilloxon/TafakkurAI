package sync

import (
	"context"
	"encoding/json"
	"errors"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/tafakkur/backend/internal/activity"
	"github.com/tafakkur/backend/internal/gamify"
)

// ProjectActivityTx is the application boundary for direct source commands. The
// source owner already wrote through its Tx port; this uses the same connection
// to publish the immutable fact to existing pull/read models and award once.
func (s *service) ProjectActivityTx(ctx context.Context, tx pgx.Tx, fact activity.Fact, awards []gamify.AwardCommand) (gamify.State, error) {
	data, err := json.Marshal(fact.Properties)
	if err != nil {
		return gamify.State{}, err
	}
	properties := map[string]json.RawMessage{}
	if err := json.Unmarshal(data, &properties); err != nil {
		return gamify.State{}, err
	}
	for name, value := range map[string]any{"type": fact.Type, "at": fact.Context.OccurredAt.UnixMilli(), "entityId": fact.EntityID, "localDate": fact.Context.LocalDate.Format(time.DateOnly), "timezone": fact.Context.Timezone, "source": fact.Source, "schemaVersion": 1} {
		if _, exists := properties[name]; exists {
			return gamify.State{}, activity.ErrInvalidCommand
		}
		encoded, err := json.Marshal(value)
		if err != nil {
			return gamify.State{}, err
		}
		properties[name] = encoded
	}
	payload, err := json.Marshal(properties)
	if err != nil {
		return gamify.State{}, err
	}
	event := Event{ID: fact.ID.String(), Feature: fact.Feature, Entity: ActivityEventEntity, EntityID: fact.ID.String(), Operation: OpInsert, Payload: payload, DeviceTime: fact.Context.OccurredAt.UnixMilli(), Timezone: fact.Context.Timezone}
	if err := event.validate(); err != nil {
		return gamify.State{}, activity.ErrInvalidCommand
	}
	claims, err := s.repo.ClaimEvents(ctx, tx, fact.UserID, []Event{event})
	if err != nil {
		return gamify.State{}, err
	}
	if claims[event.ID] == claimConflict {
		return gamify.State{}, activity.ErrConflict
	}
	if claims[event.ID] == claimFresh {
		if _, err := s.repo.Apply(ctx, tx, fact.UserID, StrategyLWW, []Event{event}, s.now()); err != nil {
			return gamify.State{}, err
		}
	}
	gamifier, ok := s.gamify.(transactionalGamifier)
	if !ok {
		return gamify.State{}, errors.New("transactional progression unavailable")
	}
	return gamifier.AwardBatchTx(ctx, tx, fact.UserID, awards)
}
