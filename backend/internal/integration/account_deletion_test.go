package integration

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"net/http"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/tafakkur/backend/internal/account"
	"github.com/tafakkur/backend/internal/auth"
	"github.com/tafakkur/backend/internal/config"
)

func deletionHTTP(t *testing.T, a *app, method, token string, key uuid.UUID) (int, account.Receipt) {
	t.Helper()
	path := "/v1/me"
	if method == http.MethodGet {
		path += "/deletion"
	}
	req, err := http.NewRequest(method, a.URL+path, strings.NewReader(`{"confirmation":"DELETE"}`))
	if err != nil {
		t.Fatal(err)
	}
	req.Header.Set("Authorization", "Bearer "+token)
	req.Header.Set("Idempotency-Key", key.String())
	req.Header.Set("Content-Type", "application/json")
	res, err := a.Client().Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer res.Body.Close()
	var receipt account.Receipt
	if res.StatusCode == 200 {
		if err := json.NewDecoder(res.Body).Decode(&receipt); err != nil {
			t.Fatal(err)
		}
	}
	return res.StatusCode, receipt
}

func TestAccountDeletionCascadesAndRevokesAllSessions(t *testing.T) {
	a := newApp(t)
	session := a.signInWithGoogle()
	otherSession := a.signInWithPhone("+998901112233")
	uid := uuid.MustParse(session.User.UID)
	other := uuid.MustParse(otherSession.User.UID)
	ctx := context.Background()
	second := a.signInWithGoogle()
	// Existing provider/session lifecycle plus every current owned table, including
	// soft-deleted rows and opaque sync finance payloads, must survive no cascade.
	for _, query := range []string{
		`UPDATE users SET provider='telegram',provider_subject='12345',phone='+998907776655' WHERE id=$1`,
		`INSERT INTO user_interests VALUES ($1,'learning')`,
		`INSERT INTO thoughts (id,user_id,text,like_count) VALUES(gen_random_uuid(),$1,'private',0)`,
		`INSERT INTO coach_conversations(id,user_id) VALUES(gen_random_uuid(),$1)`,
		`INSERT INTO coach_messages(id,conversation_id,role,content) SELECT gen_random_uuid(),id,'user','private' FROM coach_conversations WHERE user_id=$1`,
		`INSERT INTO tracker_entries(id,user_id,kind,payload) VALUES(gen_random_uuid(),$1,'expense','{"amount":200}')`,
		`INSERT INTO gratitude_entries(id,user_id,client_id,body,entry_date,deleted_at) VALUES(gen_random_uuid(),$1,'entry','private',CURRENT_DATE,now())`,
		`INSERT INTO gratitude_challenges(user_id,challenge_id) VALUES($1,'journey')`,
		`INSERT INTO gratitude_challenge_days(user_id,challenge_id,day_index) VALUES($1,'journey',1)`,
		`INSERT INTO gratitude_settings(user_id) VALUES($1)`,
		`INSERT INTO hifz_cards(user_id,surah,ayah) VALUES($1,1,1)`,
		`INSERT INTO hifz_plans(user_id) VALUES($1)`,
		`INSERT INTO prayer_completions(id,user_id,prayer,scheduled_time,completed_at,delay_minutes,on_time,late) VALUES(gen_random_uuid(),$1,'fajr',now(),now(),0,true,false)`,
		`INSERT INTO sleep_sessions(user_id,client_id,start_at,end_at,in_bed_start_at,in_bed_end_at,date_key) VALUES($1,'sleep',now(),now(),now(),now(),CURRENT_DATE)`,
		`INSERT INTO sleep_settings(user_id) VALUES($1)`,
		`INSERT INTO sleep_routine_marks(user_id,mark_id,step_id,phase,date_key) VALUES($1,'mark','step','bedtime',CURRENT_DATE)`,
		`INSERT INTO gamification_activity_days(user_id,local_date) VALUES($1,CURRENT_DATE)`,
		`INSERT INTO gamification_awards(user_id,event,idempotency_key,local_date,result_streak,result_level,result_xp,result_xp_next,result_last_active_date) VALUES($1,'focus','key',CURRENT_DATE,1,1,10,100,CURRENT_DATE)`,
		`INSERT INTO lesson_completions(user_id,lesson_id,event_id,local_date,timezone) SELECT $1,id,gen_random_uuid(),CURRENT_DATE,'Asia/Tashkent' FROM lessons LIMIT 1`,
		`INSERT INTO sync_event_log(event_id,user_id,entity) VALUES(gen_random_uuid(),$1,'activityEvent')`,
		`INSERT INTO entity_state(user_id,feature,entity,entity_id,payload,device_time,seq) VALUES($1,'finance','expense','entry','{"amount":200}',now(),nextval('entity_state_seq'))`,
		`INSERT INTO oauth_login_states(state,provider,code_verifier,user_id,expires_at) VALUES('deletion-state','google','verifier',$1,now()+interval '1 hour')`,
	} {
		if _, err := a.pool.Exec(ctx, query, uid); err != nil {
			t.Fatalf("seed deletion fixture: %v", err)
		}
	}
	for _, query := range []string{
		`INSERT INTO otp_challenges(id,phone,code_hash,expires_at) VALUES(gen_random_uuid(),'+998907776655','hash',now()+interval '1 hour')`,
		`INSERT INTO telegram_auth_codes(code,telegram_id,phone,expires_at) VALUES('123456',12345,'+998907776655',now()+interval '1 hour')`,
	} {
		if _, err := a.pool.Exec(ctx, query); err != nil {
			t.Fatal(err)
		}
	}
	post := uuid.New()
	if _, err := a.pool.Exec(ctx, `INSERT INTO thoughts(id,user_id,text,like_count) VALUES($1,$2,'other',1)`, post, other); err != nil {
		t.Fatal(err)
	}
	if _, err := a.pool.Exec(ctx, `INSERT INTO thought_likes(thought_id,user_id) VALUES($1,$2)`, post, uid); err != nil {
		t.Fatal(err)
	}
	key := uuid.New()
	code, first := deletionHTTP(t, a, http.MethodDelete, session.AccessToken, key)
	if code != 200 || first.Status != "deleted" || first.RequestID != key {
		t.Fatalf("delete status=%d receipt=%+v", code, first)
	}
	for _, table := range []string{"profiles", "user_interests", "thoughts", "thought_likes", "coach_conversations", "tracker_entries", "gratitude_entries", "gratitude_settings", "gratitude_challenges", "gratitude_challenge_days", "hifz_cards", "hifz_plans", "prayer_completions", "sleep_sessions", "sleep_settings", "sleep_routine_marks", "gamification", "gamification_activity_days", "gamification_awards", "lesson_completions", "sync_event_log", "entity_state", "oauth_login_states", "auth_sessions"} {
		var n int
		if err := a.pool.QueryRow(ctx, `SELECT count(*) FROM `+table+` WHERE user_id=$1`, uid).Scan(&n); err != nil {
			t.Fatal(err)
		}
		if n != 0 {
			t.Errorf("%s retains %d user rows", table, n)
		}
	}
	for _, table := range []string{"coach_messages", "telegram_auth_codes", "otp_challenges"} {
		var n int
		if err := a.pool.QueryRow(ctx, `SELECT count(*) FROM `+table).Scan(&n); err != nil {
			t.Fatal(err)
		}
		if n != 0 {
			t.Errorf("%s retains %d rows", table, n)
		}
	}
	var count int
	if err := a.pool.QueryRow(ctx, `SELECT like_count FROM thoughts WHERE id=$1`, post).Scan(&count); err != nil || count != 0 {
		t.Fatalf("surviving like count=%d err=%v", count, err)
	}
	for _, token := range []string{session.AccessToken, second.AccessToken} {
		if code := a.do("GET", "/v1/me", token, nil, nil); code != 401 {
			t.Fatalf("old session status=%d", code)
		}
	}
	if code := a.do("POST", "/v1/auth/refresh", "", map[string]string{"refresh_token": session.RefreshToken}, nil); code != 401 {
		t.Fatalf("refresh status=%d", code)
	}
	if code := a.do("GET", "/v1/me", otherSession.AccessToken, nil, nil); code != 200 {
		t.Fatalf("other account status=%d", code)
	}
	code, replay := deletionHTTP(t, a, http.MethodDelete, session.AccessToken, key)
	if code != 200 || !replay.DeletedAt.Equal(first.DeletedAt) {
		t.Fatalf("replay mismatch: %d %+v", code, replay)
	}
	if code, _ := deletionHTTP(t, a, http.MethodGet, session.AccessToken, key); code != 200 {
		t.Fatalf("receipt poll status=%d", code)
	}
	for _, test := range []struct {
		token string
		key   uuid.UUID
		want  int
	}{{second.AccessToken, key, 401}, {otherSession.AccessToken, key, 404}, {session.AccessToken, uuid.New(), 401}} {
		if code, _ := deletionHTTP(t, a, http.MethodGet, test.token, test.key); code != test.want {
			t.Fatalf("foreign receipt accepted: %d", code)
		}
	}
}

