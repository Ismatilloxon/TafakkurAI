import Foundation

@main
struct NativeSurfaceModelChecks {
    static func main() throws {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let json = """
        {"schemaVersion":1,"userId":"test-account","localDate":"2027-01-15","language":"uz-Cyrl","generatedAtMs":1799999940000,"validUntilMs":1800000060000,"signedIn":true,"cards":[{"kind":"today","title":"Plan","subtitle":"","detail":"","route":"today","progress":null,"items":[{"id":"task-1","title":"Task","subtitle":"","route":"today","completed":false,"action":{"title":"Complete","command":"{\\"id\\":\\"stable-id\\"}","symbol":"check"}}],"actions":[]}],"sessions":[{"id":"session-1","kind":"focus","title":"Focus","subtitle":"","route":"focus","status":"running","startedAtMs":1799999940000,"endsAtMs":1800000060000,"remainingSeconds":60,"completed":0,"total":0,"actions":[]}],"strings":{}}
        """
        let snapshot = try JSONDecoder().decode(SurfaceSnapshot.self, from: Data(json.utf8))
        precondition(snapshot.isUsable(at: now), "Fresh authenticated snapshot must display")
        let future = try JSONDecoder().decode(SurfaceSnapshot.self, from: Data(json.replacingOccurrences(of: "1799999940000", with: "1800000060001").utf8))
        precondition(!future.isUsable(at: now), "A backward clock change must hide future-generated private data")
        let yesterday = try JSONDecoder().decode(SurfaceSnapshot.self, from: Data(json.replacingOccurrences(of: "2027-01-15", with: "2027-01-14").utf8))
        precondition(!yesterday.isUsable(at: now), "Yesterday's snapshot must hide before its epoch expiry")
        let utc = TimeZone(secondsFromGMT: 0)!
        let plusFive = TimeZone(secondsFromGMT: 5 * 60 * 60)!
        let utcEvening = Date(timeIntervalSince1970: 1_800_050_400) // 2027-01-15 22:00 UTC
        let eveningJSON = json.replacingOccurrences(of: "1799999940000", with: "1800050340000")
            .replacingOccurrences(of: "1800000060000", with: "1800050460000")
        let evening = try JSONDecoder().decode(SurfaceSnapshot.self, from: Data(eveningJSON.utf8))
        precondition(evening.isUsable(at: utcEvening, timeZone: utc))
        precondition(!evening.isUsable(at: utcEvening, timeZone: plusFive), "A timezone move into tomorrow must remove the cached day's private content")
        precondition(!snapshot.isUsable(at: now.addingTimeInterval(60)), "Expiry must remove actions at the exact deadline")
        precondition(snapshot.cards[0].updates.isEmpty, "Snapshots without schedules must remain decodable")
        let scheduledJSON = json.replacingOccurrences(of: "\"detail\":\"\"", with: "\"detail\":\"\",\"updates\":[{\"atMs\":1800000030000,\"subtitle\":\"Next prayer\",\"items\":[],\"actions\":[]}]")
        let scheduled = try JSONDecoder().decode(SurfaceSnapshot.self, from: Data(scheduledJSON.utf8))
        precondition(scheduled.cards[0].effective(at: now).subtitle == "")
        precondition(scheduled.cards[0].effective(at: now.addingTimeInterval(30)).subtitle == "Next prayer", "Prayer schedules must advance without launching the app")
        precondition(scheduled.cards[0].effective(at: now.addingTimeInterval(30)).items.isEmpty, "Scheduled actions and rows must advance atomically")
        precondition(snapshot.cards[0].progress == nil, "Unknown progress must remain unknown")
        precondition(snapshot.cards[0].items[0].action?.command == "{\"id\":\"stable-id\"}", "Native layers must preserve opaque command bytes")
        precondition(snapshot.sessions[0].endDate == now.addingTimeInterval(60), "Timer deadline must preserve epoch milliseconds")
        precondition(snapshot.sessions[0].isTimed)
        precondition(snapshot.sessions[0].expiryDate == Date(timeIntervalSince1970: 1_799_999_940 + 28_740), "Legacy sessions must respect the fallback time bound")
        var boundedSession = snapshot.sessions[0]
        boundedSession.expiresAtMs = 1_800_000_010_000
        precondition(boundedSession.expiryDate == now.addingTimeInterval(10), "Shared expiry must take precedence over platform maximum")
        precondition(boundedSession.activityPresentation.expiresAtMs == boundedSession.expiresAtMs)
        let command = """
        {"id":"one-command","userId":"test-account","localDate":"2027-01-15"}
        """
        precondition(snapshot.permits(commandJSON: command, at: now))
        precondition(!snapshot.permits(commandJSON: command.replacingOccurrences(of: "test-account", with: "different-account"), at: now), "Cross-account actions must be rejected")
        precondition(!snapshot.permits(commandJSON: command.replacingOccurrences(of: "2027-01-15", with: "2027-01-14"), at: now), "Stale local-date actions must be rejected")
        precondition(!snapshot.permits(commandJSON: command, at: now.addingTimeInterval(60)))
        precondition(!snapshot.permits(commandJSON: "corrupt", at: now))
        let longSession = SurfaceSession(id: "s", kind: "dhikr", title: String(repeating: "Ж", count: 1000), subtitle: String(repeating: "Ж", count: 1000), route: "dhikr", status: "running", startedAtMs: 0, endsAtMs: nil, remainingSeconds: 0, completed: 2, total: 33, actions: [SurfaceAction(title: "Add", command: String(repeating: "x", count: 769), symbol: "plus")])
        precondition(longSession.activityPresentation.title.count == 80)
        precondition(longSession.activityPresentation.subtitle.count == 100)
        precondition(longSession.activityPresentation.actions.isEmpty, "Oversized commands must never be truncated into a different action")
        let signedOut = try JSONDecoder().decode(SurfaceSnapshot.self, from: Data(json.replacingOccurrences(of: "\"signedIn\":true", with: "\"signedIn\":false").utf8))
        precondition(!signedOut.isUsable(at: now), "Signed-out snapshots must never display private content")
        let unsupported = try JSONDecoder().decode(SurfaceSnapshot.self, from: Data(json.replacingOccurrences(of: "\"schemaVersion\":1", with: "\"schemaVersion\":2").utf8))
        precondition(!unsupported.isUsable(at: now), "Future schema cannot be interpreted as current data")
        precondition(SurfaceKind.allCases.count == 12, "All requested widget families must exist")
        precondition(SurfaceText.percentage(-1, language: "en") == "0%")
        precondition(SurfaceText.percentage(2, language: "en") == "100%")
        precondition(SurfaceText.remainingTime(65, language: "en").contains("1 minute"), "Paused timer accessibility must retain the remaining minutes")
        precondition(SurfaceText.remainingTime(65, language: "en").contains("5 seconds"), "Paused timer accessibility must retain the remaining seconds")
        precondition(Set(SurfaceKind.allCases.map(\.rawValue)).count == 12)
        for kind in SurfaceKind.allCases {
            let url = SurfaceNavigation.url(route: kind.route)
            precondition(url.scheme == "tafakkur" && url.host == "surface")
            precondition(url.lastPathComponent == kind.route)
        }
        let maliciousRoute = SurfaceNavigation.url(route: "today/../../?command=task_complete")
        precondition(maliciousRoute.query == nil, "Deep links must not turn route values into commands")
        precondition(maliciousRoute.absoluteString.contains("%2F"), "Slash must remain inside an encoded route token")
        precondition((try? JSONDecoder().decode(SurfaceSnapshot.self, from: Data("corrupt".utf8))) == nil)
        print("NativeSurfaceModelChecks passed: data/privacy/expiry/command/payload assertions and twelve widget route round trips.")
    }
}
