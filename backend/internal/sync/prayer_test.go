package sync

import (
	"encoding/json"
	"testing"
	"time"

	"github.com/google/uuid"
)

func TestPrayerMarkAcceptsTodayPastCorrectionAndLegacyShape(t *testing.T) {
	for name, properties := range map[string]map[string]any{
		"today":           {"date": "2026-09-05", "prayer": "fajr", "state": "ontime", "previous_state": "none"},
		"past correction": {"date": "2026-09-01", "prayer": "isha", "state": "qada", "previous_state": "none"},
		"cleared":         {"date": "2026-09-04", "prayer": "asr", "state": "none", "previous_state": "jamaat"},
		"dateless legacy": {"prayer": "maghrib", "state": "jamaat"},
	} {
		t.Run(name, func(t *testing.T) {
			event := prayerEvent(t, "prayer_mark_changed", "user", "prayer:x", properties)
			if err := event.validate(); err != nil {
				t.Fatalf("valid prayer mark rejected: %v", err)
			}
		})
	}
}

func TestPrayerMarkRejectsMalformedFacts(t *testing.T) {
	for name, properties := range map[string]map[string]any{
		"unknown prayer": {"date": "2026-09-05", "prayer": "witr", "state": "ontime"},
		"unknown state":  {"date": "2026-09-05", "prayer": "fajr", "state": "maybe"},
		"future day":     {"date": "2026-09-06", "prayer": "fajr", "state": "ontime"},
		"bad date":       {"date": "2026-02-30", "prayer": "fajr", "state": "ontime"},
		"untyped prayer": {"date": "2026-09-05", "prayer": 3, "state": "ontime"},
	} {
		t.Run(name, func(t *testing.T) {
			event := prayerEvent(t, "prayer_mark_changed", "user", "prayer:x", properties)
			if err := event.validate(); err == nil {
				t.Fatal("malformed prayer mark was accepted")
			}
		})
	}
	system := prayerEvent(t, "prayer_mark_changed", "system", "prayer:x",
		map[string]any{"date": "2026-09-05", "prayer": "fajr", "state": "ontime"})
	if err := system.validate(); err == nil {
		t.Fatal("a system-sourced prayer mark was accepted as a user action")
	}
}

func TestPrayerDaySummaryMustBeExactSystemFact(t *testing.T) {
	valid := func() map[string]any {
		return map[string]any{
			"date": "2026-09-05", "missed": []string{"fajr", "isha"},
			"missed_count": 2, "qada_count": 1, "prayed_count": 2,
		}
	}
	event := prayerEvent(t, "prayer_day_closed", "system", "prayer-day:2026-09-05", valid())
	if err := event.validate(); err != nil {
		t.Fatalf("valid day summary rejected: %v", err)
	}
	if _, ok := event.activityAward(); ok {
		t.Fatal("a system day summary must not earn XP or a streak day")
	}

	for _, mutation := range []struct {
		name  string
		key   string
		value any
	}{
		{"other day", "date", "2026-09-04"},
		{"unknown missed prayer", "missed", []string{"fajr", "witr"}},
		{"duplicate missed prayer", "missed", []string{"fajr", "fajr"}},
		{"count disagrees with list", "missed_count", 3},
		{"counts do not cover five prayers", "prayed_count", 1},
		{"negative made-up count", "qada_count", -1},
		{"missing count", "prayed_count", nil},
	} {
		t.Run(mutation.name, func(t *testing.T) {
			properties := valid()
			properties[mutation.key] = mutation.value
			event := prayerEvent(t, "prayer_day_closed", "system", "prayer-day:2026-09-05", properties)
			if err := event.validate(); err == nil {
				t.Fatal("inconsistent day summary was accepted")
			}
		})
	}

	fromUser := prayerEvent(t, "prayer_day_closed", "user", "prayer-day:2026-09-05", valid())
	if err := fromUser.validate(); err == nil {
		t.Fatal("a user-sourced day summary was accepted")
	}
	wrongEntity := prayerEvent(t, "prayer_day_closed", "system", "prayer-day:2026-09-04", valid())
	if err := wrongEntity.validate(); err == nil {
		t.Fatal("a day summary for another entity was accepted")
	}
}

func TestPrayerMarkStillEarnsDailyCheckin(t *testing.T) {
	event := prayerEvent(t, "prayer_mark_changed", "user", "prayer:2026-09-05:fajr",
		map[string]any{"date": "2026-09-05", "prayer": "fajr", "state": "ontime"})
	command, ok := event.activityAward()
	if !ok || command.IdempotencyKey != "sync:daily:2026-09-05" {
		t.Fatalf("user prayer lost its daily check-in: %+v %v", command, ok)
	}
}

func prayerEvent(t *testing.T, activityType, source, entity string, properties map[string]any) Event {
	t.Helper()
	id := uuid.NewString()
	instant := time.Date(2026, 9, 5, 6, 30, 0, 0, time.UTC).UnixMilli()
	payload := map[string]any{
		"type": activityType, "at": instant, "entityId": entity,
		"localDate": "2026-09-05", "timezone": "Asia/Tashkent", "source": source, "schemaVersion": 1,
	}
	for key, value := range properties {
		if value != nil {
			payload[key] = value
		}
	}
	raw, err := json.Marshal(payload)
	if err != nil {
		t.Fatal(err)
	}
	return Event{ID: id, Feature: prayerFeature, Entity: ActivityEventEntity, EntityID: id,
		Operation: OpInsert, Payload: raw, DeviceTime: instant, Timezone: "Asia/Tashkent"}
}
