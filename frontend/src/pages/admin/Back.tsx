import { useState } from 'react'
import { api, day, rupees, toPaise, useAction, useLoad, type Role, type User } from '../../api'
import { Box, Button, Empty, Field, Page, Problem, Select, Table, Tag } from '../../ui'

type Stock = { ingredientId: number; name: string; onHandG: number; reorderLevelG: number; avgCostPaisePerKg: number; low: boolean }

export function Inventory() {
  const { data, error, setData } = useLoad<Stock[]>('/admin/inventory')
  const [id, setId] = useState('')
  const [kind, setKind] = useState('purchases')
  const [kg, setKg] = useState('')
  const [extra, setExtra] = useState('')
  const action = useAction()
  const grams = Math.round(Number(kg) * 1000)
  const save = () => action.run(async () => {
    const body = kind === 'purchases' ? { grams, totalPaise: toPaise(extra) }
      : kind === 'wastage' ? { grams, reason: extra } : { grams, reorderLevelG: Math.round(Number(extra) * 1000) }
    setData(await api<Stock[]>(`/admin/inventory/${id}/${kind}`, kind === 'count' ? 'PUT' : 'POST', body))
    setKg('')
    setExtra('')
  })
  return (
    <Page title="Inventory">
      <Problem error={error} />
      <form onSubmit={(e) => { e.preventDefault(); void save() }}>
        <Box className="mb-6 space-y-3">
          <div className="grid items-end gap-3 sm:grid-cols-5">
            <Select label="Record" value={kind} onChange={(e) => { setKind(e.target.value); setExtra('') }}><option value="purchases">Purchase</option><option value="wastage">Wastage</option><option value="count">Stock count</option></Select>
            <Select label="Ingredient" required value={id} onChange={(e) => setId(e.target.value)}><option value="">Choose</option>{data?.map((s) => <option key={s.ingredientId} value={s.ingredientId}>{s.name}</option>)}</Select>
            <Field label="Raw weight (kg)" type="number" min={kind === 'count' ? 0 : 0.001} step="0.001" required value={kg} onChange={(e) => setKg(e.target.value)} />
            {kind === 'purchases' && <Field label="Total paid (₹)" type="number" min="0.01" step="0.01" required value={extra} onChange={(e) => setExtra(e.target.value)} />}
            {kind === 'wastage' && <Field label="Reason" required value={extra} onChange={(e) => setExtra(e.target.value)} />}
            {kind === 'count' && <Field label="Reorder at (kg)" type="number" min={0} step="0.001" required value={extra} onChange={(e) => setExtra(e.target.value)} />}
            <Button type="submit" disabled={action.busy}>Save</Button>
          </div>
          <Problem error={action.error} />
        </Box>
      </form>
      <Table head={['Ingredient', 'On hand', 'Reorder at', 'Average cost', '']}>
        {data?.map((s) => <tr key={s.ingredientId}><td>{s.name}</td><td className="tabular-nums">{(s.onHandG / 1000).toFixed(2)} kg</td><td className="tabular-nums">{(s.reorderLevelG / 1000).toFixed(2)} kg</td><td>{s.avgCostPaisePerKg ? `${rupees(Math.round(s.avgCostPaisePerKg))} per kg` : 'No purchase yet'}</td><td>{s.onHandG < 0 ? <Tag>Count needed</Tag> : s.low && <Tag>Reorder</Tag>}</td></tr>)}
      </Table>
    </Page>
  )
}

type Sales = { days: { date: string; orders: number; revenuePaise: number; cogsPaise: number; cogsComplete: boolean }[]; items: { name: string; quantity: number; revenuePaise: number }[] }
type Margin = { name: string; pricePaise: number; costPaise: number; costPercent: number; complete: boolean }

