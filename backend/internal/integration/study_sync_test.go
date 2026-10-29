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

func TestStudySyncAwardsAreAtomicAndSemantic(t *testing.T) {
	ctx := context.Background()
	pool := testDB(t)
	userID := uuid.New()
	if _, err := pool.Exec(ctx, `INSERT INTO users(id, provider, provider_subject) VALUES($1, 'test', $2)`, userID, userID.String()); err != nil {
		t.Fatal(err)
	}
	progression := gamify.NewService(gamify.NewRepo(pool))
	service := syncapi.NewService(syncapi.NewRepo(pool), progression)
	start := studySyncEvent(t, "study_started", "", 0)
	for range 2 {
		result, err := service.ApplyBatch(ctx, userID, []syncapi.Event{start})
		if err != nil {
			t.Fatal(err)
		}
		if result.Gamify == nil || result.Gamify.XP != 3 {
			t.Fatalf("start replay XP: %+v", result.Gamify)
		}
	}

	// Independent device UUIDs preserve both source facts but cannot farm one learned item.
	var group sync.WaitGroup
	errCh := make(chan error, 2)
	for range 2 {
		event := studySyncEvent(t, "item_reviewed", "arabic:allah", 1)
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
	state, err := progression.Get(ctx, userID)
	if err != nil {
		t.Fatal(err)
	}
	if state.XP != 8 || state.Streak != 1 {
		t.Fatalf("duplicate item progression: %+v", state)
	}

	for range 2 {
		completed := studySyncEvent(t, "study_completed", "arabic:rahim", 3)
		if _, err := service.ApplyBatch(ctx, userID, []syncapi.Event{completed}); err != nil {
			t.Fatal(err)
		}
	}
	state, err = progression.Get(ctx, userID)
	if err != nil {
		t.Fatal(err)
	}
	if state.XP != 13 {
		t.Fatalf("incomplete durable scope XP = %d, want 13", state.XP)
	}

	// An unavailable mandatory projector must roll back both the immutable event ledger
	// and the externally readable state, so retrying later is a complete transaction.
	failed := studySyncEvent(t, "item_reviewed", "arabic:rahman", 2)
	broken := syncapi.NewService(syncapi.NewRepo(pool), nil)
	if _, err := broken.ApplyBatch(ctx, userID, []syncapi.Event{failed}); err == nil {
		t.Fatal("missing projector unexpectedly committed")
	}
	var count int
	if err := pool.QueryRow(ctx, `SELECT count(*) FROM sync_event_log WHERE user_id=$1 AND event_id=$2`, userID, failed.ID).Scan(&count); err != nil {
		t.Fatal(err)
	}
	if count != 0 {
		t.Fatal("failed projection left an idempotency claim")
	}
	if err := pool.QueryRow(ctx, `SELECT count(*) FROM entity_state WHERE user_id=$1 AND entity_id=$2`, userID, failed.EntityID).Scan(&count); err != nil {
		t.Fatal(err)
	}
	if count != 0 {
		t.Fatal("failed projection left synced source state")
	}
	if _, err := service.ApplyBatch(ctx, userID, []syncapi.Event{failed}); err != nil {
		t.Fatal(err)
	}
	state, err = progression.Get(ctx, userID)
	if err != nil {
		t.Fatal(err)
	}
	if state.XP != 33 {
		t.Fatalf("repaired transaction XP = %d, want 33", state.XP)
	}

	otherUser := uuid.New()
	if _, err := pool.Exec(ctx, `INSERT INTO users(id, provider, provider_subject) VALUES($1, 'test', $2)`, otherUser, otherUser.String()); err != nil {
		t.Fatal(err)
	}
	changes, err := service.Changes(ctx, otherUser, 0, 100)
	if err != nil {
		t.Fatal(err)
	}
	if len(changes.Changes) != 0 {
		t.Fatal("study history leaked between users")
	}
}

func studySyncEvent(t *testing.T, activityType, item string, count int) syncapi.Event {
	t.Helper()
	id := uuid.NewString()
	instant := time.Date(2026, 9, 4, 19, 30, 0, 0, time.UTC).UnixMilli()
	entity := "names"
	if activityType == "item_reviewed" {
		entity = item
	}
	fields := map[string]any{
		"type": activityType, "at": instant, "entityId": entity,
		"localDate": "2026-09-05", "timezone": "Asia/Tashkent", "source": "user", "schemaVersion": 1,
		"kind": "arabic", "category_id": "names", "title_key": "study.category.arabic.names",
		"item_count": 3, "completed_count": count,
	}
	if item != "" {
		fields["item_id"] = item
		fields["learned"] = true
	}
	payload, err := json.Marshal(fields)
	if err != nil {
		t.Fatal(err)
	}
	return syncapi.Event{ID: id, Feature: "islamic_study", Entity: "activityEvent", EntityID: id,
		Operation: syncapi.OpInsert, Payload: payload, DeviceTime: instant, Timezone: "Asia/Tashkent"}
}

func TestDisjointOfflineStudyReviewsCompleteOneDurableScope(t *testing.T) {
	ctx := context.Background()
	pool := testDB(t)
	userID := uuid.New()
	if _, err := pool.Exec(ctx, `INSERT INTO users(id, provider, provider_subject) VALUES($1, 'test', $2)`, userID, userID.String()); err != nil {
		t.Fatal(err)
	}
	progression := gamify.NewService(gamify.NewRepo(pool))
	service := syncapi.NewService(syncapi.NewRepo(pool), progression)
	if _, err := service.ApplyBatch(ctx, userID, []syncapi.Event{studySyncEvent(t, "study_started", "", 0)}); err != nil {
		t.Fatal(err)
	}
	// Neither offline device completed the entire category or emitted study_completed.
	batches := [][]syncapi.Event{
		{studySyncEvent(t, "item_reviewed", "arabic:allah", 1)},
		{studySyncEvent(t, "item_reviewed", "arabic:rahman", 1), studySyncEvent(t, "item_reviewed", "arabic:rahim", 2)},
	}
	var group sync.WaitGroup
	errCh := make(chan error, len(batches))
	for _, batch := range batches {
		group.Add(1)
		go func() { defer group.Done(); _, err := service.ApplyBatch(ctx, userID, batch); errCh <- err }()
	}
	group.Wait()
	close(errCh)
	for err := range errCh {
		if err != nil {
			t.Fatal(err)
		}
	}
	state, err := progression.Get(ctx, userID)
	if err != nil {
		t.Fatal(err)
	}
	if state.XP != 33 || state.Streak != 1 {
		t.Fatalf("offline merged progress: %+v", state)
	}
	// A later complete offline session with a different final card has the same reward.
	if _, err := service.ApplyBatch(ctx, userID, []syncapi.Event{
		studySyncEvent(t, "item_reviewed", "arabic:rahim", 1),
		studySyncEvent(t, "item_reviewed", "arabic:rahman", 2),
		studySyncEvent(t, "study_completed", "arabic:allah", 3),
	}); err != nil {
		t.Fatal(err)
	}
	state, err = progression.Get(ctx, userID)
	if err != nil {
		t.Fatal(err)
	}
	if state.XP != 33 {
		t.Fatalf("different review order duplicated XP: %+v", state)
	}
}
