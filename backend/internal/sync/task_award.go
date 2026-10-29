package sync

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"

	"github.com/tafakkur/backend/internal/gamify"
)

// taskAward mirrors the offline rule: finishing a task earns XP once for its
// source identity, even if later devices complete it again on another date.
func (e Event) taskAward() (gamify.AwardCommand, bool) {
	if e.Feature != "tasks" || e.Entity != ActivityEventEntity || e.validate() != nil {
		return gamify.AwardCommand{}, false
	}
	var activity struct {
		activityEnvelope
		Completed *bool `json:"completed"`
	}
	if json.Unmarshal(e.Payload, &activity) != nil {
		return gamify.AwardCommand{}, false
	}
	switch activity.Type {
	case "task_completed":
		// Older completion facts carried only the unambiguous type. Explicit
		// false is contradictory and must never qualify as a completed task.
		if activity.Completed != nil && !*activity.Completed {
			return gamify.AwardCommand{}, false
		}
	case "task_completion_changed":
		if activity.Completed == nil || !*activity.Completed {
			return gamify.AwardCommand{}, false
		}
	default:
		return gamify.AwardCommand{}, false
	}
	date, ok := e.activityLocalDate()
	if !ok {
		return gamify.AwardCommand{}, false
	}
	// Source IDs can exceed the award ledger's key limit. Hashing preserves the
	// whole identity; delivery UUID, device metadata and local date stay out of it.
	hash := sha256.Sum256([]byte(activity.EntityID))
	return gamify.AwardCommand{
		Event:          gamify.EventTaskCompleted,
		IdempotencyKey: "sync:task:" + hex.EncodeToString(hash[:]),
		LocalDate:      date,
	}, true
}
