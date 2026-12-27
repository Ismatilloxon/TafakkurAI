---
name: app-store-submission
description: Prepares a mobile app for Apple App Store and Google Play submission — audits the project for readiness, drafts store metadata within the current field limits, checks screenshots against the live specification pages, and works through privacy declarations, account deletion, review notes, signing and a pre-submission checklist. Uploads or submits nothing without asking. Use when readying an app for store review, preparing a TestFlight or Play testing release, or responding to a store rejection.
---
# App Store Submission Preparation

Prepare the metadata, assets, configuration and compliance answers an app needs for App Store and Google Play review, and report honestly what is ready and what is not.

Ground rules:

- **Nothing leaves the machine without an explicit yes.** Building in the cloud, uploading a binary, creating credentials, submitting for review, and changing anything in App Store Connect or Play Console each need the user's go-ahead for that specific action. Preparing files locally does not.
- **Do not promise approval or a review time.** Review is done by people at Apple and Google, and their rules change. This skill lowers the risk of rejection; it cannot remove it.
- **The live page wins.** Both stores change screenshot sizes, SDK and API-level requirements, and policy wording several times a year. Where this skill names an official page, read it during the run and use what it says, even if it contradicts a number here. If you cannot reach a page, say so and ask the user to open it, rather than filling in a value from memory.
- **Do not invent facts about the app.** Privacy answers, age-rating answers and export-compliance answers are legal declarations. Derive them from the code and the user's answers, and mark anything you could not confirm.

## Step 1 — Audit the Project for Readiness

Detect the stack first (Expo `app.json` / `app.config.*` and `eas.json`, bare React Native, a native Xcode project, a native Gradle project, Flutter) and check the equivalents of the items below. Report findings; do not fix them yet.

