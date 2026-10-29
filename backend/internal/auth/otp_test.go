package auth

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"net/http/httptest"
	"testing"

	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/config"
	"github.com/tafakkur/backend/internal/platform"
)

func TestOTPStartWithoutSMSConfigurationDoesNotCreateChallenge(t *testing.T) {
	for _, tc := range []struct {
		name string
		cfg  config.Config
	}{
		{name: "no provider"},
		{name: "missing account", cfg: config.Config{TwilioAuthToken: "test-token", TwilioFrom: "+12025550100"}},
		{name: "missing token", cfg: config.Config{TwilioAccountSID: "test-account", TwilioFrom: "+12025550100"}},
		{name: "missing sender", cfg: config.Config{TwilioAccountSID: "test-account", TwilioAuthToken: "test-token"}},
	} {
		t.Run(tc.name, func(t *testing.T) {
			// A nil repository makes any attempt to persist an undeliverable
			// challenge fail the test. No database or SMS service is used.
			otp := NewOTP(nil, tc.cfg, NewSMSSender(tc.cfg))
			id, err := otp.Start(context.Background(), "+12025550100")
			if !errors.Is(err, ErrSMSNotConfigured) {
				t.Fatalf("Start error = %v, want ErrSMSNotConfigured", err)
			}
			if id != uuid.Nil {
				t.Fatalf("Start returned a challenge ID without SMS delivery")
			}
		})
	}
}

func TestSMSNotConfiguredHTTPResponse(t *testing.T) {
	for _, err := range []error{ErrSMSNotConfigured, fmt.Errorf("start phone verification: %w", ErrSMSNotConfigured)} {
		w := httptest.NewRecorder()
		writeAuthError(w, err)
		if w.Code != http.StatusServiceUnavailable {
			t.Fatalf("status = %d, want %d", w.Code, http.StatusServiceUnavailable)
		}
		var response struct {
			Error platform.APIError `json:"error"`
		}
		if err := json.Unmarshal(w.Body.Bytes(), &response); err != nil {
			t.Fatal(err)
		}
		if response.Error.Code != platform.CodeUnavailable {
			t.Fatalf("error code = %q, want %q", response.Error.Code, platform.CodeUnavailable)
		}
	}
}
