# Nathan Terminal: SEC Insider Monitor

## Master Build Prompt for Google AI Studio (Android App)

**Document purpose:** This is the complete implementation brief for the
first Android version of the SEC Insider Monitor module. Paste the
prompt in this document into Google AI Studio when creating the Android
app.

**Scope boundary:** Build only the SEC insider-filings monitoring
experience described here. Do not build the trading ledger, FiveSocket
integration, trade execution, portfolio management, or other Nathan
Terminal modules yet.

------------------------------------------------------------------------

# PART A --- MASTER PROMPT FOR THE APP-BUILDING AGENT

You are a senior Android engineer, Kotlin architect, product designer,
and API integration engineer. Build a polished, reliable, native Android
application module called **Nathan Terminal --- SEC Insider Monitor**.

The app monitors public SEC Form 4 insider ownership filings for a
remotely configurable list of companies. It retrieves filings from a
Cloudflare Worker API, identifies the reporting people and their roles,
extracts their transactions, prioritises senior company insiders, stores
filing history locally, and sends Android notifications for newly
discovered filings.

The result must be a working Android application, not a mock-up or
static prototype. Implement the networking, parsing of API responses,
local persistence, background refresh, notification handling, settings,
loading/error states, and user interface.

## 1. Product objective

The app helps the user monitor disclosed insider transactions by
significant company insiders, particularly:

-   Chief Executive Officers (CEOs)
-   Chief Financial Officers (CFOs)
-   Chairmen and chairwomen
-   Presidents
-   Chief Operating Officers (COOs)
-   Other chief officers and senior executives
-   Company directors
-   Significant 10% beneficial owners, clearly distinguished from
    company executives

The app is not intended to display every employee or every person
associated with a company. Its main experience should surface the most
relevant senior people and their Form 4 activity.

The app must distinguish an actual open-market purchase from other
transaction types. A large gift, award, option exercise, tax
withholding, or sale must never be presented as an open-market purchase.

The app is for public-information research and monitoring only. It must
not place trades, connect to a brokerage, recommend that the user buy or
sell a security, or imply that a public filing proves that an insider
possessed material nonpublic information.

## 2. Backend and API configuration

### Production API base URL

Use this exact Cloudflare Workers URL:

`https://sec-insider-monitor-api.nathanscales-marketing.workers.dev`

The API is hosted on Cloudflare Workers. The editable monitoring
configuration is stored in a Cloudflare KV namespace and is read by the
Worker. The Android app must communicate with the Worker over HTTPS. Do
not connect the Android app directly to Cloudflare KV, the SEC, or
GitHub.

### API endpoints

Implement the following GET endpoints:

1.  Health:
    `GET https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/health`

2.  Live configuration:
    `GET https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/config`

3.  All monitored companies:
    `GET https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/filings?days=7`

4.  One monitored company:
    `GET https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/filings/NVDA?days=7`

Replace `NVDA` with `AAPL`, `TSM`, or `GLNG` as appropriate.

The `days` query parameter is the lookback period. The Worker clamps it
to a supported range. The default configured period is seven days. The
app should provide a user setting for lookback period, with sensible
choices such as 1, 3, 7, 14, and 30 days. Always send a valid integer.

### API usage rules

-   Use HTTPS only.
-   Use GET requests only. The API is read-only.
-   Do not attempt to write or update Cloudflare KV from the Android
    app.
-   Do not hardcode the company watchlist in the Android UI. Fetch
    `/config` so the live configuration controls which companies are
    monitored.
-   Do not hardcode insider names or transaction records.
-   Do not scrape SEC pages from the Android app. The Worker performs
    SEC retrieval and extraction.
-   Do not assume every filing has a successful parse.
-   Do not treat a successful HTTP response as proof that every filing
    was parsed.
-   Do not repeatedly fetch the same company's endpoint if the
    all-companies endpoint already supplies the required data for the
    current refresh.
-   Add reasonable network timeouts, retry handling, and user-visible
    error states.
-   Do not use Firebase or Supabase.
-   Do not add any API key or secret to the Android application.

### Current monitored companies

The current remote configuration includes:

  -----------------------------------------------------------------------
  Company                 Ticker                  CIK
  ----------------------- ----------------------- -----------------------
  Apple Inc.              AAPL                    0000320193

  NVIDIA Corporation      NVDA                    0001045810

  Taiwan Semiconductor    TSM                     0001046179
  Manufacturing Company                           
  Limited                                         

  Golar LNG Limited       GLNG                    0001207179
  -----------------------------------------------------------------------

