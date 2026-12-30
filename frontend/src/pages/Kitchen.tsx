import { useState } from 'react'
import { api, day, useAction, useLoad, type Order, type OrderStatus } from '../api'
import { Box, Button, Empty, Field, Page, Problem, Table } from '../ui'

const COLUMNS: { status: OrderStatus; title: string; next: OrderStatus; action: string }[] = [
  { status: 'CONFIRMED', title: 'To cook', next: 'PREPARING', action: 'Start' },
  { status: 'PREPARING', title: 'Cooking', next: 'READY', action: 'Ready' },
  { status: 'READY', title: 'Ready', next: 'COMPLETED', action: 'Handed over' },
]
const TYPE = { DINE_IN: 'Eat in', PICKUP: 'Pick up', DELIVERY: 'Delivery' }

export function Kitchen() {
  const { data, error, reload } = useLoad<Order[]>('/kitchen/orders', 5000)
  const action = useAction()
  const move = (o: Order, status: OrderStatus) => action.run(async () => { await api(`/kitchen/orders/${o.id}/status`, 'POST', { status }); reload() })
  return (
    <Page title="Kitchen">
      <Problem error={error ?? action.error} />
      <div className="grid gap-4 md:grid-cols-3">
        {COLUMNS.map((c) => {
          const orders = data?.filter((o) => o.status === c.status) ?? []
          return (
            <div key={c.status}>
              <h2 className="mb-2 font-semibold">{c.title} ({orders.length})</h2>
              <div className="space-y-3">
                {orders.map((o) => (
                  <Box key={o.id} className="space-y-2">
                    <p className="flex justify-between text-sm"><strong className="text-lg">{o.id}</strong><span>{TYPE[o.type]}</span></p>
                    {o.lines.map((l, i) => (
                      <div key={i}><p className="font-medium">{l.quantity} × {l.name}</p>
                        {l.contents.length > 1 && <p className="text-sm text-neutral-600">{l.contents.map((x) => `${x.name} ${x.grams} g`).join(', ')}</p>}</div>
                    ))}
                    {o.note && <p className="rounded bg-amber-50 px-2 py-1 text-sm text-amber-900">{o.note}</p>}
                    {o.address && <p className="text-sm text-neutral-600">{o.address}</p>}
                    <div className="flex gap-2">
                      <Button disabled={action.busy} onClick={() => move(o, c.next)}>{c.action}</Button>
                      {o.status === 'CONFIRMED' && <Button quiet disabled={action.busy} onClick={() => window.confirm(`Cancel order ${o.id} and return the customer's money?`) && move(o, 'CANCELLED')}>Cancel</Button>}
                    </div>
                  </Box>
                ))}
              </div>
            </div>
          )
        })}
      </div>
    </Page>
  )
}

type Prep = { recipes: { name: string; grams: number }[]; ingredients: { name: string; grams: number }[] }

export function PrepList() {
  const [date, setDate] = useState(day(1))
  const { data, error } = useLoad<Prep>(date ? `/kitchen/prep?date=${date}` : null)
  const table = (title: string, rows: Prep['recipes']) => (
    <Table head={[title, 'Grams']}>{rows.map((r) => <tr key={r.name}><td>{r.name}</td><td className="tabular-nums">{r.grams}</td></tr>)}</Table>
  )
  return (
    <Page title="Prep list" action={<Field label="Date" type="date" value={date} onChange={(e) => setDate(e.target.value)} />}>
      <Problem error={error} />
      {data?.recipes.length === 0 ? <Empty>Nothing to prepare for this day yet.</Empty>
        : data && <div className="grid gap-4 md:grid-cols-2">{table('Finished food', data.recipes)}{table('Raw ingredients', data.ingredients)}</div>}
    </Page>
  )
}
