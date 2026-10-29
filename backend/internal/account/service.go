package account

import (
	"context"
	"log/slog"
	"time"

	"github.com/google/uuid"
)

// MediaCleaner is consumed here: media storage owns key listing/deletion.
type MediaCleaner interface {
	AccountMediaConfigured() bool
	DeleteAccountMedia(context.Context, uuid.UUID) error
}
type Repository interface {
	Delete(context.Context, Authorization, uuid.UUID, bool, []byte) (Receipt, error)
	Status(context.Context, Authorization, uuid.UUID) (Receipt, error)
	CleanupOne(context.Context, func(context.Context, uuid.UUID) error) (bool, error)
	CleanupAuthorizationOne(context.Context, func(context.Context, uuid.UUID, []byte) error) (bool, error)
	PruneReceipts(context.Context) error
	Cancel(context.Context, Authorization, uuid.UUID) (*Receipt, error)
}
type Service struct {
	repo     Repository
	media    MediaCleaner
	provider ProviderCleaner
}
type ProviderCleaner interface {
	CaptureAccountAuthorization(context.Context, uuid.UUID) ([]byte, error)
	DeleteAccountAuthorization(context.Context, uuid.UUID, []byte) error
}

func NewService(repo Repository, media MediaCleaner) *Service {
	return &Service{repo: repo, media: media}
}
func (s *Service) SetProviderCleaner(cleaner ProviderCleaner) { s.provider = cleaner }
func (s *Service) Delete(ctx context.Context, a Authorization, key uuid.UUID) (Receipt, error) {
	var data []byte
	if s.provider != nil {
		var err error
		data, err = s.provider.CaptureAccountAuthorization(ctx, a.UserID)
		if err != nil {
			return Receipt{}, err
		}
	}
	return s.repo.Delete(ctx, a, key, s.media != nil && s.media.AccountMediaConfigured(), data)
}
func (s *Service) Status(ctx context.Context, a Authorization, key uuid.UUID) (Receipt, error) {
	return s.repo.Status(ctx, a, key)
}
func (s *Service) Cancel(ctx context.Context, a Authorization, key uuid.UUID) (*Receipt, error) {
	return s.repo.Cancel(ctx, a, key)
}

// Run owns its ticker and exits on cancellation. The caller waits for Run before
// closing PostgreSQL. Every pass has a timeout and bounded job count.
func (s *Service) Run(ctx context.Context) {
	ticker := time.NewTicker(30 * time.Second)
	defer ticker.Stop()
	for {
		s.cleanup(ctx)
		select {
		case <-ctx.Done():
			return
		case <-ticker.C:
		}
	}
}
func (s *Service) cleanup(ctx context.Context) {
	for i := 0; i < 10 && s.provider != nil; i++ {
		jobCtx, cancel := context.WithTimeout(ctx, 15*time.Second)
		done, err := s.repo.CleanupAuthorizationOne(jobCtx, s.provider.DeleteAccountAuthorization)
		cancel()
		if err != nil {
			if ctx.Err() == nil {
				slog.Warn("account provider revocation pending")
			}
			break
		}
		if !done {
			break
		}
	}
	for i := 0; i < 10; i++ {
		jobCtx, cancel := context.WithTimeout(ctx, 10*time.Second)
		var done bool
		var err error
		if s.media != nil && s.media.AccountMediaConfigured() {
			done, err = s.repo.CleanupOne(jobCtx, s.media.DeleteAccountMedia)
		}
		cancel()
		if err != nil {
			slog.Warn("account media cleanup pending")
			break
		}
		if !done {
			break
		}
	}
	pruneCtx, cancel := context.WithTimeout(ctx, 5*time.Second)
	defer cancel()
	if err := s.repo.PruneReceipts(pruneCtx); err != nil && ctx.Err() == nil {
		slog.Warn("account deletion receipt cleanup unavailable")
	}
}
