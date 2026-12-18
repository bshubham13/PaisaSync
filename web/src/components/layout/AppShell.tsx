import { useEffect, useMemo, useState } from 'react'
import { Sidebar } from './Sidebar'
import { Topbar } from './Topbar'
import { DashboardPage } from '../../features/dashboard/DashboardPage'
import { TransactionsPage } from '../../features/transactions/TransactionsPage'
import { TransactionForm, type TransactionFormValues } from '../../features/transactions/components/TransactionForm'
import { AccountsPage } from '../../features/accounts/AccountsPage'
import type { AccountFormValues } from '../../features/accounts/components/AccountForm'
import { BudgetsPage } from '../../features/budgets/BudgetsPage'
import type { BudgetFormValues } from '../../features/budgets/components/BudgetForm'
import { AnalyticsPage } from '../../features/analytics/AnalyticsPage'
import { SettingsPage } from '../../features/settings/SettingsPage'
import type { CategoryFormValues } from '../../features/settings/components/CategoryForm'
import { nextTransactionId } from '../../lib/transactionIds'
import { localStorageTransactionStorage } from '../../lib/transactionStorage'
import { localStorageAccountStorage } from '../../lib/accountStorage'
import { deriveAccountBalances, nextAccountId } from '../../lib/accountBalance'
import { localStorageBudgetStorage } from '../../lib/budgetStorage'
import { nextBudgetId } from '../../lib/budgetProgress'
import { localStorageCategoryStorage, mergeCategories } from '../../lib/categoryStorage'
import { isCategoryInUse, nextCustomCategoryId, validateCategoryName } from '../../lib/categoryLifecycle'
import { findCategory, LEGACY_CATEGORY_ID_MAP, resolveCategory } from '../../lib/categoryCatalog'
import { migrateLegacyCategoryData } from '../../lib/categoryMigration'
import type { Account } from '../../features/accounts/types'
import type { Budget } from '../../features/budgets/types'
import type { Category } from '../../features/categories/types'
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
  settings: { title: 'Settings', subtitle: 'Preferences and category management' },
}

