package quran

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"github.com/google/uuid"

	"github.com/tafakkur/backend/internal/activity"
	"github.com/tafakkur/backend/internal/gamify"
	"github.com/tafakkur/backend/internal/platform"
)

type gradeServiceStub struct {
	result GradeResult
	err    error
	calls  int
	grade  Grade
}

func (*gradeServiceStub) Cards(context.Context, uuid.UUID) ([]Card, error) { return nil, nil }
func (*gradeServiceStub) Plan(context.Context, uuid.UUID) (Plan, error)    { return Plan{}, nil }
func (*gradeServiceStub) SavePlan(context.Context, uuid.UUID, Plan) (Plan, error) {
	return Plan{}, nil
}
func (s *gradeServiceStub) Grade(_ context.Context, _ uuid.UUID, g Grade) (GradeResult, error) {
	s.calls++
	s.grade = g
	return s.result, s.err
}

func gradeRequest(g Grade) GradeRequestDTO {
	return GradeRequestDTO{
		CommandContext: activity.CommandContext{
			EventID: g.Context.EventID, LocalDate: g.Context.LocalDate,
			Timezone: g.Context.Timezone, OccurredAt: g.Context.OccurredAt,
		},
		Surah: g.Surah, Ayah: g.Ayah, Rating: g.Rating, ReviewedAt: g.ReviewedAt.UnixMilli(),
		State: g.State, Stability: g.Stability, Difficulty: g.Difficulty, Due: g.Due.UnixMilli(),
	}
}

func recordGradeResponse(t *testing.T, svc Service, request any) *httptest.ResponseRecorder {
	t.Helper()
	encoded, err := json.Marshal(request)
	if err != nil {
		t.Fatal(err)
	}
	r := httptest.NewRequest(http.MethodPost, "/quran/hifz/grade", bytes.NewReader(encoded))
	r = r.WithContext(platform.WithUserID(r.Context(), uuid.New()))
	w := httptest.NewRecorder()
	NewHandler(svc, nil).grade(w, r)
	return w
}

func TestGradeHandlerPreservesResponseAndMetadata(t *testing.T) {
	g := validGrade()
	svc := &gradeServiceStub{result: GradeResult{OK: true,
		Gamification: gamify.State{Streak: 4, Level: 3, XP: 12, XPNext: 200},
	}}
	w := recordGradeResponse(t, svc, gradeRequest(g))
	if w.Code != http.StatusOK {
		t.Fatalf("status = %d, body = %s", w.Code, w.Body.String())
	}
	var response GradeResponseDTO
	if err := json.Unmarshal(w.Body.Bytes(), &response); err != nil {
		t.Fatal(err)
	}
	if !response.OK || response.Gamification != svc.result.Gamification {
		t.Fatalf("response = %+v", response)
	}
	if svc.calls != 1 || svc.grade.Context != g.Context || !svc.grade.ReviewedAt.Equal(g.ReviewedAt) {
		t.Fatalf("transport dropped review metadata: calls=%d grade=%+v", svc.calls, svc.grade)
	}
	var fields map[string]json.RawMessage
	if err := json.Unmarshal(w.Body.Bytes(), &fields); err != nil {
		t.Fatal(err)
	}
	if len(fields) != 2 || fields["ok"] == nil || fields["gamification"] == nil {
		t.Fatalf("response fields changed: %s", w.Body.String())
	}
}

func TestGradeHandlerMapsApplicationErrors(t *testing.T) {
	cases := []struct {
		name string
		err  error
		want int
	}{
		{"invalid metadata", activity.ErrInvalidCommand, http.StatusUnprocessableEntity},
		{"invalid grade", ErrInvalidGrade, http.StatusUnprocessableEntity},
		{"invalid reference", ErrInvalidRef, http.StatusBadRequest},
		{"conflicting event", activity.ErrConflict, http.StatusConflict},
		{"coordinator unavailable", activity.ErrUnavailable, http.StatusServiceUnavailable},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			w := recordGradeResponse(t, &gradeServiceStub{err: tc.err}, gradeRequest(validGrade()))
			if w.Code != tc.want {
				t.Fatalf("status = %d, want %d, body = %s", w.Code, tc.want, w.Body.String())
			}
		})
	}
}

func TestGradeHandlerRequiresMutationMetadata(t *testing.T) {
	request := gradeRequest(validGrade())
	encoded, err := json.Marshal(request)
	if err != nil {
		t.Fatal(err)
	}
	var fields map[string]any
	if err := json.Unmarshal(encoded, &fields); err != nil {
		t.Fatal(err)
	}
	for _, key := range []string{"event_id", "local_date", "timezone", "occurred_at"} {
		t.Run(key, func(t *testing.T) {
			missing := make(map[string]any, len(fields))
			for name, value := range fields {
				if name != key {
					missing[name] = value
				}
			}
			w := recordGradeResponse(t, NewService(nil), missing)
			if w.Code != http.StatusUnprocessableEntity {
				t.Fatalf("missing %s status = %d, body = %s", key, w.Code, w.Body.String())
			}
		})
	}
}

func TestGradeHandlerRejectsUnknownFieldsBeforeService(t *testing.T) {
	svc := &gradeServiceStub{}
	r := httptest.NewRequest(http.MethodPost, "/quran/hifz/grade", strings.NewReader(`{"unknown":true}`))
	w := httptest.NewRecorder()
	NewHandler(svc, nil).grade(w, r)
	if w.Code != http.StatusBadRequest || svc.calls != 0 {
		t.Fatalf("unknown field status = %d, service calls = %d", w.Code, svc.calls)
	}
}
