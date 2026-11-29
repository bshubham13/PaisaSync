import { SearchX } from 'lucide-react'

interface EmptyStateProps {
  onClear: () => void
}

/** Shown when search + filter produce no matching transactions. */
export function EmptyState({ onClear }: EmptyStateProps) {
  return (
    <div className="mt-6 flex flex-col items-center gap-3 rounded-2xl border border-dashed border-border bg-surface px-6 py-12 text-center">
      <SearchX className="size-8 text-faint" aria-hidden="true" />
      <div>
        <h3 className="font-display text-base font-medium tracking-tight text-foreground">
          No matching transactions
        </h3>
        <p className="mt-1 text-sm text-muted">
          Try adjusting your search or switching the type filter.
        </p>
      </div>
      <button
        type="button"
        onClick={onClear}
        className="mt-1 inline-flex items-center justify-center rounded-lg bg-surface-2 px-4 py-2 text-sm font-medium text-foreground transition-colors hover:bg-border"
      >
        Clear search &amp; filters
      </button>
    </div>
  )
}