1. **Identifiers** — the iOS bundle identifier and the Android application ID are set, in reverse-domain format. Apple does not allow the bundle ID to change after a build is uploaded.
2. **Versions** — the user-facing version and the build number are set. On Android, `versionCode` must be higher than any value already uploaded; Google Play rejects a reused one. On iOS, each upload needs a build number not used before for that version.
3. **Debug leftovers** — Grep shipping code for unguarded logging, test API keys, staging endpoints and placeholder text. Placeholder content is a rejection reason under App Review Guideline 2.1.
4. **Plain HTTP** — Grep for `http://` endpoints. iOS App Transport Security blocks them by default, and Android blocks cleartext traffic by default for apps targeting API level 28 or higher.
5. **Icons** — the App Store icon is present in the app icon asset (archive validation fails without it; sizes are in Apple's Human Interface Guidelines under App icons). The Google Play listing icon is a separate upload: 512 × 512 px, 32-bit PNG, at most 1024 KB.
6. **Build requirements** — read the two pages below and compare with the project. Do not rely on remembered values; both move every year.
   - Apple, "Upcoming requirements" (`developer.apple.com/news/upcoming-requirements/`): the minimum Xcode and SDK version accepted for upload, and the minimum deployment target.
   - Google, "Meet Google Play's target API level requirement" (`developer.android.com/google/play/requirements/target-sdk`): the minimum `targetSdkVersion` for new apps and updates. It differs for Wear OS, Android TV and other form factors.
7. **Android format** — new apps on Google Play must be published as an Android App Bundle (`.aab`), not an APK.
8. **Permissions** — list every permission the app requests on each platform and the feature that needs it. Flag any with no feature behind it.

## Step 2 — Prepare Apple App Store Metadata

Limits below are from App Store Connect Help ("App information" and "Platform version information"). App Store Connect enforces them when you save.

| Field | Constraints |
|-------|------------|
| Name | 2 to 30 characters. Guideline 2.3.7 asks for a unique name with no prices or other apps' names. |
| Subtitle | 30 characters max. |
| Keywords | 100 bytes, not characters, so non-Latin text and accented letters use the budget faster. Each keyword longer than two characters. Do not repeat the app or company name, and do not use other apps' or companies' names. |
| Description | 4000 characters max. Plain text; HTML is not supported. Required. Lead with the strongest sentence, since the rest is collapsed. |
| Promotional Text | 170 characters max. Can be changed without submitting a new version. |
| What's New | 4000 characters max. Not available for the first version; required for every later one. |
| Support URL | Required. Must lead to real contact information. |
| Marketing URL | Optional. |
| Privacy Policy URL | Required for iOS and macOS apps. Guideline 5.1.1(i) also requires the policy to be reachable inside the app. |
| Copyright | Required. Year and rights holder; the symbol is added automatically. |
| Category | Primary, plus an optional secondary. |
| Age Rating | Required. Set by answering the age-rating questionnaire in App Store Connect; answer from what the app actually contains. |

Count bytes for the keyword field, not characters: `printf '%s' "$KEYWORDS" | wc -c`.

**Screenshots — read the specification first.** Before producing or checking any screenshot, read "Screenshot specifications" in App Store Connect Help (`developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications/`). Take from it, on the day:

- which iPhone display class is required, and the exact pixel sizes it accepts in portrait and landscape
- whether the 13-inch iPad set is required (it is when the app runs on iPad)
- any display class with a dated upcoming requirement — Apple adds device classes and announces the date in advance on this page
- the sets required for other platforms the app ships on (Mac, Apple TV, Apple Vision Pro, Apple Watch)

Then check the files against it. What has stayed stable on that page:

- At least one screenshot is required, and up to 10 per device size and localization.
- Formats are `.jpeg`, `.jpg` or `.png`, with no alpha channel or transparency.
- If the UI is the same across sizes, only the highest required resolution is needed; App Store Connect scales it down for smaller devices.
- Dimensions must match an accepted size exactly. Check with `sips -g pixelWidth -g pixelHeight <file>` on macOS or `file <file>` elsewhere.

Guideline 2.3.3: screenshots must show the app in use, not only title art, a login page or a splash screen. Depending on orientation, the first one to three appear in search results, so put the core experience there.

**App previews** are optional: up to three per device size and localization, 15 to 30 seconds, 500 MB max, in the resolutions listed on the "App preview specifications" page. Read that page before recording.

## Step 3 — Prepare Google Play Store Metadata

This skill deliberately hardcodes no character limits or image dimensions for the Play listing. Read them at run time from the pages named here; Play Console also shows a live counter on each text field and rejects images that do not fit.

| Item | Where to get the current rule |
|-------|------------|
| App name, short description, full description | Play Console Help, "Create and set up your app" and the store listing page. Draft to the limit shown beside each field. |
| Feature graphic, phone and tablet screenshots, promo video | Play Console Help, "Add preview assets to showcase your app". Take the required dimensions, aspect ratios, formats and minimum and maximum counts from it. |
| App icon | 512 × 512 px, 32-bit PNG, at most 1024 KB (Google Play icon design specifications). |
| Target API level | `developer.android.com/google/play/requirements/target-sdk`, as in Step 1. |

**Data safety form**: every data type the app collects or shares must be declared in Play Console, including data collected by third-party SDKs — Google states the developer is responsible for those too. Build the answers from the Step 1 permission list plus each SDK's own data disclosure, then have the user confirm them. The form must agree with the privacy policy and with the Apple privacy answers in Step 4.

**Content rating**: complete the rating questionnaire in Play Console. Answer from what the app contains.

**Account deletion**: if the app lets users create an account, read Google Play's current account-deletion requirement in Play Console Help (User Data policy) and confirm the app and listing meet it.

**Testing requirement before production**: Google requires some newly created personal developer accounts to run a closed test with a minimum number of testers for a minimum period before they can apply for production access. Read "App testing requirements for new personal developer accounts" in Play Console Help for the current numbers and whether the account is affected, and plan the release date around it.

## Step 4 — Privacy Policy and Privacy Declarations

**Privacy policy.** Draft one from what the app does, not from a template's assumptions. Guideline 5.1.1(i) requires it to say:

1. What data the app collects, how, and every use of it
2. Which third parties receive data (analytics, crash reporting, advertising, AI services), with confirmation that they give the same protection
3. Retention and deletion policy, and how a user can revoke consent or request deletion
4. Contact details
5. Children's data handling, if the app is directed at children

Host it as a plain public web page. It is a legal document: tell the user to have it reviewed, and do not present a generated draft as compliant.

**Apple privacy details ("nutrition labels").** In App Store Connect the developer declares each data type collected, whether it is linked to the user, and whether it is used for tracking. This covers data collected by third-party SDKs as well as the app's own code. Read "App privacy details on the App Store" (`developer.apple.com/app-store/app-privacy-details/`) for the data-type definitions and the narrow conditions under which disclosure is optional.

**Privacy manifest and required-reason APIs.** Uploads must declare an approved reason for each "required reason" API the app or its SDKs use (`UserDefaults` and file timestamps are common ones), in `PrivacyInfo.xcprivacy`. SDKs on Apple's "SDKs that require a privacy manifest and signature" list must ship their own manifest. Check that page against the dependency list and update any listed SDK that predates its manifest.

**Tracking.** If the app tracks users across other companies' apps and sites, it must ask through App Tracking Transparency first (Guideline 5.1.2(i)).

**Account deletion (Apple).** Guideline 5.1.1(v): an app that supports account creation must let people start deleting their account inside the app. Deactivation alone is not enough, and outside regulated industries the flow may not require a phone call or an email. Apps using Sign in with Apple should revoke the user's tokens on deletion. Find the deletion flow in the code and report whether it exists.

**Export compliance.** Apple asks about encryption use with each submission. If the user determines that no documentation is required, setting `ITSAppUsesNonExemptEncryption` in `Info.plist` avoids answering each time. The determination is the developer's legal responsibility; lay out the question and let the user answer it.

## Step 5 — Handle Common App Review Rejections

Guideline numbers refer to Apple's App Review Guidelines (`developer.apple.com/app-store/review/guidelines/`). Read the current text of any guideline before quoting it to the user. Check these proactively:

**2.1 — App Completeness.** Crashes, placeholder content, broken links, or a back end that is switched off during review. Apple reports this as the most common cause of unresolved issues. Test a release build on a physical device, and provide a working demo account if the app has a login.

**2.3 — Accurate Metadata.** Screenshots that do not show the app in use (2.3.3), names or keywords stuffed with other apps' names or prices (2.3.7), and references to other mobile platforms in the app or its metadata (2.3.10).

**3.1.1 — In-App Purchase.** Unlocking features or digital content inside the app (subscriptions, premium tiers, in-game currency, full-version unlocks) must use in-app purchase. Physical goods and services consumed outside the app fall under different rules. The rules on linking to other purchase methods differ by storefront and have changed several times, so read 3.1.1(a) and 3.1.3 as they stand today before advising, and do not quote a commission rate from memory. Google Play has its own Payments policy; read it for the Android build.

**4.3 — Spam.** Several bundle IDs of the same app, or an app indistinguishable from what is already widely available in a saturated category.

**4.8 — Login Services.** An app that uses a third-party or social login for its primary account must also offer an equivalent login option that meets the privacy conditions in this guideline. Read the listed exceptions.

**5.1.1 — Data Collection and Storage.** A missing in-app privacy policy link, no account deletion, forcing a login when the app has no significant account-based features, or vague permission purpose strings. Every iOS permission needs a purpose string that says what the data is used for:

```xml
<key>NSCameraUsageDescription</key>
<string>Take a photo to use as your profile picture.</string>
<key>NSLocationWhenInUseUsageDescription</key>
<string>Show restaurants near your current location.</string>
<key>NSPhotoLibraryUsageDescription</key>
<string>Choose photos to attach to your posts.</string>
```

In an Expo project these go under `ios.infoPlist` in the app config. A string such as "This app needs camera access" does not explain the use and risks rejection.

## Step 6 — Prepare Review Notes and Demo Credentials

Write App Review notes (4000 bytes max) covering:

1. How to sign in — a demo account that will not expire, or how to use the app without one. Username and password go in the dedicated sign-in fields; extra accounts go in the notes.
2. Hardware or resources needed to exercise the app (a paired device, a sample QR code)
3. Any feature that could look like a guideline violation, and why it is not
4. Steps to reach non-obvious functionality
5. A contact name, email and phone number in international format

Ask the user for real demo credentials. Never invent them, and never write real ones into a file that is committed. Example:

```
Sign-in: use the demo account in the sign-in fields above. It has sample
data and does not expire.

To test the main feature:
1. Sign in.
2. Tap "Create" in the tab bar and choose any template.
3. Content is generated on our server, so a network connection is needed.

Location permission is requested only on the Map tab, to show nearby
events. The app works fully without it.
```

Google Play has an equivalent: if parts of the app sit behind a login, provide access instructions in Play Console's App access section.

## Step 7 — Configure Build and Signing

Explain the commands and run them only when the user says to. A cloud build uploads the project source to the build service, may create signing credentials in the developer account, and can use paid build minutes.

### EAS Build (Expo)

```bash
eas build --platform ios --profile production
eas build --platform android --profile production
```

EAS can generate and store the iOS distribution certificate and provisioning profile, and the Android keystore, or use ones you provide. Inspect or change them with `eas credentials`. For other stacks, use the project's own archive and bundle commands (Xcode archive, `./gradlew bundleRelease`).

### App Signing

- **iOS**: prefer automatic signing through Xcode or the build service.
- **Android**: with Play App Signing, Google holds the app signing key and you sign uploads with a separate upload key. If the upload key is lost or compromised, you can request a reset in Play Console. Back up any keystore you manage yourself, and never commit keystores, `.p8` or `.p12` files, or service account JSON.

## Step 8 — Submit

Stop here and confirm with the user before uploading anything. State exactly what the command will do and to which account.

### EAS Submit (Expo)

```bash
eas submit --platform ios
eas submit --platform android
```

- **iOS**: uploads the selected build to App Store Connect, where it appears in TestFlight after processing. It does not submit the app for App Review; that is a separate action in App Store Connect, taken by the user once metadata, screenshots and privacy answers are complete.
- **Android**: needs a Google service account key and an app that already exists in Play Console. By default it creates a release on the internal testing track. Promoting to production is a separate step in Play Console, available once the store listing and setup tasks are complete.

### Test before production

- **TestFlight**: internal testers are members of the App Store Connect team (up to 100). External testers (up to 10,000) can be invited after the first build of a version passes TestFlight App Review.
- **Google Play**: use the internal testing track first, then closed testing where the account requires it (Step 3).

### Pre-submission checklist

Mark each item verified (you checked it), failed, or manual (the user must confirm it in the store console). Do not tick anything you did not check.

- [ ] Build meets the current Xcode/SDK and target API level requirements (Step 1)
- [ ] Version and build number incremented
- [ ] App icons present for both stores
- [ ] Every requested permission has a specific purpose string
- [ ] Screenshots match the sizes on today's specification pages, for every required device class
- [ ] Privacy policy URL is live, and linked inside the app
- [ ] Apple privacy details and Google Data safety form completed and consistent with each other
- [ ] Privacy manifest present; required-reason APIs declared
- [ ] Account deletion available in the app, if accounts can be created
- [ ] Age rating (Apple) and content rating (Google) questionnaires completed
- [ ] Export compliance answered
- [ ] Review notes and a working demo account provided, if login is required
- [ ] No debug code, test keys or placeholder content
- [ ] Release build tested through TestFlight and a Play testing track

## Step 9 — Post-Submission

- **Review time**: do not quote a figure. Apple publishes its typical turnaround on its App Review page (`developer.apple.com/distribute/app-review/`) and Google states its current guidance in Play Console; both can take longer for new apps or complex cases. Advise the user to leave margin before any launch date.
- **Expedited review (Apple)**: can be requested for a critical bug fix or a time-bound event. Apple asks developers to use it only when truly needed.
- **Release control**: choose manual release, automatic release, or a scheduled date in App Store Connect. A released build cannot be recalled; a phased release can be paused.
- **If rejected**: read the cited guideline and the reviewer's message in full. Fix the cited issue, or reply in App Store Connect if the reviewer misunderstood the app; an appeal is available if you disagree with the outcome. Avoid unrelated changes in the resubmission. For Google Play, read the policy named in the rejection email, fix, and resubmit or appeal through Play Console.

Finish with a short report: what is ready, what failed, what the user must do by hand in each console, and which official pages could not be reached during this run.