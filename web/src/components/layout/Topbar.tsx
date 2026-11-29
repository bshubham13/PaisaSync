import { Menu, Search, Bell } from 'lucide-react'

interface TopbarProps {
  title: string
  subtitle: string
  onOpenNav: () => void
}

export function Topbar({ title, subtitle, onOpenNav }: TopbarProps) {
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