These are initial values only. The app must always respect the live
`/config` response, including future changes to the company list and
each company's enabled state.

### Current configuration intent

The current configuration is designed to:

-   Monitor Form 4 and amended Form 4/A filings.
-   Use a seven-day lookback by default.
-   Retrieve up to ten recent filings per company for screening.
-   Prioritise transaction code `P`.
-   Track other transaction codes so that the user can understand the
    context.
-   Flag Rule 10b5-1 plan disclosures.
-   Mark purchases of at least USD 100,000 as large purchases for
    attention.

The app must not assume these values will remain unchanged. Read the
live configuration response.

## 3. What the Cloudflare Worker does

The Android app consumes the Worker API. The Worker is responsible for:

1.  Reading the current monitoring configuration from Cloudflare KV.
2.  Finding enabled companies.
3.  Requesting each company's SEC submissions data from `data.sec.gov`.
4.  Filtering recent Form 4 and Form 4/A submissions.
5.  Opening the SEC filing's primary document and, when needed, falling
    back to the complete SEC submission text.
6.  Extracting reporting-owner details and transaction tables from the
    filing XML.
7.  Extracting transaction code, date, share count, price per share,
    estimated value, acquired/disposed status, and direct/indirect
    ownership information.
8.  Assigning a seniority score to reporting people using disclosed
    roles and relationships.
9.  Returning priority filings and parsing warnings as JSON.

The Worker API base URL is the only backend URL the Android app needs
for this feature.

The app should show the original SEC filing link on each filing detail
screen so the user can open the source document in a browser. The API
provides `filingUrl`; prefer that exact URL. If the response includes
`sourceUrl`, show it as a secondary source link where useful.

## 4. Expected API response structure

The API returns JSON. Parse it into typed Kotlin data models. Never show
raw JSON to the user in the normal app interface.

### Health response example

``` json
{
  "ok": true,
  "service": "sec-insider-monitor-api",
  "version": 2,
  "timestamp": "2026-12-29T13:52:00.000Z"
}
```

Use this to verify that the backend is reachable. If health fails, show
a clear connection warning and allow retry.

### Configuration response example

``` json
{
  "version": 1,
  "updated_at": "2026-12-29",
  "monitoring": {
    "enabled": true,
    "filing_types": ["4", "4/A"],
    "lookback_days": 7,
    "max_filings_per_company": 10
  },
  "companies": [
    {
      "name": "Apple Inc.",
      "ticker": "AAPL",
      "cik": "0000320193",
      "enabled": true
    }
  ],
  "filters": {
    "priority_transaction_codes": ["P"],
    "track_other_codes": ["S", "G", "A", "M", "F", "D", "J"],
    "minimum_purchase_value_usd": 100000,
    "flag_10b5_1_plans": true
  }
}
```

This is an abbreviated example. The real response may contain all
configured companies. Parse the full object and preserve unknown
optional fields safely.

### Filings response example

The Worker returns an object broadly shaped like this:

``` json
{
  "ok": true,
  "apiVersion": 2,
  "checkedAt": "2026-12-29T13:52:00.000Z",
  "lookbackDays": 7,
  "companiesChecked": 4,
  "filingCount": 8,
  "priorityInsiderFilingCount": 5,
  "returnedPriorityFilings": 5,
  "excludedNonPriorityFilings": 3,
  "selectionNote": "Returns priority filings by senior officers, directors, 10% owners, or qualifying large purchasers.",
  "filings": [
    {
      "company": "NVIDIA Corporation",
      "ticker": "NVDA",
      "cik": "0001045810",
      "form": "4",
      "accessionNumber": "0001219888-26-000004",
      "filingDate": "2026-12-28",
      "reportDate": "2026-12-23",
      "ownerName": "Example Reporting Person",
      "officerTitle": "Chief Financial Officer",
      "owners": [
        {
          "name": "Example Reporting Person",
          "officerTitle": "Chief Financial Officer",
          "otherText": null,
          "isDirector": false,
          "isOfficer": true,
          "isTenPercentOwner": false,
          "isOther": false,
          "seniorityScore": 98
        }
      ],
      "priorityOwners": [],
      "seniorityScore": 98,
      "priorityInsider": true,
      "tenB5One": false,
      "filingUrl": "https://www.sec.gov/Archives/edgar/data/example",
      "sourceUrl": "https://www.sec.gov/Archives/edgar/data/example",
      "transactions": [
        {
          "security": "Common Stock",
          "transactionDate": "2026-12-23",
          "code": "P",
          "codeMeaning": "Open-market purchase",
          "shares": 25000,
          "pricePerShare": 42.5,
          "estimatedValueUsd": 1062500,
          "acquiredDisposed": "A",
          "ownershipNature": "D",
          "priorityPurchase": true
        }
      ],
      "parseStatus": "parsed"
    }
  ],
  "parseIssues": []
}
```