func cancelHTTP(t *testing.T, a *app, token string, key uuid.UUID) (int, string) {
	t.Helper()
	req, err := http.NewRequest("POST", a.URL+"/v1/me/deletion/cancel", strings.NewReader(`{"confirmation":"CANCEL"}`))
	if err != nil {
		t.Fatal(err)
	}
	req.Header.Set("Authorization", "Bearer "+token)
	req.Header.Set("Idempotency-Key", key.String())
	req.Header.Set("Content-Type", "application/json")
	res, err := a.Client().Do(req)
	if err != nil {
		t.Fatal(err)
	}
	defer res.Body.Close()
	var body struct {
		Status string `json:"status"`
	}
	if res.StatusCode == 200 {
		if err := json.NewDecoder(res.Body).Decode(&body); err != nil {
			t.Fatal(err)
		}
	}
	return res.StatusCode, body.Status
}

func TestDeletionExpiryReceiptRecoveryAndCancellationFence(t *testing.T) {
	a := newApp(t)
	session := a.signInWithGoogle()
	uid := uuid.MustParse(session.User.UID)
	// Sign a short-lived genuine access token, delete while valid, then verify
	// only the minimal receipt can be recovered after it expires.
	manager := auth.NewManager(config.Config{JWTSecret: "test-secret-that-is-long-enough-to-be-a-key", JWTIssuer: "tafakkur", AccessTokenTTL: 2 * time.Second, RefreshTokenTTL: time.Hour}, auth.NewRepo(a.pool))
	token, _, err := manager.CreatePair(context.Background(), uid)
	if err != nil {
		t.Fatal(err)
	}
	key := uuid.New()
	if code, _ := deletionHTTP(t, a, "DELETE", token, key); code != 200 {
		t.Fatalf("initial short-lived deletion=%d", code)
	}
	time.Sleep(2100 * time.Millisecond)
	if code, _ := deletionHTTP(t, a, "DELETE", token, key); code != 401 {
		t.Fatalf("expired DELETE status=%d", code)
	}
	if code, receipt := deletionHTTP(t, a, "GET", token, key); code != 200 || receipt.Status != "deleted" {
		t.Fatalf("expired proof receipt status=%d", code)
	}
	if code, status := cancelHTTP(t, a, token, key); code != 200 || status != "deleted" {
		t.Fatal("cancellation recreated already-deleted account")
	}
	// Another account can recover a rejected command by fencing the exact key.
	fresh := a.signInWithGoogle()
	newID := uuid.MustParse(fresh.User.UID)
	expiredManager := auth.NewManager(config.Config{JWTSecret: "test-secret-that-is-long-enough-to-be-a-key", JWTIssuer: "tafakkur", AccessTokenTTL: -time.Minute, RefreshTokenTTL: time.Hour}, auth.NewRepo(a.pool))
	expired, _, err := expiredManager.CreatePair(context.Background(), newID)
	if err != nil {
		t.Fatal(err)
	}
	fenceKey := uuid.New()
	if code, _ := deletionHTTP(t, a, "DELETE", expired, fenceKey); code != 401 {
		t.Fatal("expired token initiated deletion")
	}
	if code, status := cancelHTTP(t, a, expired, fenceKey); code != 200 || status != "cancelled" {
		t.Fatalf("expired cancellation=%d %s", code, status)
	}
	if code, status := cancelHTTP(t, a, expired, fenceKey); code != 200 || status != "cancelled" {
		t.Fatal("cancellation not idempotent")
	}
	// Even a newly refreshed, valid token cannot revive a cancelled key.
	if code, _ := deletionHTTP(t, a, "DELETE", fresh.AccessToken, fenceKey); code != 409 {
		t.Fatalf("late cancelled deletion status=%d", code)
	}
	if code := a.do("GET", "/v1/me", fresh.AccessToken, nil, nil); code != 200 {
		t.Fatal("cancellation wiped account data")
	}
	wrongManager := auth.NewManager(config.Config{JWTSecret: "different-signing-secret", JWTIssuer: "tafakkur", AccessTokenTTL: time.Hour, RefreshTokenTTL: time.Hour}, auth.NewRepo(a.pool))
	wrong, _, err := wrongManager.CreatePair(context.Background(), newID)
	if err != nil {
		t.Fatal(err)
	}
	if code, _ := cancelHTTP(t, a, wrong, uuid.New()); code != 401 {
		t.Fatal("foreign signature cancellation accepted")
	}
}

