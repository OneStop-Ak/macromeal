import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api, message, readSession, rupees, useAction, type Checkout, type Order, type OrderType } from '../api'
import { clearCart, setQuantity, useCart } from '../cart'
import { pay } from '../pay'
import { Box, Button, Empty, Field, Page, Problem, Select } from '../ui'

export default function Cart() {
  const { lines, orderKey } = useCart()
  const [type, setType] = useState<OrderType>('PICKUP')
  const [address, setAddress] = useState('')
  const [note, setNote] = useState('')
  const { busy, error, run } = useAction()
  const navigate = useNavigate()
  const subtotal = lines.reduce((sum, l) => sum + l.pricePaise * l.quantity, 0)

  const checkout = () => {
    if (!readSession()) { navigate('/login?next=/cart'); return }
    void run(async () => {
      const placed = await api<{ order: Order; checkout: Checkout | null }>('/orders', 'POST', {
        idempotencyKey: orderKey, type, address: type === 'DELIVERY' ? address : null, note: note || null,
        lines: lines.map(({ menuItemId, picks, quantity }) => ({ menuItemId, picks, quantity })),
      })
      // The order exists now, so from here the customer continues on its page.
      let problem: string | undefined
      try { if (placed.checkout) await pay(placed.checkout) } catch (e) { problem = message(e) }
      clearCart()
      navigate('/orders', { state: { problem } })
    })
  }

  if (lines.length === 0) return <Page title="Cart"><Empty>Your cart is empty. <Link to="/" className="underline">See the menu</Link></Empty></Page>
  return (
    <Page title="Cart">
      <div className="grid gap-6 md:grid-cols-2">
        <ul className="space-y-2">
          {lines.map((l) => (
            <li key={l.key} className="flex items-center justify-between gap-3 rounded-lg border border-neutral-200 bg-white px-3 py-2">
              <div><p className="text-sm font-medium">{l.name}</p><p className="text-xs text-neutral-600">{rupees(l.pricePaise)} each</p></div>
              <div className="flex items-center gap-2">
                <Button quiet aria-label={`Less ${l.name}`} onClick={() => setQuantity(l.key, l.quantity - 1)}>−</Button>
                <span className="w-5 text-center tabular-nums">{l.quantity}</span>
                <Button quiet aria-label={`More ${l.name}`} onClick={() => setQuantity(l.key, l.quantity + 1)}>+</Button>
              </div>
            </li>
          ))}
        </ul>
        <form onSubmit={(e) => { e.preventDefault(); checkout() }}>
          <Box className="space-y-4">
            <Select label="How would you like it?" value={type} onChange={(e) => setType(e.target.value as OrderType)}>
              <option value="PICKUP">Pick up</option><option value="DINE_IN">Eat in</option><option value="DELIVERY">Delivery</option>
            </Select>
            {type === 'DELIVERY' && <Field label="Delivery address" required maxLength={500} autoComplete="street-address" value={address} onChange={(e) => setAddress(e.target.value)} />}
            <Field label="Note for the kitchen (optional)" maxLength={300} value={note} onChange={(e) => setNote(e.target.value)} />
            <p className="flex justify-between font-semibold"><span>Subtotal</span><span>{rupees(subtotal)}</span></p>
            <p className="text-xs text-neutral-600">GST is added at payment.</p>
            <Problem error={error} />
            <Button type="submit" className="w-full" disabled={busy}>Continue to payment</Button>
          </Box>
        </form>
      </div>
    </Page>
  )
}