This is an illustrative shape, not a promise that the example values
exist in the live SEC data. Treat nullable fields as nullable. Arrays
can be empty. The Worker can return `parse_empty`, `document_error`, or
`company_error` statuses. The UI must handle these gracefully.

### Important field meanings

-   `ownerName`: first reporting owner name where available.
-   `officerTitle`: disclosed officer title, if any.
-   `owners`: reporting owners found in the filing.
-   `priorityOwners`: reporting owners who meet the Worker seniority
    threshold.
-   `seniorityScore`: internal prioritisation score. It is not a measure
    of investment quality.
-   `priorityInsider`: whether the filing meets the Worker priority
    threshold.
-   `tenB5One`: whether the filing XML indicates a Rule 10b5-1 plan.
-   `transactions`: extracted non-derivative and derivative
    transactions.
-   `code`: SEC transaction code.
-   `shares`: transaction share count.
-   `pricePerShare`: disclosed price per share, when present.
-   `estimatedValueUsd`: calculated shares multiplied by price per
    share, when both values are available. This is an estimate, not
    necessarily the total economic value of a complex transaction.
-   `acquiredDisposed`: `A` commonly means acquired and `D` commonly
    means disposed.
-   `ownershipNature`: direct or indirect ownership code, when
    disclosed.
-   `priorityPurchase`: Worker flag for a transaction code P meeting the
    configured minimum value.
-   `filingDate`: date the filing was submitted.
-   `reportDate`: date of the reportable event, when available.
-   `filingUrl`: original SEC filing document link.
-   `parseStatus`: extraction status.

Do not infer a role if the SEC filing does not disclose one. Display
"Role not specified in filing" rather than inventing a title.

## 5. Transaction classification rules

Implement clear labels and visual distinctions for these transaction
codes:

  -----------------------------------------------------------------------
  Code                    Display label           Treatment
  ----------------------- ----------------------- -----------------------
  P                       Open-market purchase    Primary purchase signal

  S                       Sale                    Show as a sale, never
                                                  as a purchase

  G                       Gift                    Show as a gift, not a
                                                  purchase

  A                       Award / grant           Show as
                                                  compensation-related
                                                  award

  M                       Option exercise         Show as option
                                                  exercise, not
                                                  automatically a market
                                                  purchase

  F                       Tax withholding /       Show as withholding or
                          payment                 tax-related disposition

  D                       Disposition to issuer   Show as disposition to
                                                  issuer

  J                       Other transaction       Show as other; require
                                                  source review

  Unknown                 Unclassified            Do not guess
                          transaction             
  -----------------------------------------------------------------------

Important: - A code `P` is the principal indicator of an open-market
purchase. - A code `G` with zero consideration is not a purchase. - An
option exercise (`M`) is not the same as an open-market purchase. - A
transaction with missing price or missing shares must not be assigned a
fabricated dollar value. - A purchase value should be displayed only
when the API supplies a valid `estimatedValueUsd`, or the app can safely
calculate it from both shares and price. - If `acquiredDisposed` is `D`,
do not label the transaction as an acquisition even if the code is
unfamiliar. - If the transaction code and acquired/disposed indicator
appear inconsistent, show "Needs source review" and link to the SEC
filing.

The app may highlight a qualifying P transaction at or above the
configured threshold, but it must not call that transaction a guaranteed
buy signal or investment recommendation.

## 6. Senior-person prioritisation and presentation

The app should prioritise the following roles:

**Tier 1 --- highest priority** - CEO / Chief Executive Officer - CFO /
Chief Financial Officer - Chairman / Chairwoman / Chairperson -
Executive Chairman

