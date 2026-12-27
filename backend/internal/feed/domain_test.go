package feed

import (
	"errors"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/tafakkur/backend/internal/gamify"
)

func TestNormalizeCommentText(t *testing.T) {
	cases := []struct {
		name, in, want string
		err            error
	}{
		{"trims", "  salom  ", "salom", nil},
		{"blank", " \n\t ", "", ErrInvalidText},
		{"empty", "", "", ErrInvalidText},
		{"limit counts runes", strings.Repeat("ў", MaxCommentRunes), strings.Repeat("ў", MaxCommentRunes), nil},
		{"over limit", strings.Repeat("a", MaxCommentRunes+1), "", ErrInvalidText},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			got, err := normalizeCommentText(tc.in)
			if !errors.Is(err, tc.err) || got != tc.want {
				t.Fatalf("normalizeCommentText(%q) = %q, %v; want %q, %v", tc.in, got, err, tc.want, tc.err)
			}
		})
	}
}

func TestCanDeleteComment(t *testing.T) {
	commenter, thoughtAuthor, stranger := uuid.New(), uuid.New(), uuid.New()
	if !canDeleteComment(commenter, commenter, thoughtAuthor) {
		t.Fatal("a commenter must be able to retract their comment")
	}
	if !canDeleteComment(thoughtAuthor, commenter, thoughtAuthor) {
		t.Fatal("a thought's author must be able to remove comments on it")
	}
	if canDeleteComment(stranger, commenter, thoughtAuthor) {
		t.Fatal("a third party must not delete someone else's comment")
	}
	if canDeleteComment(uuid.Nil, uuid.Nil, thoughtAuthor) {
		t.Fatal("an unauthenticated viewer must never be authorized")
	}
}

func TestProgressionAwardsUseCivilDateAndStableKeys(t *testing.T) {
	thought := uuid.MustParse("6f1c3a52-6d0e-4b8f-9b0a-0f0e7d1c2b3a")
	day := time.Date(2026, 12, 23, 0, 0, 0, 0, time.UTC)
	awards := progressionAwards(gamify.EventThoughtCommented, commentAwardKey(thought), day)
	if len(awards) != 2 {
		t.Fatalf("want social award plus daily check-in, got %d", len(awards))
	}
	if awards[0].IdempotencyKey != "thought_comment:"+thought.String() || awards[0].Event != gamify.EventThoughtCommented {
		t.Fatalf("unexpected social award: %+v", awards[0])
	}
	if awards[1].Event != gamify.EventDailyCheckin || awards[1].IdempotencyKey != "sync:daily:2026-12-23" {
		t.Fatalf("daily check-in must share the sync path's key: %+v", awards[1])
	}
	if repostAwardKey(thought) == commentAwardKey(thought) {
		t.Fatal("repost and comment awards must not share an identity")
	}
}

func TestCursorRoundTrip(t *testing.T) {
	at := time.Date(2026, 12, 23, 9, 30, 15, 123456000, time.UTC)
	id := uuid.New()
	gotAt, gotID, ok, err := decodeCursor(encodeCursor(at, id))
	if err != nil || !ok || !gotAt.Equal(at) || gotID != id {
		t.Fatalf("round trip = %v %v %v %v", gotAt, gotID, ok, err)
	}
	if _, _, ok, err := decodeCursor(""); ok || err != nil {
		t.Fatalf("empty cursor must mean first page, got ok=%v err=%v", ok, err)
	}
	for _, bad := range []string{"!!", "bm8tcGlwZQ", "MTIzfG5vdC1hLXV1aWQ"} {
		if _, _, _, err := decodeCursor(bad); !errors.Is(err, ErrBadCursor) {
			t.Fatalf("decodeCursor(%q) err = %v, want ErrBadCursor", bad, err)
		}
	}
}
