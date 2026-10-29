package quran

import (
	"errors"
	"net/http"

	"github.com/go-chi/chi/v5"

	"github.com/tafakkur/backend/internal/activity"
	"github.com/tafakkur/backend/internal/gamify"
	"github.com/tafakkur/backend/internal/platform"
)

type Handler struct {
	svc Service
}

// NewHandler retains the original constructor for existing route wiring. Progress is
// now awarded by the application's transaction, never after the source write.
func NewHandler(svc Service, _ gamify.Service) *Handler { return &Handler{svc: svc} }

func (h *Handler) Register(r chi.Router) {
	r.Get("/quran/hifz", h.cards)
	r.Post("/quran/hifz/grade", h.grade)
	r.Put("/quran/hifz/plan", h.savePlan)
}

func (h *Handler) cards(w http.ResponseWriter, r *http.Request) {
	cards, err := h.svc.Cards(r.Context(), platform.MustUserID(r.Context()))
	if err != nil {
		platform.Error(w, http.StatusInternalServerError, platform.CodeInternal, "could not load hifz cards")
		return
	}
	out := make([]CardDTO, 0, len(cards))
	for _, c := range cards {
		out = append(out, cardDTO(c))
	}
	platform.JSON(w, http.StatusOK, CardsResponseDTO{Cards: out})
}

func (h *Handler) grade(w http.ResponseWriter, r *http.Request) {
	var req GradeRequestDTO
	if !platform.DecodeAndValidateLimit(w, r, &req, 8*1024) {
		return
	}
	result, err := h.svc.Grade(r.Context(), platform.MustUserID(r.Context()), req.grade())
	switch {
	case errors.Is(err, ErrInvalidRef):
		platform.Error(w, http.StatusBadRequest, platform.CodeBadRequest, "no such ayah")
		return
	case errors.Is(err, ErrInvalidGrade), errors.Is(err, activity.ErrInvalidCommand):
		platform.Error(w, http.StatusUnprocessableEntity, platform.CodeValidation, "invalid hifz review")
		return
	case errors.Is(err, activity.ErrConflict):
		platform.Error(w, http.StatusConflict, platform.CodeConflict, "review event conflicts with a recorded review")
		return
	case errors.Is(err, activity.ErrUnavailable):
		platform.Error(w, http.StatusServiceUnavailable, platform.CodeUnavailable, "review recording is temporarily unavailable")
		return
	case err != nil:
		platform.Error(w, http.StatusInternalServerError, platform.CodeInternal, "could not record the review")
		return
	}
	platform.JSON(w, http.StatusOK, GradeResponseDTO{OK: result.OK, Gamification: result.Gamification})
}

func (h *Handler) savePlan(w http.ResponseWriter, r *http.Request) {
	var req PlanDTO
	if !platform.DecodeAndValidate(w, r, &req) {
		return
	}
	plan, err := h.svc.SavePlan(r.Context(), platform.MustUserID(r.Context()),
		Plan{DailyNew: req.DailyNew, ReviewCap: req.ReviewCap})
	if err != nil {
		platform.Error(w, http.StatusInternalServerError, platform.CodeInternal, "could not save the plan")
		return
	}
	platform.JSON(w, http.StatusOK, PlanDTO{DailyNew: plan.DailyNew, ReviewCap: plan.ReviewCap})
}