**Tier 2 --- senior executives** - President - COO / Chief Operating
Officer - Other Chief-level officers - General Counsel - Other clearly
senior executive officers

**Tier 3 --- governance and significant owners** - Directors - 10%
beneficial owners

Display the person's actual SEC-reported title. Do not replace a
disclosed title with a guessed title.

The Worker provides a seniority score. Use it for sorting and
prioritisation, but show a human-readable role badge rather than
exposing the score as if it were a financial metric.

The API is currently filing-based. It does not return a guaranteed
complete executive roster. A senior person appears only when a relevant
filing is found in the selected lookback period. Make this limitation
clear in a small informational note in the app.

If a filing has multiple reporting owners, display all owners in its
detail view. Do not assume the first owner is the only insider involved.
The list view can show the primary owner and a "+ N reporting owners"
indicator.

## 7. User experience and visual design

Create a polished, high-quality finance research app. It should feel
like a restrained professional terminal, not a generic social app.

### Visual direction

-   Dark-first interface.
-   Near-black / charcoal background.
-   High-contrast white and muted grey typography.
-   Use one restrained accent colour for priority purchase indicators.
-   Avoid excessive gradients, neon glows, decorative charts, emojis, or
    oversized illustrations.
-   Use clear spacing, compact information hierarchy, rounded but not
    excessively pill-shaped cards, and subtle dividers.
-   Typography should be highly readable on a phone.
-   Support smaller Android screens and font scaling.
-   Use native Material 3 components where appropriate, with custom
    styling for the terminal aesthetic.
-   Avoid a cluttered dashboard.

### Main navigation

Use a bottom navigation bar or similarly clear navigation with these
sections:

1.  **Overview**
2.  **Insiders**
3.  **Filings**
4.  **Settings**

Do not add Ledger, FiveSocket, trading, portfolio, broker, or execution
tabs.

### Screen 1 --- Overview

The overview screen should show:

-   App title: "SEC Insider Monitor"
-   Backend status: Connected / Connection issue
-   Last successful refresh time, shown in the user's local timezone
-   Number of companies currently enabled
-   Number of filings checked in the latest refresh
-   Number of priority insider filings
-   Number of qualifying open-market purchase transactions
-   A prominent "Refresh now" action
-   A concise "Latest activity" list

Do not make up metrics. If a metric is unavailable, show an em dash or
"Not available".

The overview must not imply that a filing is a purchase if its
transaction code is not P.

### Screen 2 --- Insiders

This is the people-focused screen.

Show a clean list of distinct reporting people from the retrieved
filings. Each person card should contain:

-   Person's name
-   Company name and ticker
-   Disclosed officer title, if available
-   Role category badge, such as CEO, CFO, Chairman, Executive,
    Director, or 10% Owner
-   Most recent filing date
-   Most recent report/transaction date if available
-   A compact summary of the person's latest transaction codes
-   A clear indicator if the person has a qualifying P purchase

If a person has multiple filings in the lookback window, group them
under one person card and show a count. Do not create five duplicate
cards for the same person just because they filed multiple forms.

Allow filtering by company, role tier, and transaction type.

Tapping a person opens a Person Detail screen showing their filings and
transactions.

### Screen 3 --- Filings

Show a chronological list of filings, with useful filters:

-   All
-   Purchases
-   Sales
-   Gifts
-   Awards
-   Option exercises
-   Other
-   Parsing issues

Each filing card should contain:

-   Company name and ticker
-   Reporting person's name
-   Disclosed title or "Role not specified in filing"
-   Form type (4 or 4/A)
-   Filing date
-   Report date, if present
-   Transaction summary
-   Transaction type badge
-   Estimated transaction value if available
-   Rule 10b5-1 plan badge if `tenB5One` is true
-   Parse warning indicator if the parse status is not `parsed`

A purchase card must explicitly say "Open-market purchase" and show code
P. Never use a generic "Insider bought" headline for a gift or award.

### Screen 4 --- Filing Detail

When the user taps a filing, show:

**Header** - Company - Ticker - Filing form and accession number -
Filing date - Report date

**Reporting people** - Name - SEC-reported title - Director status -
Officer status - 10% owner status - Other reporting relationship, if
disclosed

**Transactions** For each transaction, show: - Transaction type and
code - Security - Transaction date - Shares - Price per share -
Estimated value - Acquired or disposed status - Direct or indirect
ownership