func TestDeletionAndCancellationSerializeToOneOutcome(t *testing.T) {
	a := newApp(t)
	session := a.signInWithGoogle()
	uid := uuid.MustParse(session.User.UID)
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	authz, err := a.jwt.VerifyDeletionToken(session.AccessToken)
	if err != nil {
		t.Fatal(err)
	}
	key := uuid.New()
	repo := account.NewRepo(a.pool)
	lock, err := a.pool.Begin(ctx)
	if err != nil {
		t.Fatal(err)
	}
	defer lock.Rollback(context.Background())
	if _, err := lock.Exec(ctx, `SELECT id FROM users WHERE id=$1 FOR UPDATE`, uid); err != nil {
		t.Fatal(err)
	}
	type outcome struct {
		receipt *account.Receipt
		err     error
	}
	delResult := make(chan outcome, 1)
	cancelResult := make(chan outcome, 1)
	go func() { receipt, err := repo.Delete(ctx, authz, key, false, nil); delResult <- outcome{&receipt, err} }()
	go func() { receipt, err := repo.Cancel(ctx, authz, key); cancelResult <- outcome{receipt, err} }()
	if err := lock.Commit(ctx); err != nil {
		t.Fatal(err)
	}
	del, cancellation := <-delResult, <-cancelResult
	if cancellation.err != nil {
		t.Fatalf("concurrent cancellation: %v", cancellation.err)
	}
	var n int
	if err := a.pool.QueryRow(ctx, `SELECT count(*) FROM users WHERE id=$1`, uid).Scan(&n); err != nil {
		t.Fatal(err)
	}
	switch {
	case del.err == nil:
		if cancellation.receipt == nil || !cancellation.receipt.DeletedAt.Equal(del.receipt.DeletedAt) || n != 0 {
			t.Fatal("delete won without shared receipt/source erasure")
		}
	case errors.Is(del.err, account.ErrCancelled):
		if cancellation.receipt != nil || n != 1 {
			t.Fatal("cancel won without preserving source account")
		}
	default:
		t.Fatalf("unexpected concurrent deletion error: %v", del.err)
	}
}

