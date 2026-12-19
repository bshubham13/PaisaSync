import { ChevronLeft, ChevronRight } from 'lucide-react'

interface PeriodSelectorProps {
  label: string
  canPrev: boolean
  canNext: boolean
  onPrev: () => void
  onNext: () => void
}

/** Functional period/date navigator — steps between available months. */
export function PeriodSelector({ label, canPrev, canNext, onPrev, onNext }: PeriodSelectorProps) {
  return (
    <div
      className="inline-flex items-center gap-1 rounded-xl border border-border bg-surface p-1"
      role="group"
      aria-label="Selected period"
    >
      <button
        type="button"
        onClick={onPrev}
        disabled={!canPrev}
        aria-label="Previous month"
        className="grid size-8 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground disabled:pointer-events-none disabled:opacity-40"
      >
        <ChevronLeft className="size-4" />
      </button>

      <span className="min-w-28 px-2 text-center text-sm font-medium tabular-nums text-foreground">
        {label}
      </span>

      <button
        type="button"
        onClick={onNext}
        disabled={!canNext}
        aria-label="Next month"
        className="grid size-8 place-items-center rounded-lg text-muted transition-colors hover:bg-surface-2 hover:text-foreground disabled:pointer-events-none disabled:opacity-40"
      >
        <ChevronRight className="size-4" />
      </button>
    </div>
  )
}
