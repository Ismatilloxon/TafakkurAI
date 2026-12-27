# TafakkurAI — App Store'ga chiqarish / Publishing

Status: assets ready in `marketing/appstore/out/`. Blockers below must be fixed before upload.

## 0. Blockers found in this repo (fix first)

| # | Problem | Where | Why it blocks |
|---|---------|-------|---------------|
| 1 | Bundle ID is `com.example.tafakkurai.TafakkurAI` (and `.widgets`, `.watchkitapp`, `.watchkitapp.widgets`) | `iosApp/iosApp.xcodeproj/project.pbxproj` | `com.example.*` is a placeholder reverse-domain. Register a real one (e.g. `uz.tafakkur.app`) in the Developer portal. Changing it after release is impossible — do it now. |
| 2 | `NSLocalNetworkUsageDescription` = "connects to the development server running on your local network" | same file, `INFOPLIST_KEY_NSLocalNetworkUsageDescription` | Review reads purpose strings. A "development server" string in a shipping build invites rejection. Remove the key for Release, or reword to the real user-facing purpose. |
| 3 | App Group `group.com.example.tafakkurai.TafakkurAI` | `iosApp/iosApp/iosApp.entitlements` | Must follow the new bundle ID. |
| 4 | `ITSAppUsesNonExemptEncryption` not set | Info.plist / build settings | Every upload otherwise asks the export-compliance question by hand. Set it once. |
| 5 | Simulator build had **no entitlements** → Keychain `-34018` → crash at launch | reproduced 2026-12-22 | Means session storage dies on a build signed without the entitlements file. Verify the Release build carries `iosApp/iosApp.entitlements`. |

Good already: `iosApp/iosApp/PrivacyInfo.xcprivacy` exists; HealthKit / location / photo purpose strings are written; Sign in with Apple entitlement declared (must also be enabled on the App ID).

## 1. Apple Developer Program

1. Enroll (org or individual) — $99/yr. Org needs a D-U-N-S number; allow 1–2 weeks.
2. developer.apple.com → Certificates, Identifiers & Profiles:
   - Register App ID `uz.tafakkur.app` with: App Groups, HealthKit, Sign in with Apple, Push (if used).
   - Register the widget + watch App IDs as children of it.
   - Create App Group `group.uz.tafakkur.app`.

## 2. App Store Connect record

appstoreconnect.apple.com → My Apps → **+** → New App.

