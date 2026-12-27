package feed

import (
	"errors"
	"strings"
	"time"
	"unicode/utf8"

	"github.com/google/uuid"

	"github.com/tafakkur/backend/internal/gamify"
)

// MaxCommentRunes mirrors the thought_comments.text CHECK, which PostgreSQL
// measures in characters (runes), not bytes.
const MaxCommentRunes = 300

var (
	ErrNotFound    = errors.New("thought not found")
	ErrForbidden   = errors.New("not allowed to change this comment")
	ErrConflict    = errors.New("command id reused with different content")
	ErrInvalidText = errors.New("comment text is empty or too long")
	ErrBadCursor   = errors.New("bad cursor")
)

// normalizeCommentText trims a comment and enforces the stored length invariant.
func normalizeCommentText(text string) (string, error) {
	trimmed := strings.TrimSpace(text)
	if trimmed == "" || utf8.RuneCountInString(trimmed) > MaxCommentRunes {
		return "", ErrInvalidText
	}
	return trimmed, nil
}

// canDeleteComment lets the comment's author retract it and the thought's author
// keep their own thread civil. Nobody else may remove a comment.
func canDeleteComment(viewer, commentAuthor, thoughtAuthor uuid.UUID) bool {
	return viewer != uuid.Nil && (viewer == commentAuthor || viewer == thoughtAuthor)
}

// Award identities are per user and original thought, so repeated comments on one
// thought, or undoing and redoing a repost, earn XP once.
func commentAwardKey(thoughtID uuid.UUID) string { return "thought_comment:" + thoughtID.String() }
func repostAwardKey(thoughtID uuid.UUID) string  { return "thought_repost:" + thoughtID.String() }

// progressionAwards pairs a social award with the daily check-in for the user's own
// civil date. The check-in key is the one the activity sync path uses, so the local
// ActivityEvent for the same action cannot award the day twice.
func progressionAwards(event gamify.Event, key string, localDate time.Time) []gamify.AwardCommand {
	return []gamify.AwardCommand{
		{Event: event, IdempotencyKey: key, LocalDate: localDate},
		{
			Event:          gamify.EventDailyCheckin,
			IdempotencyKey: "sync:daily:" + localDate.Format(time.DateOnly),
			LocalDate:      localDate,
		},
	}
}
