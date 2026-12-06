/**
 * AI detection returns the deadline day as "YYYY-MM-DD" and keeps any spoken time in the display text
 * (e.g. "07 Dec 2026, 12:28 AM"). Sending the bare date makes the server read it as midnight UTC, which
 * shows up as a different time in local zones (05:30 in IST). This merges the two into a local-time ISO string.
 */
export function deadlineToIso(date?: string | null, text?: string | null): string | undefined {
  if (!date) return undefined;
  const ymd = date.slice(0, 10);
  const m = text?.match(/(\d{1,2})(?:[:.](\d{2}))?\s*(am|pm)\b/i);
  const [y, mo, d] = ymd.split("-").map(Number);
  if (!m || !y || !mo || !d) return ymd;
  let hours = Number(m[1]) % 12;
  if ((m[3] ?? "").toLowerCase() === "pm") hours += 12;
  const local = new Date(y, mo - 1, d, hours, Number(m[2] || 0));
  return Number.isNaN(local.getTime()) ? ymd : local.toISOString();
}
