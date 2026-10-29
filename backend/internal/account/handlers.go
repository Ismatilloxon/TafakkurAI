package account

import (
	"context"
	"errors"
	"net/http"
	"strings"
	"time"

	"github.com/go-chi/chi/v5"
	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/platform"
)

type TokenVerifier interface {
	VerifyDeletionToken(string) (Authorization, error)
	VerifyDeletionReceiptToken(string) (Authorization, error)
}
type DeletionService interface {
	Delete(context.Context, Authorization, uuid.UUID) (Receipt, error)
	Status(context.Context, Authorization, uuid.UUID) (Receipt, error)
	Cancel(context.Context, Authorization, uuid.UUID) (*Receipt, error)
}
type Handler struct {
	svc      DeletionService
	verifier TokenVerifier
}

func NewHandler(svc DeletionService, verifier TokenVerifier) *Handler {
	return &Handler{svc: svc, verifier: verifier}
}

// Register authenticates itself, including the narrow post-deletion receipt
// exception. Never mount general data endpoints behind signature-only checks.
func (h *Handler) Register(r chi.Router) {
	r.Delete("/me", h.delete)
	r.Get("/me/deletion", h.status)
	r.Post("/me/deletion/cancel", h.cancel)
}
func (h *Handler) authorization(w http.ResponseWriter, r *http.Request) (Authorization, uuid.UUID, bool) {
	w.Header().Set("Cache-Control", "no-store")
	key, err := uuid.Parse(r.Header.Get("Idempotency-Key"))
	if err != nil || key == uuid.Nil {
		platform.Error(w, 422, platform.CodeValidation, "valid Idempotency-Key is required")
		return Authorization{}, uuid.Nil, false
	}
	value := r.Header.Get("Authorization")
	if !strings.HasPrefix(value, "Bearer ") {
		platform.Error(w, 401, platform.CodeUnauthorized, "missing bearer token")
		return Authorization{}, uuid.Nil, false
	}
	token := strings.TrimSpace(strings.TrimPrefix(value, "Bearer "))
	var a Authorization
	if r.Method == http.MethodGet || r.URL.Path == "/v1/me/deletion/cancel" || r.URL.Path == "/me/deletion/cancel" {
		a, err = h.verifier.VerifyDeletionReceiptToken(token)
	} else {
		a, err = h.verifier.VerifyDeletionToken(token)
	}
	if err != nil {
		platform.Error(w, 401, platform.CodeUnauthorized, "invalid or expired token")
		return Authorization{}, uuid.Nil, false
	}
	return a, key, true
}
func (h *Handler) delete(w http.ResponseWriter, r *http.Request) {
	a, key, ok := h.authorization(w, r)
	if !ok {
		return
	}
	var in struct {
		Confirmation string `json:"confirmation" validate:"required,eq=DELETE"`
	}
	if !platform.DecodeAndValidateLimit(w, r, &in, 1024) {
		return
	}
	ctx, cancel := context.WithTimeout(r.Context(), 30*time.Second)
	defer cancel()
	result, err := h.svc.Delete(ctx, a, key)
	h.respond(w, result, err)
}
func (h *Handler) status(w http.ResponseWriter, r *http.Request) {
	a, key, ok := h.authorization(w, r)
	if !ok {
		return
	}
	ctx, cancel := context.WithTimeout(r.Context(), 10*time.Second)
	defer cancel()
	result, err := h.svc.Status(ctx, a, key)
	h.respond(w, result, err)
}
func (h *Handler) respond(w http.ResponseWriter, result Receipt, err error) {
	if errors.Is(err, ErrCancelled) {
		platform.Error(w, 409, "deletion_cancelled", "account deletion was cancelled")
		return
	}
	if errors.Is(err, ErrNotFound) {
		platform.Error(w, 404, "deletion_not_found", "account deletion has not been applied")
		return
	}
	if errors.Is(err, ErrUnauthorized) {
		platform.Error(w, 401, platform.CodeUnauthorized, "invalid deletion authorization")
		return
	}
	if err != nil {
		platform.Error(w, 503, platform.CodeUnavailable, "account deletion temporarily unavailable")
		return
	}
	platform.JSON(w, http.StatusOK, result)
}
func (h *Handler) cancel(w http.ResponseWriter, r *http.Request) {
	a, key, ok := h.authorization(w, r)
	if !ok {
		return
	}
	var in struct {
		Confirmation string `json:"confirmation" validate:"required,eq=CANCEL"`
	}
	if !platform.DecodeAndValidateLimit(w, r, &in, 1024) {
		return
	}
	ctx, cancel := context.WithTimeout(r.Context(), 30*time.Second)
	defer cancel()
	result, err := h.svc.Cancel(ctx, a, key)
	if err != nil {
		h.respond(w, Receipt{}, err)
		return
	}
	if result != nil {
		h.respond(w, *result, nil)
		return
	}
	platform.JSON(w, 200, Cancellation{Status: "cancelled", RequestID: key})
}
