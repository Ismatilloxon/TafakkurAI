package auth

import (
	"context"
	"errors"
	"net/mail"
	"strings"

	"github.com/google/uuid"
	"golang.org/x/crypto/bcrypt"

	"github.com/tafakkur/backend/internal/user"
)

var ErrBadProviderInput = errors.New("missing or invalid fields for provider")
var ErrPhoneLoginDisabled = errors.New("phone login disabled")
var ErrEmailUnavailable = errors.New("email authentication unavailable")
var ErrEmailInvalidCredentials = errors.New("invalid email credentials")

// emailUsers is deliberately kept at the auth boundary. Most consumers only
// need the general user.Service contract and should not gain access to password
// hashes just because email sign-in exists.
type emailUsers interface {
	RegisterEmail(context.Context, string, string, string) (user.Account, error)
	EmailCredentials(context.Context, string) (user.EmailCredentials, error)
}

type Service struct {
	users             user.Service
	jwt               *Manager
	providers         *Verifier
	otp               *OTP
	apple             *AppleLifecycle
	phoneLoginEnabled bool
}

func NewService(users user.Service, jwt *Manager, providers *Verifier, otp *OTP, phoneLoginEnabled bool) *Service {
	return &Service{users: users, jwt: jwt, providers: providers, otp: otp, phoneLoginEnabled: phoneLoginEnabled}
}
func (s *Service) SetAppleLifecycle(apple *AppleLifecycle) { s.apple = apple }

func (s *Service) CreateSession(ctx context.Context, req SessionRequest) (SessionResponse, error) {
	var ident user.ProviderIdentity
	var err error
	var appleRefresh string

	switch req.Provider {
	case "google":
		if req.IDToken == "" {
			return SessionResponse{}, ErrBadProviderInput
		}
		ident, err = s.providers.VerifyGoogle(ctx, req.IDToken)
	case "apple":
		if req.IDToken == "" {
			return SessionResponse{}, ErrBadProviderInput
		}
		ident, err = s.providers.VerifyApple(ctx, req.IDToken)
		if err == nil {
			if !s.apple.Enabled() {
				return SessionResponse{}, ErrAppleUnavailable
			}
			if req.AuthorizationCode == "" {
				return SessionResponse{}, ErrBadProviderInput
			}
			appleRefresh, err = s.apple.Exchange(ctx, req.AuthorizationCode, ident.Subject)
		}
	case "phone":
		if !s.phoneLoginEnabled {
			return SessionResponse{}, ErrPhoneLoginDisabled
		}
		if req.VerificationID == "" || req.OTPCode == "" {
			return SessionResponse{}, ErrBadProviderInput
		}
		vid, perr := uuid.Parse(req.VerificationID)
		if perr != nil {
			return SessionResponse{}, ErrBadProviderInput
		}
		var phone string
		phone, err = s.otp.Verify(ctx, vid, req.OTPCode)
		if err == nil {
			ident = user.ProviderIdentity{Provider: "phone", Subject: phone, Phone: &phone}
		}
	case "email":
		acc, err := s.createEmailSession(ctx, req)
		if err != nil {
			return SessionResponse{}, err
		}
		return issueSession(ctx, s.jwt, acc)
	default:
		return SessionResponse{}, ErrBadProviderInput
	}
	if err != nil {
		return SessionResponse{}, err
	}

	acc, _, err := s.users.UpsertByProvider(ctx, ident)
	if err != nil {
		return SessionResponse{}, err
	}
	if appleRefresh != "" {
		if err := s.apple.Store(ctx, acc.User.ID, appleRefresh); err != nil {
			return SessionResponse{}, err
		}
	}
	return issueSession(ctx, s.jwt, acc)
}

