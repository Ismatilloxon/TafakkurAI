package media

import (
	"context"
	"errors"
	"strings"

	"github.com/aws/aws-sdk-go-v2/aws"
	"github.com/aws/aws-sdk-go-v2/service/s3"
	"github.com/aws/aws-sdk-go-v2/service/s3/types"
	"github.com/google/uuid"
)

func (disabledService) AccountMediaConfigured() bool                        { return false }
func (disabledService) DeleteAccountMedia(context.Context, uuid.UUID) error { return ErrNotConfigured }
func (s *s3Service) AccountMediaConfigured() bool                           { return true }
func (s *s3Service) DeleteAccountMedia(ctx context.Context, id uuid.UUID) error {
	return deleteAccountMedia(ctx, s.client, s.bucket, id)
}

type avatarStorage interface {
	ListObjectVersions(context.Context, *s3.ListObjectVersionsInput, ...func(*s3.Options)) (*s3.ListObjectVersionsOutput, error)
	DeleteObjects(context.Context, *s3.DeleteObjectsInput, ...func(*s3.Options)) (*s3.DeleteObjectsOutput, error)
}

// Delete all versions and delete markers under the exact server-owned prefix,
// including objects left by an interrupted earlier photo replacement. A profile
// URL alone is insufficient to discover every historical upload. No provider
// photo or other user's prefix can become a deletion target.
func deleteAccountMedia(ctx context.Context, store avatarStorage, bucket string, id uuid.UUID) error {
	if id == uuid.Nil {
		return ErrInvalidUpload
	}
	prefix := "avatars/" + id.String() + "/"
	input := &s3.ListObjectVersionsInput{Bucket: aws.String(bucket), Prefix: aws.String(prefix), MaxKeys: aws.Int32(1000)}
	for page := 0; page < 100; page++ {
		result, err := store.ListObjectVersions(ctx, input)
		if err != nil || result == nil {
			return errors.New("account media listing failed")
		}
		objects := make([]types.ObjectIdentifier, 0, len(result.Versions)+len(result.DeleteMarkers))
		appendObject := func(key, version *string) bool {
			if key == nil || !strings.HasPrefix(*key, prefix) || !safeObjectKey(*key) {
				return false
			}
			objects = append(objects, types.ObjectIdentifier{Key: key, VersionId: version})
			return true
		}
		for _, v := range result.Versions {
			if !appendObject(v.Key, v.VersionId) {
				return ErrInvalidUpload
			}
		}
		for _, v := range result.DeleteMarkers {
			if !appendObject(v.Key, v.VersionId) {
				return ErrInvalidUpload
			}
		}
		if len(objects) > 0 {
			deleted, err := store.DeleteObjects(ctx, &s3.DeleteObjectsInput{Bucket: aws.String(bucket), Delete: &types.Delete{Objects: objects, Quiet: aws.Bool(true)}})
			if err != nil || deleted == nil || len(deleted.Errors) > 0 {
				return errors.New("account media deletion failed")
			}
		}
		if !aws.ToBool(result.IsTruncated) {
			return nil
		}
		if result.NextKeyMarker == nil {
			return errors.New("account media pagination invalid")
		}
		input.KeyMarker = result.NextKeyMarker
		input.VersionIdMarker = result.NextVersionIdMarker
	}
	// Partial deletion is safe to retry from the prefix; never report completion
	// if a pathological storage history exceeds this pass's work budget.
	return errors.New("account media cleanup work budget reached")
}
