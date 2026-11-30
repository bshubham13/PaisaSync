/** Currency & number formatting helpers — INR, Indian grouping, tabular. */

const inr = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 0,
  maximumFractionDigits: 0,
})

const inrDecimal = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
})

const inrCompact = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  notation: 'compact',
  maximumFractionDigits: 1,
})

/**
 * Full INR amount, e.g. "₹1,38,500" or "₹125.50".
 * Integral rupee amounts (all existing mock data) render with no decimals to
 * keep them identical to before; any value carrying paise renders two decimals
 * so decimals like 125.5 show as "₹125.50" (precision preserved, no rounding
 * to whole rupees).
 */
export function formatINR(value: number): string {
  return Number.isInteger(value) ? inr.format(value) : inrDecimal.format(value)
}

/** Compact INR, e.g. "₹1.4L" for dense/small displays. */
export function formatINRCompact(value: number): string {
  return inrCompact.format(value)
}

/** Signed percentage, e.g. "+2.1%" / "-0.8%". */
export function formatPercent(value: number): string {
  const sign = value > 0 ? '+' : value < 0 ? '-' : ''
  return `${sign}${Math.abs(value).toFixed(1)}%`
}

const shortMonth = new Intl.DateTimeFormat('en-IN', { month: 'short' })

/** Short display date for a given ISO date, e.g. "Nov 28". */
export function formatShortDate(iso: string): string {
  const d = new Date(`${iso}T00:00:00`)
  if (Number.isNaN(d.getTime())) return iso
  return `${shortMonth.format(d)} ${d.getDate()}`
}

/** Absolute INR amount with an explicit sign, e.g. "+₹1,100" / "−₹486" / "+₹125.50". */
export function formatSignedINR(amount: number, positive: boolean): string {
  return `${positive ? '+' : '−'}${formatINR(amount)}`
}

const dayFormatter = new Intl.DateTimeFormat('en-IN', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
  year: 'numeric',
})

/**
 * Human day-group header for a transaction list. Returns "Today" / "Yesterday"
 * when the ISO date matches those, otherwise a readable date, e.g. "Thu, 26 Nov 2026".
 * Treated as a plain calendar date (no time component).
 */
export function formatDayGroup(iso: string): string {
  const d = new Date(`${iso}T00:00:00`)
  if (Number.isNaN(d.getTime())) return iso

  const now = new Date()
  const startOfToday = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  const day = new Date(d.getFullYear(), d.getMonth(), d.getDate())
  const diffDays = Math.round((startOfToday.getTime() - day.getTime()) / 86_400_000)

  if (diffDays === 0) return 'Today'
  if (diffDays === 1) return 'Yesterday'
  return dayFormatter.format(d)
}

/** ISO calendar-day key ("2026-11-26") for a given ISO timestamp or date. */
export function isoDayKey(iso: string): string {
  return iso.slice(0, 10)
}

const fullDateFormatter = new Intl.DateTimeFormat('en-IN', {
  weekday: 'long',
  day: 'numeric',
  month: 'long',
  year: 'numeric',
})

/** Full readable date for a given ISO date, e.g. "Saturday, 28 November 2026". */
export function formatFullDate(iso: string): string {
  const d = new Date(`${iso}T00:00:00`)
  if (Number.isNaN(d.getTime())) return iso
  return fullDateFormatter.format(d)
}