**Additional disclosure** - Rule 10b5-1 plan indicator - Parse status -
Any parse warning

**Source** - A visible "Open SEC filing" action that opens `filingUrl`
in the browser or Android Custom Tab. - If `sourceUrl` is different,
optionally provide "Open source submission" as a second link.

Never silently omit an empty or failed transaction table. If no
transactions were extracted, state that the filing was retrieved but its
transaction data could not be extracted, and provide the SEC source
link.

### Screen 5 --- Settings

Include:

-   Monitoring enabled/disabled status from remote config.
-   List of remotely enabled companies and tickers.
-   Lookback period selector.
-   Background refresh frequency selector.
-   Notifications enabled/disabled.
-   A "Test connection" action.
-   A "Refresh now" action.
-   Last refresh result and last error.
-   App version.

The app must treat the company watchlist as remote configuration. Do not
implement a local company editor that suggests it can change Cloudflare
KV. If the user wants to change companies, explain that the live
configuration is managed on the backend.

## 8. Card design and readable information

The app must present information in a readable visual interface. Do not
display raw JSON, XML, Markdown tables, or developer-style data dumps in
normal use.

Example of a good purchase card:

**NVIDIA Corporation · NVDA**

**Example Person** Chief Financial Officer

`OPEN-MARKET PURCHASE`

**\$1,062,500 estimated value**

25,000 shares · \$42.50 per share

Transaction date: 23 Dec 2026\
Filed: 28 Dec 2026

\[View filing\]

Example of a gift card:

**NVIDIA Corporation · NVDA**

**Example Person** Director

`GIFT · CODE G`

35,000 shares · No consideration reported

Transaction date: 22 Dec 2026\
Filed: 28 Dec 2026

\[View filing\]

The above names and values are illustrative formatting examples only.
Populate actual cards from API responses.

### Value formatting

-   Format USD values as `$1,062,500`, `$675,000`, etc.
-   Use compact notation only where space is constrained, such as
    `$1.06M`.
-   Show full values in the detail screen.
-   Use locale-aware dates, but store and compare ISO dates.
-   Convert timestamps to the device timezone.
-   Do not display `null`, `undefined`, `NaN`, or raw enum values.
-   For missing data, use clear wording such as "Not disclosed" or "Not
    available".

## 9. Local architecture and persistence

Use native Android development with Kotlin.

Preferred stack: - Kotlin - Jetpack Compose - Material 3 - Retrofit +
OkHttp or Ktor for HTTP networking - Kotlinx Serialization or Moshi for
JSON parsing - Room for local database - WorkManager for periodic
background refresh - Android NotificationManager for notifications -
DataStore for user preferences

Do not use Firebase. Do not use Supabase. Do not require a paid backend
service.

Use a clean architecture separation:

-   `data/remote`: API service, DTOs, serializers
-   `data/local`: Room database, entities, DAOs
-   `data/repository`: repository implementation and refresh
    orchestration
-   `domain/model`: app-facing models
-   `domain/usecase`: refresh, filter, deduplicate, classify
-   `ui`: Compose screens, components, navigation
-   `worker`: WorkManager refresh worker
-   `notifications`: notification channels and notification builder
-   `settings`: DataStore preferences

The app should remain usable when the network is unavailable by showing
the last successfully saved filings and a visible stale-data indicator.

### Suggested Room entities

**FilingEntity** - accessionNumber: primary key - ticker - companyName -
form - filingDate - reportDate - ownerName - officerTitle -
seniorityScore - priorityInsider - tenB5One - filingUrl - sourceUrl -
parseStatus - rawJson (optional, for forward compatibility and
debugging)

**OwnerEntity** - id - accessionNumber (foreign key) - name -
officerTitle - otherText - isDirector - isOfficer - isTenPercentOwner -
isOther - seniorityScore

**TransactionEntity** - id - accessionNumber (foreign key) - security -
transactionDate - code - codeMeaning - shares - pricePerShare -
estimatedValueUsd - acquiredDisposed - ownershipNature -
priorityPurchase

**AppState / preferences** - lastSuccessfulRefresh -
lastAttemptedRefresh - selectedLookbackDays - selectedRefreshInterval -
notificationsEnabled - lastRefreshError

Use database migrations when the schema changes. Do not clear the user's
local history on app update.

### Deduplication

Use SEC `accessionNumber` as the unique filing identity.

