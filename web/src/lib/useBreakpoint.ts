import { useEffect, useState } from 'react'

/**
 * Tracks whether the viewport is at or above a Tailwind breakpoint.
 *
 * The argument is the Tailwind prefix width in px (sm=640, md=768, lg=1024,
 * xl=1280, 2xl=1536). Used to make small, data-level decisions on mobile that
 * would be awkward to express purely in CSS (e.g. how many transaction rows to
 * show). Returns `true` once the media query matches, SSR-safe.
 */
export function useBreakpoint(px: number): boolean {
  const query = `(min-width: ${px}px)`

  // Default to desktop (true) on the first render so non-hydrated output never
  // flashes the mobile variant.
  const [matches, setMatches] = useState<boolean>(() => {
    if (typeof window === 'undefined') return true
    return window.matchMedia(query).matches
  })

  useEffect(() => {
    const mql = window.matchMedia(query)
    const onChange = (e: MediaQueryListEvent) => setMatches(e.matches)
    setMatches(mql.matches)
    mql.addEventListener('change', onChange)
    return () => mql.removeEventListener('change', onChange)
  }, [query])

  return matches
}
