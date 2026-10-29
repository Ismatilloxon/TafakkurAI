package sync

import (
	"encoding/json"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/gamify"
)

func TestTaskAwardsRequireTypedCompletion(t *testing.T) {
	for _, test := range []struct {
		name      string
		eventType string
		completed any
		wantAward bool
	}{
		{"created", "task_created", true, false},
		{"updated", "task_updated", true, false},
		{"deleted", "task_deleted", true, false},
		{"undo", "task_completion_changed", false, false},
		{"false completion", "task_completed", false, false},
		{"legacy missing completion", "task_completed", nil, true},
		{"missing changed completion", "task_completion_changed", nil, false},
		{"string completion", "task_completed", "true", false},
		{"numeric completion", "task_completion_changed", 1, false},
		{"unknown type", "task_scheduled", true, false},
		{"completed at creation", "task_completed", true, true},
		{"completion changed", "task_completion_changed", true, true},
	} {
		t.Run(test.name, func(t *testing.T) {
			event := taskEvent(t, "task-1", test.eventType, "2026-09-05", test.completed)
			command, ok := event.activityAward()
			if ok != test.wantAward {
				t.Fatalf("award = %v, want %v", ok, test.wantAward)
			}
			if ok && command.Event != gamify.EventTaskCompleted {
				t.Fatalf("event = %q, want task completion", command.Event)
			}
		})
	}
}

func TestTaskAwardsUseSourceIdentityAcrossDeliveryDatesAndDevices(t *testing.T) {
	first := taskEvent(t, "task-1", "task_completed", "2026-09-05", true)
	second := taskEvent(t, "task-1", "task_completion_changed", "2026-09-08", true)
	first.Metadata = json.RawMessage(`{"device":"first"}`)
	second.Metadata = json.RawMessage(`{"device":"second"}`)
	a, ok := first.activityAward()
	if !ok {
		t.Fatal("first completion has no award")
	}
	b, ok := second.activityAward()
	if !ok || a.IdempotencyKey != b.IdempotencyKey {
		t.Fatal("delivery, completion type, device or date changed task award identity")
	}
	if a.LocalDate.Format(time.DateOnly) != "2026-09-05" || b.LocalDate.Format(time.DateOnly) != "2026-09-08" {
		t.Fatal("award lost the activity civil date")
	}
	other := taskEvent(t, "task-2", "task_completed", "2026-09-05", true)
	c, ok := other.activityAward()
	if !ok || a.IdempotencyKey == c.IdempotencyKey {
		t.Fatal("different tasks share an award identity")
	}
	longID := taskEvent(t, strings.Repeat("a", MaxIDLen), "task_completed", "2026-09-05", true)
	d, ok := longID.activityAward()
	if !ok || len(d.IdempotencyKey) > gamify.MaxIdempotencyKeyBytes {
		t.Fatal("valid source ID exceeds the award ledger's key limit")
	}
}

func TestTaskAwardsRequireValidImmutableEnvelope(t *testing.T) {
	for _, test := range []struct {
		name   string
		mutate func(*Event, map[string]any)
	}{
		{"mutable entity", func(e *Event, _ map[string]any) { e.Entity = "task" }},
		{"invalid delivery ID", func(e *Event, _ map[string]any) { e.ID = "invalid" }},
		{"different fact ID", func(e *Event, _ map[string]any) { e.EntityID = uuid.NewString() }},
		{"mutable operation", func(e *Event, _ map[string]any) { e.Operation = OpUpdate }},
		{"deleted fact", func(e *Event, _ map[string]any) { e.Operation = OpDelete }},
		{"different instant", func(_ *Event, p map[string]any) { p["at"] = 1 }},
		{"missing source entity", func(_ *Event, p map[string]any) { p["entityId"] = "" }},
		{"untrimmed source entity", func(_ *Event, p map[string]any) { p["entityId"] = " task-1" }},
		{"invalid date", func(_ *Event, p map[string]any) { p["localDate"] = "2026-02-30" }},
		{"different timezone", func(_ *Event, p map[string]any) { p["timezone"] = "UTC" }},
		{"missing source", func(_ *Event, p map[string]any) { p["source"] = "" }},
		{"invalid version", func(_ *Event, p map[string]any) { p["schemaVersion"] = 0 }},
	} {
		t.Run(test.name, func(t *testing.T) {
			event := taskEvent(t, "task-1", "task_completed", "2026-09-05", true)
			var properties map[string]any
			if err := json.Unmarshal(event.Payload, &properties); err != nil {
				t.Fatal(err)
			}
			test.mutate(&event, properties)
			event.Payload, _ = json.Marshal(properties)
			if _, ok := event.activityAward(); ok {
				t.Fatal("malformed task fact received an award")
			}
		})
	}
}

func TestNonTaskActivityKeepsLegacyDailyAward(t *testing.T) {
	event := taskEvent(t, "other-1", "sleep_ended", "2026-09-05", true)
	event.Feature = "sleep"
	command, ok := event.activityAward()
	if !ok || command.Event != gamify.EventDailyCheckin || command.IdempotencyKey != "sync:daily:2026-09-05" {
		t.Fatalf("non-task award changed: %+v, %v", command, ok)
	}
}

func taskEvent(t *testing.T, entity, eventType, localDate string, completed any) Event {
	t.Helper()
	id := uuid.NewString()
	date, err := time.Parse(time.DateOnly, localDate)
	if err != nil {
		t.Fatal(err)
	}
	instant := date.Add(12 * time.Hour).UnixMilli()
	properties := map[string]any{
		"type": eventType, "at": instant, "entityId": entity,
		"localDate": localDate, "timezone": "Asia/Tashkent", "source": "user", "schemaVersion": 1,
		"task_id": entity,
	}
	if completed != nil {
		properties["completed"] = completed
	}
	payload, err := json.Marshal(properties)
	if err != nil {
		t.Fatal(err)
	}
	return Event{ID: id, Feature: "tasks", Entity: ActivityEventEntity, EntityID: id,
		Operation: OpInsert, Payload: payload, DeviceTime: instant, Timezone: "Asia/Tashkent"}
}
