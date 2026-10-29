package auth

import (
	"context"
	"time"

	"github.com/google/uuid"
)

func (r *Repo) CreateSession(ctx context.Context, id, userID uuid.UUID, expires time.Time) error {
	_, err := r.pool.Exec(ctx, `INSERT INTO auth_sessions (id, user_id, expires_at) VALUES ($1, $2, $3)`, id, userID, expires)
	return err
}

func (r *Repo) SessionActive(ctx context.Context, id, userID uuid.UUID) (bool, error) {
	var active bool
	err := r.pool.QueryRow(ctx, `SELECT EXISTS (SELECT 1 FROM auth_sessions WHERE id = $1 AND user_id = $2 AND expires_at > now())`, id, userID).Scan(&active)
	return active, err
}

func (r *Repo) RevokeSession(ctx context.Context, id, userID uuid.UUID) error {
	_, err := r.pool.Exec(ctx, `DELETE FROM auth_sessions WHERE id = $1 AND user_id = $2`, id, userID)
	return err
}
