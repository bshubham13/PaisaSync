import type { MockTransaction } from '../features/dashboard/mockData'

/**
 * Returns the next sequential `t-NNN` id, following the existing mock convention
 * (e.g. 47 existing ids `t-001..t-048` -> `t-049`). Scans the live list for the
 * highest numeric suffix and increments past any already-taken values so the id
 * is always unique and collision-safe. Falls back to a timestamp-based suffix
 * only if the `t-NNN` sequence cannot be continued (no existing `t-` ids at all).
 */
export function nextTransactionId(existing: MockTransaction[]): string {
  let max = 0
  let sawPrefixed = false

  for (const tx of existing) {
    const match = /^t-(\d+)$/.exec(tx.id)
    if (!match) continue
    sawPrefixed = true
    const n = parseInt(match[1], 10)
    if (n > max) max = n
  }

  if (sawPrefixed) {
    // Advance past any collisions (ids may be non-contiguous).
    let candidate = max
    const taken = new Set(existing.map((tx) => tx.id))
    do {
      candidate += 1
    } while (taken.has(`t-${String(candidate).padStart(3, '0')}`))
    return `t-${String(candidate).padStart(3, '0')}`
  }

  // No `t-NNN` ids present — fall back to a unique time-based suffix.
  return `t-${Date.now().toString(36)}`
}
