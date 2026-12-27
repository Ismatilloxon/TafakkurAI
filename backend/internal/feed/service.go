package feed

import (
	"context"
	"encoding/base64"
	"fmt"
	"strconv"
	"strings"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"

	"github.com/tafakkur/backend/internal/activity"
	"github.com/tafakkur/backend/internal/gamify"
	"github.com/tafakkur/backend/internal/user"
)

const (
	DefaultLimit = 20
	MaxLimit     = 50
)

type SocialPostDTO struct {
	ID             string  `json:"id"`
	Text           string  `json:"text"`
	AuthorID       string  `json:"author_id"`
	AuthorName     string  `json:"author_name"`
	AuthorHandle   string  `json:"author_handle"`
	AuthorPhotoURL *string `json:"author_photo_url"`
	LikeCount      int     `json:"like_count"`
	LikedByMe      bool    `json:"liked_by_me"`
	CommentCount   int     `json:"comment_count"`
	RepostCount    int     `json:"repost_count"`
	RepostedByMe   bool    `json:"reposted_by_me"`
	// Mine marks the viewer's own item: their thought, or their repost of another.
	Mine      bool   `json:"mine"`
	CreatedAt string `json:"created_at"`
	// On a repost item, the original it shares. Likes, comments and reposts of the
	// item all address the original.
	RepostOf *SocialPostDTO `json:"repost_of,omitempty"`
}

type FeedPage struct {
	Posts      []SocialPostDTO `json:"posts"`
	NextCursor *string         `json:"next_cursor"`
}

type Service interface {
	Publish(ctx context.Context, authorID uuid.UUID, text string) (SocialPostDTO, error)
	Feed(ctx context.Context, viewerID uuid.UUID, cursor string, limit int, includeReposts bool) (FeedPage, error)
	ToggleLike(ctx context.Context, userID, thoughtID uuid.UUID) (bool, int, error)
	SetRepost(ctx context.Context, userID, thoughtID uuid.UUID, in RepostCommand) (RepostResult, error)
	Comments(ctx context.Context, viewerID, thoughtID uuid.UUID, cursor string, limit int) (CommentPage, error)
	AddComment(ctx context.Context, userID, thoughtID uuid.UUID, in NewComment) (CommentResult, error)
	DeleteComment(ctx context.Context, userID, thoughtID, commentID uuid.UUID) (int, error)
}

// txAwarder is the transactional progression capability this package consumes, so
// a comment or repost and its XP are one atomic write.
type txAwarder interface {
	AwardBatchTx(ctx context.Context, tx pgx.Tx, userID uuid.UUID, commands []gamify.AwardCommand) (gamify.State, error)
}

type service struct {
	repo   *Repo
	users  user.Service
	gamify gamify.Service
	awards txAwarder
	now    func() time.Time
}

func NewService(repo *Repo, users user.Service, g gamify.Service) Service {
	awards, _ := g.(txAwarder)
	return &service{repo: repo, users: users, gamify: g, awards: awards, now: time.Now}
}

func (s *service) Publish(ctx context.Context, authorID uuid.UUID, text string) (SocialPostDTO, error) {
	p, err := s.repo.Insert(ctx, authorID, strings.TrimSpace(text))
	if err != nil {
		return SocialPostDTO{}, err
	}
	_, _ = s.gamify.AwardOnce(ctx, authorID, gamify.AwardCommand{
		Event:          gamify.EventThoughtPublished,
		IdempotencyKey: "thought:" + p.ID.String(),
		LocalDate:      p.CreatedAt,
	})

	authors, err := s.users.PublicProfiles(ctx, []uuid.UUID{authorID})
	if err != nil {
		return SocialPostDTO{}, err
	}
	return toDTO(p, authors[authorID], authorID), nil
}

func (s *service) Feed(ctx context.Context, viewerID uuid.UUID, cursor string, limit int, includeReposts bool) (FeedPage, error) {
	limit = clampLimit(limit)
	cTime, cID, hasCursor, err := decodeCursor(cursor)
	if err != nil {
		return FeedPage{}, err
	}

	rows, err := s.repo.Feed(ctx, viewerID, cTime, cID, hasCursor, includeReposts, limit+1)
	if err != nil {
		return FeedPage{}, err
	}

	var next *string
	if len(rows) > limit {
		last := rows[limit-1]
		c := encodeCursor(last.CreatedAt, last.ID)
		next = &c
		rows = rows[:limit]
	}

	var originalIDs []uuid.UUID
	for _, r := range rows {
		if r.RepostOfID.Valid {
			originalIDs = append(originalIDs, r.RepostOfID.UUID)
		}
	}
	originals, err := s.repo.Posts(ctx, viewerID, originalIDs)
	if err != nil {
		return FeedPage{}, err
	}

	ids := make([]uuid.UUID, 0, len(rows)+len(originals))
	for _, r := range rows {
		ids = append(ids, r.AuthorID)
	}
	for _, o := range originals {
		ids = append(ids, o.AuthorID)
	}
	authors, err := s.users.PublicProfiles(ctx, ids)
	if err != nil {
		return FeedPage{}, err
	}

	posts := make([]SocialPostDTO, 0, len(rows))
	for _, r := range rows {
		dto := toDTO(r, authors[r.AuthorID], viewerID)
		if r.RepostOfID.Valid {
			original, ok := originals[r.RepostOfID.UUID]
			if !ok {
				continue // the original was deleted between the two reads
			}
			o := toDTO(original, authors[original.AuthorID], viewerID)
			dto.RepostOf = &o
		}
		posts = append(posts, dto)
	}
	return FeedPage{Posts: posts, NextCursor: next}, nil
}