func (s *Service) createEmailSession(ctx context.Context, req SessionRequest) (user.Account, error) {
	email, ok := normalizeEmail(req.Email)
	if !ok || !validPassword(req.Password) {
		return user.Account{}, ErrBadProviderInput
	}
	emailSvc, ok := s.users.(emailUsers)
	if !ok {
		return user.Account{}, ErrEmailUnavailable
	}

	action, valid := emailAction(req)
	if !valid {
		return user.Account{}, ErrBadProviderInput
	}
	switch action {
	case "register":
		if len([]byte(req.DisplayName)) > 80 {
			return user.Account{}, ErrBadProviderInput
		}
		hash, err := bcrypt.GenerateFromPassword([]byte(req.Password), bcrypt.DefaultCost)
		if err != nil {
			return user.Account{}, err
		}
		return emailSvc.RegisterEmail(ctx, email, string(hash), strings.TrimSpace(req.DisplayName))
	case "login":
		credentials, err := emailSvc.EmailCredentials(ctx, email)
		if errors.Is(err, user.ErrNotFound) {
			return user.Account{}, ErrEmailInvalidCredentials
		}
		if err != nil {
			return user.Account{}, err
		}
		if err := bcrypt.CompareHashAndPassword([]byte(credentials.PasswordHash), []byte(req.Password)); err != nil {
			return user.Account{}, ErrEmailInvalidCredentials
		}
		return credentials.Account, nil
	default:
		return user.Account{}, ErrBadProviderInput
	}
}

func emailAction(req SessionRequest) (string, bool) {
	action := strings.ToLower(strings.TrimSpace(req.Action))
	mode := strings.ToLower(strings.TrimSpace(req.Mode))
	if action != "" && mode != "" && action != mode {
		return "", false
	}
	if action == "" {
		action = mode
	}
	if req.Register {
		if action != "" && action != "register" {
			return "", false
		}
		action = "register"
	}
	if action == "" {
		action = "login"
	}
	return action, action == "login" || action == "register"
}

func normalizeEmail(value string) (string, bool) {
	email := strings.ToLower(strings.TrimSpace(value))
	if len(email) == 0 || len(email) > 254 {
		return "", false
	}
	parsed, err := mail.ParseAddress(email)
	if err != nil || parsed.Address != email {
		return "", false
	}
	return email, true
}

func validPassword(value string) bool {
	// bcrypt deliberately considers only the first 72 bytes. Refuse longer
	// values instead of silently hashing a truncated password.
	return len([]byte(value)) >= 8 && len([]byte(value)) <= 72
}

func (s *Service) StartOTP(ctx context.Context, phone string) (uuid.UUID, error) {
	if !s.phoneLoginEnabled {
		return uuid.Nil, ErrPhoneLoginDisabled
	}
	return s.otp.Start(ctx, phone)
}

// StartAddPhone sends a code to a number the signed-in user wants to attach to
// their account. The number is checked for a clash *before* the SMS goes out, so
// the user is not asked for a code that could never be redeemed.
func (s *Service) StartAddPhone(ctx context.Context, userID uuid.UUID, phone string) (uuid.UUID, error) {
	free, err := s.users.PhoneAvailable(ctx, userID, phone)
	if err != nil {
		return uuid.Nil, err
	}
	if !free {
		return uuid.Nil, user.ErrPhoneTaken
	}
	return s.otp.Start(ctx, phone)
}

// VerifyAddPhone redeems that code and writes the number onto the account. It
// deliberately trusts only the number the OTP challenge was created for, never
// one the client repeats back.
func (s *Service) VerifyAddPhone(ctx context.Context, userID uuid.UUID, verificationID uuid.UUID, code string) (user.UserProfileDTO, error) {
	phone, err := s.otp.Verify(ctx, verificationID, code)
	if err != nil {
		return user.UserProfileDTO{}, err
	}
	acc, err := s.users.SetPhone(ctx, userID, phone)
	if err != nil {
		return user.UserProfileDTO{}, err
	}
	return user.ToUserProfileDTO(acc), nil
}

func (s *Service) Refresh(ctx context.Context, refreshToken string) (RefreshResponse, error) {
	access, err := s.jwt.Refresh(ctx, refreshToken)
	if err != nil {
		return RefreshResponse{}, err
	}
	return RefreshResponse{
		AccessToken: access,
		TokenType:   "Bearer",
		ExpiresIn:   int64(s.jwt.AccessTTL().Seconds()),
	}, nil
}

func (s *Service) Logout(ctx context.Context, token string) error {
	return s.jwt.Logout(ctx, token)
}
