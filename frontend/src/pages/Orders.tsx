import { useLocation } from 'react-router-dom'
import { api, rupees, useAction, useLoad, type Order, type OrderStatus } from '../api'
import { Box, Button, Empty, Page, Problem, Tag } from '../ui'

const LABEL: Record<OrderStatus, string> = {
  PENDING_PAYMENT: 'Waiting for payment', CONFIRMED: 'Confirmed', PREPARING: 'Being prepared', READY: 'Ready', COMPLETED: 'Completed', CANCELLED: 'Cancelled',
}

export default function Orders() {
  const { data, error, reload } = useLoad<Order[]>('/orders', 8000)
  const action = useAction()
  const problem = (useLocation().state as { problem?: string } | null)?.problem
  const cancel = (o: Order) => window.confirm(`Cancel order ${o.id}?`) && action.run(async () => { await api(`/orders/${o.id}/cancel`, 'POST'); reload() })
  return (
    <Page title="Your orders">
      <Problem error={error ?? action.error ?? (problem && `${problem} An unpaid order is cancelled automatically after 30 minutes.`)} />
      {data?.length === 0 && <Empty>No orders yet.</Empty>}
      <div className="space-y-3">
        {data?.map((o) => (
          <Box key={o.id}>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <p className="font-semibold">Order {o.id} <span className="font-normal text-neutral-600">for {o.serviceDate}</span></p>
              <Tag>{LABEL[o.status]}</Tag>
            </div>
            <ul className="my-2 text-sm">
              {o.lines.map((l, i) => (
                <li key={i}>{l.quantity} × {l.name} <span className="text-neutral-600">({l.nutrition.lines.filter((n) => ['energy_kcal', 'protein_g'].includes(n.code)).map((n) => `${Math.round(n.amount)} ${n.unit} ${n.name.toLowerCase()}`).join(', ')} each)</span></li>
              ))}
            </ul>
            <div className="flex items-center justify-between text-sm">
              <span>{rupees(o.totalPaise)} including {rupees(o.gstPaise)} GST</span>
              {(o.status === 'PENDING_PAYMENT' || o.status === 'CONFIRMED') && <Button quiet disabled={action.busy} onClick={() => cancel(o)}>Cancel</Button>}
            </div>
          </Box>
        ))}
      </div>
    </Page>
  )
}
