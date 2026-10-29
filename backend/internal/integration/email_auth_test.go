package integration

import (
	"context"
	"net/http"
	"testing"

	"golang.org/x/crypto/bcrypt"
)

func TestAuthEmailRegisterAndLogin(t *testing.T) {
	a := newAppWithPhoneLogin(t, false)

	var registered sessionResponse
	if code := a.do(http.MethodPost, "/v1/auth/session", "", map[string]any{
		"provider":     "email",
		"email":        "Aisha@Example.COM",
		"password":     "correct horse battery staple",
		"action":       "register",
		"register":     true,
		"display_name": "Aisha",
	}, &registered); code != http.StatusOK {
		t.Fatalf("email registration: status %d", code)
	}
	if registered.AccessToken == "" || registered.RefreshToken == "" {
		t.Fatal("email registration did not issue a token pair")
	}
	if registered.User.Provider != "email" || registered.User.Email == nil || *registered.User.Email != "aisha@example.com" {
		t.Fatalf("registered profile = %+v", registered.User)
	}

	var hash string
	if err := a.pool.QueryRow(context.Background(), `SELECT password_hash FROM users WHERE id = $1`, registered.User.UID).Scan(&hash); err != nil {
		t.Fatalf("read password hash: %v", err)
	}
	if hash == "" || hash == "correct horse battery staple" || bcrypt.CompareHashAndPassword([]byte(hash), []byte("correct horse battery staple")) != nil {
		t.Fatal("password was not stored as a usable bcrypt hash")
	}

	var wrong sessionResponse
	if code := a.do(http.MethodPost, "/v1/auth/session", "", map[string]any{
		"provider": "email", "email": "aisha@example.com", "password": "wrong-password", "action": "login",
	}, &wrong); code != http.StatusUnauthorized {
		t.Fatalf("wrong email password: status %d, want 401", code)
	}

	var loggedIn sessionResponse
	if code := a.do(http.MethodPost, "/v1/auth/session", "", map[string]any{
		"provider": "email", "email": "AISHA@example.com", "password": "correct horse battery staple", "mode": "login",
	}, &loggedIn); code != http.StatusOK {
		t.Fatalf("email login: status %d", code)
	}
	if loggedIn.User.UID != registered.User.UID {
		t.Fatalf("email login created a different account: got %s want %s", loggedIn.User.UID, registered.User.UID)
	}

	var duplicate sessionResponse
	if code := a.do(http.MethodPost, "/v1/auth/session", "", map[string]any{
		"provider": "email", "email": "aisha@example.com", "password": "another-password", "register": true,
	}, &duplicate); code != http.StatusConflict {
		t.Fatalf("duplicate email registration: status %d, want 409", code)
	}
}
