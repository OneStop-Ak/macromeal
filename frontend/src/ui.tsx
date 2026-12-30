import type { ButtonHTMLAttributes, InputHTMLAttributes, ReactNode, SelectHTMLAttributes } from 'react'
import type { Card } from './api'

const control = 'w-full rounded-lg border border-neutral-300 bg-white px-3 py-2 text-base focus:border-brand-600 focus:outline-none focus:ring-2 focus:ring-brand-300'

export function Page({ title, children, action }: { title: string; children: ReactNode; action?: ReactNode }) {
  return (
    <section className="mx-auto max-w-5xl px-4 py-6">
      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-semibold">{title}</h1>
        {action}
      </div>
      {children}
    </section>
  )
}

export function Button({ quiet, className = '', ...rest }: ButtonHTMLAttributes<HTMLButtonElement> & { quiet?: boolean }) {
  const look = quiet ? 'border border-neutral-300 bg-white text-neutral-800 hover:bg-neutral-50' : 'bg-brand-600 text-white hover:bg-brand-800'
  return <button type="button" className={`rounded-lg px-4 py-2 text-sm font-medium disabled:cursor-not-allowed disabled:opacity-50 ${look} ${className}`} {...rest} />
}

export function Field({ label, ...rest }: InputHTMLAttributes<HTMLInputElement> & { label: string }) {
  return <label className="block text-sm"><span className="mb-1 block text-neutral-600">{label}</span><input className={control} {...rest} /></label>
}

export function Select({ label, children, ...rest }: SelectHTMLAttributes<HTMLSelectElement> & { label: string }) {
  return <label className="block text-sm"><span className="mb-1 block text-neutral-600">{label}</span><select className={control} {...rest}>{children}</select></label>
}

export function Check({ label, ...rest }: InputHTMLAttributes<HTMLInputElement> & { label: string }) {
  return <label className="flex items-center gap-2 text-sm"><input type="checkbox" className="h-4 w-4 accent-brand-600" {...rest} />{label}</label>
}

export function Problem({ error }: { error: string | { message: string } | null | undefined }) {
  if (!error) return null
  return <p role="alert" className="my-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-800">{typeof error === 'string' ? error : error.message}</p>
}

export const Empty = ({ children }: { children: ReactNode }) => <p className="py-8 text-sm text-neutral-600">{children}</p>
export const Box = ({ children, className = '' }: { children: ReactNode; className?: string }) =>
  <div className={`rounded-xl border border-neutral-200 bg-white p-4 ${className}`}>{children}</div>
export const Tag = ({ children }: { children: ReactNode }) =>
  <span className="rounded-full bg-brand-50 px-2 py-0.5 text-xs font-medium text-brand-800">{children}</span>

export function VegMark({ veg }: { veg: boolean }) {
  const colour = veg ? 'border-green-700 text-green-700' : 'border-red-800 text-red-800'
  return <span role="img" aria-label={veg ? 'Vegetarian' : 'Non-vegetarian'} className={`inline-flex h-4 w-4 shrink-0 items-center justify-center border text-[9px] ${colour}`}>●</span>
}

export function Table({ head, children }: { head: string[]; children: ReactNode }) {
  return (
    <div className="overflow-x-auto rounded-xl border border-neutral-200 bg-white">
      <table className="w-full text-left text-sm [&_td]:px-3 [&_td]:py-2 [&_th]:px-3 [&_th]:py-2 [&_tr]:border-b [&_tr]:border-neutral-100">
        <thead className="text-neutral-600"><tr>{head.map((h, i) => <th key={i} className="font-medium">{h}</th>)}</tr></thead>
        <tbody>{children}</tbody>
      </table>
    </div>
  )
}

const amount = (card: Card, code: string) => card.lines.find((l) => l.code === code)?.amount ?? 0

export function Macros({ card }: { card: Card }) {
  return (
    <dl className="grid grid-cols-4 gap-2 text-center">
      {([['energy_kcal', 'kcal'], ['protein_g', 'protein g'], ['carbohydrate_g', 'carbs g'], ['fat_g', 'fat g']] as const).map(([code, label]) => (
        <div key={code} className="rounded-lg bg-brand-50 px-1 py-2">
          <dd className="text-lg font-semibold tabular-nums text-brand-800">{Math.round(amount(card, code))}</dd>
          <dt className="text-xs text-neutral-600">{label}</dt>
        </div>
      ))}
    </dl>
  )
}

/** The full label. The percentage basis is part of the claim, so it is always printed with it. */
export function NutritionLabel({ card }: { card: Card }) {
  return (
    <Box>
      <h2 className="mb-2 font-semibold">Nutrition per serving</h2>
      <table className="w-full text-sm">
        <tbody>
          {card.lines.map((l) => (
            <tr key={l.code} className="border-t border-neutral-100">
              <td className="py-1.5">{l.name}</td>
              <td className="py-1.5 text-right tabular-nums">{l.amount} {l.unit}</td>
              {card.rdaBasis && <td className="w-20 py-1.5 text-right tabular-nums text-neutral-600">{l.percentRda === null ? '' : `${l.percentRda}%`}</td>}
            </tr>
          ))}
        </tbody>
      </table>
      <p className="mt-3 text-xs text-neutral-600">
        {card.rdaBasis && <>Percentages are of the recommended daily allowance for: {card.rdaBasis}. </>}{card.disclosure}
      </p>
      {!card.verified && <p className="mt-2 text-xs font-medium text-amber-800">Not yet verified by a nutritionist.</p>}
    </Box>
  )
}
