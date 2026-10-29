package account

import (
	"context"
	"errors"
	"fmt"
	"strconv"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
)

type Repo struct{ pool *pgxpool.Pool }

func NewRepo(pool *pgxpool.Pool) *Repo { return &Repo{pool: pool} }

func readReceipt(ctx context.Context, q interface {
	QueryRow(context.Context, string, ...any) pgx.Row
}, a Authorization, key uuid.UUID) (Receipt, error) {
	var at time.Time
	var media, apple, automaticApple bool
	err := q.QueryRow(ctx, `SELECT deleted_at, media_pending, apple_revocation_required, apple_token_ciphertext IS NOT NULL
		FROM account_deletions WHERE user_id=$1 AND session_id=$2 AND idempotency_key=$3
		AND token_proof=$4 AND replay_expires_at > now()`, a.UserID, a.SessionID, key, a.TokenProof).Scan(&at, &media, &apple, &automaticApple)
	if errors.Is(err, pgx.ErrNoRows) {
		return Receipt{}, ErrUnauthorized
	}
	if err != nil {
		return Receipt{}, fmt.Errorf("read deletion receipt: %w", err)
	}
	return receipt(key, at, media, apple, automaticApple), nil
}

func (r *Repo) Status(ctx context.Context, a Authorization, key uuid.UUID) (Receipt, error) {
	tx, err := r.pool.Begin(ctx)
	if err != nil {
		return Receipt{}, err
	}
	defer tx.Rollback(ctx)
	// Drain a running deletion before determining that no command applied. The
	// only definitive no-receipt answer requires the still-live bound session.
	var owner uuid.UUID
	err = tx.QueryRow(ctx, `SELECT id FROM users WHERE id=$1 FOR SHARE`, a.UserID).Scan(&owner)
	if err != nil && !errors.Is(err, pgx.ErrNoRows) {
		return Receipt{}, err
	}
	result, receiptErr := readReceipt(ctx, tx, a, key)
	if receiptErr == nil {
		return result, nil
	}
	if !errors.Is(receiptErr, ErrUnauthorized) {
		return Receipt{}, receiptErr
	}
	var active bool
	if err := tx.QueryRow(ctx, `SELECT EXISTS(SELECT 1 FROM auth_sessions WHERE id=$1 AND user_id=$2 AND expires_at>now())`, a.SessionID, a.UserID).Scan(&active); err != nil {
		return Receipt{}, err
	}
	if active {
		return Receipt{}, ErrNotFound
	}
	return Receipt{}, ErrUnauthorized
}

