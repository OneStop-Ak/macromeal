import { api, type Checkout } from './api'

type RazorpayOptions = {
  key: string; order_id: string; amount: number; currency: string; name: string
  handler: () => void; modal: { ondismiss: () => void }
}
declare global {
  interface Window { Razorpay?: new (options: RazorpayOptions) => { open: () => void } }
}

function loadRazorpay(): Promise<void> {
  if (window.Razorpay) return Promise.resolve()
  return new Promise((resolve, reject) => {
    const script = document.createElement('script')
    script.src = 'https://checkout.razorpay.com/v1/checkout.js'
    script.onload = () => resolve()
    script.onerror = () => reject(new Error('The payment page could not load. Check your connection and try again.'))
    document.head.append(script)
  })
}

/**
 * Opens the payment sheet. Resolving means the customer finished it; the
 * server confirms the order separately, from the gateway's signed webhook.
 */
export async function pay(checkout: Checkout): Promise<void> {
  if (checkout.provider === 'fake') {
    if (!window.confirm('Development payment: mark this as paid?')) throw new Error('Payment was cancelled.')
    await api(`/payments/${checkout.paymentId}/simulate`, 'POST')
    return
  }
  await loadRazorpay()
  await new Promise<void>((resolve, reject) =>
    new window.Razorpay!({
      key: checkout.publicKey, order_id: checkout.gatewayOrderId, amount: checkout.amountPaise, currency: 'INR',
      name: 'MacroMeal', handler: () => resolve(), modal: { ondismiss: () => reject(new Error('Payment was cancelled.')) },
    }).open())
}
