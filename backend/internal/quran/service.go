package quran

import (
	"context"
	"encoding/json"
	"fmt"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"

	"github.com/tafakkur/backend/internal/activity"
	"github.com/tafakkur/backend/internal/gamify"
)

type Service interface {
	Cards(ctx context.Context, userID uuid.UUID) ([]Card, error)
	Grade(ctx context.Context, userID uuid.UUID, g Grade) (GradeResult, error)
	Plan(ctx context.Context, userID uuid.UUID) (Plan, error)
	SavePlan(ctx context.Context, userID uuid.UUID, p Plan) (Plan, error)
}

// The application consumes persistence and transaction orchestration interfaces; the
// domain's ayah and schedule rules do not depend on either boundary.
type repository interface {
	ListCards(context.Context, uuid.UUID) ([]Card, error)
	UpsertGradeTx(context.Context, pgx.Tx, uuid.UUID, Grade) error
	GetPlan(context.Context, uuid.UUID) (Plan, error)
	SavePlan(context.Context, uuid.UUID, Plan) error
}

type activityExecutor interface {
	Execute(context.Context, uuid.UUID, activity.Command,
		func(context.Context, pgx.Tx) (activity.SourceResult, error)) (activity.Result, error)
}

type service struct {
	repo        repository
	coordinator activityExecutor
}

// NewService's optional coordinator preserves existing read and plan callers. Grade
// fails closed when transaction orchestration has not been configured.
func NewService(repo *Repo, coordinators ...*activity.Coordinator) Service {
	s := &service{repo: repo}
	if len(coordinators) > 0 && coordinators[0] != nil {
		s.coordinator = coordinators[0]
	}
	return s
}

type GradeResult struct {
	OK           bool
	Gamification gamify.State
	Applied      bool
}

type gradeSnapshot struct {
	OK bool `json:"ok"`
}

// reviewProperties is the exact scope and on-device schedule of one review. These
// values become the immutable fact used by plan, habits, learning and balance.
type reviewProperties struct {
	Surah      int     `json:"surah"`
	Ayah       int     `json:"ayah"`
	Rating     int     `json:"rating"`
	ReviewedAt int64   `json:"reviewed_at"`
	State      int     `json:"state"`
	Stability  float64 `json:"stability"`
	Difficulty float64 `json:"difficulty"`
	Due        int64   `json:"due"`
}

func propertiesFor(g Grade) reviewProperties {
	return reviewProperties{
		Surah: g.Surah, Ayah: g.Ayah, Rating: g.Rating,
		ReviewedAt: g.ReviewedAt.UnixMilli(), State: g.State,
		Stability: g.Stability, Difficulty: g.Difficulty, Due: g.Due.UnixMilli(),
	}
}

func reviewCommand(g Grade, now time.Time) (activity.Command, activity.NormalizedContext, error) {
	if err := validateGrade(g); err != nil {
		return activity.Command{}, activity.NormalizedContext{}, err
	}
	commandContext := activity.CommandContext{
		EventID: g.Context.EventID, LocalDate: g.Context.LocalDate,
		Timezone: g.Context.Timezone, OccurredAt: g.Context.OccurredAt,
	}
	normalized, err := commandContext.Normalize(now)
	if err != nil {
		return activity.Command{}, activity.NormalizedContext{}, err
	}
	if normalized.OccurredAt.UnixMilli() != g.ReviewedAt.UnixMilli() {
		return activity.Command{}, activity.NormalizedContext{},
			fmt.Errorf("%w: reviewed_at must equal occurred_at", activity.ErrInvalidCommand)
	}
	location, err := time.LoadLocation(normalized.Timezone)
	if err != nil {
		return activity.Command{}, activity.NormalizedContext{},
			fmt.Errorf("%w: invalid review timezone", activity.ErrInvalidCommand)
	}
	if normalized.OccurredAt.In(location).Format(time.DateOnly) != normalized.LocalDate.Format(time.DateOnly) {
		return activity.Command{}, activity.NormalizedContext{},
			fmt.Errorf("%w: local_date must match the review instant in timezone", activity.ErrInvalidCommand)
	}
	return activity.Command{
		Context: commandContext, Feature: "hifz", Type: "ayah_reviewed", Source: "api",
		SemanticKey: fmt.Sprintf("%d:%d:%d", g.Surah, g.Ayah, g.ReviewedAt.UnixMilli()),
		Input:       propertiesFor(g),
	}, normalized, nil
}

func (s *service) Cards(ctx context.Context, userID uuid.UUID) ([]Card, error) {
	return s.repo.ListCards(ctx, userID)
}

func (s *service) Grade(ctx context.Context, userID uuid.UUID, g Grade) (GradeResult, error) {
	command, normalized, err := reviewCommand(g, time.Now())
	if err != nil {
		return GradeResult{}, err
	}
	if userID == uuid.Nil {
		return GradeResult{}, fmt.Errorf("%w: user id is required", activity.ErrInvalidCommand)
	}
	if s.coordinator == nil {
		return GradeResult{}, activity.ErrUnavailable
	}
	// Normalize source timestamps to the same precision and timezone as the immutable
	// event. This also makes equivalent direct service calls share one input hash.
	g.ReviewedAt = normalized.OccurredAt.UTC()
	g.Due = time.UnixMilli(g.Due.UnixMilli()).UTC()
	result, err := s.coordinator.Execute(ctx, userID, command,
		func(ctx context.Context, tx pgx.Tx) (activity.SourceResult, error) {
			if err := s.repo.UpsertGradeTx(ctx, tx, userID, g); err != nil {
				return activity.SourceResult{}, fmt.Errorf("record hifz source review: %w", err)
			}
			var awards []gamify.AwardCommand
			if g.State == stateReview {
				// Preserve the established semantic key: an ayah earns graduation XP
				// once even when later reviews use new delivery IDs or local dates.
				awards = []gamify.AwardCommand{{
					Event:          gamify.EventAyahMemorized,
					IdempotencyKey: fmt.Sprintf("ayah:%d:%d", g.Surah, g.Ayah),
					LocalDate:      normalized.LocalDate,
				}}
			}
			return activity.SourceResult{
				EntityID: fmt.Sprintf("%d:%d", g.Surah, g.Ayah), Properties: propertiesFor(g),
				Snapshot: gradeSnapshot{OK: true}, Awards: awards,
			}, nil
		})
	if err != nil {
		return GradeResult{}, err
	}
	var snapshot gradeSnapshot
	if err := json.Unmarshal(result.Source, &snapshot); err != nil {
		return GradeResult{}, fmt.Errorf("decode recorded hifz review result: %w", err)
	}
	return GradeResult{OK: snapshot.OK, Gamification: result.Gamification, Applied: result.Applied}, nil
}

func (s *service) Plan(ctx context.Context, userID uuid.UUID) (Plan, error) {
	return s.repo.GetPlan(ctx, userID)
}

func (s *service) SavePlan(ctx context.Context, userID uuid.UUID, p Plan) (Plan, error) {
	if err := s.repo.SavePlan(ctx, userID, p); err != nil {
		return Plan{}, err
	}
	return p, nil
}