func (s *service) ToggleLike(ctx context.Context, userID, thoughtID uuid.UUID) (bool, int, error) {
	return s.repo.ToggleLike(ctx, thoughtID, userID)
}

// RepostCommand sets, rather than toggles, the viewer's repost, so a retried
// request converges on the same state.
type RepostCommand struct {
	Command  activity.CommandContext
	Reposted bool
}

type RepostResult struct {
	Reposted    bool `json:"reposted"`
	RepostCount int  `json:"repost_count"`
}

func (s *service) SetRepost(ctx context.Context, userID, thoughtID uuid.UUID, in RepostCommand) (RepostResult, error) {
	if s.awards == nil {
		return RepostResult{}, activity.ErrUnavailable
	}
	command, err := in.Command.Normalize(s.now())
	if err != nil {
		return RepostResult{}, err
	}
	var result RepostResult
	err = s.repo.InTx(ctx, func(tx pgx.Tx) error {
		original, err := s.repo.TargetTx(ctx, tx, thoughtID)
		if err != nil {
			return err
		}
		if in.Reposted {
			err = s.repo.InsertRepostTx(ctx, tx, command.EventID, userID, original)
		} else {
			err = s.repo.DeleteRepostTx(ctx, tx, userID, original)
		}
		if err != nil {
			return err
		}
		reposted, count, err := s.repo.RepostStateTx(ctx, tx, userID, original)
		if err != nil {
			return err
		}
		if in.Reposted && reposted {
			awards := progressionAwards(gamify.EventThoughtReposted, repostAwardKey(original), command.LocalDate)
			if _, err := s.awards.AwardBatchTx(ctx, tx, userID, awards); err != nil {
				return err
			}
		}
		result = RepostResult{Reposted: reposted, RepostCount: count}
		return nil
	})
	return result, err
}

func toDTO(p postRow, author user.PublicProfile, viewerID uuid.UUID) SocialPostDTO {
	dto := SocialPostDTO{
		ID:           p.ID.String(),
		Text:         p.Text,
		AuthorID:     p.AuthorID.String(),
		LikeCount:    p.LikeCount,
		LikedByMe:    p.LikedByMe,
		CommentCount: p.CommentCount,
		RepostCount:  p.RepostCount,
		RepostedByMe: p.RepostedByMe,
		Mine:         p.AuthorID == viewerID,
		CreatedAt:    p.CreatedAt.Format(time.RFC3339),
	}
	applyAuthor(author, &dto.AuthorName, &dto.AuthorHandle, &dto.AuthorPhotoURL)
	return dto
}

func applyAuthor(author user.PublicProfile, name, handle *string, photo **string) {
	if author.DisplayName == "" {
		*name = "TafakkurAI user"
		return
	}
	*name = author.DisplayName
	*handle = author.Handle
	*photo = author.PhotoURL
}

func clampLimit(limit int) int {
	if limit <= 0 || limit > MaxLimit {
		return DefaultLimit
	}
	return limit
}

// Cursor: base64url("<unixNano>|<uuid>") for keyset pagination over (created_at, id).
func encodeCursor(t time.Time, id uuid.UUID) string {
	raw := fmt.Sprintf("%d|%s", t.UnixNano(), id.String())
	return base64.RawURLEncoding.EncodeToString([]byte(raw))
}

func decodeCursor(cursor string) (time.Time, uuid.UUID, bool, error) {
	if cursor == "" {
		return time.Time{}, uuid.Nil, false, nil
	}
	raw, err := base64.RawURLEncoding.DecodeString(cursor)
	if err != nil {
		return time.Time{}, uuid.Nil, false, ErrBadCursor
	}
	parts := strings.SplitN(string(raw), "|", 2)
	if len(parts) != 2 {
		return time.Time{}, uuid.Nil, false, ErrBadCursor
	}
	nanos, err := strconv.ParseInt(parts[0], 10, 64)
	if err != nil {
		return time.Time{}, uuid.Nil, false, ErrBadCursor
	}
	id, err := uuid.Parse(parts[1])
	if err != nil {
		return time.Time{}, uuid.Nil, false, ErrBadCursor
	}
	return time.Unix(0, nanos).UTC(), id, true, nil
}
