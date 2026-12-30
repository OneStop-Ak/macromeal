import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api, message, rupees, useLoad, type Group, type Option, type Quote } from '../api'
import { addToCart } from '../cart'
import { Box, Button, Empty, Macros, Page, Problem, VegMark } from '../ui'

const GROUPS: [Group, string][] = [['BASE', 'Base'], ['PROTEIN', 'Protein'], ['VEGETABLE', 'Vegetables'], ['SAUCE', 'Sauce'], ['TOPPING', 'Toppings']]

export default function Bowl() {
  const { data, error } = useLoad<Option[]>('/flex/options')
  const [portions, setPortions] = useState<Record<number, number>>({})
  const [quote, setQuote] = useState<Quote | null>(null)
  const [problem, setProblem] = useState<string | null>(null)
  const navigate = useNavigate()
  const picks = useMemo(() => Object.entries(portions).filter(([, n]) => n > 0).map(([id, n]) => ({ optionId: Number(id), portions: n })), [portions])

  useEffect(() => {
    let live = true
    setQuote(null)
    setProblem(null)
    if (picks.length === 0) return
    const timer = setTimeout(() => {
      api<Quote>('/flex/quote', 'POST', { picks })
        .then((q) => { if (live) setQuote(q) })
        .catch((e) => { if (live) setProblem(message(e)) })
    }, 200)
    return () => { live = false; clearTimeout(timer) }
  }, [picks])

  const change = (o: Option, by: number) =>
    setPortions((p) => ({ ...p, [o.id]: Math.min(o.maxPortions, Math.max(0, (p[o.id] ?? 0) + by)) }))

  return (
    <Page title="Build your own bowl">
      <Problem error={error} />
      {data?.length === 0 && <Empty>Bowl ingredients are not available yet.</Empty>}
      <div className="grid gap-6 md:grid-cols-[1fr_20rem]">
        <div className="space-y-6">
          {GROUPS.map(([group, label]) => {
            const options = data?.filter((o) => o.group === group) ?? []
            return options.length > 0 && (
              <div key={group}>
                <h2 className="mb-2 font-semibold">{label}</h2>
                <ul className="space-y-2">
                  {options.map((o) => (
                    <li key={o.id} className="flex items-center justify-between gap-3 rounded-lg border border-neutral-200 bg-white px-3 py-2">
                      <div>
                        <p className="flex items-center gap-2 text-sm font-medium"><VegMark veg={o.veg} />{o.name}</p>
                        <p className="text-xs text-neutral-600">{o.portionG} g, {Math.round(o.perPortion.energy_kcal ?? 0)} kcal, {Math.round(o.perPortion.protein_g ?? 0)} g protein, {rupees(o.pricePaise)}</p>
                      </div>
                      <div className="flex items-center gap-2">
                        <Button quiet aria-label={`Less ${o.name}`} disabled={!portions[o.id]} onClick={() => change(o, -1)}>−</Button>
                        <span className="w-4 text-center tabular-nums">{portions[o.id] ?? 0}</span>
                        <Button quiet aria-label={`More ${o.name}`} disabled={(portions[o.id] ?? 0) >= o.maxPortions} onClick={() => change(o, 1)}>+</Button>
                      </div>
                    </li>
                  ))}
                </ul>
              </div>
            )
          })}
        </div>
        <Box className="h-fit space-y-4 md:sticky md:top-4">
          <h2 className="font-semibold">Your bowl</h2>
          {quote ? <><Macros card={quote.card} /><p className="text-xl font-semibold">{rupees(quote.pricePaise)}</p></>
            : <p className="text-sm text-neutral-600">{problem ?? 'Pick a base and a protein to see the macros.'}</p>}
          <Button className="w-full" disabled={!quote} onClick={() => { addToCart({ picks, name: quote!.name, pricePaise: quote!.pricePaise }); navigate('/cart') }}>Add to cart</Button>
        </Box>
      </div>
    </Page>
  )
}
