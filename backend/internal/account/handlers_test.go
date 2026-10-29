package account

import (
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/go-chi/chi/v5"
	"github.com/google/uuid"
)

type fakeVerifier struct{ err error }

func (v fakeVerifier) VerifyDeletionToken(string) (Authorization, error) {
	return Authorization{UserID: uuid.New(), SessionID: uuid.New()}, v.err
}
func (v fakeVerifier) VerifyDeletionReceiptToken(token string) (Authorization, error) {
	return v.VerifyDeletionToken(token)
}

type fakeDeletion struct {
	calls int
	err   error
}

func (s *fakeDeletion) Delete(context.Context, Authorization, uuid.UUID) (Receipt, error) {
	s.calls++
	return Receipt{Status: "deleted"}, s.err
}
func (s *fakeDeletion) Status(context.Context, Authorization, uuid.UUID) (Receipt, error) {
	return Receipt{}, s.err
}
func (s *fakeDeletion) Cancel(context.Context, Authorization, uuid.UUID) (*Receipt, error) {
	return nil, s.err
}
func TestDeletionBoundaryRequiresExplicitValidCommand(t *testing.T) {
	for _, test := range []struct {
		name, body, key, token string
		verifierErr            error
		want                   int
	}{
		{"missing key", `{"confirmation":"DELETE"}`, "", "Bearer valid", nil, 422},
		{"missing token", `{"confirmation":"DELETE"}`, uuid.NewString(), "", nil, 401},
		{"invalid token", `{"confirmation":"DELETE"}`, uuid.NewString(), "Bearer wrong", errors.New("invalid"), 401},
		{"wrong confirmation", `{"confirmation":"yes"}`, uuid.NewString(), "Bearer valid", nil, 422},
		{"unknown field", `{"confirmation":"DELETE","user_id":"other"}`, uuid.NewString(), "Bearer valid", nil, 400},
		{"confirmed", `{"confirmation":"DELETE"}`, uuid.NewString(), "Bearer valid", nil, 200},
	} {
		t.Run(test.name, func(t *testing.T) {
			svc := &fakeDeletion{}
			router := chi.NewRouter()
			NewHandler(svc, fakeVerifier{test.verifierErr}).Register(router)
			req := httptest.NewRequest(http.MethodDelete, "/me", strings.NewReader(test.body))
			req.Header.Set("Idempotency-Key", test.key)
			req.Header.Set("Authorization", test.token)
			out := httptest.NewRecorder()
			router.ServeHTTP(out, req)
			if out.Code != test.want {
				t.Fatalf("status=%d want=%d body=%s", out.Code, test.want, out.Body.String())
			}
			if out.Header().Get("Cache-Control") != "no-store" {
				t.Fatal("private receipt caching allowed")
			}
			if test.want != 200 && svc.calls != 0 {
				t.Fatal("invalid command reached deletion service")
			}
		})
	}
}
