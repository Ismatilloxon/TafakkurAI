package account

import (
	"context"
	"testing"
	"time"

	"github.com/google/uuid"
)

type workerRepo struct{ entered chan struct{} }

func (*workerRepo) Delete(context.Context, Authorization, uuid.UUID, bool, []byte) (Receipt, error) {
	return Receipt{}, nil
}
func (*workerRepo) Status(context.Context, Authorization, uuid.UUID) (Receipt, error) {
	return Receipt{}, nil
}
func (r *workerRepo) CleanupOne(ctx context.Context, _ func(context.Context, uuid.UUID) error) (bool, error) {
	close(r.entered)
	<-ctx.Done()
	return false, ctx.Err()
}
func (*workerRepo) PruneReceipts(context.Context) error { return nil }
func (*workerRepo) Cancel(context.Context, Authorization, uuid.UUID) (*Receipt, error) {
	return nil, nil
}
func (*workerRepo) CleanupAuthorizationOne(context.Context, func(context.Context, uuid.UUID, []byte) error) (bool, error) {
	return false, nil
}

type workerMedia struct{}

func (workerMedia) AccountMediaConfigured() bool                        { return true }
func (workerMedia) DeleteAccountMedia(context.Context, uuid.UUID) error { return nil }
func TestCleanupWorkerStopsDuringProviderWork(t *testing.T) {
	r := &workerRepo{entered: make(chan struct{})}
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	done := make(chan struct{})
	go func() { defer close(done); NewService(r, workerMedia{}).Run(ctx) }()
	select {
	case <-r.entered:
	case <-time.After(time.Second):
		t.Fatal("worker did not enter job")
	}
	cancel()
	select {
	case <-done:
	case <-time.After(time.Second):
		t.Fatal("worker leaked after cancellation")
	}
}
