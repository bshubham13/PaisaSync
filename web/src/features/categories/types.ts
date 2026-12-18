export type CategoryType = 'expense' | 'income'

export type CategoryIconKey =
  | 'receipt'
  | 'landmark'
  | 'clapperboard'
  | 'utensils'
  | 'fuel'
  | 'shopping_cart'
  | 'heart_pulse'
  | 'shield_check'
  | 'trending_up'
  | 'sparkles'
  | 'house'
  | 'shopping_bag'
  | 'car'
  | 'plane'
  | 'graduation_cap'
  | 'gift'
  | 'repeat'
  | 'banknote'
  | 'briefcase'
  | 'building'
  | 'laptop'
  | 'percent'
  | 'rotate_ccw'
  | 'receipt_text'
  | 'badge_percent'
  | 'wallet'
  | 'circle_dollar'

/**
 * Transaction category entity.
 * `id` is permanent and independent of `name` so renames never break history.
 */
export interface Category {
  id: string
  name: string
  type: CategoryType
  isBuiltIn: boolean
  isArchived: boolean
  iconKey: CategoryIconKey
  accentClass: string
  /** Optional server-derived usage flag (API mode); falls back to local check when omitted. */
  inUse?: boolean
}

/** Display-safe resolved category returned by `resolveCategory()`. */
export interface ResolvedCategory {
  id: string
  name: string
  type: CategoryType | null
  isBuiltIn: boolean
  isArchived: boolean
  isKnown: boolean
  iconKey: CategoryIconKey
  accentClass: string
}