On every refresh: 1. Fetch current remote filings. 2. Validate the
response. 3. Upsert each filing by accession number. 4. Compare against
existing local records. 5. Identify genuinely new accession numbers. 6.
Store all valid records. 7. Notify only for newly discovered filings,
subject to notification settings.

Do not send a notification every time the same filing appears in a later
API response.

Do not deduplicate only by person name. One person can legitimately
submit multiple filings.

For multiple transaction rows in one filing, use a stable composite
identifier based on accession number, transaction table type, row index,
date, code, shares, and price. Avoid accidental duplicate transaction
rows.

## 10. Background refresh and Android scheduling

Use WorkManager for background polling.

Important Android limitation: periodic WorkManager jobs have a minimum
interval of 15 minutes, but Android may delay execution because of
battery optimisation, Doze mode, network availability, or system
scheduling. Do not promise exact-to-the-minute refreshes.

Provide: - Manual "Refresh now" - Configurable periodic refresh -
Default interval of 30 minutes or 1 hour - Minimum allowed periodic
interval of 15 minutes - Network-connected constraint - Retry with
exponential backoff for transient failures - No tight polling loop - No
continuously running foreground service for this MVP

When the app is first installed: 1. Request notification permission
where required by the Android version. 2. Create a notification channel.
3. Fetch `/health`. 4. Fetch `/config`. 5. Fetch
`/filings?days=<configured lookback>`. 6. Save records locally. 7. Set
up periodic WorkManager refresh.

On first installation, do not flood the user with notifications for all
historical filings in the lookback window. Save the initial batch as
baseline history and begin notifying only for filings discovered after
the baseline has been established. Offer an optional setting later to
notify for existing records, but default it to off.

## 11. Notifications

Create an Android notification channel named:

`SEC Insider Filings`

Notification title examples: - `New Form 4 filing · NVDA` -
`Large insider purchase disclosed · AAPL`

Notification content should include: - Person name - Disclosed role -
Company ticker - Transaction label - Estimated value, if known

Example:

**Large insider purchase disclosed · NVDA**\
Example Person · Chief Financial Officer\
Open-market purchase · Estimated \$1.06M

For a gift or sale, use a neutral title: - `New insider filing · NVDA` -
`Insider sale disclosed · TSM` - `Insider gift disclosed · NVDA`

Never use a purchase notification for a G, A, M, S, F, D, J, or unknown
transaction code.

If a filing contains multiple transaction types, summarise them
accurately and open the filing detail when tapped.

Notification rules: - Notify once per new accession number. - Respect
the user's notification preference. - Do not notify for repeated polling
results. - Do not notify for a company that is disabled in the latest
config. - Do not notify if the filing failed to parse, unless a separate
"filing retrieval issues" notification setting is enabled. - Use a
stable notification ID derived from the accession number.

## 12. Refresh sequence

Implement this refresh sequence in a repository/use case so both manual
refresh and WorkManager use exactly the same logic:

1.  Record refresh start time.
2.  Call `/health`.
3.  If health fails, record an error and retain local data.
4.  Call `/config`.
5.  Parse remote monitoring state and enabled companies.
6.  If monitoring is disabled, do not call `/filings`; update status and
    retain history.
7.  Call `/filings?days=<selectedLookbackDays>`.
8.  Validate `ok == true`.
9.  Parse all filings and parse issues.
10. Upsert filings, owners, and transactions into Room.
11. Identify new accession numbers.
12. Determine whether each new filing contains a qualifying P purchase.
13. Send eligible notifications.
14. Update last successful refresh time.
15. Update dashboard counts.
16. Show a concise result to the user.

If the API returns a company-level error or parse issue, keep
successfully retrieved results from other companies. Do not fail the
entire refresh because one company had a problem.

### Refresh state labels

Use readable statuses: - Connecting - Checking configuration - Checking
SEC filings - Saving new filings - Up to date - New filings found -
Partial results - Connection issue - SEC data unavailable

Show the last successful refresh separately from the last attempted
refresh.

## 13. Error handling and defensive parsing

Handle: - No internet connection - DNS failure - TLS/HTTPS failure -
HTTP 4xx and 5xx - Request timeout - Invalid JSON - Missing optional
fields - Empty `filings` array - Missing `owners` array - Missing
`transactions` array - `parse_empty` - `document_error` -
`company_error` - Unknown transaction code - API version changes -
Remote monitoring disabled - Android notification permission denied

