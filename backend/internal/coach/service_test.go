package coach

import (
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/config"
	"github.com/tafakkur/backend/internal/platform"
	"github.com/tafakkur/backend/internal/ratelimit"
)

func TestUnavailableDoesNotTouchRepositoryOrStream(t *testing.T) {
	for _, key := range []string{"", "  \n"} {
		// A nil repository makes any unintended persistence fail the test.
		svc := NewService(nil, NewClient(config.Config{AnthropicAPIKey: key}))
		id, err := svc.StreamMessage(context.Background(), uuid.New(), nil, "private message", func(string) error {
			t.Fatal("unexpected stream callback")
			return nil
		})
		if !errors.Is(err, ErrNotConfigured) || id != uuid.Nil {
			t.Fatalf("unexpected result: %v", err)
		}
		h := NewHandler(svc, ratelimit.NewPerMinute(10))
		r := httptest.NewRequest(http.MethodPost, "/coach/message", strings.NewReader(`{"message":"private message"}`))
		r = r.WithContext(platform.WithUserID(r.Context(), uuid.New()))
		w := httptest.NewRecorder()
		h.message(w, r)
		if w.Code != http.StatusServiceUnavailable {
			t.Fatalf("status = %d", w.Code)
		}
		if !strings.HasPrefix(w.Header().Get("Content-Type"), "application/json") {
			t.Fatal("expected JSON, not SSE")
		}
		if strings.Contains(w.Body.String(), "private message") {
			t.Fatal("message leaked")
		}
	}
}
