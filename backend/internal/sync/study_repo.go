package sync

import (
	"context"
	"slices"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"
	"github.com/tafakkur/backend/internal/gamify"
)

// Serializing this user's study batches before appending facts ensures concurrent
// offline uploads each see the previous commit when deriving a completed scope.
func (r *Repo) lockStudyProjection(ctx context.Context, tx pgx.Tx, userID uuid.UUID) error {
	_, err := tx.Exec(ctx, `SELECT pg_advisory_xact_lock(hashtextextended($1, 0))`, "sync-study:"+userID.String())
	return err
}

func (r *Repo) studyCompletionAwards(ctx context.Context, tx pgx.Tx, userID uuid.UUID, sessions map[studySession]bool) ([]gamify.AwardCommand, error) {
	if len(sessions) == 0 {
		return nil, nil
	}
	kinds, categories, days := make([]string, 0, len(sessions)), make([]string, 0, len(sessions)), make([]string, 0, len(sessions))
	for session := range sessions {
		kinds = append(kinds, session.Kind)
		categories = append(categories, session.CategoryID)
		days = append(days, session.Day)
	}
	rows, err := tx.Query(ctx, `
		SELECT DISTINCT scope.kind, scope.category, scope.day, state.payload->>'item_id'
		FROM unnest($2::text[], $3::text[], $4::text[]) AS scope(kind, category, day)
		JOIN entity_state AS state ON state.user_id=$1
		  AND state.entity='activityEvent' AND state.feature='islamic_study' AND NOT state.deleted
		  AND state.payload->>'kind'=scope.kind AND state.payload->>'category_id'=scope.category
		  AND state.payload->>'localDate'=scope.day
		WHERE state.payload->>'type' IN ('item_reviewed', 'study_completed')
		  AND state.payload->'learned'='true'::jsonb`, userID, kinds, categories, days)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	learned := make(map[studySession]map[string]bool, len(sessions))
	for rows.Next() {
		var session studySession
		var item string
		if err := rows.Scan(&session.Kind, &session.CategoryID, &session.Day, &item); err != nil {
			return nil, err
		}
		if !slices.Contains(studyScopes[session.Kind][session.CategoryID], item) {
			continue
		}
		if learned[session] == nil {
			learned[session] = make(map[string]bool)
		}
		learned[session][item] = true
	}
	if err := rows.Err(); err != nil {
		return nil, err
	}
	commands := make([]gamify.AwardCommand, 0, len(learned))
	for session, items := range learned {
		if len(items) == len(studyScopes[session.Kind][session.CategoryID]) {
			commands = append(commands, session.completionAward())
		}
	}
	return commands, nil
}