func TestAccountDeletionRollbackAndConcurrentReplay(t *testing.T) {
	a := newApp(t)
	session := a.signInWithGoogle()
	uid := uuid.MustParse(session.User.UID)
	ctx := context.Background()
	repo := account.NewRepo(a.pool)
	authorization, err := a.jwt.VerifyDeletionToken(session.AccessToken)
	if err != nil {
		t.Fatal(err)
	}
	key := uuid.New()
	if _, err := a.pool.Exec(ctx, `CREATE FUNCTION reject_account_delete() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'injected'; END$$; CREATE TRIGGER reject_account_delete BEFORE DELETE ON users FOR EACH ROW EXECUTE FUNCTION reject_account_delete()`); err != nil {
		t.Fatal(err)
	}
	if _, err := repo.Delete(ctx, authorization, key, true, nil); err == nil {
		t.Fatal("injected rollback succeeded")
	}
	var n int
	if err := a.pool.QueryRow(ctx, `SELECT count(*) FROM account_deletions`).Scan(&n); err != nil || n != 0 {
		t.Fatal("rollback retained deletion receipt")
	}
	if code := a.do("GET", "/v1/me", session.AccessToken, nil, nil); code != 200 {
		t.Fatal("rollback revoked session")
	}
	if _, err := a.pool.Exec(ctx, `DROP TRIGGER reject_account_delete ON users; DROP FUNCTION reject_account_delete()`); err != nil {
		t.Fatal(err)
	}
	var wg sync.WaitGroup
	results := make(chan account.Receipt, 8)
	failures := make(chan error, 8)
	for i := 0; i < 8; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			receipt, err := repo.Delete(ctx, authorization, key, false, nil)
			if err != nil {
				failures <- err
			} else {
				results <- receipt
			}
		}()
	}
	wg.Wait()
	close(results)
	close(failures)
	for err := range failures {
		t.Errorf("concurrent replay: %v", err)
	}
	var first account.Receipt
	for result := range results {
		if first.RequestID == uuid.Nil {
			first = result
		} else if !result.DeletedAt.Equal(first.DeletedAt) {
			t.Fatal("concurrent replay changed receipt")
		}
	}
	if _, err := repo.Delete(ctx, authorization, uuid.New(), false, nil); !errors.Is(err, account.ErrUnauthorized) {
		t.Fatalf("different key error=%v", err)
	}
	if err := a.pool.QueryRow(ctx, `SELECT count(*) FROM users WHERE id=$1`, uid).Scan(&n); err != nil || n != 0 {
		t.Fatal("deleted account survived")
	}
}

