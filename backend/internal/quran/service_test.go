package quran

import (
	"context"
	"encoding/json"
	"errors"
	"math"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"

	"github.com/tafakkur/backend/internal/activity"
	"github.com/tafakkur/backend/internal/gamify"
)

func validGrade() Grade {
	at := time.Now().UTC().Add(-time.Hour).Truncate(time.Millisecond)
	return Grade{
		Context: ReviewContext{
			EventID: uuid.NewString(), LocalDate: at.Add(5 * time.Hour).Format(time.DateOnly),
			Timezone: "Asia/Tashkent", OccurredAt: at.UnixMilli(),
		},
		Surah: 1, Ayah: 7, Rating: 3, ReviewedAt: at, State: stateReview,
		Stability: 5, Difficulty: 4, Due: at.Add(5 * 24 * time.Hour),
	}
}

func TestGradeDomainValidation(t *testing.T) {
	cases := []struct {
		name   string
		change func(*Grade)
		want   error
	}{
		{"invalid ayah", func(g *Grade) { g.Ayah = 8 }, ErrInvalidRef},
		{"missing rating", func(g *Grade) { g.Rating = 0 }, ErrInvalidGrade},
		{"unknown rating", func(g *Grade) { g.Rating = 5 }, ErrInvalidGrade},
		{"unknown state", func(g *Grade) { g.State = 4 }, ErrInvalidGrade},
		{"negative stability", func(g *Grade) { g.Stability = -1 }, ErrInvalidGrade},
		{"nan stability", func(g *Grade) { g.Stability = math.NaN() }, ErrInvalidGrade},
		{"infinite difficulty", func(g *Grade) { g.Difficulty = math.Inf(1) }, ErrInvalidGrade},
		{"missing review instant", func(g *Grade) { g.ReviewedAt = time.Time{} }, ErrInvalidGrade},
		{"missing due instant", func(g *Grade) { g.Due = time.Time{} }, ErrInvalidGrade},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			g := validGrade()
			tc.change(&g)
			if err := validateGrade(g); !errors.Is(err, tc.want) {
				t.Fatalf("validateGrade() error = %v, want %v", err, tc.want)
			}
		})
	}
}

func TestReviewCommandRejectsMissingOrInconsistentMetadata(t *testing.T) {
	cases := []struct {
		name   string
		change func(*Grade)
	}{
		{"missing event id", func(g *Grade) { g.Context.EventID = "" }},
		{"invalid event id", func(g *Grade) { g.Context.EventID = "review" }},
		{"missing local date", func(g *Grade) { g.Context.LocalDate = "" }},
		{"invalid local date", func(g *Grade) { g.Context.LocalDate = "2026-02-30" }},
		{"missing timezone", func(g *Grade) { g.Context.Timezone = "" }},
		{"invalid timezone", func(g *Grade) { g.Context.Timezone = "Invalid/Zone" }},
		{"missing occurred at", func(g *Grade) { g.Context.OccurredAt = 0 }},
		{"mismatched instant", func(g *Grade) { g.Context.OccurredAt++ }},
		{"mismatched civil date", func(g *Grade) { g.Context.LocalDate = g.ReviewedAt.Add(29 * time.Hour).Format(time.DateOnly) }},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			g := validGrade()
			tc.change(&g)
			if _, _, err := reviewCommand(g, time.Now()); !errors.Is(err, activity.ErrInvalidCommand) {
				t.Fatalf("reviewCommand() error = %v, want invalid command", err)
			}
		})
	}
}

func TestReviewCommandUsesCivilDateAndExactSourceScope(t *testing.T) {
	g := validGrade()
	at := time.Date(2025, 1, 2, 22, 30, 0, 0, time.UTC)
	g.ReviewedAt, g.Due = at, at.Add(24*time.Hour)
	g.Context.OccurredAt, g.Context.LocalDate = at.UnixMilli(), "2025-01-03"
	command, normalized, err := reviewCommand(g, at.Add(24*time.Hour))
	if err != nil {
		t.Fatal(err)
	}
	if normalized.LocalDate.Format(time.DateOnly) != "2025-01-03" {
		t.Fatalf("local date = %v, want January 3 in Tashkent", normalized.LocalDate)
	}
	if command.Feature != "hifz" || command.Type != "ayah_reviewed" || command.Source != "api" {
		t.Fatalf("unexpected activity command: %+v", command)
	}
	if command.SemanticKey != "1:7:1735857000000" {
		t.Fatalf("semantic key = %q", command.SemanticKey)
	}
	properties, ok := command.Input.(reviewProperties)
	if !ok || properties.Surah != 1 || properties.Ayah != 7 || properties.Rating != 3 || properties.ReviewedAt != at.UnixMilli() {
		t.Fatalf("source input lost exact review scope: %+v", command.Input)
	}
	encoded, err := json.Marshal(command.Input)
	if err != nil {
		t.Fatal(err)
	}
	var fields map[string]any
	if err := json.Unmarshal(encoded, &fields); err != nil {
		t.Fatal(err)
	}
	if _, ok := fields["event_id"]; ok {
		t.Fatal("delivery identity entered business input hash")
	}
}

