package auth

import (
	"context"
	"crypto/aes"
	"crypto/cipher"
	"crypto/ecdsa"
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/url"
	"strings"
	"time"

	"github.com/golang-jwt/jwt/v5"
	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"
	"github.com/tafakkur/backend/internal/config"
)

var ErrAppleUnavailable = errors.New("apple credential lifecycle unavailable")

type AppleLifecycle struct {
	repo                *Repo
	verifier            *Verifier
	bundle, team, keyID string
	key                 *ecdsa.PrivateKey
	cipher              cipher.AEAD
	http                *http.Client
	tokenURL, revokeURL string
}

func NewAppleLifecycle(repo *Repo, verifier *Verifier, cfg config.Config) (*AppleLifecycle, error) {
	s := &AppleLifecycle{repo: repo, verifier: verifier, bundle: cfg.AppleBundleID, team: cfg.AppleTeamID, keyID: cfg.AppleKeyID, http: &http.Client{Timeout: 10 * time.Second}, tokenURL: "https://appleid.apple.com/auth/token", revokeURL: "https://appleid.apple.com/auth/revoke"}
	if cfg.ApplePrivateKeyPEM != "" {
		key, err := jwt.ParseECPrivateKeyFromPEM([]byte(strings.ReplaceAll(cfg.ApplePrivateKeyPEM, `\n`, "\n")))
		if err != nil || key.Curve.Params().Name != "P-256" {
			return nil, errors.New("invalid Apple P-256 signing key")
		}
		s.key = key
	}
	if cfg.AppleTokenEncryptionKey != "" {
		key, err := hex.DecodeString(cfg.AppleTokenEncryptionKey)
		if err != nil || len(key) != 32 {
			return nil, errors.New("invalid Apple token encryption key")
		}
		block, err := aes.NewCipher(key)
		if err != nil {
			return nil, errors.New("invalid Apple token encryption key")
		}
		s.cipher, err = cipher.NewGCM(block)
		if err != nil {
			return nil, err
		}
	}
	return s, nil
}
func (s *AppleLifecycle) Enabled() bool {
	return s != nil && s.bundle != "" && s.team != "" && s.keyID != "" && s.key != nil && s.cipher != nil
}
func (s *AppleLifecycle) clientSecret() (string, error) {
	if !s.Enabled() {
		return "", ErrAppleUnavailable
	}
	now := time.Now()
	token := jwt.NewWithClaims(jwt.SigningMethodES256, jwt.RegisteredClaims{Issuer: s.team, Subject: s.bundle, Audience: jwt.ClaimStrings{"https://appleid.apple.com"}, IssuedAt: jwt.NewNumericDate(now), ExpiresAt: jwt.NewNumericDate(now.Add(5 * time.Minute))})
	token.Header["kid"] = s.keyID
	return token.SignedString(s.key)
}
func (s *AppleLifecycle) post(ctx context.Context, endpoint string, form url.Values, out any) error {
	secret, err := s.clientSecret()
	if err != nil {
		return err
	}
	form.Set("client_id", s.bundle)
	form.Set("client_secret", secret)
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, endpoint, strings.NewReader(form.Encode()))
	if err != nil {
		return ErrAppleUnavailable
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	response, err := s.http.Do(req)
	if err != nil {
		return ErrAppleUnavailable
	}
	defer response.Body.Close()
	if response.StatusCode != http.StatusOK {
		return ErrAppleUnavailable
	}
	if out != nil {
		if err := json.NewDecoder(io.LimitReader(response.Body, 64<<10)).Decode(out); err != nil {
			return ErrAppleUnavailable
		}
	}
	return nil
}

// Exchange validates Apple's exchanged ID token again and binds the refresh
// credential to the SAME subject as the native token already verified by auth.
func (s *AppleLifecycle) Exchange(ctx context.Context, code, subject string) (string, error) {
	var response struct {
		IDToken      string `json:"id_token"`
		RefreshToken string `json:"refresh_token"`
	}
	if err := s.post(ctx, s.tokenURL, url.Values{"grant_type": {"authorization_code"}, "code": {code}}, &response); err != nil {
		return "", err
	}
	identity, err := s.verifier.VerifyApple(ctx, response.IDToken)
	if err != nil || identity.Subject != subject || response.RefreshToken == "" || len(response.RefreshToken) > 16384 {
		return "", ErrProviderVerify
	}
	return response.RefreshToken, nil
}
func (s *AppleLifecycle) seal(owner uuid.UUID, token string) ([]byte, error) {
	if s == nil || s.cipher == nil {
		return nil, ErrAppleUnavailable
	}
	nonce := make([]byte, s.cipher.NonceSize())
	if _, err := rand.Read(nonce); err != nil {
		return nil, ErrAppleUnavailable
	}
	return s.cipher.Seal(nonce, nonce, []byte(token), []byte(owner.String())), nil
}
func (s *AppleLifecycle) Store(ctx context.Context, owner uuid.UUID, token string) error {
	data, err := s.seal(owner, token)
	if err != nil {
		return err
	}
	_, err = s.repo.pool.Exec(ctx, `INSERT INTO apple_credentials(user_id,token_ciphertext) VALUES($1,$2)
		ON CONFLICT(user_id) DO UPDATE SET token_ciphertext=EXCLUDED.token_ciphertext,updated_at=now()`, owner, data)
	if err != nil {
		return ErrAppleUnavailable
	}
	return nil
}

// Capture exports only authenticated ciphertext, never plaintext provider tokens.
// account copies it to its transactional deletion outbox before source cascades.
func (s *AppleLifecycle) CaptureAccountAuthorization(ctx context.Context, owner uuid.UUID) ([]byte, error) {
	var data []byte
	err := s.repo.pool.QueryRow(ctx, `SELECT token_ciphertext FROM apple_credentials WHERE user_id=$1`, owner).Scan(&data)
	if errors.Is(err, pgx.ErrNoRows) {
		return nil, nil
	}
	if err != nil {
		return nil, ErrAppleUnavailable
	}
	return data, nil
}
func (s *AppleLifecycle) DeleteAccountAuthorization(ctx context.Context, owner uuid.UUID, data []byte) error {
	if !s.Enabled() || len(data) < s.cipher.NonceSize() {
		return ErrAppleUnavailable
	}
	n := s.cipher.NonceSize()
	token, err := s.cipher.Open(nil, data[:n], data[n:], []byte(owner.String()))
	if err != nil {
		return ErrAppleUnavailable
	}
	return s.post(ctx, s.revokeURL, url.Values{"token": {string(token)}, "token_type_hint": {"refresh_token"}}, nil)
}
