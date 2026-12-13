/**
 * Open-source Cloudflare Worker proxy for voluntary NowBarColor DexKit diagnostics.
 *
 * Security & privacy model:
 * - No secrets live in the Android APK; TELEGRAM_BOT_TOKEN and TELEGRAM_CHAT_ID
 *   are injected strictly via Cloudflare Worker encrypted environment variables (`env`).
 * - Only accepts POST /report with validated diagnostics payloads submitted
 *   manually by the user after informed consent.
 * - Forwards plain sanitized technical diagnostics text to Telegram (escaping PIDs
 *   client-side and formatting long reports safely as a `.txt` document if needed).
 */

const MAX_BODY_BYTES = 32768;
const MAX_REPORT_CHARS = 20000;
const MAX_NOTE_CHARS = 500;
const REQUIRED_HEADER = "=== NowBarColor Diagnostics ===";

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method !== "POST") {
      return jsonResponse(405, { ok: false, error: "method_not_allowed" });
    }
    if (url.pathname !== "/report") {
      return jsonResponse(404, { ok: false, error: "not_found" });
    }
    if (!env.TELEGRAM_BOT_TOKEN || !env.TELEGRAM_CHAT_ID) {
      return jsonResponse(500, { ok: false, error: "worker_not_configured" });
    }

    let rawBody;
    try {
      rawBody = await request.text();
    } catch {
      return jsonResponse(400, { ok: false, error: "invalid_body" });
    }
    if (!rawBody || rawBody.length > MAX_BODY_BYTES) {
      return jsonResponse(413, { ok: false, error: "payload_too_large" });
    }

    let parsed;
    try {
      parsed = JSON.parse(rawBody);
    } catch {
      return jsonResponse(400, { ok: false, error: "invalid_json" });
    }

    const report = typeof parsed.report === "string" ? parsed.report.trim().slice(0, MAX_REPORT_CHARS) : "";
    const note = typeof parsed.note === "string" ? parsed.note.trim().slice(0, MAX_NOTE_CHARS) : "";
    const appVersion = typeof parsed.appVersion === "string" ? parsed.appVersion.trim().slice(0, 32) : "";

    if (!report.includes(REQUIRED_HEADER) || !report.includes("Device:") || !report.includes("Android:")) {
      return jsonResponse(400, { ok: false, error: "invalid_diagnostics_report" });
    }

    const summaryHeader = [
      `NowBarColor Diagnostics${appVersion ? ` v${appVersion}` : ""}`,
      note ? `User Note: ${note}` : null,
    ]
      .filter(Boolean)
      .join("\n");

    const telegramApiBase = `https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}`;
    const combinedText = `${summaryHeader}\n\n${report}`;

    let tgResp;
    if (combinedText.length <= 3900) {
      tgResp = await fetch(`${telegramApiBase}/sendMessage`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          chat_id: env.TELEGRAM_CHAT_ID,
          text: combinedText,
          disable_web_page_preview: true,
        }),
      });
    } else {
      const form = new FormData();
      form.append("chat_id", env.TELEGRAM_CHAT_ID);
      form.append("caption", summaryHeader.slice(0, 1000));
      form.append(
        "document",
        new Blob([report], { type: "text/plain;charset=utf-8" }),
        `nowbar-diag-${Date.now()}.txt`
      );
      tgResp = await fetch(`${telegramApiBase}/sendDocument`, {
        method: "POST",
        body: form,
      });
    }

    if (tgResp.status === 429) {
      return jsonResponse(429, { ok: false, error: "rate_limited" });
    }
    if (!tgResp.ok) {
      return jsonResponse(502, { ok: false, error: "upstream_error" });
    }

    return jsonResponse(200, { ok: true });
  },
};

function jsonResponse(status, obj) {
  return new Response(JSON.stringify(obj), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}
