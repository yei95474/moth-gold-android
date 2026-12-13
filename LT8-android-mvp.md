# SaBai Android MVP verification

13 December 2026 · LT8 Procedure 5 Step 12 · Business logic v1.1

The source in this checkout expands the earlier guest-search build. The previous signed 1.0.0 bundle still represents the older implementation. The new installable artifact is a debug APK built with the default HTTPS production origin. No release, database change in production, staff assignment or policy approval was made.

## Screen and contract inventory

Paths below are relative to the web proxy /api. Android never holds the service-role key.

| Scope | Screens and actions | Contract and verification |
| --- | --- | --- |
| Discovery | Offers, keyword and category chips, newest-first paging, byline, pilot, price or quote, photo, public policies and website links | offers, offers/{id}/photo, policies/{type}. Guest UI tests cover empty, matching, overlong, malformed, unauthorized, slow, rotation and offline retry. The database test filters by category. |
| Account | Browser Google sign-in with PKCE, role-specific navigation, profile, agreements, safety and sign-out | auth/contributor, sync/account, sync/staff_role_assignment, sync/setting, sync/moderation_action, policies/{id}/accept. Scoped reads establish the role. The backend checks every write. Sessions stay in memory. Expired tokens require sign-in again. |
| Listings | My listings, goods and services, price or quote, optional JPEG after posting, title and description edits, closure, availability confirmation on renewal | offers/batch, requests/batch, sync/offer, sync/request, offers/{id}/renew and /photo. The server controls expiry and ownership. Duplicate renewals and cross-owner changes were denied. |
| Requests | Browse, publish, close, link own active offer, view replies and unavailable links | requests, requests/{id}/replies, actions/replies/{id}. A completed goods exchange made the linked offer unavailable. |
| Inbox | Threads, unread and pending counts, explicit mark-read, private text, exchanges, confirmations, ratings and reviews | actions/inbox/{id}, offers/{id}/conversation, conversations/{id}/messages and /exchanges, messages/{id}/read, exchanges/{id}/confirm, /cancel and /review, members/{id}/reviews and scoped sync. Tested a locked review after one confirmation, simultaneous confirmations, duplicate review preservation, service availability and goods closure. |
| Safety | Report content or accounts, block and unblock, claim, evidence, decisions, suspension and reinstatement | actions/{operation}/{id}, sync/report, sync/account_block, sync/moderation_action. The private message was inaccessible to a third account. Evidence required a claim. Blocking cancelled the pending exchange. |
| Pilot | Category status and name, listing duration, community rules, support queue and deletion decisions | actions/category, expiry, publish, deletion and process with target UUIDs. A new policy blocked further posting. Skipped verification was denied. Completed deletion revoked access. |
| Operations | Verified members, staff roles, support owner, backup schedule, run status and recovery checklist | actions/role, support and backup with target UUIDs, sync/account and sync/backup_run. Actual jobs run in the operations console. The app records checks. See the specs repository Design/api/recovery.md. |

All screens share loading, refresh, access failure and retry states. After an ambiguous write, refresh before resubmitting. Conflict results prompt a reload. A saved write followed by an unsuccessful reload is distinguished from a rejected write. Device rotation retains screen state through the ViewModel. Use horizontal scrolling for additional actions and choices on a small screen.

## Evidence

- Oracle JDK 25.0.5.1, Gradle wrapper 9.7.1, minSdk 26, compileSdk and targetSdk 36. Both fixture and production-origin debug builds succeeded. 13 JVM tests passed. Lint reported 0 errors and 12 warnings, including skipped AndroidX UnsafeLifecycleWhenUsage and RepeatOnLifecycleWrongUsage checks due to a lint API mismatch.
- On both the API 26 phone and API 36 tablet emulators, GuestOfferSearchUiTest passed 4 tests, MarketJourneyTest passed 4 and DatabaseJourneyTest passed 1. The instrumented coverage combines UI assertions with direct Android client calls. It does not automate every button. Four-role navigation used injected synthetic sessions in the test APK only.
- The in-memory fixture exercised Flask routing and payloads. The second fixture used the Flask application and isolated PostgreSQL 16.16 migrated through v1.0.25. The local adapter translated PostgREST queries and ran under service_role. Account and marketplace transitions used the actual SQL functions. Local JPEG files replaced hosted object storage. Neither fixture verifies Google consent, Vercel routing or production writes.
- Restored a pg_dump snapshot into a separate empty database, copied the synthetic image, and matched all 53 exported INSERT rows and the JPEG SHA-256. The restored API returned the photo and active maker, and rejected the deleted account with HTTP 401. This exercise used disposable synthetic data.
- Resolved a conversation navigation crash, API 26 handling of offset timestamps, and immediate edit failures caused by small clock differences. The final guest and authenticated suites passed after the changes.
- Read-only live checks returned 200 with zero items for offers, 401 for unauthenticated contributor access and 404 for terms, community rules, privacy notice and support contact. The production-origin APK opened on both profiles and displayed the empty marketplace. The API 26 phone also showed the disabled Google provider message.

## Remaining verification

The production Supabase project must enable Google and allow the exact return URL ph.sabai.marketplace://auth/callback. The Google client must allow https://oqzdbnxdonznktlspfnv.supabase.co/auth/v1/callback. The owner must link verified accounts. Current approved policies and staff assignments are still pending. Repeat sign-in, policy acceptance and the two-member pilot flow after configuration. No physical phone appeared in adb devices during this run.

The public API accepts categoryUuid but omits a public category catalog and names. Guest filters use examples from already loaded offers. Contributors get the synchronized catalog. A public catalog or category name in the discovery response would enable complete named filters for guests. A listing photo can be checked on demand because discovery does not return a photo flag. A 404 displays the unavailable state.

## Reproduction

Use sibling Android, API and specs repositories. Install the API requirements into an isolated Python environment. Build from the Android checkout.

```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA/Android/Sdk"
.\gradlew.bat "-PsabaiApiOrigin=http://127.0.0.1:19781" :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest
python tools/market_fixture.py
```

In a second terminal run the following for each emulator, substituting its serial. Run the guest suite before the market suite. The guest runner installs both APKs and toggles only the test port for offline recovery.

```powershell
$adb = "$env:LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
$serial = "emulator-5554"
python tools/guest_offer_qc.py $serial
& $adb -s $serial shell am instrument -w -e class ph.sabai.marketplace.MarketJourneyTest ph.sabai.marketplace.test/androidx.test.runner.AndroidJUnitRunner
```

DatabaseJourneyTest requires a fresh private PostgreSQL cluster with a Unix socket in a private /tmp/sabai.* directory. Disable TCP listeners. Create the anon, authenticated and service_role roles, with BYPASSRLS for service_role. Apply Design/db-schema/v*.sql in numeric version order to a fresh template database, then clone to an empty-of-data android_qc database per run. Set PGHOST, PGPORT and PGDATABASE accordingly. Install psycopg 3 in the test environment and run python3 tools/postgres_fixture.py. Never point a fixture at a shared database.

```powershell
& $adb -s $serial reverse tcp:19781 tcp:19782
& $adb -s $serial shell am instrument -w -e class ph.sabai.marketplace.DatabaseJourneyTest ph.sabai.marketplace.test/androidx.test.runner.AndroidJUnitRunner
& $adb -s $serial reverse --remove tcp:19781
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

The last command restores the default production API origin. Stop the disposable servers after testing.
