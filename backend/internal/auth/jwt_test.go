package auth

import (
	"context"
	"errors"
	"testing"
	"time"

	"github.com/golang-jwt/jwt/v5"
	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/config"
)

type fakeSessions struct {
	id, user uuid.UUID
	active   bool
	err      error
}

func (s *fakeSessions) CreateSession(ctx context.Context, id, uid uuid.UUID, expires time.Time) error {
	if s.err != nil {
		return s.err
	}
	s.id, s.user, s.active = id, uid, true
	return ctx.Err()
}
func (s *fakeSessions) SessionActive(ctx context.Context, id, uid uuid.UUID) (bool, error) {
	if ctx.Err() != nil {
		return false, ctx.Err()
	}
	return s.active && s.id == id && s.user == uid, s.err
}
func (s *fakeSessions) RevokeSession(ctx context.Context, id, uid uuid.UUID) error {
	if s.err != nil {
		return s.err
	}
	if s.id == id && s.user == uid {
		s.active = false
	}
	return ctx.Err()
}
func TestSessionValidation(t *testing.T) {
	ctx := context.Background()
	store := &fakeSessions{}
	cfg := config.Config{JWTSecret: "unit-test-only-secret-with-32-characters", JWTIssuer: "test", AccessTokenTTL: time.Minute, RefreshTokenTTL: time.Hour}
	manager := NewManager(cfg, store)
	uid := uuid.New()
	access, refresh, err := manager.CreatePair(ctx, uid)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := manager.VerifyAccess(ctx, refresh); err == nil {
		t.Fatal("refresh accepted as access")
	}
	if _, err := manager.Refresh(ctx, access); err == nil {
		t.Fatal("access accepted as refresh")
	}
	if _, err := manager.VerifyAccess(ctx, access+"tampered"); err == nil {
		t.Fatal("tampered token accepted")
	}
	c, _, _, err := manager.parse(access, tokenTypeAccess)
	if err != nil {
		t.Fatal(err)
	}
	c.Subject = uuid.NewString()
	forged, _ := jwt.NewWithClaims(jwt.SigningMethodHS256, c).SignedString(manager.secret)
	if _, err := manager.VerifyAccess(ctx, forged); err == nil {
		t.Fatal("wrong user session accepted")
	}
	c.Subject = uid.String()
	c.ExpiresAt = nil
	noExpiry, _ := jwt.NewWithClaims(jwt.SigningMethodHS256, c).SignedString(manager.secret)
	if _, err := manager.VerifyAccess(ctx, noExpiry); err == nil {
		t.Fatal("token without expiration accepted")
	}
	c.ExpiresAt = jwt.NewNumericDate(time.Now().Add(-time.Hour))
	expired, _ := jwt.NewWithClaims(jwt.SigningMethodHS256, c).SignedString(manager.secret)
	if _, err := manager.VerifyAccess(ctx, expired); err == nil {
		t.Fatal("expired token accepted")
	}
	store.err = errors.New("database unavailable")
	if _, err := manager.VerifyAccess(ctx, access); err == nil {
		t.Fatal("database failure did not fail closed")
	}
	if _, err := manager.Refresh(ctx, refresh); err == nil {
		t.Fatal("refresh failed open")
	}
	store.err = nil
	cancelled, cancel := context.WithCancel(ctx)
	cancel()
	if _, err := manager.VerifyAccess(cancelled, access); !errors.Is(err, context.Canceled) {
		t.Fatalf("cancellation lost: %v", err)
	}
	if err := manager.Logout(ctx, access); err != nil {
		t.Fatal(err)
	}
	restarted := NewManager(cfg, store)
	if _, err := restarted.VerifyAccess(ctx, access); err == nil {
		t.Fatal("revoked session survived restart")
	}
	if _, err := restarted.Refresh(ctx, refresh); err == nil {
		t.Fatal("revoked refresh survived restart")
	}
	if err := restarted.Logout(ctx, access); err != nil {
		t.Fatal("logout replay must succeed")
	}
}
