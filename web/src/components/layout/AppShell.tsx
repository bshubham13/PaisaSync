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
import {
  accountsApi,
  ApiError,
  budgetsApi,
  categoriesApi,
  isApiModeEnabled,
  mapAccountDto,
  mapBudgetProgressDto,
  mapCategoryDto,
  mapTransactionDto,
  toPaise,
  transactionsApi,
  type TransactionRequestDto,
} from '../../lib/api'
import type { Account, AccountWithBalance } from '../../features/accounts/types'
import type { Budget, BudgetProgress } from '../../features/budgets/types'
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
  const apiMode = isApiModeEnabled()
  const [active, setActive] = useState<NavId>('overview')
  const [navOpen, setNavOpen] = useState(false)

  // Run recoverable legacy category migration once before loading persisted mock stores.
  useState(() => {
    if (!apiMode) migrateLegacyCategoryData()
  })

  // Live transaction list — single source of truth for Dashboard and Transactions.
  // Restores persisted user transactions merged with static mock data (mock mode only).
  const [transactions, setTransactions] = useState<MockTransaction[]>(() =>
    apiMode ? [] : localStorageTransactionStorage.loadAll(),
  )

  // Live accounts list — single source of truth owned by AppShell.
  const [mockAccounts, setMockAccounts] = useState<Account[]>(() =>
    apiMode ? [] : localStorageAccountStorage.loadAll(),
  )
  const [apiAccounts, setApiAccounts] = useState<AccountWithBalance[]>([])

  // Live monthly budgets list — single source of truth owned by AppShell.
  const [budgets, setBudgets] = useState<Budget[]>(() =>
    apiMode ? [] : localStorageBudgetStorage.loadAll(),
  )
  const [apiBudgetProgress, setApiBudgetProgress] = useState<BudgetProgress[]>([])

  // Live category catalog (built-in + persisted custom categories).
  const [customCategories, setCustomCategories] = useState<Category[]>(() =>
    apiMode ? [] : localStorageCategoryStorage.loadCustom(),
  )
  const [apiCategories, setApiCategories] = useState<Category[]>([])

  const [apiLoading, setApiLoading] = useState(apiMode)
  const [apiError, setApiError] = useState<string | null>(null)
  const [apiReloadToken, setApiReloadToken] = useState(0)

  const mockAccountsWithBalances = useMemo(
    () => deriveAccountBalances(mockAccounts, transactions),
    [mockAccounts, transactions],
  )
  const mockCategories = useMemo(() => mergeCategories(customCategories), [customCategories])

  const accounts: Account[] = apiMode ? apiAccounts : mockAccounts
  const accountsWithBalances: AccountWithBalance[] = apiMode ? apiAccounts : mockAccountsWithBalances
  const categories: Category[] = apiMode ? apiCategories : mockCategories

  useEffect(() => {
    if (!apiMode) return
    const controller = new AbortController()
    setApiLoading(true)
    setApiError(null)

    Promise.all([
      accountsApi.list(controller.signal),
      categoriesApi.list({ includeArchived: true }, controller.signal),
      transactionsApi.listAll(undefined, controller.signal),
      budgetsApi.list(undefined, controller.signal),
    ])
      .then(([accountDtos, categoryDtos, txDtos, budgetListDto]) => {
        if (controller.signal.aborted) return
        const mappedBudgets = budgetListDto.items.map(mapBudgetProgressDto)
        setApiAccounts(accountDtos.map(mapAccountDto))
        setApiCategories(categoryDtos.map(mapCategoryDto))
        setTransactions(txDtos.map(mapTransactionDto))
        setApiBudgetProgress(mappedBudgets)
        setBudgets(mappedBudgets)
        setApiLoading(false)
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted) return
        const message = err instanceof Error ? err.message : 'Could not load data from server'
        setApiError(message)
        setApiLoading(false)
      })

    return () => controller.abort()
  }, [apiMode, apiReloadToken])

  const refreshAccountsAndCategories = () => {
    void Promise.all([
      accountsApi.list(),
      categoriesApi.list({ includeArchived: true }),
      budgetsApi.list(),
    ])
      .then(([accountDtos, categoryDtos, budgetListDto]) => {
        const mappedBudgets = budgetListDto.items.map(mapBudgetProgressDto)
        setApiAccounts(accountDtos.map(mapAccountDto))
        setApiCategories(categoryDtos.map(mapCategoryDto))
        setApiBudgetProgress(mappedBudgets)
        setBudgets(mappedBudgets)
      })
      .catch(() => {
        // Keep current UI state if background refresh fails; mutation already succeeded.
      })
  }

  const refreshBudgetsAndCategories = () => {
    void Promise.all([budgetsApi.list(), categoriesApi.list({ includeArchived: true })])
      .then(([budgetListDto, categoryDtos]) => {
        const mappedBudgets = budgetListDto.items.map(mapBudgetProgressDto)
        setApiBudgetProgress(mappedBudgets)
        setBudgets(mappedBudgets)
        setApiCategories(categoryDtos.map(mapCategoryDto))
      })
      .catch(() => {
        // Keep current UI state if background refresh fails; mutation already succeeded.
      })
  }

  const toTransactionRequestDto = (values: TransactionFormValues): TransactionRequestDto => {
    const amountPaise = toPaise(values.amount)
    const description = values.description?.trim() ? values.description.trim() : null

    if (values.classification === 'TRANSFER') {
      return {
        classification: 'TRANSFER',
        legacyType: 'debit',
        amountPaise,
        txDate: values.date,
        categoryId: null,
        accountId: null,
        fromAccountId: values.fromAccountId ?? null,
        toAccountId: values.toAccountId ?? null,
        description,
      }
    }

    if (values.classification === 'LOAN_RECEIVED') {
      return {
        classification: 'LOAN_RECEIVED',
        legacyType: 'credit',
        amountPaise,
        merchant: values.merchant,
        txDate: values.date,
        categoryId: null,
        accountId: values.accountId ?? null,
        fromAccountId: null,
        toAccountId: null,
        description,
      }
    }

    return {
      classification: values.classification,
      legacyType: values.classification === 'INCOME' ? 'credit' : 'debit',
      amountPaise,
      merchant: values.merchant,
      txDate: values.date,
      categoryId: values.category ?? null,
      accountId: values.accountId ?? null,
      fromAccountId: null,
      toAccountId: null,
      description,
    }
  }

  const showApiError = (err: unknown, fallback: string) => {
    if (err instanceof ApiError) {
      setToast(err.message)
      return
    }
    setToast(err instanceof Error && err.message ? err.message : fallback)
  }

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
    if (apiMode) {
      let payload: TransactionRequestDto
      try {
        payload = toTransactionRequestDto(values)
      } catch (err: unknown) {
        showApiError(err, 'Invalid transaction amount')
        return
      }
      void transactionsApi
        .create(payload)
        .then((dto) => {
          const created = mapTransactionDto(dto)
          setTransactions((prev) => [created, ...prev])
          setShowAdd(false)
          setToast(`${created.merchant} added`)
          refreshAccountsAndCategories()
        })
        .catch((err: unknown) => showApiError(err, 'Could not add transaction'))
      return
    }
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
    if (apiMode) {
      let payload: TransactionRequestDto
      try {
        payload = toTransactionRequestDto(values)
      } catch (err: unknown) {
        showApiError(err, 'Invalid transaction amount')
        return
      }
      void transactionsApi
        .update(id, payload)
        .then((dto) => {
          const updated = mapTransactionDto(dto)
          setTransactions((prev) => prev.map((t) => (t.id === id ? updated : t)))
          setToast(`${updated.merchant} updated`)
          refreshAccountsAndCategories()
        })
        .catch((err: unknown) => showApiError(err, 'Could not update transaction'))
      return
    }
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
    if (apiMode) {
      const target = transactions.find((t) => t.id === id)
      void transactionsApi
        .delete(id)
        .then(() => {
          setTransactions((prev) => prev.filter((t) => t.id !== id))
          setToast(`${target?.merchant ?? 'Transaction'} deleted`)
          refreshAccountsAndCategories()
        })
        .catch((err: unknown) => showApiError(err, 'Could not delete transaction'))
      return
    }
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
    if (apiMode) {
      void accountsApi
        .create({
          name: values.name,
          type: values.type,
          openingBalancePaise: toPaise(values.openingBalance),
        })
        .then((dto) => {
          const created = mapAccountDto(dto)
          setApiAccounts((prev) => [...prev, created])
          setToast(`${created.name} added`)
        })
        .catch((err: unknown) => showApiError(err, 'Could not add account'))
      return
    }
    const account: Account = {
      id: nextAccountId(mockAccounts),
      name: values.name,
      type: values.type,
      openingBalance: values.openingBalance,
    }
    const next = [...mockAccounts, account]
    const saved = localStorageAccountStorage.saveAll(next)
    setMockAccounts(next)
    setToast(
      saved
        ? `${values.name} added`
        : `${values.name} added for this session (could not save locally)`,
    )
  }

  const onUpdateAccount = (id: string, values: AccountFormValues) => {
    if (apiMode) {
      void accountsApi
        .update(id, {
          name: values.name,
          type: values.type,
          openingBalancePaise: toPaise(values.openingBalance),
        })
        .then((dto) => {
          const updated = mapAccountDto(dto)
          setApiAccounts((prev) => prev.map((a) => (a.id === id ? updated : a)))
          setToast(`${updated.name} updated`)
        })
        .catch((err: unknown) => showApiError(err, 'Could not update account'))
      return
    }
    const next = mockAccounts.map((a) =>
      a.id === id
        ? { ...a, name: values.name, type: values.type, openingBalance: values.openingBalance }
        : a,
    )
    const saved = localStorageAccountStorage.saveAll(next)
    setMockAccounts(next)
    setToast(
      saved
        ? `${values.name} updated`
        : `${values.name} updated for this session (could not save locally)`,
    )
  }

  const onDeleteAccount = (id: string) => {
    if (apiMode) {
      const target = apiAccounts.find((a) => a.id === id)
      void accountsApi
        .delete(id)
        .then(() => {
          setApiAccounts((prev) => prev.filter((a) => a.id !== id))
          setToast(`${target?.name ?? 'Account'} deleted`)
        })
        .catch((err: unknown) => showApiError(err, 'Could not delete account'))
      return
    }
    if (
      transactions.some(
        (tx) => tx.accountId === id || tx.fromAccountId === id || tx.toAccountId === id,
      )
    ) {
      setToast('Cannot delete an account with linked transactions')
      return
    }
    const target = mockAccounts.find((a) => a.id === id)
    const next = mockAccounts.filter((a) => a.id !== id)
    const saved = localStorageAccountStorage.saveAll(next)
    setMockAccounts(next)
    const label = target?.name ?? 'Account'
    setToast(
      saved
        ? `${label} deleted`
        : `${label} deleted for this session (could not save locally)`,
    )
  }

  const onAddBudget = (values: BudgetFormValues) => {
    if (apiMode) {
      let limitPaise: number
      try {
        limitPaise = toPaise(values.limit)
      } catch (err: unknown) {
        showApiError(err, 'Invalid budget limit')
        return
      }
      void budgetsApi
        .create({ month: values.month, categoryId: values.category, limitPaise })
        .then((dto) => {
          const created = mapBudgetProgressDto(dto)
          setApiBudgetProgress((prev) => [...prev, created])
          setBudgets((prev) => [...prev, created])
          setToast(`${resolveCategory(created.category, categories).name} budget added`)
          refreshBudgetsAndCategories()
        })
        .catch((err: unknown) => showApiError(err, 'Could not add budget'))
      return
    }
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
    if (apiMode) {
      let limitPaise: number
      try {
        limitPaise = toPaise(values.limit)
      } catch (err: unknown) {
        showApiError(err, 'Invalid budget limit')
        return
      }
      void budgetsApi
        .update(id, { month: values.month, categoryId: values.category, limitPaise })
        .then((dto) => {
          const updated = mapBudgetProgressDto(dto)
          setApiBudgetProgress((prev) => prev.map((b) => (b.id === id ? updated : b)))
          setBudgets((prev) => prev.map((b) => (b.id === id ? updated : b)))
          setToast(`${resolveCategory(updated.category, categories).name} budget updated`)
          refreshBudgetsAndCategories()
        })
        .catch((err: unknown) => showApiError(err, 'Could not update budget'))
      return
    }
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
    if (apiMode) {
      const target = budgets.find((b) => b.id === id)
      void budgetsApi
        .delete(id)
        .then(() => {
          setApiBudgetProgress((prev) => prev.filter((b) => b.id !== id))
          setBudgets((prev) => prev.filter((b) => b.id !== id))
          const label = target
            ? `${resolveCategory(target.category, categories).name} budget`
            : 'Budget'
          setToast(`${label} deleted`)
          refreshBudgetsAndCategories()
        })
        .catch((err: unknown) => showApiError(err, 'Could not delete budget'))
      return
    }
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
    if (apiMode) {
      void categoriesApi
        .create({ name: values.name.trim(), type: values.type })
        .then((dto) => {
          const created = mapCategoryDto(dto)
          setApiCategories((prev) => [...prev, created])
          setToast(`${created.name} category added`)
        })
        .catch((err: unknown) => showApiError(err, 'Could not add category'))
      return
    }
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
    if (apiMode) {
      void categoriesApi
        .rename(id, { name: name.trim() })
        .then((dto) => {
          const updated = mapCategoryDto(dto)
          setApiCategories((prev) => prev.map((c) => (c.id === id ? updated : c)))
          setToast(`${updated.name} updated`)
        })
        .catch((err: unknown) => showApiError(err, 'Could not rename category'))
      return
    }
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
    if (apiMode) {
      void categoriesApi
        .archive(id)
        .then((dto) => {
          const updated = mapCategoryDto(dto)
          setApiCategories((prev) => prev.map((c) => (c.id === id ? updated : c)))
          setToast(`${updated.name} archived`)
        })
        .catch((err: unknown) => showApiError(err, 'Could not archive category'))
      return
    }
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
    if (apiMode) {
      void categoriesApi
        .restore(id)
        .then((dto) => {
          const updated = mapCategoryDto(dto)
          setApiCategories((prev) => prev.map((c) => (c.id === id ? updated : c)))
          setToast(`${updated.name} restored`)
        })
        .catch((err: unknown) => showApiError(err, 'Could not restore category'))
      return
    }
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
    if (apiMode) {
      const target = apiCategories.find((c) => c.id === id)
      void categoriesApi
        .delete(id)
        .then(() => {
          setApiCategories((prev) => prev.filter((c) => c.id !== id))
          setToast(`${target?.name ?? 'Category'} deleted`)
        })
        .catch((err: unknown) => showApiError(err, 'Could not delete category'))
      return
    }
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
          budgetProgressOverride={apiMode ? apiBudgetProgress : undefined}
          onAddBudget={onAddBudget}
          onUpdateBudget={onUpdateBudget}
          onDeleteBudget={onDeleteBudget}
        />
      )
    }
    if (active === 'analytics') {
      return <AnalyticsPage transactions={transactions} categories={categories} apiMode={apiMode} />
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
        <main className="flex-1">
          {apiMode && apiLoading && (
            <div
              role="status"
              className="mx-auto mt-4 w-full max-w-6xl px-4 text-sm text-faint sm:px-6"
            >
              Loading accounts and categories…
            </div>
          )}
          {apiMode && apiError && (
            <div
              role="alert"
              className="mx-auto mt-4 flex w-full max-w-6xl items-center justify-between gap-3 px-4 sm:px-6"
            >
              <div className="flex flex-1 items-center justify-between gap-3 rounded-xl border border-border bg-surface px-4 py-3 text-sm text-foreground">
                <span>{apiError}</span>
                <button
                  type="button"
                  onClick={() => setApiReloadToken((t) => t + 1)}
                  className="rounded-lg border border-border px-3 py-1 text-xs font-medium text-foreground hover:bg-surface-2"
                >
                  Retry
                </button>
              </div>
            </div>
          )}
          {renderPage()}
        </main>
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
