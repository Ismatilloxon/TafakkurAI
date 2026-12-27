package feed

import (
	"context"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"

	"github.com/tafakkur/backend/internal/activity"
	"github.com/tafakkur/backend/internal/gamify"
	"github.com/tafakkur/backend/internal/user"
)

// NewComment is one composed comment. Its command event ID becomes the comment ID,
// so the client can retry after a timeout without posting twice.
type NewComment struct {
	Command activity.CommandContext
	Text    string
}

type CommentDTO struct {
	ID             string  `json:"id"`
	ThoughtID      string  `json:"thought_id"`
	Text           string  `json:"text"`
	AuthorID       string  `json:"author_id"`
	AuthorName     string  `json:"author_name"`
	AuthorHandle   string  `json:"author_handle"`
	AuthorPhotoURL *string `json:"author_photo_url"`
	CreatedAt      string  `json:"created_at"`
	Mine           bool    `json:"mine"`
	CanDelete      bool    `json:"can_delete"`
}

type CommentPage struct {
	Comments   []CommentDTO `json:"comments"`
	NextCursor *string      `json:"next_cursor"`
}

type CommentResult struct {
	Comment      CommentDTO `json:"comment"`
	CommentCount int        `json:"comment_count"`
}

func (s *service) Comments(ctx context.Context, viewerID, thoughtID uuid.UUID, cursor string, limit int) (CommentPage, error) {
	limit = clampLimit(limit)
	cTime, cID, hasCursor, err := decodeCursor(cursor)
	if err != nil {
		return CommentPage{}, err
	}
	original, err := s.repo.Target(ctx, thoughtID)
	if err != nil {
		return CommentPage{}, err
	}
	rows, err := s.repo.Comments(ctx, original, cTime, cID, hasCursor, limit+1)
	if err != nil {
		return CommentPage{}, err
	}

	var next *string
	if len(rows) > limit {
		last := rows[limit-1]
		c := encodeCursor(last.CreatedAt, last.ID)
		next = &c
		rows = rows[:limit]
	}

	ids := make([]uuid.UUID, 0, len(rows))
	for _, r := range rows {
		ids = append(ids, r.AuthorID)
	}
	authors, err := s.users.PublicProfiles(ctx, ids)
	if err != nil {
		return CommentPage{}, err
	}
	comments := make([]CommentDTO, 0, len(rows))
	for _, r := range rows {
		comments = append(comments, commentDTO(r, authors[r.AuthorID], viewerID))
	}
	return CommentPage{Comments: comments, NextCursor: next}, nil
}

func (s *service) AddComment(ctx context.Context, userID, thoughtID uuid.UUID, in NewComment) (CommentResult, error) {
	if s.awards == nil {
		return CommentResult{}, activity.ErrUnavailable
	}
	command, err := in.Command.Normalize(s.now())
	if err != nil {
		return CommentResult{}, err
	}
	text, err := normalizeCommentText(in.Text)
	if err != nil {
		return CommentResult{}, err
	}

	var stored commentRow
	var count int
	err = s.repo.InTx(ctx, func(tx pgx.Tx) error {
		original, err := s.repo.TargetTx(ctx, tx, thoughtID)
		if err != nil {
			return err
		}
		stored, err = s.repo.InsertCommentTx(ctx, tx, commentRow{
			ID: command.EventID, ThoughtID: original, AuthorID: userID, Text: text,
		})
		if err != nil {
			return err
		}
		awards := progressionAwards(gamify.EventThoughtCommented, commentAwardKey(original), command.LocalDate)
		if _, err := s.awards.AwardBatchTx(ctx, tx, userID, awards); err != nil {
			return err
		}
		count, err = s.repo.CommentCountTx(ctx, tx, original)
		return err
	})
	if err != nil {
		return CommentResult{}, err
	}

	authors, err := s.users.PublicProfiles(ctx, []uuid.UUID{userID})
	if err != nil {
		return CommentResult{}, err
	}
	return CommentResult{Comment: commentDTO(stored, authors[userID], userID), CommentCount: count}, nil
}

// DeleteComment removes a comment and returns the thread's remaining count. Earned
// XP stays: the user did take part in the conversation.
func (s *service) DeleteComment(ctx context.Context, userID, thoughtID, commentID uuid.UUID) (int, error) {
	var count int
	err := s.repo.InTx(ctx, func(tx pgx.Tx) error {
		original, err := s.repo.TargetTx(ctx, tx, thoughtID)
		if err != nil {
			return err
		}
		comment, err := s.repo.CommentForDeleteTx(ctx, tx, original, commentID)
		if err != nil {
			return err
		}
		if !canDeleteComment(userID, comment.AuthorID, comment.ThoughtAuthorID) {
			return ErrForbidden
		}
		if err := s.repo.DeleteCommentTx(ctx, tx, commentID); err != nil {
			return err
		}
		count, err = s.repo.CommentCountTx(ctx, tx, original)
		return err
	})
	return count, err
}

func commentDTO(c commentRow, author user.PublicProfile, viewerID uuid.UUID) CommentDTO {
	dto := CommentDTO{
		ID:        c.ID.String(),
		ThoughtID: c.ThoughtID.String(),
		Text:      c.Text,
		AuthorID:  c.AuthorID.String(),
		CreatedAt: c.CreatedAt.Format(time.RFC3339),
		Mine:      c.AuthorID == viewerID,
		CanDelete: canDeleteComment(viewerID, c.AuthorID, c.ThoughtAuthorID),
	}
	applyAuthor(author, &dto.AuthorName, &dto.AuthorHandle, &dto.AuthorPhotoURL)
	return dto
}
