const MONTH_KEY_RE = /^\d{4}-\d{2}$/

const FULL_MONTH_FORMAT = new Intl.DateTimeFormat('en-US', {
  month: 'long',
  year: 'numeric',
})

const SHORT_MONTH_FORMAT = new Intl.DateTimeFormat('en-US', {
  month: 'short',
})

/** Returns the real local calendar month key as "YYYY-MM". */
export function getCurrentMonthKey(now: Date = new Date()): string {
  const year = now.getFullYear()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  return `${year}-${month}`
}

/** Formats "2026-12" -> "December 2026". */
export function formatMonthLabel(monthKey: string): string {
  if (!MONTH_KEY_RE.test(monthKey)) return monthKey
  const [y, m] = monthKey.split('-').map(Number)
  return FULL_MONTH_FORMAT.format(new Date(y, m - 1, 1))
}

/** Formats "2026-12" -> "Dec". */
export function formatShortMonthLabel(monthKey: string): string {
  if (!MONTH_KEY_RE.test(monthKey)) return monthKey
  const [y, m] = monthKey.split('-').map(Number)
  return SHORT_MONTH_FORMAT.format(new Date(y, m - 1, 1))
}

/**
 * Merges backend available months with the current calendar month,
 * deduplicates, and sorts newest first ("2026-12", "2026-11", ...).
 */
export function buildDashboardMonths(
  apiMonths: readonly string[],
  currentMonthKey: string = getCurrentMonthKey(),
): string[] {
  const set = new Set<string>()
  if (MONTH_KEY_RE.test(currentMonthKey)) {
    set.add(currentMonthKey)
  }
  for (const m of apiMonths) {
    if (MONTH_KEY_RE.test(m)) {
      set.add(m)
    }
  }
  return Array.from(set).sort((a, b) => b.localeCompare(a))
}
