import type { LucideIcon } from 'lucide-react'

interface PlaceholderPageProps {
  title: string
  description: string
  icon: LucideIcon
}

/** Lightweight, elegant in-shell placeholder for modules not yet built. */
export function PlaceholderPage({ title, description, icon: Icon }: PlaceholderPageProps) {
  return (
    <div className="mx-auto flex w-full max-w-xl flex-col items-center px-4 py-16 text-center sm:py-24">
      <span className="grid size-14 place-items-center rounded-2xl border border-border bg-surface text-accent">
        <Icon className="size-6" />
      </span>
      <h2 className="mt-5 font-display text-2xl font-medium tracking-tight text-foreground">
        {title}
      </h2>
      <p className="mt-2 max-w-md text-sm leading-relaxed text-muted">{description}</p>
      <span className="mt-6 rounded-full border border-border bg-surface px-3 py-1 text-xs text-faint">
        Coming in a later phase
      </span>
    </div>
  )
}
