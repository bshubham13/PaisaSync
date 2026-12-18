import {
  BadgePercent,
  Banknote,
  Briefcase,
  Building2,
  Car,
  CircleDollarSign,
  Clapperboard,
  Fuel,
  Gift,
  GraduationCap,
  HeartPulse,
  House,
  Landmark,
  Laptop,
  Percent,
  Plane,
  Receipt,
  ReceiptText,
  Repeat,
  RotateCcw,
  ShieldCheck,
  ShoppingBag,
  ShoppingCart,
  Sparkles,
  TrendingUp,
  UtensilsCrossed,
  Wallet,
  type LucideIcon,
} from 'lucide-react'
import type { CategoryIconKey } from '../features/categories/types'
import { findCategory } from './categoryCatalog'

export interface CategoryMeta {
  icon: LucideIcon
  accentClass: string
}

const ICON_BY_KEY: Record<CategoryIconKey, LucideIcon> = {
  receipt: Receipt,
  landmark: Landmark,
  clapperboard: Clapperboard,
  utensils: UtensilsCrossed,
  fuel: Fuel,
  shopping_cart: ShoppingCart,
  heart_pulse: HeartPulse,
  shield_check: ShieldCheck,
  trending_up: TrendingUp,
  sparkles: Sparkles,
  house: House,
  shopping_bag: ShoppingBag,
  car: Car,
  plane: Plane,
  graduation_cap: GraduationCap,
  gift: Gift,
  repeat: Repeat,
  banknote: Banknote,
  briefcase: Briefcase,
  building: Building2,
  laptop: Laptop,
  percent: Percent,
  rotate_ccw: RotateCcw,
  receipt_text: ReceiptText,
  badge_percent: BadgePercent,
  wallet: Wallet,
  circle_dollar: CircleDollarSign,
}

export function categoryIcon(iconKey: CategoryIconKey): LucideIcon {
  return ICON_BY_KEY[iconKey] ?? Banknote
}

/**
 * Legacy category metadata map — preserved for backward compatibility with
 * existing forms, budgets, and mock data until Stage 4 UI integration.
 */
export const CATEGORY_META: Record<string, CategoryMeta> = {
  'Food & Dining': { icon: UtensilsCrossed, accentClass: 'bg-accent/10 text-accent' },
  Shopping: { icon: ShoppingBag, accentClass: 'bg-info/10 text-info' },
  Transport: { icon: Car, accentClass: 'bg-chart-sky/10 text-chart-sky' },
  Health: { icon: HeartPulse, accentClass: 'bg-chart-coral/10 text-chart-coral' },
  Entertainment: { icon: Clapperboard, accentClass: 'bg-chart-lilac/10 text-chart-lilac' },
  'Rent & Housing': { icon: House, accentClass: 'bg-muted/15 text-muted' },
  Income: { icon: CircleDollarSign, accentClass: 'bg-pos/10 text-pos' },
}

export const FALLBACK_META: CategoryMeta = { icon: Banknote, accentClass: 'bg-muted/15 text-muted' }

export function categoryMeta(category: string): CategoryMeta {
  const legacy = CATEGORY_META[category]
  if (legacy) return legacy

  const builtIn = findCategory(category)
  if (builtIn) {
    return {
      icon: categoryIcon(builtIn.iconKey),
      accentClass: builtIn.accentClass,
    }
  }

  return FALLBACK_META
}