func TestGradeFailsClosedWithoutCoordinator(t *testing.T) {
	_, err := NewService(nil).Grade(context.Background(), uuid.New(), validGrade())
	if !errors.Is(err, activity.ErrUnavailable) {
		t.Fatalf("Grade() error = %v, want unavailable", err)
	}
}

type gradeRepoStub struct {
	writes int
	grade  Grade
	err    error
}

func (*gradeRepoStub) ListCards(context.Context, uuid.UUID) ([]Card, error) { return nil, nil }
func (*gradeRepoStub) GetPlan(context.Context, uuid.UUID) (Plan, error)     { return Plan{}, nil }
func (*gradeRepoStub) SavePlan(context.Context, uuid.UUID, Plan) error      { return nil }
func (r *gradeRepoStub) UpsertGradeTx(_ context.Context, _ pgx.Tx, _ uuid.UUID, g Grade) error {
	r.writes++
	r.grade = g
	return r.err
}

type executorStub struct {
	runSource bool
	command   activity.Command
	source    activity.SourceResult
	result    activity.Result
	err       error
}

func (e *executorStub) Execute(ctx context.Context, _ uuid.UUID, command activity.Command,
	write func(context.Context, pgx.Tx) (activity.SourceResult, error)) (activity.Result, error) {
	e.command = command
	if e.err != nil {
		return activity.Result{}, e.err
	}
	if e.runSource {
		source, err := write(ctx, nil)
		if err != nil {
			return activity.Result{}, err
		}
		e.source = source
	}
	return e.result, nil
}

func TestGradeCoordinatesSourceAndGraduationAward(t *testing.T) {
	g := validGrade()
	repo := &gradeRepoStub{}
	executor := &executorStub{runSource: true, result: activity.Result{
		Source: json.RawMessage(`{"ok":true}`), Gamification: gamify.State{Streak: 2, Level: 1, XP: 23, XPNext: 100}, Applied: true,
	}}
	s := &service{repo: repo, coordinator: executor}
	result, err := s.Grade(context.Background(), uuid.New(), g)
	if err != nil {
		t.Fatal(err)
	}
	if repo.writes != 1 || !repo.grade.ReviewedAt.Equal(g.ReviewedAt) {
		t.Fatalf("source writes = %d, grade = %+v", repo.writes, repo.grade)
	}
	if executor.source.EntityID != "1:7" || len(executor.source.Awards) != 1 {
		t.Fatalf("source result = %+v", executor.source)
	}
	award := executor.source.Awards[0]
	if award.Event != gamify.EventAyahMemorized || award.IdempotencyKey != "ayah:1:7" || award.LocalDate.Format(time.DateOnly) != g.Context.LocalDate {
		t.Fatalf("graduation award = %+v", award)
	}
	if !result.OK || !result.Applied || result.Gamification != executor.result.Gamification {
		t.Fatalf("grade result = %+v", result)
	}
}

func TestGradeReplayUsesOriginalSnapshotAndProgress(t *testing.T) {
	repo := &gradeRepoStub{}
	executor := &executorStub{result: activity.Result{
		Source: json.RawMessage(`{"ok":true}`), Gamification: gamify.State{Streak: 3, Level: 2, XP: 8, XPNext: 150}, Applied: false,
	}}
	result, err := (&service{repo: repo, coordinator: executor}).Grade(context.Background(), uuid.New(), validGrade())
	if err != nil {
		t.Fatal(err)
	}
	if repo.writes != 0 || !result.OK || result.Applied || result.Gamification != executor.result.Gamification {
		t.Fatalf("replay wrote source or changed original result: writes=%d result=%+v", repo.writes, result)
	}
}

func TestGradeSourceFailurePropagatesAndNoAwardResultIsReturned(t *testing.T) {
	failure := errors.New("source unavailable")
	repo := &gradeRepoStub{err: failure}
	executor := &executorStub{runSource: true}
	result, err := (&service{repo: repo, coordinator: executor}).Grade(context.Background(), uuid.New(), validGrade())
	if !errors.Is(err, failure) || result != (GradeResult{}) || executor.source.EntityID != "" {
		t.Fatalf("source failure = %v, result = %+v, coordinator source = %+v", err, result, executor.source)
	}
}

func TestLearningGradeAddsNoGraduationAward(t *testing.T) {
	g := validGrade()
	g.State = 1
	executor := &executorStub{runSource: true, result: activity.Result{Source: json.RawMessage(`{"ok":true}`)}}
	_, err := (&service{repo: &gradeRepoStub{}, coordinator: executor}).Grade(context.Background(), uuid.New(), g)
	if err != nil {
		t.Fatal(err)
	}
	if len(executor.source.Awards) != 0 {
		t.Fatalf("learning review awarded graduation: %+v", executor.source.Awards)
	}
}
