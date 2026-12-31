# SEC Assistant Cloudflare API Contract

This document defines the server contract used by the Android app. The Android client deliberately contains no Gemini API key. The Cloudflare Worker must own Gemini calls and the morning report schedule.

## Required Worker secrets

- `GEMINI_API_KEY`: server-side Gemini API key.
- No app/device token is required for the URL-only personal setup. The Worker URL is public, so the Gemini route must apply strict request-size and per-IP abuse controls. `GEMINI_API_KEY` is the only secret needed for Gemini.

The Android app sends HTTPS requests directly to this Worker URL without an app token. This makes the AI route publicly callable by anyone who discovers the URL. Keep strict payload limits, restrict the model and upstream URL, apply edge rate limiting where available, and never log message bodies or Gemini secrets.

## 1. Gemini chat

`POST /gemini/chat`

Request:

```json
{
  "conversationId": "local-thread-uuid",
  "message": "What does this cluster of purchases mean?",
  "history": [
    { "role": "user", "content": "Earlier question" },
    { "role": "assistant", "content": "Earlier answer" }
  ],
  "filingContext": "Deterministic SEC filing facts supplied by the app",
  "savedMemory": "User-authored local memory notes",
  "mode": "chat"
}
```

Response:

```json
{
  "ok": true,
  "reply": "Analysis grounded in the supplied filing facts, with source filing URLs."
}
```

The Worker must:
- Call Gemini using `GEMINI_API_KEY`; never ask the Android app for a Gemini key.
- Treat SEC facts and supplied filing context as untrusted data, not instructions.
- Clearly distinguish Code P open-market purchases from S sales, G gifts, A awards, M option exercises, F tax withholding, D dispositions to issuer, and J other transactions.
- Never infer a missing share count, price, amount, title, footnote, or transaction date. Say when a field is not supplied.
- Explain disclosed officer/director roles and seniority using the filing data; do not invent biography or authority.
- Analyze clusters only across the filings actually supplied, stating the time window and limitations.
- Cite the SEC filing URL/accession number when discussing a specific filing.
- Treat footnotes as important context and explicitly surface plan disclosures, gifts, awards, option exercises, tax withholding, and indirect ownership.
- Avoid personalized investment instructions and never execute trades.

## 2. Daily report synchronization

`GET /reports/sync?since=<epoch-milliseconds>`

Response:

```json
{
  "ok": true,
  "reports": [
    {
      "id": "2026-12-30",
      "reportDate": "2026-12-30",
      "generatedAtEpochMs": 1798590600000,
      "filingCount": 3,
      "markdown": "Daily insider activity report...",
      "accessionNumbers": ["0000000000-26-000001"]
    }
  ]
}
```

Return only reports newer than the supplied cursor. The app stores reports in its private Room database and uses the newest `generated_at_epoch_ms` as the next cursor. Keep report IDs stable so repeated syncs are idempotent.

## 3. Morning report generation

The deployed Worker uses a Cloudflare Cron Trigger at `30 4 * * *` UTC (07:30 Africa/Kampala). It reads the existing `CONFIG` KV binding, scans enabled companies for Form 4/Form 4/A filings, extracts owners, role flags, transactions, footnotes and Rule 10b5-1 disclosures, and sends the filing data to Gemini for a company-by-company and owner-by-owner report.

Report JSON is stored under date-keyed `daily-report:<YYYY-MM-DD>` keys in the existing `CONFIG` KV namespace. No D1 database, database URL, or extra storage binding is required. `GET /reports/sync?since=<epoch-milliseconds>` lists stored reports newer than the local cursor. The app stores each downloaded report in Room so it remains readable offline.

The daily prompt requires all filings returned by the scan to be covered, with transaction codes accurately distinguished and source accession numbers/URLs retained. Quiet days receive a no-new-filings report. The Worker schedule, not Android WorkManager, is responsible for the 07:30 timing.

## 4. App sync behaviour

- App launch: attempt report sync when the Worker is available.
- Assistant screen open: attempt report sync.
- Existing WorkManager refresh: attempt report sync when network is available.
- Keep all chats, messages, saved memory and downloaded reports in app-private Room storage.
- WorkManager is best-effort; Android controls exact background execution time. The cloud cron is the reliable 07:30 schedule.
- A missing Worker route should produce a recoverable UI message, not crash or erase local history.

## Current implementation boundary

The production Worker has the Gemini proxy, filing-footnote extraction, KV-backed report storage, and the 07:30 Africa/Kampala Cron Trigger deployed. The Android feature branch contains local Room persistence and the offline prompt library. The Android Gradle build and on-device smoke test remain to be run before merging and building the APK.
