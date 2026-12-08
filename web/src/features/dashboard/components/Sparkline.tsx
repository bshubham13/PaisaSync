interface SparklineProps {
  data: number[]
  /** Tailwind text-color class to drive the stroke via currentColor. */
  colorClass?: string
  className?: string
  'aria-hidden'?: boolean
}

/** Minimal dependency-free inline sparkline for KPI indicators. */
export function Sparkline({
  data,
  colorClass = 'text-muted',
  className = '',
}: SparklineProps) {
  if (data.length < 2) return null

  const w = 80
  const h = 28
  const min = Math.min(...data)
  const max = Math.max(...data)
  const range = max - min || 1

  const points = data
    .map((v, i) => {
      const x = (i / (data.length - 1)) * w
      const y = h - 2 - ((v - min) / range) * (h - 4)
      return `${x.toFixed(1)},${y.toFixed(1)}`
    })
    .join(' ')

  return (
    <svg
      viewBox={`0 0 ${w} ${h}`}
      preserveAspectRatio="none"
      className={`h-7 w-20 shrink-0 ${colorClass} ${className}`}
      aria-hidden="true"
    >
      <polyline
        points={points}
        fill="none"
        stroke="currentColor"
        strokeWidth="1.5"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  )
}
