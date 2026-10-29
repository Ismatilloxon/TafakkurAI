package activity

import (
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"strings"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"
	"github.com/tafakkur/backend/internal/gamify"
)

type Command struct {
	Context                            CommandContext
	Feature, Type, SemanticKey, Source string
	Input                              any
}
type SourceResult struct {
	EntityID   string
	Properties any
	Snapshot   any
	Awards     []gamify.AwardCommand
}
type Result struct {
	Source       json.RawMessage
	Gamification gamify.State
	Applied      bool
}

// These interfaces are consumed by the orchestration layer. Feature domains do
// not depend on another domain's repository; source callbacks use owned Tx ports.
type TransactionRunner interface {
	Begin(context.Context) (pgx.Tx, error)
}
type Projector interface {
	ProjectActivityTx(context.Context, pgx.Tx, Fact, []gamify.AwardCommand) (gamify.State, error)
}
type Coordinator struct {
	transactions TransactionRunner
	projector    Projector
	now          func() time.Time
}

func NewCoordinator(transactions TransactionRunner, projector Projector) *Coordinator {
	return &Coordinator{transactions: transactions, projector: projector, now: time.Now}
}

func (s *Coordinator) Execute(ctx context.Context, userID uuid.UUID, command Command, write func(context.Context, pgx.Tx) (SourceResult, error)) (Result, error) {
	if s == nil || s.transactions == nil || s.projector == nil {
		return Result{}, ErrUnavailable
	}
	normalized, err := command.Context.Normalize(s.now())
	if err != nil {
		return Result{}, err
	}
	if userID == uuid.Nil || command.Feature == "" || len(command.Feature) > 64 || command.Type == "" || len(command.Type) > 64 || strings.TrimSpace(command.SemanticKey) == "" || len(command.SemanticKey) > 512 || command.Source == "" || len(command.Source) > 32 {
		return Result{}, ErrInvalidCommand
	}
	// Event ID is identity, not content. A second device with a different delivery
	// UUID can replay the same actual semantic command without another source write.
	document := struct {
		Feature, Type, SemanticKey, Source, LocalDate, Timezone string
		OccurredAt                                              int64
		Input                                                   any
	}{command.Feature, command.Type, command.SemanticKey, command.Source, command.Context.LocalDate, command.Context.Timezone, command.Context.OccurredAt, command.Input}
	encoded, err := json.Marshal(document)
	if err != nil {
		return Result{}, ErrInvalidCommand
	}
	hash := sha256.Sum256(encoded)
	fingerprint := hex.EncodeToString(hash[:])
	tx, err := s.transactions.Begin(ctx)
	if err != nil {
		return Result{}, err
	}
	defer tx.Rollback(ctx)
	// One user-scoped lock covers UUID and semantic-key lookup together and avoids
	// a race between two devices publishing the same intention under different IDs.
	if _, err := tx.Exec(ctx, `SELECT pg_advisory_xact_lock(hashtextextended($1,1))`, userID.String()); err != nil {
		return Result{}, err
	}
	lookup := func(query string, args ...any) (Result, bool, error) {
		var feature, key, storedHash string
		var source, progress []byte
		err := tx.QueryRow(ctx, query, args...).Scan(&feature, &key, &storedHash, &source, &progress)
		if errors.Is(err, pgx.ErrNoRows) {
			return Result{}, false, nil
		}
		if err != nil {
			return Result{}, false, err
		}
		if feature != command.Feature || key != command.SemanticKey || storedHash != fingerprint {
			return Result{}, true, ErrConflict
		}
		var state gamify.State
		if err := json.Unmarshal(progress, &state); err != nil {
			return Result{}, true, err
		}
		return Result{Source: source, Gamification: state, Applied: false}, true, nil
	}
	columns := `SELECT feature,semantic_key,fingerprint,source_snapshot,gamification_snapshot FROM activity_commands `
	if result, found, err := lookup(columns+`WHERE user_id=$1 AND event_id=$2`, userID, normalized.EventID); found || err != nil {
		return result, err
	}
	if result, found, err := lookup(columns+`WHERE user_id=$1 AND feature=$2 AND semantic_key=$3`, userID, command.Feature, command.SemanticKey); found || err != nil {
		return result, err
	}
	source, err := write(ctx, tx)
	if err != nil {
		return Result{}, err
	}
	if source.EntityID == "" || len(source.EntityID) > 512 {
		return Result{}, ErrInvalidCommand
	}
	awards := append([]gamify.AwardCommand(nil), source.Awards...)
	awards = append(awards, gamify.AwardCommand{Event: gamify.EventDailyCheckin, IdempotencyKey: "sync:daily:" + normalized.LocalDate.Format(time.DateOnly), LocalDate: normalized.LocalDate})
	state, err := s.projector.ProjectActivityTx(ctx, tx, Fact{ID: normalized.EventID, UserID: userID, Feature: command.Feature, Type: command.Type, EntityID: source.EntityID, Source: command.Source, Context: normalized, Properties: source.Properties}, awards)
	if err != nil {
		return Result{}, err
	}
	snapshot, err := json.Marshal(source.Snapshot)
	if err != nil {
		return Result{}, err
	}
	progress, err := json.Marshal(state)
	if err != nil {
		return Result{}, err
	}
	if _, err := tx.Exec(ctx, `INSERT INTO activity_commands(user_id,event_id,feature,semantic_key,fingerprint,source_snapshot,gamification_snapshot)
		VALUES($1,$2,$3,$4,$5,$6::jsonb,$7::jsonb)`, userID, normalized.EventID, command.Feature, command.SemanticKey, fingerprint, string(snapshot), string(progress)); err != nil {
		return Result{}, err
	}
	if err := tx.Commit(ctx); err != nil {
		return Result{}, err
	}
	return Result{Source: snapshot, Gamification: state, Applied: true}, nil
}
