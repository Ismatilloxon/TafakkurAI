package user

import (
	"bytes"
	"context"
	"image/png"
	"mime/multipart"
	"net/http"
	"net/http/httptest"
	"testing"

	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/media"
	"github.com/tafakkur/backend/internal/platform"
)

type erasedAccount struct{ Service }

func (erasedAccount) GetAccount(context.Context, uuid.UUID) (Account, error) {
	return Account{}, ErrNotFound
}

type recordingStorage struct {
	media.Service
	uploads int
}

func (s *recordingStorage) Upload(context.Context, media.Upload) (string, error) {
	s.uploads++
	return "https://media.example.com/photo", nil
}
func TestPreviouslyAuthorizedPhotoCannotUploadAfterAccountDeletion(t *testing.T) {
	var body bytes.Buffer
	form := multipart.NewWriter(&body)
	file, err := form.CreateFormFile("photo", "photo.png")
	if err != nil {
		t.Fatal(err)
	}
	if err := png.Encode(file, testImage()); err != nil {
		t.Fatal(err)
	}
	if err := form.Close(); err != nil {
		t.Fatal(err)
	}
	req := httptest.NewRequest(http.MethodPost, "/v1/me/photo", &body)
	req.Header.Set("Content-Type", form.FormDataContentType())
	req = req.WithContext(platform.WithUserID(req.Context(), uuid.New()))
	storage := &recordingStorage{}
	out := httptest.NewRecorder()
	NewHandler(erasedAccount{}, storage).uploadPhoto(out, req)
	if out.Code != 404 || storage.uploads != 0 {
		t.Fatalf("deleted owner status=%d uploads=%d", out.Code, storage.uploads)
	}
}
