// Package auth verifies provider identities and issues revocable sessions.
package auth

import (
	"context"
	"errors"
	"time"

	"github.com/golang-jwt/jwt/v5"
	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/config"
	"github.com/tafakkur/backend/internal/platform"
)

var ErrInvalidToken = errors.New("invalid token")

const (
	tokenTypeAccess  = "access"
	tokenTypeRefresh = "refresh"
)

type Claims struct {
	jwt.RegisteredClaims
	TokenType string `json:"typ"`
	SessionID string `json:"sid"`
}

type SessionRepository interface {
	CreateSession(context.Context, uuid.UUID, uuid.UUID, time.Time) error
	SessionActive(context.Context, uuid.UUID, uuid.UUID) (bool, error)
	RevokeSession(context.Context, uuid.UUID, uuid.UUID) error
}

// Manager never accepts a JWT without its live, user-bound database session.
// Database failures fail closed; request cancellation reaches every lookup.
type Manager struct {
	secret     []byte
	issuer     string
	accessTTL  time.Duration
	refreshTTL time.Duration
	sessions   SessionRepository
}

func NewManager(cfg config.Config, sessions SessionRepository) *Manager {
	return &Manager{secret: []byte(cfg.JWTSecret), issuer: cfg.JWTIssuer,
		accessTTL: cfg.AccessTokenTTL, refreshTTL: cfg.RefreshTokenTTL, sessions: sessions}
}

func (m *Manager) AccessTTL() time.Duration { return m.accessTTL }

func (m *Manager) issue(userID, sessionID uuid.UUID, typ string, expires time.Time) (string, error) {
	claims := Claims{
		RegisteredClaims: jwt.RegisteredClaims{
			Subject: userID.String(), Issuer: m.issuer,
			IssuedAt: jwt.NewNumericDate(time.Now()), ExpiresAt: jwt.NewNumericDate(expires),
		},
		TokenType: typ, SessionID: sessionID.String(),
	}
	return jwt.NewWithClaims(jwt.SigningMethodHS256, claims).SignedString(m.secret)
}

func (m *Manager) CreatePair(ctx context.Context, userID uuid.UUID) (string, string, error) {
	id := uuid.New()
	expires := time.Now().Add(m.refreshTTL)
	access, err := m.issue(userID, id, tokenTypeAccess, time.Now().Add(m.accessTTL))
	if err != nil {
		return "", "", err
	}
	refresh, err := m.issue(userID, id, tokenTypeRefresh, expires)
	if err != nil {
		return "", "", err
	}
	if err := m.sessions.CreateSession(ctx, id, userID, expires); err != nil {
		return "", "", err
	}
	return access, refresh, nil
}

func (m *Manager) parse(token, expectedType string) (Claims, uuid.UUID, uuid.UUID, error) {
	var c Claims
	_, err := jwt.ParseWithClaims(token, &c, func(t *jwt.Token) (any, error) {
		return m.secret, nil
	}, jwt.WithValidMethods([]string{"HS256"}), jwt.WithIssuer(m.issuer), jwt.WithExpirationRequired())
	if err != nil || c.TokenType != expectedType {
		return Claims{}, uuid.Nil, uuid.Nil, ErrInvalidToken
	}
	uid, err := uuid.Parse(c.Subject)
	if err != nil || uid == uuid.Nil {
		return Claims{}, uuid.Nil, uuid.Nil, ErrInvalidToken
	}
	sid, err := uuid.Parse(c.SessionID)
	if err != nil || sid == uuid.Nil {
		return Claims{}, uuid.Nil, uuid.Nil, ErrInvalidToken
	}
	return c, uid, sid, nil
}

func (m *Manager) active(ctx context.Context, uid, sid uuid.UUID) error {
	active, err := m.sessions.SessionActive(ctx, sid, uid)
	if err != nil {
		return errors.Join(platform.ErrAuthUnavailable, err)
	}
	if !active {
		return ErrInvalidToken
	}
	return nil
}

func (m *Manager) VerifyAccess(ctx context.Context, token string) (uuid.UUID, error) {
	_, uid, sid, err := m.parse(token, tokenTypeAccess)
	if err != nil {
		return uuid.Nil, err
	}
	if err := m.active(ctx, uid, sid); err != nil {
		return uuid.Nil, err
	}
	return uid, nil
}

func (m *Manager) Refresh(ctx context.Context, token string) (string, error) {
	c, uid, sid, err := m.parse(token, tokenTypeRefresh)
	if err != nil {
		return "", err
	}
	if err := m.active(ctx, uid, sid); err != nil {
		return "", err
	}
	expires := time.Now().Add(m.accessTTL)
	if expires.After(c.ExpiresAt.Time) {
		expires = c.ExpiresAt.Time
	}
	return m.issue(uid, sid, tokenTypeAccess, expires)
}

func (m *Manager) Logout(ctx context.Context, token string) error {
	_, uid, sid, err := m.parse(token, tokenTypeAccess)
	if err != nil {
		return err
	}
	return m.sessions.RevokeSession(ctx, sid, uid)
}
