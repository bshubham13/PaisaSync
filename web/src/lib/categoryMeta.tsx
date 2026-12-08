import {
  Banknote,
  Car,
  CircleDollarSign,
  Clapperboard,
  HeartPulse,
  House,
  ShoppingBag,
  UtensilsCrossed,
  type LucideIcon,
} from 'lucide-react'

export interface CategoryMeta {
  icon: LucideIcon
  accentClass: string
}

/** Merchant/category icon treatment — kept inside the theme family. */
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
  return CATEGORY_META[category] ?? FALLBACK_META
}
