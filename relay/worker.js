// Azangoo report relay: turns one in-app report into one GitHub issue.
//
// The GitHub token is a Worker secret (`wrangler secret put GH_TOKEN`) with the smallest
// scope that works: Issues read/write on this one repository. It never ships in the APK,
// so a decompiled app cannot file issues as the owner.
//
// Owner and repository are non-secret Worker vars in wrangler.toml.

// the prayer log travels in the same POST as the text, so the read body has to hold both.
const MAX_BODY = 32768;
const MAX_TEXT = 4000;
const MAX_DIAGNOSTICS = 12000;
const TITLE_CHARS = 64;
const DAILY_PER_IP = 10;

const CORS_HEADERS = {
  "access-control-allow-origin": "*",
  "access-control-allow-headers": "content-type",
  "access-control-allow-methods": "GET, POST, OPTIONS",
};

function json(status, payload) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", ...CORS_HEADERS },
  });
}

function clip(value, max) {
  return typeof value === "string" ? value.slice(0, max) : "";
}

// Best effort only: an isolate keeps this map in memory, so a burst spread over many
// isolates can still exceed it. The owned repository plus a closeable label is the real
// safety net; the GitHub token is scoped to issues and nothing else.
const seen = new Map();

function overDailyLimit(ip) {
  if (!ip) return false;
  const day = new Date().toISOString().slice(0, 10);
  for (const key of seen.keys()) {
    if (!key.startsWith(day + "|")) seen.delete(key);
  }
  const key = day + "|" + ip;
  const count = (seen.get(key) || 0) + 1;
  seen.set(key, count);
  return count > DAILY_PER_IP;
}

function oneLine(value, max) {
  return value.replace(/\s+/g, " ").trim().slice(0, max);
}

// the app marks its own diagnostics block; the issue keeps one marker (the report one), so a
// leading copy of the app's marker is dropped and the block loses its blank edges.
const DIAGNOSTICS_MARKER = "<!-- azangoo-diagnostics -->";

function trimDiagnostics(value) {
  const lines = value.split("\n");
  // drop the app's marker and the blank edges in one pass, so a padded marker cannot slip through.
  while (lines.length && (!lines[0].trim() || lines[0].trim() === DIAGNOSTICS_MARKER)) lines.shift();
  while (lines.length && !lines[lines.length - 1].trim()) lines.pop();
  return lines.join("\n");
}

/**
 * The issue body: the user's words first, the machine facts under a rule.
 * The HTML comment is a marker so a later script can find these issues without
 * matching on the title.
 */
function issueBody({ type, text, diagnostics, appVersion, device, ip, receivedAt }) {
  const lines = [
    "<!-- azangoo-report -->",
    text,
    "",
    "---",
    "- Type: " + type,
    "- App: " + (appVersion || "unknown"),
    "- Device: " + (device || "unknown"),
    "- IP: " + (ip || "unknown"),
    "- Received: " + receivedAt,
  ];
  const block = diagnostics ? trimDiagnostics(diagnostics) : "";
  if (block) {
    // pushed line by line so the fence is a plain string and always closes.
    lines.push(
      "",
      "<details><summary>Diagnostics</summary>",
      "",
      "```text",
      block,
      "```",
      "",
      "</details>"
    );
  }
  return lines.join("\n");
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }
    if (request.method === "GET") {
      return json(200, { ok: true, service: "azangoo-reports" });
    }
    if (request.method !== "POST") {
      return json(405, { error: "method_not_allowed" });
    }
    if (!env.GH_TOKEN || !env.GH_OWNER || !env.GH_REPO) {
      return json(500, { error: "not_configured" });
    }

    // content-length can be absent or dishonest, so the read body is measured too.
    if (Number(request.headers.get("content-length") || 0) > MAX_BODY) {
      return json(413, { error: "too_large" });
    }
    const raw = await request.text();
    if (raw.length > MAX_BODY) {
      return json(413, { error: "too_large" });
    }

    let body;
    try {
      body = JSON.parse(raw);
    } catch {
      return json(400, { error: "bad_json" });
    }
    if (body === null || typeof body !== "object" || Array.isArray(body)) {
      return json(400, { error: "bad_json" });
    }

    const text = typeof body.text === "string" ? body.text.trim() : "";
    if (!text) {
      return json(400, { error: "empty_text" });
    }
    if (text.length > MAX_TEXT) {
      return json(413, { error: "too_large" });
    }

    const ip = request.headers.get("cf-connecting-ip") || "";
    if (overDailyLimit(ip)) {
      return json(429, { error: "rate_limited" });
    }

    const report = {
      type: body.type === "bug" ? "bug" : "suggestion",
      text,
      // clip drops anything that is not a string, so an object or array here means no block.
      diagnostics: clip(body.diagnostics, MAX_DIAGNOSTICS),
      appVersion: clip(body.app_version, 32),
      device: clip(body.device, 120),
      ip,
      receivedAt: new Date().toISOString(),
    };

    const title = "[" + report.type + "] " + oneLine(text, TITLE_CHARS);
    let response;
    try {
      response = await fetch(
        "https://api.github.com/repos/" + env.GH_OWNER + "/" + env.GH_REPO + "/issues",
        {
          method: "POST",
          headers: {
            authorization: "Bearer " + env.GH_TOKEN,
            accept: "application/vnd.github+json",
            "content-type": "application/json",
            "user-agent": "azangoo-reports",
            "x-github-api-version": "2022-11-28",
          },
          body: JSON.stringify({ title, body: issueBody(report) }),
        }
      );
    } catch {
      return json(502, { error: "upstream_failed" });
    }

    // GitHub answers 201 with the new issue. Anything else means the report did not land:
    // a bad token, a revoked scope, a repository rename, or a GitHub outage. The token and
    // the upstream message stay in the Worker logs, never in the reply.
    if (response.status !== 201) {
      console.log("github_status", response.status, (await response.text()).slice(0, 300));
      return json(502, { error: "upstream_failed" });
    }

    return json(200, { ok: true });
  },
};
