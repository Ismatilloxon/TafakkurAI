package feed

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"github.com/go-chi/chi/v5"
	"github.com/google/uuid"

	"github.com/tafakkur/backend/internal/platform"
	"github.com/tafakkur/backend/internal/ratelimit"
)

type fakeService struct {
	Service
	includeReposts bool
	repost         RepostCommand
	comment        NewComment
	err            error
}

func (f *fakeService) Feed(_ context.Context, _ uuid.UUID, _ string, _ int, includeReposts bool) (FeedPage, error) {
	f.includeReposts = includeReposts
	return FeedPage{Posts: []SocialPostDTO{}}, f.err
}

func (f *fakeService) SetRepost(_ context.Context, _, _ uuid.UUID, in RepostCommand) (RepostResult, error) {
	f.repost = in
	return RepostResult{Reposted: in.Reposted, RepostCount: 1}, f.err
}

func (f *fakeService) AddComment(_ context.Context, _, _ uuid.UUID, in NewComment) (CommentResult, error) {
	f.comment = in
	return CommentResult{Comment: CommentDTO{Text: in.Text}, CommentCount: 1}, f.err
}

func (f *fakeService) DeleteComment(context.Context, uuid.UUID, uuid.UUID, uuid.UUID) (int, error) {
	return 0, f.err
}

func (f *fakeService) Comments(context.Context, uuid.UUID, uuid.UUID, string, int) (CommentPage, error) {
	return CommentPage{Comments: []CommentDTO{}}, f.err
}

func serve(t *testing.T, svc Service, method, target, body string) *httptest.ResponseRecorder {
	t.Helper()
	router := chi.NewRouter()
	router.Use(func(next http.Handler) http.Handler {
		return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			next.ServeHTTP(w, r.WithContext(platform.WithUserID(r.Context(), uuid.New())))
		})
	})
	NewHandler(svc, ratelimit.NewPerMinute(100)).Register(router)
	req := httptest.NewRequest(method, target, strings.NewReader(body))
	req.Header.Set("Content-Type", "application/json")
	rec := httptest.NewRecorder()
	router.ServeHTTP(rec, req)
	return rec
}

func commandJSON(extra string) string {
	now := time.Now().UTC()
	return `{"event_id":"` + uuid.NewString() + `","local_date":"` + now.Format(time.DateOnly) +
		`","timezone":"UTC","occurred_at":` + jsonInt(now.UnixMilli()) + extra + `}`
}

func jsonInt(v int64) string {
	b, _ := json.Marshal(v)
	return string(b)
}

func TestFeedRepostsAreOptIn(t *testing.T) {
	svc := &fakeService{}
	if rec := serve(t, svc, http.MethodGet, "/thoughts", ""); rec.Code != http.StatusOK || svc.includeReposts {
		t.Fatalf("plain feed: code=%d includeReposts=%v", rec.Code, svc.includeReposts)
	}
	if rec := serve(t, svc, http.MethodGet, "/thoughts?include=reposts", ""); rec.Code != http.StatusOK || !svc.includeReposts {
		t.Fatalf("opted-in feed: code=%d includeReposts=%v", rec.Code, svc.includeReposts)
	}
}

func TestFeedBadCursorIsClientError(t *testing.T) {
	rec := serve(t, &fakeService{err: ErrBadCursor}, http.MethodGet, "/thoughts?cursor=x", "")
	if rec.Code != http.StatusBadRequest {
		t.Fatalf("code = %d, want 400", rec.Code)
	}
}

func TestRepostRequiresExplicitState(t *testing.T) {
	id := uuid.NewString()
	if rec := serve(t, &fakeService{}, http.MethodPost, "/thoughts/"+id+"/repost", commandJSON("")); rec.Code != http.StatusUnprocessableEntity {
		t.Fatalf("missing reposted: code = %d, want 422", rec.Code)
	}
	svc := &fakeService{}
	rec := serve(t, svc, http.MethodPost, "/thoughts/"+id+"/repost", commandJSON(`,"reposted":false`))
	if rec.Code != http.StatusOK || svc.repost.Reposted {
		t.Fatalf("explicit false: code=%d command=%+v", rec.Code, svc.repost)
	}
}

func TestAddCommentValidatesAndPassesCommand(t *testing.T) {
	id := uuid.NewString()
	if rec := serve(t, &fakeService{}, http.MethodPost, "/thoughts/"+id+"/comments", `{"text":"hi"}`); rec.Code != http.StatusUnprocessableEntity {
		t.Fatalf("missing command context: code = %d, want 422", rec.Code)
	}
	if rec := serve(t, &fakeService{}, http.MethodPost, "/thoughts/"+id+"/comments", commandJSON(`,"text":"hi","extra":1`)); rec.Code != http.StatusBadRequest {
		t.Fatalf("unknown field: code = %d, want 400", rec.Code)
	}
	tooLong := strings.Repeat("a", MaxCommentRunes+1)
	if rec := serve(t, &fakeService{}, http.MethodPost, "/thoughts/"+id+"/comments", commandJSON(`,"text":"`+tooLong+`"`)); rec.Code != http.StatusUnprocessableEntity {
		t.Fatalf("too long: code = %d, want 422", rec.Code)
	}
	if rec := serve(t, &fakeService{}, http.MethodPost, "/thoughts/not-a-uuid/comments", commandJSON(`,"text":"hi"`)); rec.Code != http.StatusBadRequest {
		t.Fatalf("bad id: code = %d, want 400", rec.Code)
	}
	svc := &fakeService{}
	rec := serve(t, svc, http.MethodPost, "/thoughts/"+id+"/comments", commandJSON(`,"text":"Barakalloh"`))
	if rec.Code != http.StatusCreated || svc.comment.Text != "Barakalloh" || svc.comment.Command.EventID == "" {
		t.Fatalf("valid comment: code=%d command=%+v", rec.Code, svc.comment)
	}
}

func TestCommandErrorsMapToStatus(t *testing.T) {
	cases := map[error]int{
		ErrNotFound:    http.StatusNotFound,
		ErrForbidden:   http.StatusForbidden,
		ErrConflict:    http.StatusConflict,
		ErrInvalidText: http.StatusBadRequest,
	}
	path := "/thoughts/" + uuid.NewString() + "/comments/" + uuid.NewString()
	for err, want := range cases {
		if rec := serve(t, &fakeService{err: err}, http.MethodDelete, path, ""); rec.Code != want {
			t.Fatalf("%v: code = %d, want %d", err, rec.Code, want)
		}
	}
}
