import { useState } from 'react'
import {
  ArrowLeftRight,
  Wallet,
  PiggyBank,
  TrendingUp,
  Settings,
  type LucideIcon,
} from 'lucide-react'
import { Sidebar } from './Sidebar'
import { Topbar } from './Topbar'
import { DashboardPage } from '../../features/dashboard/DashboardPage'
import { TransactionsPage } from '../../features/transactions/TransactionsPage'
import { PlaceholderPage } from '../../features/placeholder/PlaceholderPage'
import type { NavId } from '../../features/navigation/config'

interface PageMeta {
  title: string
  subtitle: string
}

const PAGE_META: Record<NavId, PageMeta> = {
  overview: { title: 'Overview', subtitle: 'Your financial picture at a glance' },
  transactions: { title: 'Transactions', subtitle: 'Every transaction, recorded and searchable' },
  accounts: { title: 'Accounts', subtitle: 'Where your money lives' },
  budgets: { title: 'Budgets', subtitle: 'Plan and stay on track' },
  analytics: { title: 'Analytics', subtitle: 'Spending trends and insights' },
  settings: { title: 'Settings', subtitle: 'Preferences and profile' },
}

const PLACEHOLDER_ICONS: Record<NavId, LucideIcon> = {
  overview: Wallet,
  transactions: ArrowLeftRight,
  accounts: Wallet,
  budgets: PiggyBank,
  analytics: TrendingUp,
  settings: Settings,
}

const PLACEHOLDER_DESC: Record<NavId, string> = {
  overview: '',
  transactions:
    'Record and manage every movement of money. Transactions will be built in a dedicated phase.',
  accounts:
    'Track balances across bank accounts, cards and wallets. Accounts will be built in a dedicated phase.',
  budgets:
    'Set monthly limits and keep spending in check. Budgets will be built in a dedicated phase.',
  analytics:
    'Understand where your money goes with clear charts. Analytics will be built in a dedicated phase.',
  settings:
    'Manage preferences, currency and profile. Settings will be available soon.',
}

export function AppShell() {
  const [active, setActive] = useState<NavId>('overview')
  const [navOpen, setNavOpen] = useState(false)

  const meta = PAGE_META[active]
  const navigate = (id: NavId) => {
    setActive(id)
    setNavOpen(false)
  }

  function renderPage() {
    if (active === 'overview') {
      return <DashboardPage onNavigateTransactions={() => navigate('transactions')} />
    }
    if (active === 'transactions') return <TransactionsPage />
    return (
      <PlaceholderPage
        title={meta.title}
        description={PLACEHOLDER_DESC[active]}
        icon={PLACEHOLDER_ICONS[active]}
      />
    )
  }

  return (
    <div className="flex min-h-screen bg-background">
      <Sidebar active={active} onNavigate={navigate} open={navOpen} onClose={() => setNavOpen(false)} />
      <div className="flex min-w-0 flex-1 flex-col">
        <Topbar
          title={meta.title}
          subtitle={meta.subtitle}
          onOpenNav={() => setNavOpen(true)}
        />
        <main className="flex-1">{renderPage()}</main>
      </div>
    </div>
  )
}