func TestAccountDeletionDoesNotAcceptLoggedOutSession(t *testing.T) {
	a := newApp(t)
	session := a.signInWithGoogle()
	if code := a.do("POST", "/v1/auth/logout", session.AccessToken, nil, nil); code != 200 {
		t.Fatal("logout failed")
	}
	if code, _ := deletionHTTP(t, a, http.MethodDelete, session.AccessToken, uuid.New()); code != 401 {
		t.Fatalf("logged out deletion status=%d", code)
	}
}

func TestAccountDeletionMediaRetryAndApplePending(t *testing.T) {
	a := newApp(t)
	session := a.signInWithGoogle()
	uid := uuid.MustParse(session.User.UID)
	ctx := context.Background()
	authorization, err := a.jwt.VerifyDeletionToken(session.AccessToken)
	if err != nil {
		t.Fatal(err)
	}
	repo := account.NewRepo(a.pool)
	key := uuid.New()
	result, err := repo.Delete(ctx, authorization, key, true, nil)
	if err != nil || result.Status != "pending_external_cleanup" {
		t.Fatalf("pending=%+v err=%v", result, err)
	}
	calls := 0
	clean := func(context.Context, uuid.UUID) error { calls++; return errors.New("provider unavailable") }
	if done, err := repo.CleanupOne(ctx, clean); err != nil || done || calls != 0 {
		t.Fatal("cleanup ran before in-flight upload grace")
	}
	if _, err := a.pool.Exec(ctx, `UPDATE account_deletions SET media_not_before=now()-interval '1 second' WHERE user_id=$1`, uid); err != nil {
		t.Fatal(err)
	}
	if done, err := repo.CleanupOne(ctx, clean); !done || err == nil {
		t.Fatal("failed provider cleanup lost job")
	}
	if result, err := repo.Status(ctx, authorization, key); err != nil || result.Status != "pending_external_cleanup" {
		t.Fatal("failed cleanup reported done")
	}
	if _, err := a.pool.Exec(ctx, `UPDATE account_deletions SET media_not_before=now()-interval '1 second' WHERE user_id=$1`, uid); err != nil {
		t.Fatal(err)
	}
	if done, err := repo.CleanupOne(ctx, func(_ context.Context, owner uuid.UUID) error {
		if owner != uid {
			t.Fatal("foreign media owner")
		}
		return nil
	}); err != nil || !done {
		t.Fatalf("retry done=%v err=%v", done, err)
	}
	if result, err := repo.Status(ctx, authorization, key); err != nil || result.Status != "deleted" {
		t.Fatal("successful cleanup still pending")
	}
	// No credential exchange/revocation exists yet. An Apple account's primary
	// deletion still succeeds, but must never imply its provider grant was revoked.
	apple := a.signInWithGoogle()
	appleID := uuid.MustParse(apple.User.UID)
	if _, err := a.pool.Exec(ctx, `UPDATE users SET provider='apple' WHERE id=$1`, appleID); err != nil {
		t.Fatal(err)
	}
	code, appleReceipt := deletionHTTP(t, a, http.MethodDelete, apple.AccessToken, uuid.New())
	if code != 200 || !appleReceipt.AppleRevocationRequired || appleReceipt.Status != "deleted" {
		t.Fatalf("apple receipt=%+v code=%d", appleReceipt, code)
	}
}

