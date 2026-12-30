import { useCallback, useEffect, useState } from 'react'

export type Role = 'CUSTOMER' | 'STAFF' | 'NUTRITIONIST' | 'ADMIN'
export type User = { id: number; phone: string; name: string | null; role: Role }
export type Tier = 'CUT' | 'BUILD' | 'MAINTAIN' | 'FLEX'
export type Card = {
  lines: { code: string; name: string; unit: string; amount: number; percentRda: number | null }[]
  verified: boolean
  rdaBasis: string | null
  disclosure: string
}
export type Dish = {
  id: number; recipeId: number; slug: string; name: string; description: string | null; tier: Tier; veg: boolean
  pricePaise: number; servingG: number; available: boolean; published: boolean; publishable: boolean
  sortOrder: number; nutrition: Card
}
export type Group = 'BASE' | 'PROTEIN' | 'VEGETABLE' | 'SAUCE' | 'TOPPING'
export type Option = {
  id: number; recipeId: number; name: string; group: Group; portionG: number; pricePaise: number
  maxPortions: number; veg: boolean; available: boolean; publishable: boolean; perPortion: Record<string, number>
}
export type Pick = { optionId: number; portions: number }
export type Quote = { name: string; pricePaise: number; card: Card; contents: { name: string; grams: number }[] }
export type OrderType = 'DINE_IN' | 'PICKUP' | 'DELIVERY'
export type OrderStatus = 'PENDING_PAYMENT' | 'CONFIRMED' | 'PREPARING' | 'READY' | 'COMPLETED' | 'CANCELLED'
export type Order = {
  id: number; status: OrderStatus; type: OrderType; source: string; serviceDate: string; address: string | null
  note: string | null; subtotalPaise: number; gstPaise: number; totalPaise: number; placedAt: string
  lines: { name: string; quantity: number; unitPricePaise: number; contents: { name: string; grams: number }[]; nutrition: Card }[]
}
export type Checkout = { paymentId: number; provider: string; gatewayOrderId: string; amountPaise: number; publicKey: string }

const SESSION = 'macromeal.session'
export type Session = { token: string; expiresAt: string; user: User }

export function readSession(): Session | null {
  try {
    const s = JSON.parse(localStorage.getItem(SESSION) ?? 'null') as Session | null
    return s && new Date(s.expiresAt) > new Date() ? s : null
  } catch {
    return null
  }
}

export function writeSession(s: Session | null) {
  if (s) localStorage.setItem(SESSION, JSON.stringify(s))
  else localStorage.removeItem(SESSION)
  window.dispatchEvent(new Event('session'))
}

export class ApiError extends Error {
  constructor(readonly status: number, message: string) { super(message) }
}

export async function api<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
  const session = readSession()
  let response: Response
  try {
    response = await fetch('/api' + path, {
      method,
      headers: {
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
        ...(session ? { Authorization: `Bearer ${session.token}` } : {}),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, 'You appear to be offline. Try again when you have a connection.')
  }
  const text = await response.text()
  let data: unknown = null
  try { data = text ? JSON.parse(text) : null } catch { /* a proxy error page, not our JSON */ }
  if (!response.ok) {
    if (response.status === 401 && session) writeSession(null)
    const detail = (data as { detail?: string } | null)?.detail
    throw new ApiError(response.status, detail ?? (response.status === 403
      ? 'Your account cannot do that.' : 'Something went wrong. Please try again.'))
  }
  return data as T
}

export const message = (e: unknown) => (e instanceof Error ? e.message : 'Something went wrong.')

/** Loads on mount and whenever the path changes; optionally polls. */
export function useLoad<T>(path: string | null, pollMs = 0) {
  const [data, setData] = useState<T | null>(null)
  const [error, setError] = useState<ApiError | null>(null)
  const [version, setVersion] = useState(0)
  useEffect(() => {
    if (path === null) return
    let live = true
    const load = () => api<T>(path)
      .then((d) => { if (live) { setData(d); setError(null) } })
      .catch((e: ApiError) => { if (live) setError(e) })
    load()
    const timer = pollMs ? setInterval(load, pollMs) : undefined
    return () => { live = false; clearInterval(timer) }
  }, [path, pollMs, version])
  return { data, error, setData, reload: useCallback(() => setVersion((v) => v + 1), []) }
}

/** Runs one action at a time and keeps its error for display. */
export function useAction() {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const run = useCallback(async (action: () => Promise<unknown>) => {
    setBusy(true)
    setError(null)
    try { await action(); return true } catch (e) { setError(message(e)); return false } finally { setBusy(false) }
  }, [])
  return { busy, error, run }
}

export const rupees = (paise: number) =>
  new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', minimumFractionDigits: paise % 100 ? 2 : 0 }).format(paise / 100)
export const toPaise = (value: string) => Math.round(Number(value) * 100)

/** Local calendar date, days from today, as YYYY-MM-DD. */
export function day(offset = 0) {
  const d = new Date()
  d.setDate(d.getDate() + offset)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
