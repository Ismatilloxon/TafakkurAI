package quran

import (
	"time"

	"github.com/tafakkur/backend/internal/activity"
	"github.com/tafakkur/backend/internal/gamify"
)

type CardDTO struct {
	Surah      int     `json:"surah"`
	Ayah       int     `json:"ayah"`
	State      int     `json:"state"`
	Stability  float64 `json:"stability"`
	Difficulty float64 `json:"difficulty"`
	Due        int64   `json:"due"`
	LastReview *int64  `json:"last_review"`
	Reps       int     `json:"reps"`
	Lapses     int     `json:"lapses"`
}

type CardsResponseDTO struct {
	Cards []CardDTO `json:"cards"`
}

type GradeRequestDTO struct {
	activity.CommandContext
	Surah      int     `json:"surah" validate:"required,min=1,max=114"`
	Ayah       int     `json:"ayah" validate:"required,min=1"`
	Rating     int     `json:"rating" validate:"required,min=1,max=4"`
	ReviewedAt int64   `json:"reviewed_at" validate:"required,gt=0"`
	State      int     `json:"state" validate:"min=0,max=3"`
	Stability  float64 `json:"stability" validate:"min=0"`
	Difficulty float64 `json:"difficulty" validate:"min=0"`
	Due        int64   `json:"due" validate:"required,gt=0"`
}

type PlanDTO struct {
	DailyNew  int `json:"daily_new" validate:"required,min=1,max=20"`
	ReviewCap int `json:"review_cap" validate:"required,min=5,max=200"`
}

func cardDTO(c Card) CardDTO {
	dto := CardDTO{
		Surah: c.Surah, Ayah: c.Ayah, State: c.State,
		Stability: c.Stability, Difficulty: c.Difficulty,
		Due:  c.Due.UnixMilli(),
		Reps: c.Reps, Lapses: c.Lapses,
	}
	if c.LastReview != nil {
		ms := c.LastReview.UnixMilli()
		dto.LastReview = &ms
	}
	return dto
}

func (req GradeRequestDTO) grade() Grade {
	return Grade{
		Context: ReviewContext{
			EventID: req.EventID, LocalDate: req.LocalDate,
			Timezone: req.Timezone, OccurredAt: req.OccurredAt,
		},
		Surah: req.Surah, Ayah: req.Ayah, Rating: req.Rating,
		ReviewedAt: time.UnixMilli(req.ReviewedAt).UTC(),
		State:      req.State, Stability: req.Stability, Difficulty: req.Difficulty,
		Due: time.UnixMilli(req.Due).UTC(),
	}
}

type GradeResponseDTO struct {
	OK           bool         `json:"ok"`
	Gamification gamify.State `json:"gamification"`
}
