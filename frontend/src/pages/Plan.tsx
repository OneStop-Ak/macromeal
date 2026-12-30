import { useState } from 'react'
import { api, day, rupees, toPaise, useAction, useLoad, type Checkout, type Dish, type OrderType } from '../api'
import { pay } from '../pay'
import { Box, Button, Check, Empty, Field, Page, Problem, Select, Table, Tag } from '../ui'

type Wallet = { balancePaise: number; entries: { kind: string; amountPaise: number; createdAt: string }[] }
type Sub = {
  id: number; menuItemId: number; quantity: number; days: string[]; type: OrderType; status: string; startDate: string
  deliveries: { deliveryDate: string; status: string }[]
}
const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']
const short = (d: string) => d[0] + d.slice(1, 3).toLowerCase()
const DELIVERY: Record<string, string> = { PLACED: 'ordered', SKIPPED_BY_USER: 'skipped', LOW_BALANCE: 'missed: wallet too low', UNAVAILABLE: 'missed: dish unavailable' }
const KIND: Record<string, string> = { TOPUP: 'Added', MEAL: 'Meal', REFUND: 'Refund' }

export default function Plan() {
  const wallet = useLoad<Wallet>('/wallet', 8000)
  const subs = useLoad<Sub[]>('/subscriptions')
  const menu = useLoad<Dish[]>('/menu')
  const action = useAction()
  const [amount, setAmount] = useState('1000')
  const [dish, setDish] = useState('')
  const [days, setDays] = useState(DAYS.slice(0, 5))
  const [type, setType] = useState<OrderType>('PICKUP')
  const [address, setAddress] = useState('')
  const [start, setStart] = useState(day(1))
  const [skip, setSkip] = useState(day(1))
  const change = (path: string, body: unknown) => action.run(async () => subs.setData(await api<Sub[]>(path, 'POST', body)))
  const name = (id: number) => menu.data?.find((d) => d.id === id)?.name ?? 'Dish not on the menu right now'

  return (
    <Page title="Meal plan">
      <Problem error={action.error ?? wallet.error ?? subs.error} />
      <div className="grid gap-6 md:grid-cols-2">
        <Box className="space-y-4">
          <h2 className="font-semibold">Wallet</h2>
          <p className="text-3xl font-semibold tabular-nums">{rupees(wallet.data?.balancePaise ?? 0)}</p>
          <form className="flex items-end gap-2" onSubmit={(e) => { e.preventDefault(); void action.run(async () => { await pay(await api<Checkout>('/wallet/topups', 'POST', { amountPaise: toPaise(amount) })); wallet.reload() }) }}>
            <Field label="Add money (₹100 to ₹10,000)" type="number" min={100} max={10000} required value={amount} onChange={(e) => setAmount(e.target.value)} />
            <Button type="submit" disabled={action.busy}>Add</Button>
          </form>
          <ul className="text-sm">
            {wallet.data?.entries.slice(0, 8).map((e, i) => <li key={i} className="flex justify-between border-t border-neutral-100 py-1.5"><span>{KIND[e.kind]} {new Date(e.createdAt).toLocaleDateString('en-IN')}</span><span className="tabular-nums">{rupees(e.amountPaise)}</span></li>)}
          </ul>
        </Box>
        <form onSubmit={(e) => { e.preventDefault(); void change('/subscriptions', { menuItemId: Number(dish), quantity: 1, days, type, address: type === 'DELIVERY' ? address : null, startDate: start }) }}>
          <Box className="space-y-4">
            <h2 className="font-semibold">New subscription</h2>
            <Select label="Dish" required value={dish} onChange={(e) => setDish(e.target.value)}>
              <option value="">Choose a dish</option>
              {menu.data?.map((d) => <option key={d.id} value={d.id}>{d.name}, {rupees(d.pricePaise)} + GST</option>)}
            </Select>
            <div className="flex flex-wrap gap-3">{DAYS.map((d) => <Check key={d} label={short(d)} checked={days.includes(d)} onChange={(e) => setDays(e.target.checked ? [...days, d] : days.filter((x) => x !== d))} />)}</div>
            <Select label="How" value={type} onChange={(e) => setType(e.target.value as OrderType)}><option value="PICKUP">Pick up</option><option value="DINE_IN">Eat in</option><option value="DELIVERY">Delivery</option></Select>
            {type === 'DELIVERY' && <Field label="Delivery address" required value={address} onChange={(e) => setAddress(e.target.value)} />}
            <Field label="Starting" type="date" min={day(1)} required value={start} onChange={(e) => setStart(e.target.value)} />
            <p className="text-xs text-neutral-600">Each meal is paid from your wallet the evening before.</p>
            <Button type="submit" disabled={action.busy || days.length === 0}>Subscribe</Button>
          </Box>
        </form>
      </div>
      <h2 className="mb-3 mt-8 font-semibold">Your subscriptions</h2>
      {subs.data?.length === 0 && <Empty>No subscriptions yet.</Empty>}
      <div className="space-y-3">
        {subs.data?.map((s) => (
          <Box key={s.id} className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2"><p className="font-medium">{s.quantity} × {name(s.menuItemId)}</p><Tag>{s.status === 'ACTIVE' ? 'Active' : 'Paused'}</Tag></div>
            <p className="text-sm text-neutral-600">{s.days.map(short).join(', ')} from {s.startDate}</p>
            {s.deliveries.length > 0 && <p className="text-sm">{s.deliveries.slice(0, 3).map((d) => `${d.deliveryDate}: ${DELIVERY[d.status]}`).join('; ')}</p>}
            <div className="flex flex-wrap items-end gap-2">
              <Field label="Skip a day" type="date" min={day(1)} value={skip} onChange={(e) => setSkip(e.target.value)} />
              <Button quiet disabled={action.busy} onClick={() => change(`/subscriptions/${s.id}/skips`, { date: skip })}>Skip</Button>
              <Button quiet disabled={action.busy} onClick={() => change(`/subscriptions/${s.id}/status`, { status: s.status === 'ACTIVE' ? 'PAUSED' : 'ACTIVE' })}>{s.status === 'ACTIVE' ? 'Pause' : 'Resume'}</Button>
              <Button quiet disabled={action.busy} onClick={() => window.confirm('Cancel this subscription for good?') && change(`/subscriptions/${s.id}/status`, { status: 'CANCELLED' })}>Cancel</Button>
            </div>
          </Box>
        ))}
      </div>
    </Page>
  )
}