Use nullable model fields. Do not crash on a missing optional field.
Preserve unknown values for future compatibility.

If the API returns an unfamiliar `apiVersion`, attempt compatible
parsing if possible and show a warning rather than crashing.

Never show raw exception stack traces to the user. Store technical
details in debug logs without logging sensitive device data.

## 14. API DTO and Kotlin model requirements

Create DTOs that match the API response. Use nullable types for fields
that can be absent.

Suggested models:

-   `HealthResponse`
-   `MonitorConfig`
-   `MonitoringSettings`
-   `CompanyConfig`
-   `MonitorFilters`
-   `FilingsResponse`
-   `FilingDto`
-   `OwnerDto`
-   `TransactionDto`
-   `ParseIssueDto`

The `filings` array may contain different parse states. A
`company_error` record may not have all the fields of a successfully
parsed filing. Design deserialization defensively.

For `transactions`, use `Double?` or a suitable decimal representation
for price and value. Avoid floating-point rounding errors when
displaying currency; use a decimal-safe formatting approach.

## 15. Security and privacy

-   No API keys are required by the Android client.
-   No secret tokens should be embedded in the app.
-   Use HTTPS.
-   Do not request contacts, SMS, location, microphone, or unrelated
    permissions.
-   Request only notification permission when required.
-   Do not send user data to the Worker.
-   Do not include personal financial account information.
-   Do not execute trades.
-   Do not use Firebase or Supabase.
-   Keep the app's local database on the device.
-   Provide a clear option to clear locally cached filing history in
    Settings, with confirmation.

The API is currently a public, read-only endpoint returning public SEC
filing information and public monitoring configuration. The app should
not assume the endpoint is authenticated.

## 16. Testing requirements

Before declaring the app complete, test:

### API and networking

-   `/health` returns a valid health response.
-   `/config` returns the live company list.
-   `/filings?days=7` returns a valid response.
-   One-company endpoint works, e.g. `/filings/NVDA?days=7`.
-   HTTP failures show useful errors.
-   Empty filing arrays render correctly.

### Parsing and classification

-   A P transaction is shown as an open-market purchase.
-   A G transaction is shown as a gift.
-   An A transaction is shown as an award.
-   An M transaction is shown as an option exercise.
-   An S transaction is shown as a sale.
-   A missing transaction price does not create a fabricated value.
-   Multiple reporting owners appear correctly.
-   Missing officer title displays "Role not specified in filing".
-   `parse_empty` is clearly marked as a parsing issue.
-   `document_error` is not displayed as a successfully extracted
    transaction.

### Persistence and notifications

-   A filing is saved locally.
-   A second refresh does not create a duplicate.
-   A new accession number is detected.
-   The first installation baseline does not create a notification
    flood.
-   A later new P filing creates a purchase notification.
-   A G filing does not create a purchase notification.
-   Notification permission denial does not crash the app.
-   App restart retains local filing history.

### UI

-   All main screens work on a narrow Android phone.
-   Cards are readable without horizontal scrolling.
-   Long names and titles wrap correctly.
-   Currency and dates are formatted correctly.
-   Loading, empty, stale, offline, and error states are designed.
-   SEC source links open correctly.

## 17. Performance and implementation discipline

-   Keep network calls off the main thread.
-   Use coroutines and structured concurrency.
-   Avoid duplicate simultaneous refresh jobs.
-   Use pagination only if the API adds it later; do not invent
    unsupported pagination parameters.
-   Do not download SEC XML from the Android app.
-   Do not call the SEC separately for every card.
-   Avoid unnecessary refreshes.
-   Cache the configuration for offline display, but refresh it from
    `/config` during normal refresh.
-   Use local Room queries for filters and sorting instead of repeatedly
    requesting the API.
-   Keep the code modular enough to add future modules without
    implementing them now.

## 18. Explicitly out of scope

Do not implement any of the following in this build:

-   Trading ledger
-   Trade journal
-   FiveSocket
-   Broker integration
-   Trade execution
-   Buy/sell order placement
-   Portfolio management
-   Price alerts
-   Volume-spike analysis
-   Market candle ingestion
-   Twelve Data integration
-   Gemini API integration
-   AI-generated investment recommendations
-   Cloud database
-   Firebase
-   Supabase
-   User accounts or authentication
-   Cloudflare KV editing from the phone

