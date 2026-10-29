package integration

import (
	"context"
	"encoding/json"
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/gamify"
	syncapi "github.com/tafakkur/backend/internal/sync"
)

func TestTaskSyncAwardsAreAtomicAndSemantic(t *testing.T) {
	ctx := context.Background()
	pool := testDB(t)
	userID := uuid.New()
	if _, err := pool.Exec(ctx, `INSERT INTO users(id, provider, provider_subject) VALUES($1, 'test', $2)`, userID, userID.String()); err != nil {
		t.Fatal(err)
	}
	progression := gamify.NewService(gamify.NewRepo(pool))
	service := syncapi.NewService(syncapi.NewRepo(pool), progression)
	for _, event := range []syncapi.Event{
		taskSyncEvent(t, "task-1", "task_created", "2026-09-05", nil),
		taskSyncEvent(t, "task-1", "task_updated", "2026-09-05", nil),
		taskSyncEvent(t, "task-1", "task_deleted", "2026-09-05", nil),
		taskSyncEvent(t, "task-1", "task_completion_changed", "2026-09-05", false),
	} {
		result, err := service.ApplyBatch(ctx, userID, []syncapi.Event{event})
		if err != nil {
			t.Fatal(err)
		}
		if result.Stats.Applied != 1 || result.Gamify != nil {
			t.Fatalf("nonqualifying task result: %+v", result)
		}
	}
	state, err := progression.Get(ctx, userID)
	if err != nil || state.XP != 0 || state.Streak != 0 {
		t.Fatalf("nonqualifying task progression: %+v, %v", state, err)
	}

	// Two offline devices preserve separate facts but share one task reward,
	// regardless of delivery UUID, completion type or local date.
	completions := []syncapi.Event{
		taskSyncEvent(t, "task-1", "task_completed", "2026-09-05", nil),
		taskSyncEvent(t, "task-1", "task_completion_changed", "2026-09-08", true),
	}
	var group sync.WaitGroup
	errCh := make(chan error, len(completions))
	for _, event := range completions {
		group.Add(1)
		go func() {
			defer group.Done()
			_, err := service.ApplyBatch(ctx, userID, []syncapi.Event{event})
			errCh <- err
		}()
	}
	group.Wait()
	close(errCh)
	for err := range errCh {
		if err != nil {
			t.Fatal(err)
		}
	}
	for _, event := range completions {
		if _, err := service.ApplyBatch(ctx, userID, []syncapi.Event{event}); err != nil {
			t.Fatal(err)
		}
	}
	state, err = progression.Get(ctx, userID)
	if err != nil || state.XP != 5 {
		t.Fatalf("replayed task progression: %+v, %v", state, err)
	}
	var awardCount, factCount int
	if err := pool.QueryRow(ctx, `SELECT count(*) FROM gamification_awards WHERE user_id=$1 AND event=$2`, userID, gamify.EventTaskCompleted).Scan(&awardCount); err != nil {
		t.Fatal(err)
	}
	if err := pool.QueryRow(ctx, `SELECT count(*) FROM entity_state WHERE user_id=$1 AND entity=$2`, userID, syncapi.ActivityEventEntity).Scan(&factCount); err != nil {
		t.Fatal(err)
	}
	if awardCount != 1 || factCount != 6 {
		t.Fatalf("durable awards/facts = %d/%d, want 1/6", awardCount, factCount)
	}

	// Missing mandatory progression rolls back a new completion's source fact
	// and delivery claim together. A later healthy retry performs the whole write.
	failed := taskSyncEvent(t, "task-2", "task_completed", "2026-09-08", true)
	broken := syncapi.NewService(syncapi.NewRepo(pool), nil)
	if _, err := broken.ApplyBatch(ctx, userID, []syncapi.Event{failed}); err == nil {
		t.Fatal("missing progression unexpectedly committed")
	}
	var count int
	if err := pool.QueryRow(ctx, `SELECT count(*) FROM sync_event_log WHERE user_id=$1 AND event_id=$2`, userID, failed.ID).Scan(&count); err != nil {
		t.Fatal(err)
	}
	if count != 0 {
		t.Fatal("failed task projection left a delivery claim")
	}
	if err := pool.QueryRow(ctx, `SELECT count(*) FROM entity_state WHERE user_id=$1 AND entity_id=$2`, userID, failed.EntityID).Scan(&count); err != nil {
		t.Fatal(err)
	}
	if count != 0 {
		t.Fatal("failed task projection left a synced source fact")
	}
	if _, err := service.ApplyBatch(ctx, userID, []syncapi.Event{failed}); err != nil {
		t.Fatal(err)
	}
	state, err = progression.Get(ctx, userID)
	if err != nil || state.XP != 10 {
		t.Fatalf("distinct task progression: %+v, %v", state, err)
	}

	// Award identity is user-scoped even when both accounts have the same task ID.
	otherUser := uuid.New()
	if _, err := pool.Exec(ctx, `INSERT INTO users(id, provider, provider_subject) VALUES($1, 'test', $2)`, otherUser, otherUser.String()); err != nil {
		t.Fatal(err)
	}
	changes, err := service.Changes(ctx, otherUser, 0, 100)
	if err != nil || len(changes.Changes) != 0 {
		t.Fatalf("task history leaked between users: %+v, %v", changes, err)
	}
	if _, err := service.ApplyBatch(ctx, otherUser, []syncapi.Event{completions[0]}); err != nil {
		t.Fatal(err)
	}
	state, err = progression.Get(ctx, otherUser)
	if err != nil || state.XP != 5 {
		t.Fatalf("user-scoped task progression: %+v, %v", state, err)
	}
}

func taskSyncEvent(t *testing.T, taskID, activityType, localDate string, completed any) syncapi.Event {
	t.Helper()
	id := uuid.NewString()
	date, err := time.Parse(time.DateOnly, localDate)
	if err != nil {
		t.Fatal(err)
	}
	instant := date.Add(12 * time.Hour).UnixMilli()
	fields := map[string]any{
		"type": activityType, "at": instant, "entityId": taskID,
		"localDate": localDate, "timezone": "Asia/Tashkent", "source": "user", "schemaVersion": 1,
		"task_id": taskID,
	}
	if completed != nil {
		fields["completed"] = completed
	}
	payload, err := json.Marshal(fields)
	if err != nil {
		t.Fatal(err)
	}
	return syncapi.Event{ID: id, Feature: "tasks", Entity: syncapi.ActivityEventEntity, EntityID: id,
		Operation: syncapi.OpInsert, Payload: payload, DeviceTime: instant, Timezone: "Asia/Tashkent"}
}
