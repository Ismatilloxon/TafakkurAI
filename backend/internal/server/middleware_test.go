package server

import (
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"testing"

	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/platform"
)

type unavailableVerifier struct{ err error }

func (v unavailableVerifier) VerifyAccess(context.Context, string) (uuid.UUID, error) {
	return uuid.Nil, v.err
}

func TestAuthOutageDoesNotInvalidateMobileSession(t *testing.T) {
	for _, tc := range []struct {
		err    error
		status int
	}{
		{platform.ErrAuthUnavailable, 503},
		{errors.New("invalid token"), 401},
	} {
		h := Auth(unavailableVerifier{tc.err})(http.HandlerFunc(func(http.ResponseWriter, *http.Request) { t.Fatal("unauthenticated request reached handler") }))
		r := httptest.NewRequest("GET", "/v1/me", nil)
		r.Header.Set("Authorization", "Bearer test")
		w := httptest.NewRecorder()
		h.ServeHTTP(w, r)
		if w.Code != tc.status {
			t.Fatalf("got %d, want %d", w.Code, tc.status)
		}
	}
}
