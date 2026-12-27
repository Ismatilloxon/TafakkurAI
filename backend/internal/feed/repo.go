// Package feed owns the "thoughts" social feed: posts, reposts, comments, the
// newest-first feed, and likes. It owns the thoughts, thought_likes and
// thought_comments tables, and fetches author display data through user.Service.
package feed

import (
	"context"
	"errors"
	"fmt"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
)

type Repo struct{ pool *pgxpool.Pool }

func NewRepo(pool *pgxpool.Pool) *Repo { return &Repo{pool: pool} }

// querier is satisfied by both the pool and a transaction.
type querier interface {
	QueryRow(ctx context.Context, sql string, args ...any) pgx.Row
}

type postRow struct {
	ID           uuid.UUID
	AuthorID     uuid.UUID
	Text         string
	LikeCount    int
	CommentCount int
	RepostCount  int
	CreatedAt    time.Time
	LikedByMe    bool
	RepostedByMe bool
	// Set on a repost row; the row's own text and counts are then meaningless.
	RepostOfID uuid.NullUUID
}

// postColumns selects a post with the flags of the viewer bound to $1. Comment and
// repost counts are derived on read through the thread and repost indexes.
const postColumns = `
	t.id, t.user_id, t.text, t.like_count, t.created_at, t.repost_of_id,
	(SELECT count(*) FROM thought_comments c WHERE c.thought_id = t.id),
	(SELECT count(*) FROM thoughts r WHERE r.repost_of_id = t.id),
	EXISTS (SELECT 1 FROM thought_likes l WHERE l.thought_id = t.id AND l.user_id = $1),
	EXISTS (SELECT 1 FROM thoughts r WHERE r.repost_of_id = t.id AND r.user_id = $1)`

func scanPost(row pgx.Row) (postRow, error) {
	var p postRow
	err := row.Scan(&p.ID, &p.AuthorID, &p.Text, &p.LikeCount, &p.CreatedAt, &p.RepostOfID,
		&p.CommentCount, &p.RepostCount, &p.LikedByMe, &p.RepostedByMe)
	return p, err
}

// InTx runs fn in one transaction, so a source write and its XP award commit or
// roll back together.
func (r *Repo) InTx(ctx context.Context, fn func(pgx.Tx) error) error {
	tx, err := r.pool.Begin(ctx)
	if err != nil {
		return err
	}
	defer tx.Rollback(ctx)
	if err := fn(tx); err != nil {
		return err
	}
	return tx.Commit(ctx)
}

func (r *Repo) Insert(ctx context.Context, authorID uuid.UUID, text string) (postRow, error) {
	p := postRow{ID: uuid.New(), AuthorID: authorID, Text: text}
	err := r.pool.QueryRow(ctx, `
		INSERT INTO thoughts (id, user_id, text)
		VALUES ($1, $2, $3)
		RETURNING like_count, created_at`,
		p.ID, authorID, text,
	).Scan(&p.LikeCount, &p.CreatedAt)
	return p, err
}

// Target maps a feed item to the thought it is about. A repost forwards every
// interaction to its original, so nothing ever attaches to a repost row.
func (r *Repo) Target(ctx context.Context, id uuid.UUID) (uuid.UUID, error) {
	return target(ctx, r.pool, id)
}

func (r *Repo) TargetTx(ctx context.Context, tx pgx.Tx, id uuid.UUID) (uuid.UUID, error) {
	return target(ctx, tx, id)
}

func target(ctx context.Context, q querier, id uuid.UUID) (uuid.UUID, error) {
	var original uuid.UUID
	err := q.QueryRow(ctx, `SELECT COALESCE(repost_of_id, id) FROM thoughts WHERE id = $1`, id).Scan(&original)
	if errors.Is(err, pgx.ErrNoRows) {
		return uuid.Nil, ErrNotFound
	}
	return original, err
}

// Feed returns up to limit posts newest-first. When hasCursor is set, only rows
// strictly older than (cursorTime, cursorID) are returned. Repost rows are left
// out unless includeReposts is set, so clients that predate reposts never see a
// blank post.
func (r *Repo) Feed(ctx context.Context, viewerID uuid.UUID, cursorTime time.Time, cursorID uuid.UUID, hasCursor, includeReposts bool, limit int) ([]postRow, error) {
	query := `SELECT ` + postColumns + ` FROM thoughts t WHERE TRUE`
	args := []any{viewerID}
	if !includeReposts {
		query += ` AND t.repost_of_id IS NULL`
	}
	if hasCursor {
		args = append(args, cursorTime, cursorID.String())
		query += fmt.Sprintf(` AND (t.created_at, t.id) < ($%d, $%d::uuid)`, len(args)-1, len(args))
	}
	args = append(args, limit)
	query += fmt.Sprintf(` ORDER BY t.created_at DESC, t.id DESC LIMIT $%d`, len(args))

	rows, err := r.pool.Query(ctx, query, args...)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var out []postRow
	for rows.Next() {
		p, err := scanPost(rows)
		if err != nil {
			return nil, err
		}
		out = append(out, p)
	}
	return out, rows.Err()
}

