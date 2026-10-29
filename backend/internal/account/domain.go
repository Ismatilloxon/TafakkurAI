// Package account coordinates irreversible account teardown across owned data.
package account

import (
	"errors"
	"time"

	"github.com/google/uuid"
)

var ErrUnauthorized = errors.New("deletion authorization invalid")
var ErrNotFound = errors.New("deletion not applied")
var ErrCancelled = errors.New("deletion cancelled")

// Authorization is a verified access-token identity. A signature alone does not
// authorize deletion: the repository also requires a live session or exact receipt.
type Authorization struct {
	UserID     uuid.UUID
	SessionID  uuid.UUID
	ExpiresAt  time.Time
	TokenProof string
}

type Receipt struct {
	Status                  string    `json:"status"`
	RequestID               uuid.UUID `json:"request_id"`
	DeletedAt               time.Time `json:"deleted_at"`
	AppleRevocationRequired bool      `json:"apple_revocation_required"`
}
type Cancellation struct {
	Status    string    `json:"status"`
	RequestID uuid.UUID `json:"request_id"`
}

func receipt(key uuid.UUID, deletedAt time.Time, mediaPending, applePending, automaticApplePending bool) Receipt {
	status := "deleted"
	if mediaPending || automaticApplePending {
		status = "pending_external_cleanup"
	}
	return Receipt{Status: status, RequestID: key, DeletedAt: deletedAt, AppleRevocationRequired: applePending}
}
