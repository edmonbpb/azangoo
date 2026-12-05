# Azangoo report relay — contract

Reports travel: Android app → Cloudflare Worker (HTTPS) → GitHub issue in `edmonbpb/azangoo`.

There is no intermediate server. The Worker talks to the GitHub REST API directly, so the
whole path is HTTPS and nothing needs to be awake on a free hosting plan.

## Public endpoint

`POST https://azangoo-reports.sbedmon13379.workers.dev/`
Content-Type: `application/json`
No API key ships in the app; abuse protection is input validation + a per-IP daily cap.

Request body:

    { "type": "bug" | "suggestion", "text": "...", "app_version": "2.1.0", "device": "samsung SM-A155F / Android 16" }

`type` falls back to `suggestion` for anything else. `app_version` is clipped to 32 chars,
`device` to 120, `text` is capped at 4000 characters.

Responses:

| Status | Body | Meaning |
|---|---|---|
| 200 | `{"ok":true}` | the issue was created |
| 400 | `{"error":"bad_json"}` / `{"error":"empty_text"}` | malformed request |
| 413 | `{"error":"too_large"}` | body over 16 KB or text over 4000 chars |
| 405 | `{"error":"method_not_allowed"}` | not POST (GET `/` answers a health check) |
| 429 | `{"error":"rate_limited"}` | more than 10 reports from one IP in a day |
| 500 | `{"error":"not_configured"}` | `GH_TOKEN`, `GH_OWNER` or `GH_REPO` missing |
| 502 | `{"error":"upstream_failed"}` | GitHub refused or was unreachable |

The app never sees the GitHub token and never sees the upstream error text; both stay in the
Worker logs.

## Secrets and vars

- `GH_TOKEN` — Worker secret (`wrangler secret put GH_TOKEN`). Fine-grained token, limited to
  the `azangoo` repository, permission **Issues: read and write**, nothing else. Never in the
  APK, the repository, or this file.
- `GH_OWNER` = `edmonbpb`, `GH_REPO` = `azangoo` — non-secret vars in `wrangler.toml`.

## What the issue looks like

- Title: `[bug] ` or `[suggestion] ` plus the first 64 characters of the text, on one line.
- Body: the user's text verbatim, a `---` rule, then type, app version, device, IP and the
  receipt time.
- First line of the body is `<!-- azangoo-report -->`, a marker for later tooling.

## Health check

`GET /` → `{"ok":true,"service":"azangoo-reports"}`.
