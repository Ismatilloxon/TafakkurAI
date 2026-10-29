package auth

import (
	"context"
	"crypto/ecdsa"
	"crypto/elliptic"
	"crypto/rand"
	"crypto/rsa"
	"crypto/x509"
	"encoding/base64"
	"encoding/json"
	"encoding/pem"
	"math/big"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/golang-jwt/jwt/v5"
	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/config"
)

func appleTestConfig(t *testing.T) config.Config {
	t.Helper()
	key, err := ecdsa.GenerateKey(elliptic.P256(), rand.Reader)
	if err != nil {
		t.Fatal(err)
	}
	der, err := x509.MarshalECPrivateKey(key)
	if err != nil {
		t.Fatal(err)
	}
	return config.Config{AppleBundleID: "test.bundle", AppleTeamID: "test-team", AppleKeyID: "test-key", ApplePrivateKeyPEM: string(pem.EncodeToMemory(&pem.Block{Type: "EC PRIVATE KEY", Bytes: der})), AppleTokenEncryptionKey: strings.Repeat("01", 32)}
}
func TestAppleExchangeRevocationAndEncryptedOwnerBinding(t *testing.T) {
	cfg := appleTestConfig(t)
	rsaKey, err := rsa.GenerateKey(rand.Reader, 2048)
	if err != nil {
		t.Fatal(err)
	}
	verifier := NewVerifier(cfg)
	lifecycle, err := NewAppleLifecycle(nil, verifier, cfg)
	if err != nil {
		t.Fatal(err)
	}
	subject := "subject-a"
	var failedRevoke atomic.Bool
	var revoked atomic.Int32
	provider := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/keys" {
			json.NewEncoder(w).Encode(map[string]any{"keys": []any{map[string]string{"kid": "rsa-key", "kty": "RSA", "n": base64.RawURLEncoding.EncodeToString(rsaKey.N.Bytes()), "e": base64.RawURLEncoding.EncodeToString(big.NewInt(int64(rsaKey.E)).Bytes())}}})
			return
		}
		if err := r.ParseForm(); err != nil {
			t.Error(err)
			w.WriteHeader(400)
			return
		}
		if r.Form.Get("client_id") != cfg.AppleBundleID {
			t.Error("wrong Apple client id")
		}
		var secret jwt.RegisteredClaims
		if _, err := jwt.ParseWithClaims(r.Form.Get("client_secret"), &secret, func(token *jwt.Token) (any, error) {
			if token.Header["kid"] != cfg.AppleKeyID {
				t.Error("missing signing key id")
			}
			return &lifecycle.key.PublicKey, nil
		}, jwt.WithValidMethods([]string{"ES256"}), jwt.WithAudience("https://appleid.apple.com"), jwt.WithIssuer(cfg.AppleTeamID), jwt.WithExpirationRequired()); err != nil {
			t.Error("invalid client secret")
		}
		if secret.Subject != cfg.AppleBundleID {
			t.Error("wrong client secret subject")
		}
		switch r.URL.Path {
		case "/token":
			if r.Form.Get("code") != "one-time-code" || r.Form.Get("grant_type") != "authorization_code" {
				t.Error("wrong exchange form")
			}
			token := jwt.NewWithClaims(jwt.SigningMethodRS256, jwt.RegisteredClaims{Issuer: appleIssuer, Subject: subject, Audience: jwt.ClaimStrings{cfg.AppleBundleID}, ExpiresAt: jwt.NewNumericDate(time.Now().Add(time.Hour))})
			token.Header["kid"] = "rsa-key"
			signed, err := token.SignedString(rsaKey)
			if err != nil {
				t.Error(err)
			}
			json.NewEncoder(w).Encode(map[string]string{"id_token": signed, "refresh_token": "synthetic-refresh-credential"})
		case "/revoke":
			if r.Form.Get("token") != "synthetic-refresh-credential" || r.Form.Get("token_type_hint") != "refresh_token" {
				t.Error("wrong revoke form")
			}
			if failedRevoke.Load() {
				w.WriteHeader(503)
				return
			}
			revoked.Add(1)
			w.WriteHeader(200)
		default:
			w.WriteHeader(404)
		}
	}))
	defer provider.Close()
	verifier.SetJWKSURLs("", provider.URL+"/keys")
	lifecycle.tokenURL = provider.URL + "/token"
	lifecycle.revokeURL = provider.URL + "/revoke"
	token, err := lifecycle.Exchange(context.Background(), "one-time-code", subject)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := lifecycle.Exchange(context.Background(), "one-time-code", "another-subject"); err == nil {
		t.Fatal("exchanged token substituted another identity")
	}
	owner := uuid.New()
	data, err := lifecycle.seal(owner, token)
	if err != nil {
		t.Fatal(err)
	}
	if strings.Contains(string(data), token) {
		t.Fatal("plaintext provider token persisted")
	}
	if err := lifecycle.DeleteAccountAuthorization(context.Background(), uuid.New(), data); err == nil {
		t.Fatal("ciphertext accepted for wrong owner")
	}
	tampered := append([]byte(nil), data...)
	tampered[len(tampered)-1] ^= 1
	if err := lifecycle.DeleteAccountAuthorization(context.Background(), owner, tampered); err == nil {
		t.Fatal("tampered ciphertext accepted")
	}
	failedRevoke.Store(true)
	if err := lifecycle.DeleteAccountAuthorization(context.Background(), owner, data); err == nil {
		t.Fatal("provider failure reported revoked")
	}
	failedRevoke.Store(false)
	if err := lifecycle.DeleteAccountAuthorization(context.Background(), owner, data); err != nil {
		t.Fatal(err)
	}
	if revoked.Load() != 1 {
		t.Fatalf("revocations=%d, want 1", revoked.Load())
	}
}
func TestPhoneLoginDisabledBeforeOTPWork(t *testing.T) {
	svc := NewService(nil, nil, nil, nil, false)
	if _, err := svc.StartOTP(context.Background(), "+998901112233"); err != ErrPhoneLoginDisabled {
		t.Fatalf("start error=%v", err)
	}
	if _, err := svc.CreateSession(context.Background(), SessionRequest{Provider: "phone", VerificationID: uuid.NewString(), OTPCode: "123456"}); err != ErrPhoneLoginDisabled {
		t.Fatalf("session error=%v", err)
	}
	writer := httptest.NewRecorder()
	writeAuthError(writer, ErrPhoneLoginDisabled)
	if writer.Code != 403 || !strings.Contains(writer.Body.String(), "phone_login_disabled") {
		t.Fatalf("disabled envelope=%d", writer.Code)
	}
}
