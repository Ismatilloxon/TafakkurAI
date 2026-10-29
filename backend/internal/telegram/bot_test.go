package telegram

import (
	"context"
	"io"
	"net/http"
	"strings"
	"testing"
)

type testTransport func(*http.Request) (*http.Response, error)

func (f testTransport) RoundTrip(r *http.Request) (*http.Response, error) { return f(r) }

func TestLoginCodeOnlyIssuedInSendersPrivateChat(t *testing.T) {
	for _, tc := range []struct {
		name, chatType      string
		chatID, contactID   int64
		wantIssue, wantSend bool
	}{
		{"private own contact", "private", 42, 42, true, true},
		{"group", "group", -42, 42, false, false},
		{"supergroup", "supergroup", -42, 42, false, false},
		{"channel", "channel", -42, 42, false, false},
		{"missing type", "", 42, 42, false, false},
		{"mismatched private recipient", "private", 43, 42, false, false},
		{"foreign contact", "private", 42, 43, false, true},
	} {
		t.Run(tc.name, func(t *testing.T) {
			issued, sent := false, false
			client := &Client{token: "test-only", http: &http.Client{Transport: testTransport(func(r *http.Request) (*http.Response, error) {
				sent = true
				return &http.Response{StatusCode: 200, Header: make(http.Header), Body: io.NopCloser(strings.NewReader(`{"ok":true,"result":{}}`))}, nil
			})}}
			bot := NewBot(client, nil, func(context.Context, User, Contact) (string, error) { issued = true; return "123456", nil })
			bot.Dispatch(context.Background(), Update{Message: &Message{From: &User{ID: 42}, Chat: Chat{ID: tc.chatID, Type: tc.chatType}, Contact: &Contact{UserID: tc.contactID, PhoneNumber: "+998900000000"}}})
			if issued != tc.wantIssue || sent != tc.wantSend {
				t.Fatalf("issued=%v sent=%v; want %v %v", issued, sent, tc.wantIssue, tc.wantSend)
			}
		})
	}
}
