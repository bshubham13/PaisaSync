/**
 * Safe integer paise <-> decimal INR conversion utilities.
 * Backend stores and returns all monetary values as integer paise (BIGINT).
 */

export function toPaise(amountInr: number): number {
  if (!Number.isFinite(amountInr)) {
    throw new RangeError(`Expected a finite INR amount, received: ${amountInr}`)
  }
  const paise = Math.round(amountInr * 100)
  if (!Number.isSafeInteger(paise)) {
    throw new RangeError(`Amount exceeds safe integer paise range: ${amountInr}`)
  }
  return paise
}

export function fromPaise(amountPaise: number): number {
  if (!Number.isFinite(amountPaise)) {
    throw new RangeError(`Expected a finite paise amount, received: ${amountPaise}`)
  }
  if (!Number.isSafeInteger(amountPaise)) {
    throw new RangeError(`Paise value is not a safe integer: ${amountPaise}`)
  }
  return amountPaise / 100
}
