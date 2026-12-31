# Nathan Terminal — SEC Insider Monitor (Android)

Native Kotlin + Jetpack Compose Android app for monitoring public SEC Form 4 and Form 4/A insider ownership filings served by the Cloudflare Worker API.

## Architecture

- **`data/remote`**: Retrofit + OkHttp + Moshi (`SecMonitorApiService`, `SecMonitorDtos`, `NetworkClient`) consuming HTTPS GET endpoints `/health`, `/config`, `/filings?days=N`, and `/filings/{ticker}?days=N` with defensive nullable parsing and retry logic.
- **`data/local`**: Room database (`SecMonitorDatabase`, `SecMonitorDao`, `Entities`) persisting filings keyed by `accessionNumber`, reporting owners, deduplicated transactions (deterministic composite IDs), cached remote company configs, and parse issues.
- **`domain/model`**: Typed domain models, transaction classification (`P`, `S`, `G`, `A`, `M`, `F`, `D`, `J`, unknown), role tier classification (Tier 1 C-Suite/Chair, Tier 2 Senior Executives, Tier 3 Directors/10% Owners), insider grouping, and decimal-safe USD/date formatting.
- **`data/repository` & `settings`**: `SecMonitorRepository` executing the single-flight 16-step refresh sequence, `MonitorPreferencesRepository` (DataStore Preferences), and `PlaceholderAiAnalysisRepository` behind `AiAnalysisRepository`.
- **`worker` & `notifications`**: `RefreshWorker` (WorkManager periodic sync with network constraints and exponential backoff) and `FilingNotificationManager` (`SEC Insider Filings` channel, baseline protection, per-accession notification deduplication).
- **`ui`**: Dark-first Material 3 terminal screens (`OverviewScreen`, `InsidersScreen`, `PersonDetailScreen`, `FilingsScreen`, `FilingDetailScreen`, `SettingsScreen`) with adaptive `NavigationBar` / `NavigationRail` layout.

## Changing the API Base URL for Development

The API base URL is defined via `BuildConfig.API_BASE_URL` in `app/build.gradle.kts`:

```kotlin
buildConfigField(
  "String",
  "API_BASE_URL",
  "\"https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/\"",
)
```

To point the app at a staging or development Worker, update that `buildConfigField` string (must use `https://` and end with `/`) and rebuild.

## Running & Testing

Run local JVM and Robolectric unit tests:

```bash
./gradlew :app:testDebugUnitTest
```

Build the debug APK:

```bash
./gradlew :app:assembleDebug
```


## SEC Intelligence Assistant

The AI tab adds separate persistent conversations, user-managed local memory, and a daily report inbox. Assistant threads, messages, saved memory and downloaded reports live in a separate app-private Room database (`sec_assistant_private.db`), so clearing the SEC filing cache does not erase chat history.

The app sends recent conversation turns and locally cached filing facts to the Cloudflare Worker. The Gemini key stays server-side. A personal device token is entered once and encrypted with Android Keystore; it is not stored in source code or BuildConfig.

The app checks for daily reports on launch, when the AI tab opens, and during network-constrained WorkManager refresh. Android background execution is best-effort; the 07:30 Kampala schedule belongs to Cloudflare Cron.

**Backend deployment is still required:** implement the authenticated `POST /gemini/chat` and `GET /reports/sync?since=<epoch-ms>` routes, Cloudflare D1 report storage, the `30 4 * * *` UTC cron, and filing footnote extraction in the existing SEC Worker. Configure Worker secrets `GEMINI_API_KEY` and `SEC_APP_DEVICE_TOKEN`. See [the complete Worker API contract](docs/assistant-cloudflare-api-contract.md).

The feature branch is intentionally separate from `main` until a Gradle build and app smoke test can be run.
