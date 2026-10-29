package config

import (
	"strings"
	"testing"
)

func TestProductionAppleRequiresRevocationSecrets(t *testing.T) {
	cfg := Config{Env: "production", HTTPPort: "8080", DatabaseURL: "postgres://db", JWTSecret: strings.Repeat("a", 32), PublicBaseURL: "https://api.example.com", AppleBundleID: "app.bundle"}
	if err := cfg.Validate(); err == nil {
		t.Fatal("Apple login accepted without revocation configuration")
	}
	cfg.AppleTeamID = "team"
	cfg.AppleKeyID = "key"
	cfg.ApplePrivateKeyPEM = "validated by lifecycle"
	cfg.AppleTokenEncryptionKey = strings.Repeat("01", 32)
	if err := cfg.Validate(); err != nil {
		t.Fatal(err)
	}
	cfg.AppleTokenEncryptionKey = "unsafe"
	if err := cfg.Validate(); err == nil {
		t.Fatal("invalid token encryption key accepted")
	}
}
