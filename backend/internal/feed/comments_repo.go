package feed

import (
	"context"
	"errors"
	"fmt"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgconn"
)

type commentRow struct {
	ID              uuid.UUID
	ThoughtID       uuid.UUID
	AuthorID        uuid.UUID
	ThoughtAuthorID uuid.UUID
	Text            string
	CreatedAt       time.Time
}

const commentColumns = `c.id, c.thought_id, c.user_id, t.user_id, c.text, c.created_at`

func scanComment(row pgx.Row) (commentRow, error) {
	var c commentRow
	err := row.Scan(&c.ID, &c.ThoughtID, &c.AuthorID, &c.ThoughtAuthorID, &c.Text, &c.CreatedAt)
	return c, err
}

// InsertCommentTx stores a comment under its client-chosen ID. A replay of the same
// command returns the stored row; the same ID with other content is ErrConflict.
func (r *Repo) InsertCommentTx(ctx context.Context, tx pgx.Tx, c commentRow) (commentRow, error) {
	_, err := tx.Exec(ctx, `
		INSERT INTO thought_comments (id, thought_id, user_id, text)
		VALUES ($1, $2, $3, $4)
		ON CONFLICT (id) DO NOTHING`,
		c.ID, c.ThoughtID, c.AuthorID, c.Text)
	if err != nil {
		var pgErr *pgconn.PgError
		if errors.As(err, &pgErr) && pgErr.Code == "23503" { // thought deleted meanwhile
			return commentRow{}, ErrNotFound
		}
		return commentRow{}, err
	}
	stored, err := scanComment(tx.QueryRow(ctx, `
		SELECT `+commentColumns+`
		FROM thought_comments c JOIN thoughts t ON t.id = c.thought_id
		WHERE c.id = $1`, c.ID))
	if err != nil {
		return commentRow{}, err
	}
	if stored.AuthorID != c.AuthorID || stored.ThoughtID != c.ThoughtID || stored.Text != c.Text {
		return commentRow{}, ErrConflict
	}
	return stored, nil
}

// CommentForDeleteTx locks one comment of a thread for an authorization decision.
func (r *Repo) CommentForDeleteTx(ctx context.Context, tx pgx.Tx, thoughtID, commentID uuid.UUID) (commentRow, error) {
	c, err := scanComment(tx.QueryRow(ctx, `
		SELECT `+commentColumns+`
		FROM thought_comments c JOIN thoughts t ON t.id = c.thought_id
		WHERE c.id = $1 AND c.thought_id = $2
		FOR UPDATE OF c`, commentID, thoughtID))
	if errors.Is(err, pgx.ErrNoRows) {
		return commentRow{}, ErrNotFound
	}
	return c, err
}

func (r *Repo) DeleteCommentTx(ctx context.Context, tx pgx.Tx, commentID uuid.UUID) error {
	_, err := tx.Exec(ctx, `DELETE FROM thought_comments WHERE id = $1`, commentID)
	return err
}

func (r *Repo) CommentCountTx(ctx context.Context, tx pgx.Tx, thoughtID uuid.UUID) (int, error) {
	var n int
	err := tx.QueryRow(ctx, `SELECT count(*) FROM thought_comments WHERE thought_id = $1`, thoughtID).Scan(&n)
	return n, err
}

// Comments returns up to limit comments of one thread oldest-first, strictly after
// (cursorTime, cursorID) when hasCursor is set, so a conversation reads in order.
func (r *Repo) Comments(ctx context.Context, thoughtID uuid.UUID, cursorTime time.Time, cursorID uuid.UUID, hasCursor bool, limit int) ([]commentRow, error) {
	query := `SELECT ` + commentColumns + `
		FROM thought_comments c JOIN thoughts t ON t.id = c.thought_id
		WHERE c.thought_id = $1`
	args := []any{thoughtID}
	if hasCursor {
		args = append(args, cursorTime, cursorID.String())
		query += fmt.Sprintf(` AND (c.created_at, c.id) > ($%d, $%d::uuid)`, len(args)-1, len(args))
	}
	args = append(args, limit)
	query += fmt.Sprintf(` ORDER BY c.created_at, c.id LIMIT $%d`, len(args))

	rows, err := r.pool.Query(ctx, query, args...)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var out []commentRow
	for rows.Next() {
		c, err := scanComment(rows)
		if err != nil {
			return nil, err
		}
		out = append(out, c)
	}
	return out, rows.Err()
}