// Posts loads the given thoughts in one round trip, keyed by ID. A thought deleted
// since its ID was read is simply absent.
func (r *Repo) Posts(ctx context.Context, viewerID uuid.UUID, ids []uuid.UUID) (map[uuid.UUID]postRow, error) {
	out := make(map[uuid.UUID]postRow, len(ids))
	if len(ids) == 0 {
		return out, nil
	}
	keys := make([]string, len(ids))
	for i, id := range ids {
		keys[i] = id.String()
	}
	rows, err := r.pool.Query(ctx, `SELECT `+postColumns+` FROM thoughts t WHERE t.id = ANY($2::uuid[])`, viewerID, keys)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	for rows.Next() {
		p, err := scanPost(rows)
		if err != nil {
			return nil, err
		}
		out[p.ID] = p
	}
	return out, rows.Err()
}

// ToggleLike flips the viewer's like on a thought and returns the new state. A
// like on a repost lands on its original.
func (r *Repo) ToggleLike(ctx context.Context, thoughtID, userID uuid.UUID) (liked bool, count int, err error) {
	tx, err := r.pool.Begin(ctx)
	if err != nil {
		return false, 0, err
	}
	defer tx.Rollback(ctx)

	if thoughtID, err = target(ctx, tx, thoughtID); err != nil {
		return false, 0, err
	}

	var exists bool
	if err = tx.QueryRow(ctx,
		`SELECT EXISTS(SELECT 1 FROM thought_likes WHERE thought_id=$1 AND user_id=$2)`,
		thoughtID, userID).Scan(&exists); err != nil {
		return false, 0, err
	}

	if exists {
		if _, err = tx.Exec(ctx,
			`DELETE FROM thought_likes WHERE thought_id=$1 AND user_id=$2`, thoughtID, userID); err != nil {
			return false, 0, err
		}
		err = tx.QueryRow(ctx,
			`UPDATE thoughts SET like_count = GREATEST(like_count - 1, 0) WHERE id=$1 RETURNING like_count`,
			thoughtID).Scan(&count)
		liked = false
	} else {
		if _, err = tx.Exec(ctx,
			`INSERT INTO thought_likes (thought_id, user_id) VALUES ($1,$2) ON CONFLICT DO NOTHING`,
			thoughtID, userID); err != nil {
			return false, 0, err
		}
		err = tx.QueryRow(ctx,
			`UPDATE thoughts SET like_count = like_count + 1 WHERE id=$1 RETURNING like_count`,
			thoughtID).Scan(&count)
		liked = true
	}
	if errors.Is(err, pgx.ErrNoRows) {
		return false, 0, ErrNotFound
	}
	if err != nil {
		return false, 0, err
	}
	return liked, count, tx.Commit(ctx)
}

// InsertRepostTx records userID's repost of originalID. The event ID is the primary
// key and (original, user) is unique, so a replay or a second device is a no-op.
func (r *Repo) InsertRepostTx(ctx context.Context, tx pgx.Tx, id, userID, originalID uuid.UUID) error {
	_, err := tx.Exec(ctx, `
		INSERT INTO thoughts (id, user_id, text, repost_of_id)
		VALUES ($1, $2, '', $3)
		ON CONFLICT DO NOTHING`,
		id, userID, originalID)
	return err
}

func (r *Repo) DeleteRepostTx(ctx context.Context, tx pgx.Tx, userID, originalID uuid.UUID) error {
	_, err := tx.Exec(ctx, `DELETE FROM thoughts WHERE repost_of_id = $1 AND user_id = $2`, originalID, userID)
	return err
}

// RepostStateTx reads the outcome after a write instead of trusting the request,
// so concurrent devices converge on what is actually stored.
func (r *Repo) RepostStateTx(ctx context.Context, tx pgx.Tx, userID, originalID uuid.UUID) (reposted bool, count int, err error) {
	err = tx.QueryRow(ctx, `
		SELECT EXISTS (SELECT 1 FROM thoughts WHERE repost_of_id = $1 AND user_id = $2),
		       (SELECT count(*) FROM thoughts WHERE repost_of_id = $1)`,
		originalID, userID).Scan(&reposted, &count)
	return reposted, count, err
}
