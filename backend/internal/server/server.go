// Package server builds the chi router, wires cross-cutting middleware, and
// mounts every domain module's routes. It depends on each module's Handler and
// on the TokenVerifier interface — never on their repos.
package server

import (
	"context"
	"net/http"
	"time"

	"github.com/go-chi/chi/v5"

	"github.com/tafakkur/backend/internal/account"
	"github.com/tafakkur/backend/internal/auth"
	"github.com/tafakkur/backend/internal/coach"
	"github.com/tafakkur/backend/internal/config"
	"github.com/tafakkur/backend/internal/feed"
	"github.com/tafakkur/backend/internal/gratitude"
	"github.com/tafakkur/backend/internal/habits"
	"github.com/tafakkur/backend/internal/learn"
	"github.com/tafakkur/backend/internal/platform"
	"github.com/tafakkur/backend/internal/prayer"
	"github.com/tafakkur/backend/internal/quran"
	"github.com/tafakkur/backend/internal/sleep"
	syncsvc "github.com/tafakkur/backend/internal/sync"
	"github.com/tafakkur/backend/internal/tracker"
	"github.com/tafakkur/backend/internal/user"
)

// Deps carries everything NewRouter needs. main.go constructs and injects it.
type Deps struct {
	Config   config.Config
	Verifier TokenVerifier
	Ready    func(ctx context.Context) error

	Auth      *auth.Handler
	Account   *account.Handler
	User      *user.Handler
	Prayer    *prayer.Handler
	Coach     *coach.Handler
	Feed      *feed.Handler
	Learn     *learn.Handler
	Gratitude *gratitude.Handler
	Habits    *habits.Handler
	Tracker   *tracker.Handler
	Quran     *quran.Handler
	Sleep     *sleep.Handler

	// Sync is the generic event-sync platform. Every feature synchronises through
	// it, so this is the one handler that never gains a sibling when a feature ships.
	Sync *syncsvc.Handler

	// TelegramWebhook is nil when the bot is disabled or long-polling instead.
	// It authenticates itself via Telegram's secret-token header, so it is
	// mounted outside /v1 and outside the bearer-token middleware.
	TelegramWebhook http.HandlerFunc
}

func NewRouter(d Deps) http.Handler {
	r := chi.NewRouter()
	r.Use(RequestID, Recoverer, Logger, SecurityHeaders, CORS(d.Config))

	health := func(w http.ResponseWriter, r *http.Request) {
		platform.JSON(w, http.StatusOK, map[string]string{"status": "ok"})
	}
	ready := func(w http.ResponseWriter, r *http.Request) {
		if d.Ready != nil {
			ctx, cancel := context.WithTimeout(r.Context(), 3*time.Second)
			defer cancel()
			if err := d.Ready(ctx); err != nil {
				platform.Error(w, http.StatusServiceUnavailable, platform.CodeUnavailable, "not ready")
				return
			}
		}
		platform.JSON(w, http.StatusOK, map[string]string{"status": "ready"})
	}
	// Exact paths used by container/orchestrator probes. Keep the z-suffixed
	// aliases for existing clients and the previous Fly configuration.
	r.Get("/health", health)
	r.Get("/healthz", health)
	r.Get("/ready", ready)
	r.Get("/readyz", ready)

	if d.TelegramWebhook != nil {
		r.Post("/telegram/webhook", d.TelegramWebhook)
	}

	// Google's redirect lands here from the user's browser with no bearer token,
	// so it is mounted at the root rather than inside the protected /v1 group.
	d.Auth.RegisterCallback(r)

	r.Route("/v1", func(r chi.Router) {
		// Public (no access token required).
		r.Group(func(pub chi.Router) {
			d.Auth.RegisterPublic(pub)
			if d.Account != nil {
				d.Account.Register(pub)
			}
		})
		// Protected (valid access token required).
		r.Group(func(pr chi.Router) {
			pr.Use(Auth(d.Verifier))
			d.Auth.RegisterProtected(pr)
			d.User.Register(pr)
			d.Prayer.Register(pr)
			d.Coach.Register(pr)
			d.Feed.Register(pr)
			d.Learn.Register(pr)
			d.Tracker.Register(pr)
			d.Gratitude.Register(pr)
			if d.Habits != nil {
				d.Habits.Register(pr)
			}
			d.Quran.Register(pr)
			if d.Sleep != nil {
				d.Sleep.Register(pr)
			}
			if d.Sync != nil {
				d.Sync.Register(pr)
			}
		})
	})

	return r
}