type Range = { low: number; high: number }
type Goal = { daily: { energyKcal: Range; proteinG: Range; carbohydrateG: Range; fatG: Range }; disclaimer: string; signedOffBy: string }

export function Goals() {
  const [form, setForm] = useState({ sex: 'MALE', age: '30', heightCm: '170', weightKg: '70', activity: 'MODERATE', goal: 'MAINTAIN' })
  const [result, setResult] = useState<Goal | null>(null)
  const { busy, error, run } = useAction()
  const bind = (key: keyof typeof form) => ({ value: form[key], onChange: (e: { target: { value: string } }) => setForm({ ...form, [key]: e.target.value }) })
  const range = (r: Range, unit: string) => `${r.low} to ${r.high} ${unit}`
  return (
    <Page title="Daily macro ranges">
      <form className="grid max-w-xl grid-cols-2 gap-4" onSubmit={(e) => { e.preventDefault(); setResult(null); void run(async () => setResult(await api<Goal>('/goals/estimate', 'POST', { ...form, age: Number(form.age), heightCm: Number(form.heightCm), weightKg: Number(form.weightKg) }))) }}>
        <Select label="Sex" {...bind('sex')}><option value="MALE">Male</option><option value="FEMALE">Female</option></Select>
        <Field label="Age" type="number" min={18} max={65} required {...bind('age')} />
        <Field label="Height (cm)" type="number" min={130} max={220} required {...bind('heightCm')} />
        <Field label="Weight (kg)" type="number" min={35} max={200} step="0.1" required {...bind('weightKg')} />
        <Select label="Activity" {...bind('activity')}><option value="SEDENTARY">Mostly sitting</option><option value="LIGHT">Light, 1 to 3 days a week</option><option value="MODERATE">Moderate, 3 to 5 days</option><option value="HEAVY">Heavy, 6 to 7 days</option></Select>
        <Select label="Goal" {...bind('goal')}><option value="CUT">Lose fat</option><option value="MAINTAIN">Maintain</option><option value="BUILD">Build muscle</option></Select>
        <Button type="submit" disabled={busy}>Estimate</Button>
      </form>
      <Problem error={error?.startsWith('feature not found') ? 'This calculator is not available yet.' : error} />
      {result && (
        <div className="mt-6 max-w-xl space-y-3">
          <Table head={['Per day', 'Range']}>
            <tr><td>Energy</td><td>{range(result.daily.energyKcal, 'kcal')}</td></tr>
            <tr><td>Protein</td><td>{range(result.daily.proteinG, 'g')}</td></tr>
            <tr><td>Carbohydrate</td><td>{range(result.daily.carbohydrateG, 'g')}</td></tr>
            <tr><td>Fat</td><td>{range(result.daily.fatG, 'g')}</td></tr>
          </Table>
          <p className="text-sm text-neutral-600">{result.disclaimer} Formula reviewed by {result.signedOffBy}.</p>
        </div>
      )}
    </Page>
  )
}
