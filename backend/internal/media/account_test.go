package media

import (
	"context"
	"testing"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/s3"
	"github.com/aws/aws-sdk-go-v2/service/s3/types"
	"github.com/google/uuid"
)

type avatarStore struct {
	output   s3.ListObjectVersionsOutput
	deletes  []types.ObjectIdentifier
	failures bool
}

func (s *avatarStore) ListObjectVersions(_ context.Context, in *s3.ListObjectVersionsInput, _ ...func(*s3.Options)) (*s3.ListObjectVersionsOutput, error) {
	return &s.output, nil
}
func (s *avatarStore) DeleteObjects(_ context.Context, in *s3.DeleteObjectsInput, _ ...func(*s3.Options)) (*s3.DeleteObjectsOutput, error) {
	s.deletes = append(s.deletes, in.Delete.Objects...)
	out := &s3.DeleteObjectsOutput{}
	if s.failures {
		out.Errors = []types.Error{{Code: aws.String("AccessDenied")}}
	}
	return out, nil
}
func TestAccountMediaDeletesHistoryAndRejectsForeignPrefix(t *testing.T) {
	id := uuid.New()
	key := "avatars/" + id.String() + "/photo.jpg"
	store := &avatarStore{output: s3.ListObjectVersionsOutput{Versions: []types.ObjectVersion{{Key: aws.String(key), VersionId: aws.String("v1")}, {Key: aws.String(key), VersionId: aws.String("v2")}}, DeleteMarkers: []types.DeleteMarkerEntry{{Key: aws.String(key), VersionId: aws.String("marker")}}}}
	if err := deleteAccountMedia(context.Background(), store, "bucket", id); err != nil {
		t.Fatal(err)
	}
	if len(store.deletes) != 3 {
		t.Fatalf("deleted %d versions, want 3", len(store.deletes))
	}
	foreign := &avatarStore{output: s3.ListObjectVersionsOutput{Versions: []types.ObjectVersion{{Key: aws.String("avatars/other/photo.jpg")}}}}
	if err := deleteAccountMedia(context.Background(), foreign, "bucket", id); err == nil {
		t.Fatal("foreign object accepted")
	}
	if len(foreign.deletes) > 0 {
		t.Fatal("foreign object deleted")
	}
	store.failures = true
	if err := deleteAccountMedia(context.Background(), store, "bucket", id); err == nil {
		t.Fatal("partial storage failure reported complete")
	}
}
