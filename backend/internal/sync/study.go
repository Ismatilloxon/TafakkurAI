package sync

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"regexp"
	"slices"
	"strings"
	"time"

	"github.com/tafakkur/backend/internal/gamify"
)

const islamicStudyFeature = "islamic_study"

type studyProperties struct {
	Kind           string `json:"kind"`
	CategoryID     string `json:"category_id"`
	TitleKey       string `json:"title_key"`
	ItemID         string `json:"item_id"`
	ItemCount      *int   `json:"item_count"`
	CompletedCount *int   `json:"completed_count"`
	Learned        *bool  `json:"learned"`
}

var studyIdentifier = regexp.MustCompile(`^[a-zA-Z0-9_.:-]{1,120}$`)

func (e Event) validateIslamicStudyActivity(activity activityEnvelope) error {
	var study studyProperties
	if err := json.Unmarshal(e.Payload, &study); err != nil {
		return errors.New("islamic study properties are invalid")
	}
	if study.Kind != "quran_meaning" && study.Kind != "hadith" && study.Kind != "arabic" {
		return errors.New("islamic study kind is invalid")
	}
	if !studyIdentifier.MatchString(study.CategoryID) || strings.Contains(study.CategoryID, ":") {
		return errors.New("islamic study category is invalid")
	}
	if !studyIdentifier.MatchString(study.TitleKey) {
		return errors.New("islamic study title key is invalid")
	}
	scope := studyScopes[study.Kind][study.CategoryID]
	titleKind := study.Kind
	if titleKind == "quran_meaning" {
		titleKind = "quran"
	}
	if len(scope) == 0 || study.TitleKey != "study.category."+titleKind+"."+study.CategoryID {
		return errors.New("islamic study category does not match the source catalog")
	}
	if study.ItemCount == nil || *study.ItemCount < 1 || *study.ItemCount > 2000 ||
		study.CompletedCount == nil || *study.CompletedCount < 0 || *study.CompletedCount > *study.ItemCount {
		return errors.New("islamic study progress counts are invalid")
	}
	if *study.ItemCount != len(scope) {
		return errors.New("islamic study item count does not match the source scope")
	}
	switch activity.Type {
	case "study_started":
		if activity.EntityID != study.CategoryID {
			return errors.New("islamic study start entity must equal category")
		}
	case "item_reviewed", "study_completed":
		if !studyIdentifier.MatchString(study.ItemID) || !slices.Contains(scope, study.ItemID) || study.Learned == nil {
			return errors.New("islamic study review item and learned result are required")
		}
		if activity.Type == "study_completed" &&
			(!*study.Learned || *study.CompletedCount != *study.ItemCount || activity.EntityID != study.CategoryID) {
			return errors.New("islamic study completion must finish the category")
		}
		if activity.Type == "item_reviewed" && activity.EntityID != study.ItemID {
			return errors.New("islamic study review entity must equal item")
		}
	default:
		return errors.New("islamic study activity type is invalid")
	}
	return nil
}

// activityAward is a semantic command, independent of the delivery UUID. Two devices
// reviewing the same category/item on the same local day cannot award it twice.
func (e Event) activityAward() (gamify.AwardCommand, bool) {
	if e.Feature == "tasks" {
		return e.taskAward()
	}
	date, ok := e.activityLocalDate()
	if !ok {
		return gamify.AwardCommand{}, false
	}
	day := date.Format("2006-01-02")
	var envelope activityEnvelope
	if json.Unmarshal(e.Payload, &envelope) == nil && envelope.Source == systemActivitySource {
		// System summaries (e.g. prayer_day_closed) are not user activity.
		return gamify.AwardCommand{}, false
	}
	command := gamify.AwardCommand{
		Event: gamify.EventDailyCheckin, IdempotencyKey: "sync:daily:" + day, LocalDate: date,
	}
	if e.Feature != islamicStudyFeature {
		return command, true
	}
	var study studyProperties
	var activity activityEnvelope
	if json.Unmarshal(e.Payload, &study) != nil || json.Unmarshal(e.Payload, &activity) != nil {
		return gamify.AwardCommand{}, false
	}
	identity := []string{study.Kind, study.CategoryID, day, activity.Type}
	switch activity.Type {
	case "study_started":
		command.Event = gamify.EventStudyStarted
	case "item_reviewed", "study_completed":
		if study.Learned == nil || !*study.Learned {
			return gamify.AwardCommand{}, false
		}
		command.Event = gamify.EventStudyReviewed
		identity[3] = "item_reviewed"
		identity = append(identity, study.ItemID)
	default:
		return gamify.AwardCommand{}, false
	}
	command.IdempotencyKey = studyAwardKey(identity...)
	return command, true
}

type studySession struct{ Kind, CategoryID, Day string }

func (e Event) studySession() (studySession, bool) {
	if e.Feature != islamicStudyFeature || e.Entity != ActivityEventEntity {
		return studySession{}, false
	}
	var study studyProperties
	date, ok := e.activityLocalDate()
	if !ok || json.Unmarshal(e.Payload, &study) != nil {
		return studySession{}, false
	}
	return studySession{study.Kind, study.CategoryID, date.Format(time.DateOnly)}, true
}

func (session studySession) completionAward() gamify.AwardCommand {
	date, _ := time.Parse(time.DateOnly, session.Day)
	return gamify.AwardCommand{
		Event:          gamify.EventStudyCompleted,
		IdempotencyKey: studyAwardKey(session.Kind, session.CategoryID, session.Day, "study_completed"),
		LocalDate:      date,
	}
}

func studyAwardKey(identity ...string) string {
	hash := sha256.Sum256([]byte(strings.Join(identity, "\x1f")))
	return "sync:study:" + hex.EncodeToString(hash[:])
}