export function Reports() {
  const [from, setFrom] = useState(day(-29))
  const [to, setTo] = useState(day())
  const sales = useLoad<Sales>(from && to ? `/admin/reports/sales?from=${from}&to=${to}` : null)
  const margins = useLoad<Margin[]>('/admin/reports/margins')
  const days = sales.data?.days ?? []
  const total = (pick: (d: Sales['days'][number]) => number) => days.reduce((sum, d) => sum + pick(d), 0)
  const revenue = total((d) => d.revenuePaise)
  const cost = total((d) => d.cogsPaise)
  const partial = days.some((d) => !d.cogsComplete)
  return (
    <Page title="Sales" action={<div className="flex gap-2"><Field label="From" type="date" value={from} onChange={(e) => setFrom(e.target.value)} /><Field label="To" type="date" value={to} onChange={(e) => setTo(e.target.value)} /></div>}>
      <Problem error={sales.error ?? margins.error} />
      <dl className="mb-6 grid grid-cols-2 gap-3 sm:grid-cols-4">
        {[['Orders', String(total((d) => d.orders))], ['Revenue before GST', rupees(revenue)], ['Ingredient cost', rupees(cost)], ['Cost share', revenue ? `${((cost / revenue) * 100).toFixed(1)}%` : 'No sales']].map(([label, value]) => (
          <Box key={label}><dt className="text-sm text-neutral-600">{label}</dt><dd className="text-xl font-semibold tabular-nums">{value}</dd></Box>
        ))}
      </dl>
      {partial && <p className="mb-4 rounded bg-amber-50 px-3 py-2 text-sm text-amber-900">Ingredient cost is understated: some ingredients had no purchase price when they were used.</p>}
      {sales.data && days.length === 0 ? <Empty>No sales in this period.</Empty> : (
        <div className="grid gap-4 md:grid-cols-2">
          <Table head={['Day', 'Orders', 'Revenue', 'Cost']}>{days.map((d) => <tr key={d.date}><td>{d.date}</td><td>{d.orders}</td><td>{rupees(d.revenuePaise)}</td><td>{rupees(d.cogsPaise)}</td></tr>)}</Table>
          <Table head={['Dish', 'Sold', 'Revenue']}>{sales.data?.items.map((i) => <tr key={i.name}><td>{i.name}</td><td>{i.quantity}</td><td>{rupees(i.revenuePaise)}</td></tr>)}</Table>
        </div>
      )}
      <h2 className="mb-3 mt-8 font-semibold">Dish cost at current prices</h2>
      <Table head={['Dish', 'Price', 'Ingredients', 'Cost share']}>{margins.data?.map((m) => <tr key={m.name}><td>{m.name}</td><td>{rupees(m.pricePaise)}</td><td>{rupees(m.costPaise)}</td><td>{m.costPercent}%{!m.complete && ' (some prices missing)'}</td></tr>)}</Table>
    </Page>
  )
}

export function Team() {
  const { data, error, reload } = useLoad<User[]>('/admin/team')
  const [phone, setPhone] = useState('')
  const [name, setName] = useState('')
  const [role, setRole] = useState<Role>('STAFF')
  const action = useAction()
  return (
    <Page title="Team">
      <Problem error={error} />
      <form className="mb-6" onSubmit={(e) => { e.preventDefault(); void action.run(async () => { await api('/admin/team', 'PUT', { phone: '+91' + phone, name, role }); reload() }) }}>
        <Box className="space-y-3">
          <div className="grid items-end gap-3 sm:grid-cols-4">
            <Field label="Mobile number (+91)" type="tel" pattern="[6-9][0-9]{9}" maxLength={10} required value={phone} onChange={(e) => setPhone(e.target.value.replace(/\D/g, ''))} />
            <Field label="Name" required value={name} onChange={(e) => setName(e.target.value)} />
            <Select label="Role" value={role} onChange={(e) => setRole(e.target.value as Role)}><option value="STAFF">Kitchen staff</option><option value="NUTRITIONIST">Nutritionist</option><option value="ADMIN">Admin</option><option value="CUSTOMER">No access</option></Select>
            <Button type="submit" disabled={action.busy}>Save</Button>
          </div>
          <Problem error={action.error} />
        </Box>
      </form>
      <Table head={['Name', 'Phone', 'Role']}>{data?.map((u) => <tr key={u.id}><td>{u.name}</td><td>{u.phone}</td><td>{u.role}</td></tr>)}</Table>
    </Page>
  )
}