export function AppShell() {
  const [active, setActive] = useState<NavId>('overview')
  const [navOpen, setNavOpen] = useState(false)

  // Run recoverable legacy category migration once before loading persisted stores.
  useState(() => migrateLegacyCategoryData())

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

  // Live category catalog (built-in + persisted custom categories).
  const [customCategories, setCustomCategories] = useState<Category[]>(() =>
    localStorageCategoryStorage.loadCustom(),
  )
  const categories = useMemo(() => mergeCategories(customCategories), [customCategories])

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

  function buildValidatedTransaction(id: string, values: TransactionFormValues): MockTransaction | null {
    if (values.classification === 'TRANSFER') {
      const fromAcc = accounts.find((a) => a.id === values.fromAccountId)
      const toAcc = accounts.find((a) => a.id === values.toAccountId)
      if (!fromAcc || !toAcc || fromAcc.id === toAcc.id) {
        setToast('Choose two valid distinct accounts for the transfer')
        return null
      }
      return {
        id,
        merchant: `Transfer: ${fromAcc.name} → ${toAcc.name}`,
        date: values.date,
        type: 'debit',
        classification: 'TRANSFER',
        amount: values.amount,
        fromAccountId: fromAcc.id,
        toAccountId: toAcc.id,
        description: values.description,
      }
    }

    const accountExists = accounts.some((a) => a.id === values.accountId)
    if (!values.accountId || !accountExists) {
      setToast('Selected account no longer exists')
      return null
    }

    if (values.classification === 'LOAN_RECEIVED') {
      return {
        id,
        merchant: values.merchant,
        date: values.date,
        type: 'credit',
        classification: 'LOAN_RECEIVED',
        amount: values.amount,
        accountId: values.accountId,
        description: values.description,
      }
    }

    const rawCategory = values.category ?? ''
    const categoryId = LEGACY_CATEGORY_ID_MAP[rawCategory] ?? rawCategory
    if (!categoryId.trim()) {
      setToast('Choose a valid category')
      return null
    }

    return {
      id,
      merchant: values.merchant,
      category: categoryId,
      date: values.date,
      type: values.classification === 'INCOME' ? 'credit' : 'debit',
      classification: values.classification,
      amount: values.amount,
      accountId: values.accountId,
      description: values.description,
    }
  }

  const onAddTransaction = (values: TransactionFormValues) => {
    const tx = buildValidatedTransaction(nextTransactionId(transactions), values)
    if (!tx) return
    const next = [tx, ...transactions]
    const saved = localStorageTransactionStorage.saveAll(next)
    setTransactions(next)
    setShowAdd(false)
    setToast(
      saved
        ? `${tx.merchant} added`
        : `${tx.merchant} added for this session (could not save locally)`,
    )
  }

  const onUpdateTransaction = (id: string, values: TransactionFormValues) => {
    const tx = buildValidatedTransaction(id, values)
    if (!tx) return
    const next = transactions.map((t) => (t.id === id ? tx : t))
    const saved = localStorageTransactionStorage.saveAll(next)
    setTransactions(next)
    setToast(
      saved
        ? `${tx.merchant} updated`
        : `${tx.merchant} updated for this session (could not save locally)`,
    )
  }

  const onDeleteTransaction = (id: string) => {
    const target = transactions.find((t) => t.id === id)
    const next = transactions.filter((t) => t.id !== id)
    const saved = localStorageTransactionStorage.saveAll(next)
    setTransactions(next)
    const label = target?.merchant ?? 'Transaction'
    setToast(
      saved
        ? `${label} deleted`
        : `${label} deleted for this session (could not save locally)`,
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
    if (
      transactions.some(
        (tx) => tx.accountId === id || tx.fromAccountId === id || tx.toAccountId === id,
      )
    ) {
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
    // Stage 3 compatibility adapter: normalize known legacy form labels to stable IDs.
    const categoryId = LEGACY_CATEGORY_ID_MAP[values.category] ?? values.category
    const matchedCategory = findCategory(categoryId, categories)
    if (!matchedCategory || matchedCategory.type !== 'expense' || !Number.isFinite(values.limit) || values.limit <= 0) {
      return
    }
    const duplicate = budgets.some(
      (b) => b.month === values.month && b.category.toLowerCase() === matchedCategory.id.toLowerCase(),
    )
    if (duplicate) {
      setToast('A budget for this category and month already exists')
      return
    }
    const budget: Budget = {
      id: nextBudgetId(budgets),
      month: values.month,
      category: matchedCategory.id,
      limit: values.limit,
    }
    const next = [...budgets, budget]
    const saved = localStorageBudgetStorage.saveAll(next)
    setBudgets(next)
    setToast(
      saved
        ? `${matchedCategory.name} budget added`
        : `${matchedCategory.name} budget added for this session (could not save locally)`,
    )
  }

  const onUpdateBudget = (id: string, values: BudgetFormValues) => {
    const existingBudget = budgets.find((b) => b.id === id)
    if (!existingBudget) return

    const categoryId = LEGACY_CATEGORY_ID_MAP[values.category] ?? values.category
    const matchedCategory = findCategory(categoryId, categories)

    // Allow preserving an existing budget's unchanged unknown legacy category string,
    // while still rejecting any newly introduced unknown or non-expense category.
    const isPreservedUnknown =
      !matchedCategory &&
      values.category.trim().length > 0 &&
      values.category === existingBudget.category

    if (
      ((!matchedCategory || matchedCategory.type !== 'expense') && !isPreservedUnknown) ||
      !Number.isFinite(values.limit) ||
      values.limit <= 0
    ) {
      return
    }

    const resolvedCategoryId = matchedCategory ? matchedCategory.id : existingBudget.category
    const displayCategoryName = matchedCategory
      ? matchedCategory.name
      : resolveCategory(existingBudget.category, categories).name

    const duplicate = budgets.some(
      (b) =>
        b.id !== id &&
        b.month === values.month &&
        b.category.toLowerCase() === resolvedCategoryId.toLowerCase(),
    )
    if (duplicate) {
      setToast('A budget for this category and month already exists')
      return
    }
    const next = budgets.map((b) =>
      b.id === id
        ? { ...b, month: values.month, category: resolvedCategoryId, limit: values.limit }
        : b,
    )
    const saved = localStorageBudgetStorage.saveAll(next)
    setBudgets(next)
    setToast(
      saved
        ? `${displayCategoryName} budget updated`
        : `${displayCategoryName} budget updated for this session (could not save locally)`,
    )
  }

  const onDeleteBudget = (id: string) => {
    const target = budgets.find((b) => b.id === id)
    const next = budgets.filter((b) => b.id !== id)
    const saved = localStorageBudgetStorage.saveAll(next)
    setBudgets(next)
    const label = target ? `${resolveCategory(target.category, categories).name} budget` : 'Budget'
    setToast(
      saved
        ? `${label} deleted`
        : `${label} deleted for this session (could not save locally)`,
    )
  }

  const onAddCategory = (values: CategoryFormValues) => {
    const err = validateCategoryName(values.name, values.type, categories)
    if (err) {
      setToast(err)
      return
    }
    const category: Category = {
      id: nextCustomCategoryId(categories),
      name: values.name.trim(),
      type: values.type,
      isBuiltIn: false,
      isArchived: false,
      iconKey: values.type === 'income' ? 'circle_dollar' : 'banknote',
      accentClass: values.type === 'income' ? 'bg-pos/10 text-pos' : 'bg-accent/10 text-accent',
    }
    const nextCustom = [...customCategories, category]
    const saved = localStorageCategoryStorage.saveCustom(nextCustom)
    setCustomCategories(nextCustom)
    setToast(
      saved
        ? `${category.name} category added`
        : `${category.name} added for this session (could not save locally)`,
    )
  }

  const onRenameCategory = (id: string, name: string) => {
    const target = customCategories.find((c) => c.id === id && !c.isBuiltIn)
    if (!target) {
      setToast('Built-in categories cannot be renamed')
      return
    }
    const err = validateCategoryName(name, target.type, categories, id)
    if (err) {
      setToast(err)
      return
    }
    const trimmed = name.trim()
    const nextCustom = customCategories.map((c) => (c.id === id ? { ...c, name: trimmed } : c))
    const saved = localStorageCategoryStorage.saveCustom(nextCustom)
    setCustomCategories(nextCustom)
    setToast(
      saved
        ? `${trimmed} updated`
        : `${trimmed} updated for this session (could not save locally)`,
    )
  }

  const onArchiveCategory = (id: string) => {
    const target = customCategories.find((c) => c.id === id && !c.isBuiltIn)
    if (!target) {
      setToast('Built-in categories cannot be archived')
      return
    }
    const nextCustom = customCategories.map((c) => (c.id === id ? { ...c, isArchived: true } : c))
    const saved = localStorageCategoryStorage.saveCustom(nextCustom)
    setCustomCategories(nextCustom)
    setToast(
      saved
        ? `${target.name} archived`
        : `${target.name} archived for this session (could not save locally)`,
    )
  }

  const onRestoreCategory = (id: string) => {
    const target = customCategories.find((c) => c.id === id && !c.isBuiltIn)
    if (!target) return
    const nextCustom = customCategories.map((c) => (c.id === id ? { ...c, isArchived: false } : c))
    const saved = localStorageCategoryStorage.saveCustom(nextCustom)
    setCustomCategories(nextCustom)
    setToast(
      saved
        ? `${target.name} restored`
        : `${target.name} restored for this session (could not save locally)`,
    )
  }

  const onDeleteCategory = (id: string) => {
    const target = customCategories.find((c) => c.id === id && !c.isBuiltIn)
    if (!target) {
      setToast('Built-in categories cannot be deleted')
      return
    }
    if (isCategoryInUse(id, transactions, budgets)) {
      setToast('Used categories cannot be deleted — archive instead')
      return
    }
    const nextCustom = customCategories.filter((c) => c.id !== id)
    const saved = localStorageCategoryStorage.saveCustom(nextCustom)
    setCustomCategories(nextCustom)
    setToast(
      saved
        ? `${target.name} deleted`
        : `${target.name} deleted for this session (could not save locally)`,
    )
  }

  function renderPage() {
    if (active === 'overview') {
      return (
        <DashboardPage
          transactions={transactions}
          accounts={accountsWithBalances}
          budgets={budgets}
          categories={categories}
          onNavigateTransactions={() => navigate('transactions')}
          onNavigateAccounts={() => navigate('accounts')}
          onNavigateBudgets={() => navigate('budgets')}
        />
      )
    }
    if (active === 'transactions') {
      return (
        <TransactionsPage
          transactions={transactions}
          accounts={accounts}
          categories={categories}
          onUpdateTransaction={onUpdateTransaction}
          onDeleteTransaction={onDeleteTransaction}
        />
      )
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
          categories={categories}
          onAddBudget={onAddBudget}
          onUpdateBudget={onUpdateBudget}
          onDeleteBudget={onDeleteBudget}
        />
      )
    }
    if (active === 'analytics') {
      return <AnalyticsPage transactions={transactions} categories={categories} />
    }
    return (
      <SettingsPage
        categories={categories}
        transactions={transactions}
        budgets={budgets}
        onAddCategory={onAddCategory}
        onRenameCategory={onRenameCategory}
        onArchiveCategory={onArchiveCategory}
        onRestoreCategory={onRestoreCategory}
        onDeleteCategory={onDeleteCategory}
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
          categories={categories}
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
