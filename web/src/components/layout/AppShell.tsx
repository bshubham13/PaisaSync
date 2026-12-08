import { useEffect, useMemo, useState } from 'react'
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
import { TransactionForm, type TransactionFormValues } from '../../features/transactions/components/TransactionForm'
import { AccountsPage } from '../../features/accounts/AccountsPage'
import type { AccountFormValues } from '../../features/accounts/components/AccountForm'
import { BudgetsPage } from '../../features/budgets/BudgetsPage'
import { BUDGET_EXPENSE_CATEGORIES, type BudgetFormValues } from '../../features/budgets/components/BudgetForm'
import { AnalyticsPage } from '../../features/analytics/AnalyticsPage'
import { PlaceholderPage } from '../../features/placeholder/PlaceholderPage'
import { nextTransactionId } from '../../lib/transactionIds'
import { localStorageTransactionStorage } from '../../lib/transactionStorage'
import { localStorageAccountStorage } from '../../lib/accountStorage'
import { deriveAccountBalances, nextAccountId } from '../../lib/accountBalance'
import { localStorageBudgetStorage } from '../../lib/budgetStorage'
import { nextBudgetId } from '../../lib/budgetProgress'
import type { Account } from '../../features/accounts/types'
import type { Budget } from '../../features/budgets/types'
import type { MockTransaction } from '../../features/dashboard/mockData'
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

  // Live transaction list — single source of truth for Dashboard and Transactions.
  // Restores persisted user transactions merged with static mock data.
  const [transactions, setTransactions] = useState<MockTransaction[]>(() =>
    localStorageTransactionStorage.loadAll(),
  )

  // Live accounts list — single source of truth owned by AppShell.
  const [accounts, setAccounts] = useState<Account[]>(() => localStorageAccountStorage.loadAll())
  const accountsWithBalances = useMemo(
    () => deriveAccountBalances(accounts, transactions),
    [accounts, transactions],
  )

  // Live monthly budgets list — single source of truth owned by AppShell.
  const [budgets, setBudgets] = useState<Budget[]>(() => localStorageBudgetStorage.loadAll())

  // Add-transaction dialog + success toast.
  const [showAdd, setShowAdd] = useState(false)
  const [toast, setToast] = useState<string | null>(null)

  // Auto-dismiss the success toast.
  useEffect(() => {
    if (!toast) return
    const t = setTimeout(() => setToast(null), 2600)
    return () => clearTimeout(t)
  }, [toast])

  const meta = PAGE_META[active]
  const navigate = (id: NavId) => {
    setActive(id)
    setNavOpen(false)
    setShowAdd(false)
  }

  const onAddTransaction = (values: TransactionFormValues) => {
    const tx: MockTransaction = {
      id: nextTransactionId(transactions),
      merchant: values.merchant,
      category: values.category,
      date: values.date,
      type: values.type,
      amount: values.amount,
      accountId: values.accountId,
      description: values.description,
    }
    const next = [tx, ...transactions]
    const saved = localStorageTransactionStorage.saveAll(next)
    setTransactions(next)
    setShowAdd(false)
    setToast(
      saved
        ? `${values.merchant} added`
        : `${values.merchant} added for this session (could not save locally)`,
    )
  }

  const onAddAccount = (values: AccountFormValues) => {
    const account: Account = {
      id: nextAccountId(accounts),
      name: values.name,
      type: values.type,
      openingBalance: values.openingBalance,
    }
    const next = [...accounts, account]
    const saved = localStorageAccountStorage.saveAll(next)
    setAccounts(next)
    setToast(
      saved
        ? `${values.name} added`
        : `${values.name} added for this session (could not save locally)`,
    )
  }

  const onUpdateAccount = (id: string, values: AccountFormValues) => {
    const next = accounts.map((a) =>
      a.id === id
        ? { ...a, name: values.name, type: values.type, openingBalance: values.openingBalance }
        : a,
    )
    const saved = localStorageAccountStorage.saveAll(next)
    setAccounts(next)
    setToast(
      saved
        ? `${values.name} updated`
        : `${values.name} updated for this session (could not save locally)`,
    )
  }

  const onDeleteAccount = (id: string) => {
    if (transactions.some((tx) => tx.accountId === id)) {
      setToast('Cannot delete an account with linked transactions')
      return
    }
    const target = accounts.find((a) => a.id === id)
    const next = accounts.filter((a) => a.id !== id)
    const saved = localStorageAccountStorage.saveAll(next)
    setAccounts(next)
    const label = target?.name ?? 'Account'
    setToast(
      saved
        ? `${label} deleted`
        : `${label} deleted for this session (could not save locally)`,
    )
  }

  const onAddBudget = (values: BudgetFormValues) => {
    if (!BUDGET_EXPENSE_CATEGORIES.includes(values.category) || !Number.isFinite(values.limit) || values.limit <= 0) {
      return
    }
    const duplicate = budgets.some(
      (b) => b.month === values.month && b.category.toLowerCase() === values.category.toLowerCase(),
    )
    if (duplicate) {
      setToast('A budget for this category and month already exists')
      return
    }
    const budget: Budget = {
      id: nextBudgetId(budgets),
      month: values.month,
      category: values.category,
      limit: values.limit,
    }
    const next = [...budgets, budget]
    const saved = localStorageBudgetStorage.saveAll(next)
    setBudgets(next)
    setToast(
      saved
        ? `${values.category} budget added`
        : `${values.category} budget added for this session (could not save locally)`,
    )
  }

  const onUpdateBudget = (id: string, values: BudgetFormValues) => {
    if (!BUDGET_EXPENSE_CATEGORIES.includes(values.category) || !Number.isFinite(values.limit) || values.limit <= 0) {
      return
    }
    const duplicate = budgets.some(
      (b) =>
        b.id !== id &&
        b.month === values.month &&
        b.category.toLowerCase() === values.category.toLowerCase(),
    )
    if (duplicate) {
      setToast('A budget for this category and month already exists')
      return
    }
    const next = budgets.map((b) =>
      b.id === id
        ? { ...b, month: values.month, category: values.category, limit: values.limit }
        : b,
    )
    const saved = localStorageBudgetStorage.saveAll(next)
    setBudgets(next)
    setToast(
      saved
        ? `${values.category} budget updated`
        : `${values.category} budget updated for this session (could not save locally)`,
    )
  }

  const onDeleteBudget = (id: string) => {
    const target = budgets.find((b) => b.id === id)
    const next = budgets.filter((b) => b.id !== id)
    const saved = localStorageBudgetStorage.saveAll(next)
    setBudgets(next)
    const label = target ? `${target.category} budget` : 'Budget'
    setToast(
      saved
        ? `${label} deleted`
        : `${label} deleted for this session (could not save locally)`,
    )
  }

  function renderPage() {
    if (active === 'overview') {
      return (
        <DashboardPage
          transactions={transactions}
          accounts={accountsWithBalances}
          budgets={budgets}
          onNavigateTransactions={() => navigate('transactions')}
          onNavigateAccounts={() => navigate('accounts')}
          onNavigateBudgets={() => navigate('budgets')}
        />
      )
    }
    if (active === 'transactions') {
      return <TransactionsPage transactions={transactions} accounts={accounts} />
    }
    if (active === 'accounts') {
      return (
        <AccountsPage
          accounts={accountsWithBalances}
          onAddAccount={onAddAccount}
          onUpdateAccount={onUpdateAccount}
          onDeleteAccount={onDeleteAccount}
        />
      )
    }
    if (active === 'budgets') {
      return (
        <BudgetsPage
          budgets={budgets}
          transactions={transactions}
          onAddBudget={onAddBudget}
          onUpdateBudget={onUpdateBudget}
          onDeleteBudget={onDeleteBudget}
        />
      )
    }
    if (active === 'analytics') {
      return <AnalyticsPage transactions={transactions} />
    }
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
      <Sidebar
        active={active}
        onNavigate={navigate}
        onAddTransaction={() => {
          setNavOpen(false)
          setShowAdd(true)
        }}
        open={navOpen}
        onClose={() => setNavOpen(false)}
      />
      <div className="flex min-w-0 flex-1 flex-col">
        <Topbar
          title={meta.title}
          subtitle={meta.subtitle}
          onOpenNav={() => setNavOpen(true)}
          onAddTransaction={active === 'transactions' ? () => setShowAdd(true) : undefined}
        />
        <main className="flex-1">{renderPage()}</main>
      </div>

      {showAdd && (
        <TransactionForm
          accounts={accounts}
          onClose={() => setShowAdd(false)}
          onSubmit={onAddTransaction}
        />
      )}

      {/* Success toast */}
      {toast && (
        <div
          role="status"
          className="fixed bottom-5 left-1/2 z-50 -translate-x-1/2 rounded-xl bg-foreground px-4 py-2.5 text-sm font-medium text-background shadow-lg"
        >
          {toast}
        </div>
      )}
    </div>
  )
}
