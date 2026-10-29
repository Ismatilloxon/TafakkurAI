package auth

import (
	"strings"
	"testing"

	"golang.org/x/crypto/bcrypt"
)

func TestEmailActionSupportsBooleanCompatibilityField(t *testing.T) {
	tests := []struct {
		name string
		req  SessionRequest
		want string
		ok   bool
	}{
		{name: "default login", want: "login", ok: true},
		{name: "register boolean", req: SessionRequest{Register: true}, want: "register", ok: true},
		{name: "action register", req: SessionRequest{Action: "register"}, want: "register", ok: true},
		{name: "mode login", req: SessionRequest{Mode: "login"}, want: "login", ok: true},
		{name: "conflicting action and mode", req: SessionRequest{Action: "login", Mode: "register"}, ok: false},
		{name: "boolean conflicts with action", req: SessionRequest{Action: "login", Register: true}, ok: false},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			got, ok := emailAction(tt.req)
			if got != tt.want || ok != tt.ok {
				t.Fatalf("emailAction(%+v)=(%q,%v), want (%q,%v)", tt.req, got, ok, tt.want, tt.ok)
			}
		})
	}
}

func TestNormalizeEmailCanonicalizesAndRejectsDisplayAddresses(t *testing.T) {
	got, ok := normalizeEmail("  User@Example.COM ")
	if !ok || got != "user@example.com" {
		t.Fatalf("normalizeEmail()=(%q,%v), want canonical address", got, ok)
	}
	for _, input := range []string{"", "not-an-email", "Name <user@example.com>", strings.Repeat("a", 250) + "@x.com"} {
		if got, ok := normalizeEmail(input); ok {
			t.Fatalf("normalizeEmail(%q) accepted as %q", input, got)
		}
	}
}

func TestPasswordHashUsesBcryptAndRejectsTruncationLength(t *testing.T) {
	password := "correct horse battery staple"
	hash, err := bcrypt.GenerateFromPassword([]byte(password), bcrypt.DefaultCost)
	if err != nil {
		t.Fatal(err)
	}
	if err := bcrypt.CompareHashAndPassword(hash, []byte(password)); err != nil {
		t.Fatalf("bcrypt hash does not verify: %v", err)
	}
	if err := bcrypt.CompareHashAndPassword(hash, []byte(password+"!")); err == nil {
		t.Fatal("wrong password verified")
	}
	if validPassword(strings.Repeat("a", 73)) {
		t.Fatal("password longer than bcrypt's 72-byte limit accepted")
	}
}