func TestAccountDeletionCopiesAppleCredentialToDurableOutbox(t *testing.T) {
	a := newApp(t)
	session := a.signInWithGoogle()
	uid := uuid.MustParse(session.User.UID)
	ctx := context.Background()
	if _, err := a.pool.Exec(ctx, `UPDATE users SET provider='apple' WHERE id=$1`, uid); err != nil {
		t.Fatal(err)
	}
	provider, err := auth.NewAppleLifecycle(auth.NewRepo(a.pool), auth.NewVerifier(config.Config{}), config.Config{AppleTokenEncryptionKey: strings.Repeat("02", 32)})
	if err != nil {
		t.Fatal(err)
	}
	const plain = "synthetic provider credential"
	if err := provider.Store(ctx, uid, plain); err != nil {
		t.Fatal(err)
	}
	data, err := provider.CaptureAccountAuthorization(ctx, uid)
	if err != nil || bytes.Contains(data, []byte(plain)) || len(data) == 0 {
		t.Fatal("provider credential was not encrypted at rest")
	}
	if _, err := a.pool.Exec(ctx, `UPDATE apple_credentials SET updated_at=now() WHERE user_id=$1`, uid); err != nil {
		t.Fatal(err)
	}
	authz, err := a.jwt.VerifyDeletionToken(session.AccessToken)
	if err != nil {
		t.Fatal(err)
	}
	repo := account.NewRepo(a.pool)
	key := uuid.New()
	result, err := repo.Delete(ctx, authz, key, false, data)
	if err != nil || result.Status != "pending_external_cleanup" || !result.AppleRevocationRequired {
		t.Fatalf("outbox receipt=%+v err=%v", result, err)
	}
	var n int
	if err := a.pool.QueryRow(ctx, `SELECT count(*) FROM apple_credentials WHERE user_id=$1`, uid).Scan(&n); err != nil || n != 0 {
		t.Fatal("source Apple credential did not cascade")
	}
	if done, err := repo.CleanupAuthorizationOne(ctx, func(_ context.Context, owner uuid.UUID, ciphertext []byte) error {
		if owner != uid || !bytes.Equal(ciphertext, data) {
			t.Fatal("outbox corrupted credential")
		}
		return errors.New("provider unavailable")
	}); err == nil || !done {
		t.Fatal("provider failure lost durable retry")
	}
	if result, err := repo.Status(ctx, authz, key); err != nil || result.Status != "pending_external_cleanup" {
		t.Fatal("failed revocation claimed complete")
	}
	if _, err := a.pool.Exec(ctx, `UPDATE account_deletions SET apple_not_before=now()-interval '1 second' WHERE user_id=$1`, uid); err != nil {
		t.Fatal(err)
	}
	if done, err := repo.CleanupAuthorizationOne(ctx, func(context.Context, uuid.UUID, []byte) error { return nil }); err != nil || !done {
		t.Fatalf("revocation retry=%v %v", done, err)
	}
	if result, err := repo.Status(ctx, authz, key); err != nil || result.Status != "deleted" || result.AppleRevocationRequired {
		t.Fatal("confirmed revocation retained pending flag")
	}
	var cleared bool
	if err := a.pool.QueryRow(ctx, `SELECT apple_token_ciphertext IS NULL FROM account_deletions WHERE user_id=$1`, uid).Scan(&cleared); err != nil || !cleared {
		t.Fatal("completed outbox retained credential")
	}
}
func TestPhoneLoginDisabledDoesNotSendSMS(t *testing.T) {
	a := newAppWithPhoneLogin(t, false)
	if code := a.do("POST", "/v1/auth/otp/start", "", map[string]string{"phone": "+998901112233"}, nil); code != 403 {
		t.Fatalf("OTP start status=%d", code)
	}
	if code := a.do("POST", "/v1/auth/session", "", map[string]string{"provider": "phone", "verification_id": uuid.NewString(), "otp_code": "123456"}, nil); code != 403 {
		t.Fatalf("phone session status=%d", code)
	}
	var n int
	if err := a.pool.QueryRow(context.Background(), `SELECT count(*) FROM otp_challenges`).Scan(&n); err != nil || n != 0 {
		t.Fatal("disabled phone login created OTP work")
	}
	google := a.signInWithGoogle()
	if code := a.do("POST", "/v1/me/phone/start", google.AccessToken, map[string]string{"phone": "+998901112233"}, nil); code != 200 {
		t.Fatalf("verified contact attachment unexpectedly disabled: %d", code)
	}
}
