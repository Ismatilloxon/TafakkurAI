package feed

import (
	"errors"
	"net/http"
	"strconv"

	"github.com/go-chi/chi/v5"
	"github.com/google/uuid"

	"github.com/tafakkur/backend/internal/activity"
	"github.com/tafakkur/backend/internal/platform"
	"github.com/tafakkur/backend/internal/ratelimit"
)

type Handler struct {
	svc     Service
	limiter *ratelimit.Limiter
}

func NewHandler(svc Service, limiter *ratelimit.Limiter) *Handler {
	return &Handler{svc: svc, limiter: limiter}
}

func (h *Handler) Register(r chi.Router) {
	r.Get("/thoughts", h.feed)
	r.Post("/thoughts", h.publish)
	r.Post("/thoughts/{id}/like", h.like)
	r.Post("/thoughts/{id}/repost", h.repost)
	r.Get("/thoughts/{id}/comments", h.comments)
	r.Post("/thoughts/{id}/comments", h.addComment)
	r.Delete("/thoughts/{id}/comments/{commentID}", h.deleteComment)
}

type PublishInput struct {
	Text string `json:"text" validate:"required,min=1,max=500"`
}

type CommentInput struct {
	activity.CommandContext
	Text string `json:"text" validate:"required,max=300"`
}

type RepostInput struct {
	activity.CommandContext
	Reposted *bool `json:"reposted" validate:"required"`
}

func (h *Handler) feed(w http.ResponseWriter, r *http.Request) {
	limit, _ := strconv.Atoi(r.URL.Query().Get("limit"))
	// Reposts are opt-in so clients that predate them never render a blank post.
	includeReposts := r.URL.Query().Get("include") == "reposts"
	page, err := h.svc.Feed(r.Context(), platform.MustUserID(r.Context()), r.URL.Query().Get("cursor"), limit, includeReposts)
	if err != nil {
		writeError(w, err, "could not load feed")
		return
	}
	platform.JSON(w, http.StatusOK, page)
}

func (h *Handler) publish(w http.ResponseWriter, r *http.Request) {
	uid := platform.MustUserID(r.Context())
	if !h.limiter.Allow(uid.String()) {
		platform.Error(w, http.StatusTooManyRequests, platform.CodeRateLimited, "posting too fast")
		return
	}
	var in PublishInput
	if !platform.DecodeAndValidate(w, r, &in) {
		return
	}
	post, err := h.svc.Publish(r.Context(), uid, in.Text)
	if err != nil {
		platform.Error(w, http.StatusInternalServerError, platform.CodeInternal, "could not publish")
		return
	}
	platform.JSON(w, http.StatusCreated, post)
}

func (h *Handler) like(w http.ResponseWriter, r *http.Request) {
	id, ok := pathUUID(w, r, "id")
	if !ok {
		return
	}
	liked, count, err := h.svc.ToggleLike(r.Context(), platform.MustUserID(r.Context()), id)
	if err != nil {
		writeError(w, err, "could not toggle like")
		return
	}
	platform.JSON(w, http.StatusOK, map[string]any{"liked": liked, "like_count": count})
}

func (h *Handler) repost(w http.ResponseWriter, r *http.Request) {
	uid := platform.MustUserID(r.Context())
	id, ok := pathUUID(w, r, "id")
	if !ok {
		return
	}
	// Each repost puts a row in everyone's feed, so it shares a posting budget of
	// its own rather than being free to toggle without limit.
	if !h.limiter.Allow("repost:" + uid.String()) {
		platform.Error(w, http.StatusTooManyRequests, platform.CodeRateLimited, "reposting too fast")
		return
	}
	var in RepostInput
	if !platform.DecodeAndValidate(w, r, &in) {
		return
	}
	result, err := h.svc.SetRepost(r.Context(), uid, id, RepostCommand{Command: in.CommandContext, Reposted: *in.Reposted})
	if err != nil {
		writeError(w, err, "could not update repost")
		return
	}
	platform.JSON(w, http.StatusOK, result)
}

func (h *Handler) comments(w http.ResponseWriter, r *http.Request) {
	id, ok := pathUUID(w, r, "id")
	if !ok {
		return
	}
	limit, _ := strconv.Atoi(r.URL.Query().Get("limit"))
	page, err := h.svc.Comments(r.Context(), platform.MustUserID(r.Context()), id, r.URL.Query().Get("cursor"), limit)
	if err != nil {
		writeError(w, err, "could not load comments")
		return
	}
	platform.JSON(w, http.StatusOK, page)
}

func (h *Handler) addComment(w http.ResponseWriter, r *http.Request) {
	uid := platform.MustUserID(r.Context())
	id, ok := pathUUID(w, r, "id")
	if !ok {
		return
	}
	if !h.limiter.Allow("comment:" + uid.String()) {
		platform.Error(w, http.StatusTooManyRequests, platform.CodeRateLimited, "commenting too fast")
		return
	}
	var in CommentInput
	if !platform.DecodeAndValidate(w, r, &in) {
		return
	}
	result, err := h.svc.AddComment(r.Context(), uid, id, NewComment{Command: in.CommandContext, Text: in.Text})
	if err != nil {
		writeError(w, err, "could not add comment")
		return
	}
	platform.JSON(w, http.StatusCreated, result)
}

func (h *Handler) deleteComment(w http.ResponseWriter, r *http.Request) {
	id, ok := pathUUID(w, r, "id")
	if !ok {
		return
	}
	commentID, ok := pathUUID(w, r, "commentID")
	if !ok {
		return
	}
	count, err := h.svc.DeleteComment(r.Context(), platform.MustUserID(r.Context()), id, commentID)
	if err != nil {
		writeError(w, err, "could not delete comment")
		return
	}
	platform.JSON(w, http.StatusOK, map[string]any{"comment_count": count})
}

func pathUUID(w http.ResponseWriter, r *http.Request, name string) (uuid.UUID, bool) {
	id, err := uuid.Parse(chi.URLParam(r, name))
	if err != nil {
		platform.Error(w, http.StatusBadRequest, platform.CodeBadRequest, "invalid "+name)
		return uuid.Nil, false
	}
	return id, true
}

func writeError(w http.ResponseWriter, err error, internal string) {
	switch {
	case errors.Is(err, ErrNotFound):
		platform.Error(w, http.StatusNotFound, platform.CodeNotFound, "thought or comment not found")
	case errors.Is(err, ErrForbidden):
		platform.Error(w, http.StatusForbidden, platform.CodeForbidden, "not allowed")
	case errors.Is(err, ErrConflict), errors.Is(err, activity.ErrConflict):
		platform.Error(w, http.StatusConflict, platform.CodeConflict, "command id already used")
	case errors.Is(err, ErrBadCursor):
		platform.Error(w, http.StatusBadRequest, platform.CodeBadRequest, "invalid cursor")
	case errors.Is(err, ErrInvalidText), errors.Is(err, activity.ErrInvalidCommand):
		platform.Error(w, http.StatusBadRequest, platform.CodeValidation, "invalid command")
	case errors.Is(err, activity.ErrUnavailable):
		platform.Error(w, http.StatusServiceUnavailable, platform.CodeUnavailable, "temporarily unavailable")
	default:
		platform.Error(w, http.StatusInternalServerError, platform.CodeInternal, internal)
	}
}
