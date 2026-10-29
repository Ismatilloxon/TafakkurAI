package quran

import (
	"context"
	"errors"
	"fmt"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
)

type Repo struct{ pool *pgxpool.Pool }

func NewRepo(pool *pgxpool.Pool) *Repo { return &Repo{pool: pool} }

func (r *Repo) ListCards(ctx context.Context, userID uuid.UUID) ([]Card, error) {
	rows, err := r.pool.Query(ctx,
		`SELECT surah, ayah, state, stability, difficulty, due, last_review, reps, lapses, last_rating
		   FROM hifz_cards WHERE user_id = $1 ORDER BY surah, ayah`, userID)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var out []Card
	for rows.Next() {
		var c Card
		if err := rows.Scan(&c.Surah, &c.Ayah, &c.State, &c.Stability, &c.Difficulty,
			&c.Due, &c.LastReview, &c.Reps, &c.Lapses, &c.LastRating); err != nil {
			return nil, err
		}
		out = append(out, c)
	}
	return out, rows.Err()
}

// UpsertGradeTx persists the source write in the coordinator's transaction. The
// command ledger owns delivery and semantic deduplication; every callback invocation
// is therefore one distinct review. Historical reviews count without regressing the
// latest on-device schedule.
func (r *Repo) UpsertGradeTx(ctx context.Context, tx pgx.Tx, userID uuid.UUID, g Grade) error {
	if tx == nil {
		return errors.New("hifz source write requires a transaction")
	}
	lapse := 0
	if g.Rating == ratingAgain {
		lapse = 1
	}
	_, err := tx.Exec(ctx,
		`INSERT INTO hifz_cards
		     (user_id, surah, ayah, state, stability, difficulty, due, last_review,
		      reps, lapses, last_rating, updated_at)
		 VALUES ($1, $2, $3, $4, $5, $6, $7, $8, 1, $9, $10, now())
		 ON CONFLICT (user_id, surah, ayah) DO UPDATE SET
		     state = CASE WHEN hifz_cards.last_review IS NULL OR EXCLUDED.last_review >= hifz_cards.last_review
		         THEN EXCLUDED.state ELSE hifz_cards.state END,
		     stability = CASE WHEN hifz_cards.last_review IS NULL OR EXCLUDED.last_review >= hifz_cards.last_review
		         THEN EXCLUDED.stability ELSE hifz_cards.stability END,
		     difficulty = CASE WHEN hifz_cards.last_review IS NULL OR EXCLUDED.last_review >= hifz_cards.last_review
		         THEN EXCLUDED.difficulty ELSE hifz_cards.difficulty END,
		     due = CASE WHEN hifz_cards.last_review IS NULL OR EXCLUDED.last_review >= hifz_cards.last_review
		         THEN EXCLUDED.due ELSE hifz_cards.due END,
		     last_review = GREATEST(hifz_cards.last_review, EXCLUDED.last_review),
		     reps = hifz_cards.reps + 1,
		     lapses = hifz_cards.lapses + $9,
		     last_rating = CASE WHEN hifz_cards.last_review IS NULL OR EXCLUDED.last_review >= hifz_cards.last_review
		         THEN EXCLUDED.last_rating ELSE hifz_cards.last_rating END,
		     updated_at = now()`,
		userID, g.Surah, g.Ayah, g.State, g.Stability, g.Difficulty, g.Due, g.ReviewedAt,
		lapse, g.Rating)
	if err != nil {
		return fmt.Errorf("persist hifz review: %w", err)
	}
	return nil
}

func (r *Repo) GetPlan(ctx context.Context, userID uuid.UUID) (Plan, error) {
	var p Plan
	err := r.pool.QueryRow(ctx,
		`SELECT daily_new, review_cap FROM hifz_plans WHERE user_id = $1`, userID,
	).Scan(&p.DailyNew, &p.ReviewCap)
	if errors.Is(err, pgx.ErrNoRows) {
		return Plan{DailyNew: defaultDailyNew, ReviewCap: defaultReviewCap}, nil
	}
	return p, err
}

func (r *Repo) SavePlan(ctx context.Context, userID uuid.UUID, p Plan) error {
	_, err := r.pool.Exec(ctx,
		`INSERT INTO hifz_plans (user_id, daily_new, review_cap, updated_at)
		 VALUES ($1, $2, $3, now())
		 ON CONFLICT (user_id) DO UPDATE SET
		     daily_new = EXCLUDED.daily_new,
		     review_cap = EXCLUDED.review_cap,
		     updated_at = now()`,
		userID, p.DailyNew, p.ReviewCap)
	return err
}
