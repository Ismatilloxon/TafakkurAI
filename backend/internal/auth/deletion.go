package auth

import (
	"crypto/sha256"
	"encoding/hex"
	"github.com/golang-jwt/jwt/v5"
	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/account"
	"time"
)

func deletionProof(token string) string {
	sum := sha256.Sum256([]byte(token))
	return hex.EncodeToString(sum[:])
}

// VerifyDeletionToken verifies signature, issuer, expiry and access-token type.
// ONLY account deletion consumes this identity: its transaction separately proves
// a live session, or an exact already-authorized (user,session,key) receipt.
func (m *Manager) VerifyDeletionToken(token string) (account.Authorization, error) {
	c, uid, sid, err := m.parse(token, tokenTypeAccess)
	if err != nil {
		return account.Authorization{}, err
	}
	return account.Authorization{UserID: uid, SessionID: sid, ExpiresAt: c.ExpiresAt.Time, TokenProof: deletionProof(token)}, nil
}

// Receipt lookup is the ONLY expiry exception. It requires the exact original
// signed token proof and deletion UUID in the database, exposes no private data,
// and can never authorize DELETE or a normal product endpoint.
func (m *Manager) VerifyDeletionReceiptToken(token string) (account.Authorization, error) {
	var c Claims
	_, err := jwt.ParseWithClaims(token, &c, func(*jwt.Token) (any, error) { return m.secret, nil }, jwt.WithValidMethods([]string{"HS256"}), jwt.WithoutClaimsValidation())
	if err != nil || c.Issuer != m.issuer || c.TokenType != tokenTypeAccess || c.ExpiresAt == nil || time.Now().After(c.ExpiresAt.Time.Add(7*24*time.Hour)) {
		return account.Authorization{}, ErrInvalidToken
	}
	uid, err := uuid.Parse(c.Subject)
	if err != nil || uid == uuid.Nil {
		return account.Authorization{}, ErrInvalidToken
	}
	sid, err := uuid.Parse(c.SessionID)
	if err != nil || sid == uuid.Nil {
		return account.Authorization{}, ErrInvalidToken
	}
	return account.Authorization{UserID: uid, SessionID: sid, ExpiresAt: c.ExpiresAt.Time, TokenProof: deletionProof(token)}, nil
}
