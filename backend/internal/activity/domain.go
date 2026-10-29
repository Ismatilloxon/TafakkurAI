// Package activity defines the common immutable command and fact boundaries.
package activity

import (
	"errors"
	"strings"
	"time"
	_ "time/tzdata"

	"github.com/google/uuid"
)

var (
	ErrInvalidCommand = errors.New("invalid activity command")
	ErrConflict       = errors.New("activity command identity conflict")
	ErrUnavailable    = errors.New("atomic activity integration unavailable")
)

// CommandContext carries actual occurrence and user civil-date attribution. No
// server timezone or placeholder date can silently stand in for missing context.
type CommandContext struct {
	EventID    string `json:"event_id" validate:"required,uuid"`
	LocalDate  string `json:"local_date" validate:"required,datetime=2006-01-02"`
	Timezone   string `json:"timezone" validate:"required,max=64"`
	OccurredAt int64  `json:"occurred_at" validate:"required,gt=0"`
}
type NormalizedContext struct {
	EventID    uuid.UUID
	LocalDate  time.Time
	Timezone   string
	OccurredAt time.Time
}

func (c CommandContext) Normalize(now time.Time) (NormalizedContext, error) {
	id, err := uuid.Parse(c.EventID)
	if err != nil || id == uuid.Nil {
		return NormalizedContext{}, ErrInvalidCommand
	}
	day, err := time.Parse(time.DateOnly, c.LocalDate)
	if err != nil || day.Format(time.DateOnly) != c.LocalDate {
		return NormalizedContext{}, ErrInvalidCommand
	}
	if c.Timezone == "" || strings.TrimSpace(c.Timezone) != c.Timezone || len(c.Timezone) > 64 {
		return NormalizedContext{}, ErrInvalidCommand
	}
	zone, err := time.LoadLocation(c.Timezone)
	if err != nil {
		return NormalizedContext{}, ErrInvalidCommand
	}
	at := time.UnixMilli(c.OccurredAt).UTC()
	if c.OccurredAt <= 0 || at.After(now.UTC().Add(24*time.Hour)) || at.In(zone).Format(time.DateOnly) != c.LocalDate {
		return NormalizedContext{}, ErrInvalidCommand
	}
	return NormalizedContext{EventID: id, LocalDate: day, Timezone: c.Timezone, OccurredAt: at}, nil
}

type Fact struct {
	ID                              uuid.UUID
	UserID                          uuid.UUID
	Feature, Type, EntityID, Source string
	Context                         NormalizedContext
	Properties                      any
}
