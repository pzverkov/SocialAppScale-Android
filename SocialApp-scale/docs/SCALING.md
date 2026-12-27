# Scaling guide

How a team would take SocialApp-scale from a reference app to a product with 1M, 5M and 10M+ monthly active users, without stopping feature work.

"Users" means monthly active users (MAU). Numbers marked "suggested" are starting targets to argue about, not measurements. Replace them with your own data as soon as you have it.

## Where the code stands today

| Area | Today | Why it matters at scale |
|---|---|---|
| Item list | `SocialAppApi.getItems()` returns the whole catalog | Payload, memory and backend cost grow with the catalog |
| Cache | In-memory list in `ItemRepositoryImpl`, plus the last good list as a JSON file for when the backend does not answer | Every cold start still waits on the backend; the file holds one whole list and cannot page |
| Network | One OkHttp client with timeouts; reads retry once after a connection failure or a 502, 503 or 504 | No HTTP cache |
| Screen state | Query, filter and grid layout survive process death | Detail screen state still reloads |
| Local data | Room, favorites only, on one device | Favorites do not follow the user |
| Telemetry | `CrashReporter` writes to Logcat | Nobody sees field failures |
| Release | Tag builds an unsigned APK | No store track, staged rollout or kill switch |

What already helps: modules with an enforced dependency rule, a `CrashReporter` seam, Store interceptors, a baseline profile, pinned and checksummed dependencies, provenance on releases.

## Load, roughly

Peak requests per second = MAU x daily-active share x sessions per day x requests per session / 86400 x peak factor.

With 30% daily-active, 4 sessions, 5 requests per session and a 5x peak (all assumptions):

| MAU | Requests per day | Average rps | Peak rps |
|---|---|---|---|
| 1M | 6M | 70 | 350 |
| 5M | 30M | 350 | 1,700 |
| 10M | 60M | 700 | 3,500 |

The client controls the two biggest factors, requests per session and bytes per request. Caching and pagination are product work with a direct infrastructure bill.

## Reliability targets

Google Play treats a user-perceived crash rate of 1.09% or an ANR rate of 0.47% across devices as bad behaviour (8% on a single device model; [Android vitals](https://developer.android.com/google/play/vitals)). Crossing a threshold can reduce store visibility, so treat these as ceilings.

| Signal (suggested) | 1M | 5M | 10M+ |
|---|---|---|---|
| Crash-free users, daily | 99.5% | 99.7% | 99.8% |
| ANR rate | under 0.3% | under 0.2% | under 0.15% |
| Cold start, p95, mid-range device | under 3s | under 2.5s | under 2s |
| List load success, excluding offline | 99% | 99.5% | 99.9% |

Each target needs an owner and a rule for what happens when it slips. The simple rule: a missed target pauses rollout of the feature that caused it.

## Stages

### Before launch

Nothing below works without these.

- Real backend with a versioned contract (`/v1`). Keep the DTO to domain mapping as the only place the wire format appears.
- Signed app bundle, Play internal and closed tracks, staged production rollout ([Play staged rollouts](https://support.google.com/googleplay/android-developer/answer/6346149)).
- A crash and ANR SDK bound behind `CrashReporter`, with mapping file upload from CI.
- Remote flags with safe local defaults, including a kill switch per feature.
- Privacy review for the installation id in share links and any analytics.

### 1M: see it, survive it

What breaks first: you cannot tell what is broken. One bad release reaches everyone.

- Staged rollout at 1, 5, 20, 50, 100 percent with a written halt rule at each step.
- Cursor pagination in the contract and Paging 3 in the list.
- Room as the source of truth for items in place of the JSON file, refreshed in the background (show cached data first, then refresh).
- Grow the single read retry into backoff with a retry budget. Keep writes out until they carry an idempotency key.

Done when: a killed process restores the search, airplane mode shows the last list, a bad release halts at 5% and a flag disables the new feature without a release.

### 5M: make change cheap

What breaks first: build time, release coordination, backend cost.

- Split features into `:api` and `:impl` once incremental builds hurt. Measure first.
- One release train (weekly or biweekly) with feature flags, so unfinished work ships dark.
- HTTP cache headers, image sizing from the server, a payload budget per screen.
- Macrobenchmark in CI for startup and scroll, failing on a regression budget.
- Favorites sync with a server, with conflict rules written down (last write wins is fine for a toggle).
- Module ownership through CODEOWNERS.

Done when: a team ships a feature without editing another team's module. Startup and scroll regressions fail in CI.

### 10M+: isolate failure

What breaks first: rare device and network conditions become daily incidents.

- Per-feature SLOs and error budgets, dashboards split by app version, device tier and country.
- Server-driven degradation: the backend can lower page size, turn off prefetch or disable AI features.
- Client-side backoff that respects `Retry-After`, so an outage does not become a retry storm.
- Experiment platform with guardrail metrics on crash rate, ANR rate and start time.
- Device-tier rules for heavy features; on-device AI already gates by capability.
- Incident runbooks, an on-call rotation and a tested hotfix path.

Done when: a backend outage degrades the app to cached content. The team can name the owner and the runbook for each SLO.

## Migrating while shipping features

Use the same four moves for every migration: add the new path beside the old one, run both behind a flag, move traffic in steps, delete the old path. Rollback is the flag. A migration without a delete step is not finished.

Reserve a fixed share of each cycle (suggested: 20%) for this work. Attach each migration to a feature that needs it.

| Migration | Ride along with | Steps | Done when |
|---|---|---|---|
| Pagination | Next list or search feature | New `/v1` paged endpoint, Paging source behind a flag, ramp, remove `getItems()` | No full-catalog fetch in production |
| Offline-first | Favorites or detail work | Item table, repository reads Room and refreshes, ramp, remove the in-memory and file caches | Airplane-mode test passes in CI |
| Observability | First store release | SDK behind `CrashReporter`, mapping upload, dashboards, alerts | A forced crash shows up with its breadcrumbs |
| Favorites sync | Accounts | Add sync fields with a Room migration test, sync behind a flag | Reinstall restores favorites |
| Module split | A feature owned by a second team | Extract `:api`, move callers, hide `:impl` | The build rule rejects a dependency on another `:impl` |

## How a team uses this

1. Pick the stage you are in by the last "Done when" you can prove, not by user count.
2. Turn each missing item into an issue with an owner and a check.
3. Put one checkable claim in each release note.
4. Review the targets every quarter against field data and change them in this file.

[ARCHITECTURE.md](../ARCHITECTURE.md) explains the current design choices.