// Delete serializes on the user row. Its FK lock also drains concurrent source
// writes; no later write can repopulate the old account after this transaction.
func (r *Repo) Delete(ctx context.Context, a Authorization, key uuid.UUID, mediaConfigured bool, appleToken []byte) (Receipt, error) {
	tx, err := r.pool.Begin(ctx)
	if err != nil {
		return Receipt{}, fmt.Errorf("begin account deletion: %w", err)
	}
	defer tx.Rollback(ctx)
	var provider, subject string
	var phone *string
	err = tx.QueryRow(ctx, `SELECT provider, provider_subject, phone FROM users WHERE id=$1 FOR UPDATE`, a.UserID).Scan(&provider, &subject, &phone)
	if errors.Is(err, pgx.ErrNoRows) {
		return readReceipt(ctx, tx, a, key)
	}
	if err != nil {
		return Receipt{}, fmt.Errorf("lock account deletion: %w", err)
	}
	var active bool
	err = tx.QueryRow(ctx, `SELECT EXISTS(SELECT 1 FROM auth_sessions WHERE id=$1 AND user_id=$2 AND expires_at>now())`, a.SessionID, a.UserID).Scan(&active)
	if err != nil {
		return Receipt{}, fmt.Errorf("authorize account deletion: %w", err)
	}
	if !active {
		return Receipt{}, ErrUnauthorized
	}
	if !time.Now().Before(a.ExpiresAt) {
		return Receipt{}, ErrUnauthorized
	}
	var cancelled bool
	if err := tx.QueryRow(ctx, `SELECT EXISTS(SELECT 1 FROM account_deletion_cancellations WHERE user_id=$1 AND idempotency_key=$2 AND expires_at>now())`, a.UserID, key).Scan(&cancelled); err != nil {
		return Receipt{}, err
	}
	if cancelled {
		return Receipt{}, ErrCancelled
	}
	// If storage was disabled after an earlier upload, still retain the cleanup
	// job; an unavailable provider is not proof that its public objects vanished.
	var historicalPhoto bool
	err = tx.QueryRow(ctx, `SELECT EXISTS(SELECT 1 FROM profiles WHERE user_id=$1
		AND position('/avatars/' || $1::text || '/' in photo_url)>0)`, a.UserID).Scan(&historicalPhoto)
	if err != nil {
		return Receipt{}, fmt.Errorf("inspect account photo ownership: %w", err)
	}
	mediaConfigured = mediaConfigured || historicalPhoto

	// These short-lived credentials do not have a user FK. Remove artifacts for
	// this verified identity, without deleting another provider's user account.
	if phone != nil {
		if _, err := tx.Exec(ctx, `DELETE FROM otp_challenges WHERE phone=$1`, *phone); err != nil {
			return Receipt{}, fmt.Errorf("delete account OTP challenges: %w", err)
		}
	}
	if provider == "telegram" {
		id, err := strconv.ParseInt(subject, 10, 64)
		if err != nil {
			return Receipt{}, fmt.Errorf("invalid stored telegram identity")
		}
		if _, err := tx.Exec(ctx, `DELETE FROM telegram_auth_codes WHERE telegram_id=$1`, id); err != nil {
			return Receipt{}, fmt.Errorf("delete account Telegram codes: %w", err)
		}
	}
	// FK cascades remove likes but cannot maintain the denormalized count on
	// another user's posts. Correct that projection in the same transaction.
	if _, err := tx.Exec(ctx, `WITH removed AS (
		DELETE FROM thought_likes WHERE user_id=$1 RETURNING thought_id
	), counts AS (SELECT thought_id, count(*)::integer AS n FROM removed GROUP BY thought_id)
	UPDATE thoughts SET like_count=GREATEST(0,like_count-counts.n)
	FROM counts WHERE thoughts.id=counts.thought_id`, a.UserID); err != nil {
		return Receipt{}, fmt.Errorf("remove account likes: %w", err)
	}
	var deletedAt time.Time
	apple := provider == "apple"
	if !apple {
		appleToken = nil
	}
	err = tx.QueryRow(ctx, `INSERT INTO account_deletions
		(user_id,session_id,idempotency_key,replay_expires_at,media_pending,media_not_before,apple_revocation_required,apple_token_ciphertext,token_proof)
		VALUES ($1,$2,$3,now()+interval '7 days',$4,now()+interval '1 minute',$5,$6,$7) RETURNING deleted_at`,
		a.UserID, a.SessionID, key, mediaConfigured, apple, appleToken, a.TokenProof).Scan(&deletedAt)
	if err != nil {
		return Receipt{}, fmt.Errorf("record account deletion: %w", err)
	}
	// Current schema cascades profiles, interests, posts, conversations/messages,
	// tracker/sleep/gratitude/hifz/learning state, sync events/projections, XP and
	// streak ledgers, OAuth states and EVERY authentication session atomically.
	if _, err := tx.Exec(ctx, `DELETE FROM users WHERE id=$1`, a.UserID); err != nil {
		return Receipt{}, fmt.Errorf("erase account: %w", err)
	}
	if err := tx.Commit(ctx); err != nil {
		return Receipt{}, fmt.Errorf("commit account deletion: %w", err)
	}
	return receipt(key, deletedAt, mediaConfigured, apple, len(appleToken) > 0), nil
}

// CleanupOne holds a bounded transaction while processing one durable job.
// SKIP LOCKED permits a retry worker and concurrent polling without duplicate work.
func (r *Repo) CleanupOne(ctx context.Context, clean func(context.Context, uuid.UUID) error) (bool, error) {
	tx, err := r.pool.Begin(ctx)
	if err != nil {
		return false, err
	}
	defer tx.Rollback(ctx)
	var id uuid.UUID
	err = tx.QueryRow(ctx, `SELECT user_id FROM account_deletions WHERE media_pending
		AND media_not_before<=now() ORDER BY media_not_before LIMIT 1 FOR UPDATE SKIP LOCKED`).Scan(&id)
	if errors.Is(err, pgx.ErrNoRows) {
		return false, nil
	}
	if err != nil {
		return false, err
	}
	if err := clean(ctx, id); err != nil {
		// Persist a bounded backoff rather than hot-looping a failed provider.
		if _, updateErr := tx.Exec(ctx, `UPDATE account_deletions SET media_not_before=now()+interval '1 minute' WHERE user_id=$1`, id); updateErr != nil {
			return true, updateErr
		}
		if commitErr := tx.Commit(ctx); commitErr != nil {
			return true, commitErr
		}
		return true, errors.New("account media cleanup unavailable")
	}
	if _, err := tx.Exec(ctx, `UPDATE account_deletions SET media_pending=false WHERE user_id=$1`, id); err != nil {
		return true, err
	}
	return true, tx.Commit(ctx)
}

