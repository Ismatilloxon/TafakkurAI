package sync

import (
	"encoding/json"
	"errors"
	"slices"
	"time"
)

const prayerFeature = "prayer"

// systemActivitySource marks facts the app derives (e.g. a closed prayer day) rather
// than ones the user performed. They are projected but never earn XP or streak days.
const systemActivitySource = "system"

var (
	prayerKeys   = []string{"fajr", "dhuhr", "asr", "maghrib", "isha"}
	prayerStates = []string{"none", "upcoming", "ontime", "jamaat", "qada"}
)

type prayerProperties struct {
	Date        string   `json:"date"`
	Prayer      string   `json:"prayer"`
	State       string   `json:"state"`
	Missed      []string `json:"missed"`
	MissedCount *int     `json:"missed_count"`
	QadaCount   *int     `json:"qada_count"`
	PrayedCount *int     `json:"prayed_count"`
}

// validatePrayerActivity checks prayer facts so a qazo calendar rebuilt after
// re-login matches what the device recorded. Marks are lenient (older clients omit
// the date); day summaries are system facts and must be exact.
func (e Event) validatePrayerActivity(activity activityEnvelope) error {
	var p prayerProperties
	if err := json.Unmarshal(e.Payload, &p); err != nil {
		return errors.New("prayer properties are invalid")
	}
	switch activity.Type {
	case "prayer_mark_changed":
		if activity.Source == systemActivitySource {
			return errors.New("prayer mark must be a user action")
		}
		if p.Prayer != "" && !slices.Contains(prayerKeys, p.Prayer) {
			return errors.New("prayer is invalid")
		}
		if p.State != "" && !slices.Contains(prayerStates, p.State) {
			return errors.New("prayer state is invalid")
		}
		if p.Date != "" {
			date, err := time.Parse(time.DateOnly, p.Date)
			if err != nil || date.Format(time.DateOnly) != p.Date {
				return errors.New("prayer date must be yyyy-mm-dd")
			}
			if p.Date > activity.LocalDate {
				return errors.New("prayer date cannot be in the future")
			}
		}
	case "prayer_day_closed":
		if activity.Source != systemActivitySource {
			return errors.New("prayer day summary must come from system")
		}
		if p.Date != activity.LocalDate {
			return errors.New("prayer day summary date must equal localDate")
		}
		if activity.EntityID != "prayer-day:"+p.Date {
			return errors.New("prayer day summary entity must name its day")
		}
		seen := map[string]bool{}
		for _, key := range p.Missed {
			if !slices.Contains(prayerKeys, key) || seen[key] {
				return errors.New("prayer day summary missed list is invalid")
			}
			seen[key] = true
		}
		if p.MissedCount == nil || p.QadaCount == nil || p.PrayedCount == nil {
			return errors.New("prayer day summary counts are required")
		}
		if *p.MissedCount != len(p.Missed) || *p.QadaCount < 0 || *p.PrayedCount < 0 ||
			*p.MissedCount+*p.QadaCount+*p.PrayedCount != len(prayerKeys) {
			return errors.New("prayer day summary counts are inconsistent")
		}
	}
	return nil
}
