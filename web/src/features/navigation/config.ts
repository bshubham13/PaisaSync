import {
  LayoutGrid,
  ArrowLeftRight,
  Wallet,
  PiggyBank,
  TrendingUp,
  Settings,
} from 'lucide-react'

export type NavId =
  | 'overview'
  | 'transactions'
  | 'accounts'
  | 'budgets'
  | 'analytics'
  | 'settings'

export interface NavItem {
  id: NavId
  label: string
  icon: typeof LayoutGrid
}

export const NAV_ITEMS: NavItem[] = [
  { id: 'overview', label: 'Overview', icon: LayoutGrid },
  { id: 'transactions', label: 'Transactions', icon: ArrowLeftRight },
  { id: 'accounts', label: 'Accounts', icon: Wallet },
  { id: 'budgets', label: 'Budgets', icon: PiggyBank },
  { id: 'analytics', label: 'Analytics', icon: TrendingUp },
]

export const SETTINGS_ITEM: NavItem = {
  id: 'settings',
  label: 'Settings',
  icon: Settings,
}