func (r *Repo) PruneReceipts(ctx context.Context) error {
	_, err := r.pool.Exec(ctx, `DELETE FROM account_deletions WHERE user_id IN (
		SELECT user_id FROM account_deletions WHERE replay_expires_at<now()
		AND NOT media_pending AND apple_token_ciphertext IS NULL LIMIT 100)`)
	if err != nil {
		return err
	}
	_, err = r.pool.Exec(ctx, `DELETE FROM account_deletion_cancellations WHERE (user_id,idempotency_key) IN (
		SELECT user_id,idempotency_key FROM account_deletion_cancellations WHERE expires_at<now() LIMIT 100)`)
	return err
}

// Cancel locks the SAME user row as Delete. A receipt wins if deletion already
// committed. Otherwise an active session can only fence this exact command;
// it cannot erase anything or gain general authorization with an expired JWT.
func (r *Repo) Cancel(ctx context.Context, a Authorization, key uuid.UUID) (*Receipt, error) {
	tx, err := r.pool.Begin(ctx)
	if err != nil {
		return nil, err
	}
	defer tx.Rollback(ctx)
	var owner uuid.UUID
	err = tx.QueryRow(ctx, `SELECT id FROM users WHERE id=$1 FOR UPDATE`, a.UserID).Scan(&owner)
	if errors.Is(err, pgx.ErrNoRows) {
		result, err := readReceipt(ctx, tx, a, key)
		if err != nil {
			return nil, err
		}
		return &result, nil
	}
	if err != nil {
		return nil, err
	}
	var sid uuid.UUID
	var proof string
	err = tx.QueryRow(ctx, `SELECT session_id,token_proof FROM account_deletion_cancellations WHERE user_id=$1 AND idempotency_key=$2`, a.UserID, key).Scan(&sid, &proof)
	if err == nil {
		if sid != a.SessionID || proof != a.TokenProof {
			return nil, ErrUnauthorized
		}
		return nil, nil
	}
	if !errors.Is(err, pgx.ErrNoRows) {
		return nil, err
	}
	var active bool
	if err := tx.QueryRow(ctx, `SELECT EXISTS(SELECT 1 FROM auth_sessions WHERE id=$1 AND user_id=$2 AND expires_at>now())`, a.SessionID, a.UserID).Scan(&active); err != nil {
		return nil, err
	}
	if !active {
		return nil, ErrUnauthorized
	}
	if _, err := tx.Exec(ctx, `INSERT INTO account_deletion_cancellations(user_id,idempotency_key,session_id,token_proof) VALUES($1,$2,$3,$4)`, a.UserID, key, a.SessionID, a.TokenProof); err != nil {
		return nil, err
	}
	return nil, tx.Commit(ctx)
}

func (r *Repo) CleanupAuthorizationOne(ctx context.Context, clean func(context.Context, uuid.UUID, []byte) error) (bool, error) {
	tx, err := r.pool.Begin(ctx)
	if err != nil {
		return false, err
	}
	defer tx.Rollback(ctx)
	var id uuid.UUID
	var data []byte
	err = tx.QueryRow(ctx, `SELECT user_id,apple_token_ciphertext FROM account_deletions
		WHERE apple_token_ciphertext IS NOT NULL AND apple_not_before<=now()
		ORDER BY apple_not_before LIMIT 1 FOR UPDATE SKIP LOCKED`).Scan(&id, &data)
	if errors.Is(err, pgx.ErrNoRows) {
		return false, nil
	}
	if err != nil {
		return false, err
	}
	if err := clean(ctx, id, data); err != nil {
		if _, err := tx.Exec(ctx, `UPDATE account_deletions SET apple_not_before=now()+interval '1 minute' WHERE user_id=$1`, id); err != nil {
			return true, err
		}
		if err := tx.Commit(ctx); err != nil {
			return true, err
		}
		return true, errors.New("provider authorization cleanup unavailable")
	}
	if _, err := tx.Exec(ctx, `UPDATE account_deletions SET apple_token_ciphertext=NULL,apple_revocation_required=false WHERE user_id=$1`, id); err != nil {
		return true, err
	}
	return true, tx.Commit(ctx)
}