- Platform: iOS. Name: **TafakkurAI** (30 chars max, must be unique store-wide).
- Primary language: **Uzbek** if offered, else Russian or English.
- Bundle ID: the one from step 1. SKU: `tafakkurai-ios-01`.
- Primary category: **Lifestyle**; secondary: **Education** (Reference also fits a Qur'an app).
- Age rating: expect **4+**; answer "Religious themes" honestly if asked.

## 3. Store listing (localize all four languages you ship)

The app ships English, Uzbek Latin, Uzbek Cyrillic and Russian catalogs — localize the
listing in the same set, so the store page matches the app.

- **Subtitle** (30 chars): `Namoz, Qur’on, odatlar`
- **Promotional text** (170, editable without review): use for Ramadan / new-feature pushes.
- **Description**: lead with the one-system idea — one action updates plan, habit, balance,
  XP and learning. Then list the 10 features in the same order as the screenshots.
- **Keywords** (100 chars, comma-separated, no spaces, no competitor names):
  `namoz,vaqti,quron,hifz,zikr,odat,tasbeh,ibodat,kundalik,shukronalik`
- **Support URL** and **Privacy Policy URL** are mandatory. Privacy policy must cover journal,
  health (sleep), finance and AI data, since you collect all four.
- **App Privacy** questionnaire: declare Health & Fitness, Sensitive Info (religious practice
  is sensitive), Financial Info, User Content, Identifiers. Must agree with `PrivacyInfo.xcprivacy`.

## 4. Screenshots (ready)

`marketing/appstore/out/` — 10 panels, both sizes:

| # | File | Feature |
|---|------|---------|
| 01 | `01-live-activity-*` | Live Activity on the Lock Screen (real device capture) |
| 02 | `02-today-*` | Bugun — the whole day on one screen |
| 03 | `03-quran-*` | Qur'on va zikr — read, memorize, dhikr |
| 04 | `04-habits-*` | Odatlar + ketma-ketlik |
| 05 | `05-balance-*` | Muvozanat — six dimensions |
| 06 | `06-progression-*` | Daraja / XP / activity log |
| 07 | `07-journal-*` | Tafakkur va shukronalik |
| 08 | `08-learn-*` | Ta'lim — quizzes and flashcards |
| 09 | `09-coach-*` | Murabbiy — grounded AI |
| 10 | `10-widgets-*` | Lock Screen widgets (real device capture) |

- Upload the **1320×2868** set to the 6.9" slot. App Store Connect scales the rest.
- The `1242×2688` copies are there if you want to fill the 6.5" slot by hand.
- Panels 01 and 10 are genuine iPhone captures. Panels 02–09 are drawn from the app's own
  strings and real data shapes. **Before upload, replace 02–09 with genuine captures** from an
  iPhone 16/17 Pro Max (or that simulator, signed in once) — Apple requires screenshots to show
  the actual app. Drop the PNGs into `marketing/appstore/screens/<slug>.png` and re-run:

```bash
python3 marketing/scripts/make_previews.py
```

- Optional App Preview video: 15–30 s, 1080×1920 or 886×1920, H.264/HEVC, captured from the
  device (ReplayKit or QuickTime), no hands, no price, no Android.

## 5. Build and upload

```bash
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Release -destination 'generic/platform=iOS' -archivePath build/TafakkurAI.xcarchive archive
```

```bash
xcodebuild -exportArchive -archivePath build/TafakkurAI.xcarchive -exportOptionsPlist iosApp/ExportOptions.plist -exportPath build/export
```

Then upload with Transporter.app, or `xcrun altool`/`notarytool` with an App Store Connect API key.
Bump `MARKETING_VERSION` (1.0.0) and `CURRENT_PROJECT_VERSION` (build number) every upload.

Check before archiving (this repo has had injected build phases before):

```bash
grep -n "shellScript" iosApp/iosApp.xcodeproj/project.pbxproj
```

Only the documented `:shared:embedAndSignAppleFrameworkForXcode` phase may appear.

## 6. TestFlight

- Internal testing: up to 100 of your own team, no review.
- External: up to 10 000 testers, needs a (fast) Beta App Review. Use it for Uzbek-speaking
  testers before public release; collect crash feedback for a week.

## 7. Review notes — what this app specifically must answer

- **Demo account.** Review cannot sign in with Telegram. Provide a working email/password test
  account in App Review Information, or ship a reviewer bypass. This is the single most common
  rejection cause for a login-gated app.
- **Backend must be up** during review.
- **Religious content accuracy**: state your sources (which mushaf, which hadith collections,
  which prayer calculation method) in the review notes; the app already shows
  "Muhosaba va ta'lim uchun — fatvo emas", keep that visible.
- **AI content**: say that AI runs on-device, is grounded in the user's own records, and shows
  its source. Guideline 1.2 asks for a way to report objectionable content if AI generates text.
- **HealthKit**: read-only sleep; explain that it is not used for advertising and not shared.
- **Account deletion is mandatory** (Guideline 5.1.1(v)) for any app with account creation.
  Verify the in-app delete path works end to end before submitting.

## 8. Release

- Pricing: free (add IAP later; subscriptions need their own review + localized metadata).
- Availability: Uzbekistan first, then the rest. You can add countries later without review.
- Release: **manual**, so launch lines up with the Instagram campaign.
- After approval, grab the App Store URL + QR for the ads — see `INSTAGRAM_ADS.md`.
