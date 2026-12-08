import { Menu, Search, Bell, Plus } from 'lucide-react'

interface TopbarProps {
  title: string
  subtitle: string
  onOpenNav: () => void
  onAddTransaction?: () => void
}

export function Topbar({ title, subtitle, onOpenNav, onAddTransaction }: TopbarProps) {
  return (
    <header className="sticky top-0 z-20 flex h-16 items-center gap-2 border-b border-border bg-background/85 px-4 backdrop-blur-md sm:px-6">
      <button
        type="button"
        onClick={onOpenNav}
        aria-label="Open navigation"
        className="grid size-9 shrink-0 place-items-center rounded-lg text-muted hover:bg-surface hover:text-foreground lg:hidden"
      >
        <Menu className="size-5" />
      </button>

      <div className="min-w-0 flex-1">
        <h1 className="truncate font-display text-lg font-medium tracking-tight text-foreground sm:text-xl">
          {title}
        </h1>
        <p className="hidden truncate text-xs text-faint sm:block">{subtitle}</p>
      </div>

      <div className="flex items-center gap-1">
        {onAddTransaction && (
          <button
            type="button"
            onClick={onAddTransaction}
            className="mr-1 inline-flex items-center gap-1.5 rounded-lg bg-accent px-3 py-2 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-strong focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
          >
            <Plus className="size-4" aria-hidden="true" />
            <span className="hidden sm:inline">Add transaction</span>
            <span className="sm:hidden">Add</span>
          </button>
        )}
        <button
          type="button"
          aria-label="Search"
          className="grid size-9 place-items-center rounded-lg text-muted transition-colors hover:bg-surface hover:text-foreground"
        >
          <Search className="size-[18px]" />
        </button>
        <button
          type="button"
          aria-label="Notifications"
          className="relative grid size-9 place-items-center rounded-lg text-muted transition-colors hover:bg-surface hover:text-foreground"
        >
          <Bell className="size-[18px]" />
          <span className="absolute right-2 top-2 size-1.5 rounded-full bg-accent" />
        </button>
      </div>
    </header>
  )
}
