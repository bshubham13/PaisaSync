/** Currency & number formatting helpers — INR, Indian grouping, tabular. */

const inr = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  maximumFractionDigits: 0,
})

const inrCompact = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  notation: 'compact',
  maximumFractionDigits: 1,
})

/** Full INR amount, e.g. "₹1,38,500". */
export function formatINR(value: number): string {
  return inr.format(value)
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
