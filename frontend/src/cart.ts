import { useSyncExternalStore } from 'react'
import type { Pick } from './api'

/** Prices here are only for display. The server prices the order again. */
export type CartLine = { key: string; name: string; pricePaise: number; quantity: number; menuItemId?: number; picks?: Pick[] }
type Cart = { orderKey: string; lines: CartLine[] }

const KEY = 'macromeal.cart'
const newKey = () => Array.from(crypto.getRandomValues(new Uint8Array(16)), (b) => b.toString(16).padStart(2, '0')).join('')

function read(): Cart {
  try {
    const saved = JSON.parse(localStorage.getItem(KEY) ?? 'null') as Cart | null
    if (saved?.orderKey && Array.isArray(saved.lines)) return saved
  } catch { /* start fresh */ }
  return { orderKey: newKey(), lines: [] }
}

let cart = read()
const listeners = new Set<() => void>()

/** Any change makes it a different order, so it gets a new idempotency key. */
function write(lines: CartLine[]) {
  cart = { orderKey: newKey(), lines }
  try { localStorage.setItem(KEY, JSON.stringify(cart)) } catch { /* private window: keep it in memory */ }
  listeners.forEach((l) => l())
}

export const useCart = () => useSyncExternalStore((l) => { listeners.add(l); return () => listeners.delete(l) }, () => cart)

export function addToCart(line: Omit<CartLine, 'key' | 'quantity'>) {
  const key = line.menuItemId ? `dish-${line.menuItemId}` : JSON.stringify(line.picks)
  const found = cart.lines.some((l) => l.key === key)
  write(found
    ? cart.lines.map((l) => (l.key === key ? { ...l, quantity: Math.min(20, l.quantity + 1) } : l))
    : [...cart.lines, { ...line, key, quantity: 1 }])
}
export const setQuantity = (key: string, quantity: number) =>
  write(cart.lines.flatMap((l) => (l.key !== key ? [l] : quantity > 0 ? [{ ...l, quantity: Math.min(20, quantity) }] : [])))
export const clearCart = () => write([])
