package sync

import (
	"encoding/json"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/gamify"
)

func TestStudyActivitiesValidateScopeAndProgress(t *testing.T) {
	for kind, categories := range studyScopes {
		for category, items := range categories {
			t.Run(kind+"/"+category, func(t *testing.T) {
				for _, activityType := range []string{"study_started", "item_reviewed", "study_completed"} {
					event := studyEvent(t, kind, category, items[0], activityType, true, len(items))
					if err := event.validate(); err != nil {
						t.Fatalf("validate %s: %v", activityType, err)
					}
				}
			})
		}
	}
	for _, mutation := range []struct {
		name  string
		key   string
		value any
	}{
		{"unknown kind", "kind", "invented"},
		{"unknown category", "category_id", "made-up"},
		{"wrong title", "title_key", "settings.title"},
		{"missing item", "item_id", nil},
		{"different source item", "item_id", "arabic:shams"},
		{"fabricated count", "item_count", 1000},
		{"incomplete category", "completed_count", 1},
		{"unlearned completion", "learned", false},
		{"untyped completion", "learned", "true"},
		{"wrong entity", "entityId", "arabic:allah"},
	} {
		t.Run(mutation.name, func(t *testing.T) {
			event := studyEvent(t, "arabic", "names", "arabic:allah", "study_completed", true, 3)
			var properties map[string]any
			if err := json.Unmarshal(event.Payload, &properties); err != nil {
				t.Fatal(err)
			}
			properties[mutation.key] = mutation.value
			event.Payload, _ = json.Marshal(properties)
			if err := event.validate(); err == nil {
				t.Fatal("malformed study was accepted")
			}
		})
	}
}

func TestStudyAwardsUseSemanticScopeAndLocalDay(t *testing.T) {
	first := studyEvent(t, "arabic", "names", "arabic:allah", "item_reviewed", true, 1)
	second := studyEvent(t, "arabic", "names", "arabic:allah", "item_reviewed", true, 1)
	a, ok := first.activityAward()
	if !ok || a.Event != gamify.EventStudyReviewed {
		t.Fatal("learned review has no award")
	}
	b, ok := second.activityAward()
	if !ok || a.IdempotencyKey != b.IdempotencyKey {
		t.Fatal("delivery UUID changed semantic award")
	}
	if a.LocalDate.Format(time.DateOnly) != "2026-09-05" {
		t.Fatal("award lost the activity civil date")
	}
	other := studyEvent(t, "arabic", "names", "arabic:rahman", "item_reviewed", true, 2)
	c, _ := other.activityAward()
	if a.IdempotencyKey == c.IdempotencyKey {
		t.Fatal("different source items shared an award")
	}
	again := studyEvent(t, "arabic", "names", "arabic:allah", "item_reviewed", false, 0)
	if _, ok := again.activityAward(); ok {
		t.Fatal("Again must not earn learned-item XP")
	}
	start := studyEvent(t, "arabic", "names", "", "study_started", false, 0)
	s, _ := start.activityAward()
	if s.Event != gamify.EventStudyStarted {
		t.Fatal("start used generic daily award")
	}
	completed := studyEvent(t, "arabic", "names", "arabic:rahim", "study_completed", true, 3)
	d, _ := completed.activityAward()
	if d.Event != gamify.EventStudyReviewed || d.IdempotencyKey == s.IdempotencyKey {
		t.Fatal("final review lost its item command")
	}
	session, _ := completed.studySession()
	bonus := session.completionAward()
	if bonus.Event != gamify.EventStudyCompleted || bonus.IdempotencyKey == d.IdempotencyKey {
		t.Fatal("completion bonus lost its separate semantic command")
	}
}

func studyEvent(t *testing.T, kind, category, item, activityType string, learned bool, count int) Event {
	t.Helper()
	id := uuid.NewString()
	titleKind := kind
	if kind == "quran_meaning" {
		titleKind = "quran"
	}
	entity := category
	if activityType == "item_reviewed" {
		entity = item
	}
	instant := time.Date(2026, 9, 4, 19, 30, 0, 0, time.UTC).UnixMilli()
	properties := map[string]any{
		"type": activityType, "at": instant, "entityId": entity,
		"localDate": "2026-09-05", "timezone": "Asia/Tashkent", "source": "user", "schemaVersion": 1,
		"kind": kind, "category_id": category, "title_key": "study.category." + titleKind + "." + category,
		"item_count": len(studyScopes[kind][category]), "completed_count": count,
	}
	if item != "" {
		properties["item_id"] = item
		properties["learned"] = learned
	}
	payload, err := json.Marshal(properties)
	if err != nil {
		t.Fatal(err)
	}
	return Event{ID: id, Feature: islamicStudyFeature, Entity: ActivityEventEntity, EntityID: id,
		Operation: OpInsert, Payload: payload, DeviceTime: instant, Timezone: "Asia/Tashkent"}
}