The future ledger and FiveSocket work will be introduced separately. Do
not create placeholder screens for them.

## 19. Deliverables

Produce:

1.  A working native Android project.
2.  Jetpack Compose UI for Overview, Insiders, Filings, Filing Detail,
    and Settings.
3.  API networking and typed DTOs.
4.  Room database and migrations.
5.  Repository and refresh use case.
6.  WorkManager periodic refresh.
7.  Android notification channel and notification logic.
8.  Local preferences using DataStore.
9.  Error, loading, empty, stale, and offline states.
10. A short README explaining the architecture, how to run the app, and
    how to change the API base URL for development.
11. A clear list of anything that could not be completed.

Do not claim a feature works unless it is implemented and tested. Do not
replace backend integration with mock data. If a real API response is
empty or has parsing issues, show that honestly.

------------------------------------------------------------------------

# PART B --- REFERENCE NOTES FOR THE BUILDER

## B1. Production endpoints at a glance

  ----------------------------------------------------------------------------------------------------------------------------
  Purpose                             URL
  ----------------------------------- ----------------------------------------------------------------------------------------
  Health                              https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/health

  Live config                         https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/config

  All filings, 7 days                 https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/filings?days=7

  NVIDIA filings                      https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/filings/NVDA?days=7

  Apple filings                       https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/filings/AAPL?days=7

  TSM filings                         https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/filings/TSM?days=7

  Golar LNG filings                   https://sec-insider-monitor-api.nathanscales-marketing.workers.dev/filings/GLNG?days=7
  ----------------------------------------------------------------------------------------------------------------------------

## B2. Source code and configuration repository

Private GitHub repository:

`https://github.com/nathantendosaas-star/Nathan-Terminal`

Relevant files:

-   Worker source: `sec-insider-monitor/worker.js`
-   Remote configuration mirror:
    `sec-insider-monitor/config/monitor.json`
-   Project notes: `sec-insider-monitor/README.md`

The Android app must not fetch files from this private GitHub
repository. The Worker API is the client-facing interface.

## B3. Configuration management

The live configuration is stored in Cloudflare KV and read by the
Worker. The GitHub JSON file is a version-controlled mirror. Editing the
GitHub file alone does not automatically update the live KV
configuration unless a future synchronisation mechanism is implemented.

For the first Android version: - Read `/config` at runtime. - Treat the
returned configuration as authoritative. - Do not attempt to edit it
from the app. - Do not assume the sample company list is permanent.

## B4. Interpretation cautions

-   Form 4 is a public disclosure form for changes in beneficial
    ownership by certain insiders.
-   Filing date and transaction/report date are different fields.
-   A filing may contain more than one reporting owner.
-   A filing may contain multiple transactions.
-   Form 4 can include gifts, awards, option exercises, sales,
    tax-related dispositions, and other events.
-   Transaction code P is the main open-market purchase indicator.
-   Form 4 filings are generally due shortly after a reportable
    transaction, but public disclosure can lag the actual transaction
    date.
-   A filing is a disclosure, not proof of illegal conduct or access to
    material nonpublic information.
-   A seniority score is a sorting aid, not an investment score.
-   A large disclosed purchase is a data point for research, not a
    recommendation to trade.

## B5. First-run acceptance checklist

The initial Android build is ready for user testing only when all of
these are true:

-   [ ] App can reach the production `/health` endpoint.
-   [ ] App loads `/config` from Cloudflare.
-   [ ] App reads the enabled company list dynamically.
-   [ ] App fetches the filings endpoint.
-   [ ] App shows people and roles rather than raw JSON.
-   [ ] App distinguishes P, S, G, A, M, F, D, J and unknown codes.
-   [ ] App opens the original SEC filing.
-   [ ] App stores filings locally.
-   [ ] App deduplicates using accession number.
-   [ ] App sends notifications only for new eligible filings.
-   [ ] App does not notify for the initial historical baseline.
-   [ ] App can display cached records offline.
-   [ ] App handles parsing errors without crashing.
-   [ ] No ledger, FiveSocket, brokerage, or trading execution features
    are included.

------------------------------------------------------------------------

# END OF BUILD PROMPT

**Instruction to the app builder:** Follow Part A as the implementation
specification. Part B is reference material and acceptance criteria.
Build the real app against the production API; do not substitute a mock
application.
