const money = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' })
const dateFormat = new Intl.DateTimeFormat('en-US', { dateStyle: 'medium', timeZone: 'UTC' })

const dateTimeFormat = new Intl.DateTimeFormat('en-US', { dateStyle: 'medium', timeStyle: 'short' })

export const formatMoney = (amount: number) => money.format(amount)

/**
 * Formats a calendar date ("2026-11-28") or a timestamp. Calendar dates are read as UTC
 * so they never shift a day in time zones behind UTC.
 */
export function formatDate(value: string): string {
  const date = /^\d{4}-\d{2}-\d{2}$/.test(value) ? new Date(`${value}T00:00:00Z`) : new Date(value)
  return dateFormat.format(date)
}

/** A moment in the viewer's own time zone, e.g. "Nov 30, 2026, 4:05 PM". */
export const formatDateTime = (value: string) => dateTimeFormat.format(new Date(value))

/** Today's date as YYYY-MM-DD in the user's own time zone, for date inputs. */
export function todayIso(now = new Date()): string {
  const local = new Date(now.getTime() - now.getTimezoneOffset() * 60_000)
  return local.toISOString().slice(0, 10)
}

/** File sizes as people read them: "820 KB", "2.4 MB". */
export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}
