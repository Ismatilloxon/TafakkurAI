package integration

import (
	"context"
	"encoding/json"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/gamify"
	syncapi "github.com/tafakkur/backend/internal/sync"
)

// taskRow is the device's SQLDelight `task` row as SyncPayload materialises it.
type taskRow struct {
	ID              string `json:"id"`
	UserID          string `json:"userId"`
	Title           string `json:"title"`
	CompletedAt     *int64 `json:"completedAt"`
	CreatedAt       int64  `json:"createdAt"`
	UpdatedAt       int64  `json:"updatedAt"`
	StatusChangedAt *int64 `json:"statusChangedAt,omitempty"`
	Deleted         int    `json:"deleted"`
}

func TestTaskStatusClockKeepsConcurrentStatusAndContent(t *testing.T) {
	ctx := context.Background()
	pool := testDB(t)
	userID := uuid.New()
	if _, err := pool.Exec(ctx, `INSERT INTO users(id, provider, provider_subject) VALUES($1, 'test', $2)`, userID, userID.String()); err != nil {
		t.Fatal(err)
	}
	service := syncapi.NewService(syncapi.NewRepo(pool), gamify.NewService(gamify.NewRepo(pool)))
	apply := func(event syncapi.Event) string {
		t.Helper()
		result, err := service.ApplyBatch(ctx, userID, []syncapi.Event{event})
		if err != nil {
			t.Fatal(err)
		}
		if len(result.Results) != 1 {
			t.Fatalf("results = %+v", result.Results)
		}
		return result.Results[0].Status
	}
	ms := func(v int64) *int64 { return &v }
	owner := userID.String()

	created := taskStateEvent(t, taskRow{ID: "task-1", UserID: owner, Title: "Read", CreatedAt: 1000, UpdatedAt: 1000, StatusChangedAt: ms(1000)}, 1000)
	if got := apply(created); got != syncapi.ResultApplied {
		t.Fatalf("create = %s", got)
	}
	// Device B renames online after device A completed offline but before A delivered.
	renamed := taskStateEvent(t, taskRow{ID: "task-1", UserID: owner, Title: "Read Al-Mulk", CreatedAt: 1000, UpdatedAt: 2000, StatusChangedAt: ms(1000)}, 2000)
	if got := apply(renamed); got != syncapi.ResultApplied {
		t.Fatalf("rename = %s", got)
	}
	// Whole-row LWW reported this older completion stale and lost it.
	completedOffline := taskStateEvent(t, taskRow{ID: "task-1", UserID: owner, Title: "Read", CompletedAt: ms(1500), CreatedAt: 1000, UpdatedAt: 1000, StatusChangedAt: ms(1500)}, 1500)
	if got := apply(completedOffline); got != syncapi.ResultApplied {
		t.Fatalf("offline completion = %s", got)
	}
	assertTaskRow(t, service, userID, func(row taskRow) bool {
		return row.Title == "Read Al-Mulk" && row.CompletedAt != nil && *row.CompletedAt == 1500 && row.Deleted == 0
	})

	// A retried delivery is a ledger duplicate and changes nothing.
	if got := apply(completedOffline); got != syncapi.ResultDuplicate {
		t.Fatalf("replayed completion = %s", got)
	}
	// An older "not done" cannot overwrite the newer completion status.
	staleUncomplete := taskStateEvent(t, taskRow{ID: "task-1", UserID: owner, Title: "Read", CreatedAt: 1000, UpdatedAt: 1000, StatusChangedAt: ms(1200)}, 1200)
	if got := apply(staleUncomplete); got != syncapi.ResultStale {
		t.Fatalf("stale uncomplete = %s", got)
	}
	assertTaskRow(t, service, userID, func(row taskRow) bool {
		return row.CompletedAt != nil && *row.CompletedAt == 1500
	})

	// Soft deletion is status: a later edit from a device that never saw it cannot
	// resurrect the task, but its content still lands for an explicit restore.
	deleted := taskStateEvent(t, taskRow{ID: "task-1", UserID: owner, Title: "Read Al-Mulk", CompletedAt: ms(1500), CreatedAt: 1000, UpdatedAt: 2000, StatusChangedAt: ms(3000), Deleted: 1}, 3000)
	if got := apply(deleted); got != syncapi.ResultApplied {
		t.Fatalf("delete = %s", got)
	}
	editedBlind := taskStateEvent(t, taskRow{ID: "task-1", UserID: owner, Title: "Read Al-Mulk tonight", CompletedAt: ms(1500), CreatedAt: 1000, UpdatedAt: 3500, StatusChangedAt: ms(1500)}, 3500)
	if got := apply(editedBlind); got != syncapi.ResultApplied {
		t.Fatalf("blind edit = %s", got)
	}
	assertTaskRow(t, service, userID, func(row taskRow) bool {
		return row.Deleted == 1 && row.Title == "Read Al-Mulk tonight" && row.StatusChangedAt != nil && *row.StatusChangedAt == 3000
	})

	// Legacy rows without statusChangedAt order their status by updatedAt.
	legacy := taskStateEvent(t, taskRow{ID: "task-2", UserID: owner, Title: "Legacy", CompletedAt: ms(900), CreatedAt: 500, UpdatedAt: 900}, 900)
	if got := apply(legacy); got != syncapi.ResultApplied {
		t.Fatalf("legacy = %s", got)
	}
	reopened := taskStateEvent(t, taskRow{ID: "task-2", UserID: owner, Title: "Legacy", CreatedAt: 500, UpdatedAt: 900, StatusChangedAt: ms(950)}, 950)
	if got := apply(reopened); got != syncapi.ResultApplied {
		t.Fatalf("reopen legacy = %s", got)
	}

	// A reinstalled device pulls from cursor zero: one merged row per task, no duplicates,
	// and nothing from this account is visible to another one.
	changes, err := service.Changes(ctx, userID, 0, 100)
	if err != nil {
		t.Fatal(err)
	}
	rows := map[string]taskRow{}
	for _, change := range changes.Changes {
		if change.Entity != "task" {
			continue
		}
		if _, seen := rows[change.EntityID]; seen {
			t.Fatalf("duplicate restored task %s", change.EntityID)
		}
		var row taskRow
		if err := json.Unmarshal(change.Payload, &row); err != nil {
			t.Fatal(err)
		}
		rows[change.EntityID] = row
	}
	if len(rows) != 2 || rows["task-2"].CompletedAt != nil || rows["task-1"].Deleted != 1 {
		t.Fatalf("restored tasks = %+v", rows)
	}
	other := uuid.New()
	if _, err := pool.Exec(ctx, `INSERT INTO users(id, provider, provider_subject) VALUES($1, 'test', $2)`, other, other.String()); err != nil {
		t.Fatal(err)
	}
	if leaked, err := service.Changes(ctx, other, 0, 100); err != nil || len(leaked.Changes) != 0 {
		t.Fatalf("other account sees %+v, %v", leaked, err)
	}
}

func taskStateEvent(t *testing.T, row taskRow, deviceTime int64) syncapi.Event {
	t.Helper()
	payload, err := json.Marshal(row)
	if err != nil {
		t.Fatal(err)
	}
	return syncapi.Event{ID: uuid.NewString(), Feature: "tasks", Entity: "task", EntityID: row.ID,
		Operation: syncapi.OpUpdate, Payload: payload, DeviceTime: deviceTime, Timezone: "Asia/Tashkent"}
}

func assertTaskRow(t *testing.T, service syncapi.Service, userID uuid.UUID, ok func(taskRow) bool) {
	t.Helper()
	changes, err := service.Changes(context.Background(), userID, 0, 100)
	if err != nil {
		t.Fatal(err)
	}
	for _, change := range changes.Changes {
		if change.Entity != "task" || change.EntityID != "task-1" {
			continue
		}
		var row taskRow
		if err := json.Unmarshal(change.Payload, &row); err != nil {
			t.Fatal(err)
		}
		if !ok(row) {
			t.Fatalf("task row = %+v", row)
		}
		return
	}
	t.Fatalf("task row missing at %s", time.Now().Format(time.RFC3339))
}
