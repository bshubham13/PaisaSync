import { ChevronLeft, ChevronRight } from 'lucide-react'
import { MONTHS, isCurrentMonth, type MonthBalance } from '../mockData'

interface PeriodSelectorProps {
  index: number
  onChange: (index: number) => void
}

/** Functional period/date navigator — moves through the mock months. */
export function PeriodSelector({ index, onChange }: PeriodSelectorProps) {
  const month = MONTHS[index]
  const isCurrent = isCurrentMonth(month)
  const atStart = index <= 0
  const atEnd = index >= MONTHS.length - 1

  const label = isCurrent
    ? 'This month'
    : `${month.month} ${month.year}`

  return (
    <div
      className="inline-flex items-center gap-1 rounded-xl border border-border bg-surface p-1"
      role="group"
      aria-label="Selected period"
    >
      <button
        type="button"
        onClick={() => onChange(index - 1)}
        disabled={atStart}
        aria-label="Previous month"
        className="grid size-8 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground disabled:pointer-events-none disabled:opacity-40"
      >
        <ChevronLeft className="size-4" />
      </button>

      <span className="min-w-24 px-2 text-center text-sm font-medium tabular-nums text-foreground">
        {label}
      </span>

      <button
        type="button"
        onClick={() => onChange(index + 1)}
        disabled={atEnd}
        aria-label="Next month"
        className="grid size-8 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground disabled:pointer-events-none disabled:opacity-40"
      >
        <ChevronRight className="size-4" />
      </button>
    </div>
  )
}

export type { MonthBalance }
