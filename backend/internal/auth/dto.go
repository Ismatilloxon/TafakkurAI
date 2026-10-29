package auth

import "github.com/tafakkur/backend/internal/user"

type SessionRequest struct {
	Provider          string `json:"provider" validate:"required,oneof=google apple phone email"`
	IDToken           string `json:"id_token"`
	AuthorizationCode string `json:"authorization_code" validate:"omitempty,max=4096"`
	Phone             string `json:"phone"`
	OTPCode           string `json:"otp_code"`
	VerificationID    string `json:"verification_id"`
	// Email credentials use the same session endpoint as the OAuth providers.
	// Action is required for registration and defaults to login for backwards
	// compatible clients that only send provider/email/password.
	Action string `json:"action" validate:"omitempty,oneof=login register"`
	Mode   string `json:"mode" validate:"omitempty,oneof=login register"`
	// Register is retained for clients that used the original boolean-shaped
	// email request. Action/mode take precedence when they agree with it.
	Register    bool   `json:"register"`
	Email       string `json:"email" validate:"omitempty,email,max=254"`
	Password    string `json:"password" validate:"omitempty,min=8,max=72"`
	DisplayName string `json:"display_name" validate:"omitempty,min=1,max=80"`
}

type OTPStartRequest struct {
	Phone string `json:"phone" validate:"required,e164"`
}

// ---- Google browser sign-in ----

type GoogleStartResponse struct {
	State          string `json:"state"`
	AuthURL        string `json:"auth_url"`
	PollIntervalMS int64  `json:"poll_interval_ms"`
	ExpiresIn      int64  `json:"expires_in"`
}

type GooglePollRequest struct {
	State string `json:"state" validate:"required"`
}

// GooglePollResponse carries the session only once the browser leg has finished;
// Status is "pending" until then.
type GooglePollResponse struct {
	Status  string           `json:"status"`
	Session *SessionResponse `json:"session,omitempty"`
}

// ---- Attaching a phone to an account that signed in another way ----

type AddPhoneStartRequest struct {
	Phone string `json:"phone" validate:"required,e164"`
}

type AddPhoneVerifyRequest struct {
	VerificationID string `json:"verification_id" validate:"required,uuid"`
	Code           string `json:"code" validate:"required,len=6,numeric"`
}

type TelegramBotResponse struct {
	BotUsername string `json:"bot_username"`
	DeepLink    string `json:"deep_link"`
	CodeLength  int    `json:"code_length"`
}

type TelegramVerifyRequest struct {
	Code string `json:"code" validate:"required,len=6,numeric"`
}

type RefreshRequest struct {
	RefreshToken string `json:"refresh_token" validate:"required"`
}

type SessionResponse struct {
	AccessToken     string              `json:"access_token"`
	RefreshToken    string              `json:"refresh_token"`
	TokenType       string              `json:"token_type"`
	ExpiresIn       int64               `json:"expires_in"`
	User            user.UserProfileDTO `json:"user"`
	NeedsOnboarding bool                `json:"needs_onboarding"`
}

type OTPStartResponse struct {
	VerificationID string `json:"verification_id"`
}

type RefreshResponse struct {
	AccessToken string `json:"access_token"`
	TokenType   string `json:"token_type"`
	ExpiresIn   int64  `json:"expires_in"`
}
