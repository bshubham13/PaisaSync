import { useEffect } from 'react'
import { X, Plus } from 'lucide-react'
import { NAV_ITEMS, SETTINGS_ITEM, type NavId } from '../../features/navigation/config'

interface SidebarProps {
  active: NavId
  onNavigate: (id: NavId) => void
  onAddTransaction: () => void
  open: boolean
  onClose: () => void
}

/**
 * Brand mark — a temporary, minimal mark built from an inline SVG
 * (placeholder pending an approved logo). Kept here so it can be
 * swapped in one place.
 */
function BrandMark() {
  return (
    <span className="grid size-9 shrink-0 place-items-center rounded-xl border border-accent/30 bg-accent/10">
      <svg viewBox="0 0 24 24" className="size-5" aria-hidden="true">
        <circle cx="12" cy="13" r="6" fill="none" stroke="currentColor" strokeWidth="2" className="text-accent" />
        <circle cx="12" cy="13" r="2" className="fill-accent" />
        <circle cx="18" cy="7" r="1.8" className="fill-pos" />
      </svg>
    </span>
  )
}

const sections = [
  { label: 'Menu', items: NAV_ITEMS },
  { label: 'General', items: [SETTINGS_ITEM] },
]

function NavButton({
  active,
  icon: Icon,
  label,
  onClick,
}: {
  active: boolean
  icon: typeof NAV_ITEMS[number]['icon']
  label: string
  onClick: () => void
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-current={active ? 'page' : undefined}
      className={[
        'group relative flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition-colors',
        'focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent',
        active
          ? 'bg-surface-2 text-foreground'
          : 'text-muted hover:bg-surface hover:text-foreground',
      ].join(' ')}
    >
      {/* Active indicator */}
      <span
        aria-hidden="true"
        className={`absolute left-0 top-1/2 h-5 w-0.5 -translate-y-1/2 rounded-full bg-accent transition-all duration-200 ${
          active ? 'opacity-100' : 'opacity-0'
        }`}
      />
      <Icon
        className={`size-[18px] shrink-0 transition-colors ${
          active ? 'text-accent' : 'text-faint group-hover:text-muted'
        }`}
      />
      <span className="truncate">{label}</span>
    </button>
  )
}

export function Sidebar({ active, onNavigate, onAddTransaction, open, onClose }: SidebarProps) {
  useEffect(() => {
    if (!open) return
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        e.preventDefault()
        onClose()
      }
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [open, onClose])

  return (
    <>
      {/* Mobile overlay */}
      <div
        aria-hidden="true"
        onClick={onClose}
        className={`fixed inset-0 z-30 bg-black/50 backdrop-blur-[2px] transition-opacity duration-200 lg:hidden ${
          open ? 'opacity-100' : 'pointer-events-none opacity-0'
        }`}
      />

      <aside
        className={`fixed inset-y-0 left-0 z-40 flex w-64 flex-col border-r border-border bg-background transition-transform duration-200 lg:static lg:translate-x-0 ${
          open ? 'translate-x-0' : '-translate-x-full'
        }`}
        aria-label="Primary"
      >
        {/* Brand */}
        <div className="flex h-16 items-center justify-between gap-3 border-b border-border px-5">
          <a
            href="#"
            onClick={(e) => {
              e.preventDefault()
              onNavigate('overview')
            }}
            className="flex items-center gap-3 rounded-lg focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
          >
            <BrandMark />
            <span className="font-display text-lg font-medium tracking-tight text-foreground">
              PaisaSync
            </span>
          </a>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close navigation"
            className="grid size-8 place-items-center rounded-lg text-muted hover:bg-surface hover:text-foreground lg:hidden"
          >
            <X className="size-5" />
          </button>
        </div>

        {/* Navigation */}
        <nav className="flex-1 space-y-6 overflow-y-auto px-3 py-5">
          {sections.map((section) => (
            <div key={section.label}>
              <p className="px-3 pb-2 text-[11px] font-semibold uppercase tracking-wider text-faint">
                {section.label}
              </p>
              <div className="space-y-1">
                {section.items.map((item) => (
                  <NavButton
                    key={item.id}
                    active={active === item.id}
                    icon={item.icon}
                    label={item.label}
                    onClick={() => onNavigate(item.id)}
                  />
                ))}
              </div>
            </div>
          ))}
        </nav>

        {/* Primary action */}
        <div className="border-t border-border p-3">
          <button
            type="button"
            onClick={() => {
              onClose()
              onAddTransaction()
            }}
            className="flex w-full items-center justify-center gap-2 rounded-xl bg-accent px-3 py-2.5 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-strong focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent"
          >
            <Plus className="size-4" />
            Add transaction
          </button>
        </div>
      </aside>
    </>
  )
}
