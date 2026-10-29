// Package quran owns per-user Qur'an memorization schedules. FSRS runs on-device;
// grades are uploaded afterwards and atomically recorded as immutable activity facts.
// No ayah text passes through this package: a reference is the whole record.
package quran

import (
	"errors"
	"fmt"
	"math"
	"time"
)

// Canonical Hafs ʻan ʻĀsim ayah counts, indexed by surah number. Structural data, not
// scripture — it is what makes an out-of-range reference rejectable rather than stored.
var ayahCounts = [115]int{
	0,
	7, 286, 200, 176, 120, 165, 206, 75, 129, 109,
	123, 111, 43, 52, 99, 128, 111, 110, 98, 135,
	112, 78, 118, 64, 77, 227, 93, 88, 69, 60,
	34, 30, 73, 54, 45, 83, 182, 88, 75, 85,
	54, 53, 89, 59, 37, 35, 38, 29, 18, 45,
	60, 49, 62, 55, 78, 96, 29, 22, 24, 13,
	14, 11, 11, 18, 12, 12, 30, 52, 52, 44,
	28, 28, 20, 56, 40, 31, 50, 40, 46, 42,
	29, 19, 36, 25, 22, 17, 19, 26, 30, 20,
	15, 21, 11, 8, 8, 19, 5, 8, 8, 11,
	11, 8, 3, 9, 5, 4, 7, 3, 6, 3,
	5, 4, 5, 6,
}

// ValidRef reports whether a surah/ayah pair exists in the mushaf.
func ValidRef(surah, ayah int) bool {
	if surah < 1 || surah > 114 {
		return false
	}
	return ayah >= 1 && ayah <= ayahCounts[surah]
}

type Card struct {
	Surah      int
	Ayah       int
	State      int
	Stability  float64
	Difficulty float64
	Due        time.Time
	LastReview *time.Time
	Reps       int
	Lapses     int
	LastRating *int
}

type Plan struct {
	DailyNew  int
	ReviewCap int
}

// Grade is one graded ayah as it arrives from the client's outbox.
type Grade struct {
	Context    ReviewContext `json:"-"`
	Surah      int
	Ayah       int
	Rating     int
	ReviewedAt time.Time
	// Schedule the device computed. Stored as-is: recomputing it here would risk two
	// different answers for the same card, and the device's is the one the user sees.
	State      int
	Stability  float64
	Difficulty float64
	Due        time.Time
}

// ReviewContext identifies one immutable device review. It carries plain values so the
// domain remains independent of the activity coordinator and PostgreSQL.
type ReviewContext struct {
	EventID    string
	LocalDate  string
	Timezone   string
	OccurredAt int64
}

var (
	ErrInvalidRef   = errors.New("invalid ayah reference")
	ErrInvalidGrade = errors.New("invalid hifz grade")
)

func validateGrade(g Grade) error {
	if !ValidRef(g.Surah, g.Ayah) {
		return ErrInvalidRef
	}
	switch {
	case g.Rating < 1 || g.Rating > 4:
		return fmt.Errorf("%w: rating must be between 1 and 4", ErrInvalidGrade)
	case g.State < 0 || g.State > 3:
		return fmt.Errorf("%w: state must be between 0 and 3", ErrInvalidGrade)
	case math.IsNaN(g.Stability) || math.IsInf(g.Stability, 0) || g.Stability < 0:
		return fmt.Errorf("%w: stability must be finite and nonnegative", ErrInvalidGrade)
	case math.IsNaN(g.Difficulty) || math.IsInf(g.Difficulty, 0) || g.Difficulty < 0:
		return fmt.Errorf("%w: difficulty must be finite and nonnegative", ErrInvalidGrade)
	case g.ReviewedAt.IsZero() || g.ReviewedAt.UnixMilli() <= 0:
		return fmt.Errorf("%w: reviewed_at must be epoch millis", ErrInvalidGrade)
	case g.Due.IsZero() || g.Due.UnixMilli() <= 0:
		return fmt.Errorf("%w: due must be epoch millis", ErrInvalidGrade)
	}
	return nil
}

const (
	ratingAgain = 1
	// CardState.REVIEW on the client: a card that has graduated out of learning.
	stateReview      = 2
	defaultDailyNew  = 2
	defaultReviewCap = 40
)
