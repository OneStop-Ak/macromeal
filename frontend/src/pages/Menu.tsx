import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { rupees, useLoad, type Dish, type Tier } from '../api'
import { addToCart } from '../cart'
import { Box, Button, Empty, Macros, NutritionLabel, Page, Problem, Tag, VegMark } from '../ui'

const TIERS: { value: Tier | null; label: string }[] = [
  { value: null, label: 'All' }, { value: 'CUT', label: 'Cut' }, { value: 'BUILD', label: 'Build' }, { value: 'MAINTAIN', label: 'Maintain' },
]

function AddButton({ dish }: { dish: Dish }) {
  const [added, setAdded] = useState(false)
  if (!dish.available) return <Button disabled>Sold out</Button>
  return (
    <Button onClick={() => { addToCart({ menuItemId: dish.id, name: dish.name, pricePaise: dish.pricePaise }); setAdded(true); setTimeout(() => setAdded(false), 1200) }}>
      {added ? 'Added' : 'Add to cart'}
    </Button>
  )
}

export function Menu() {
  const [tier, setTier] = useState<Tier | null>(null)
  const { data, error } = useLoad<Dish[]>('/menu')
  const shown = data?.filter((d) => !tier || d.tier === tier)
  return (
    <Page title="Menu" action={<Link to="/bowl" className="text-sm font-medium text-brand-600 underline">Build your own bowl</Link>}>
      <div className="mb-5 flex gap-2" role="group" aria-label="Filter by goal">
        {TIERS.map((t) => <Button key={t.label} quiet={tier !== t.value} aria-pressed={tier === t.value} onClick={() => setTier(t.value)}>{t.label}</Button>)}
      </div>
      <Problem error={error} />
      {shown?.length === 0 && <Empty>No dishes here yet.</Empty>}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {shown?.map((d) => (
          <Box key={d.id} className="flex flex-col gap-3">
            <div className="flex items-start justify-between gap-2">
              <Link to={`/dish/${d.slug}`} className="font-semibold hover:underline">{d.name}</Link>
              <VegMark veg={d.veg} />
            </div>
            <Macros card={d.nutrition} />
            <div className="mt-auto flex items-center justify-between"><span className="font-semibold">{rupees(d.pricePaise)}</span><AddButton dish={d} /></div>
          </Box>
        ))}
      </div>
    </Page>
  )
}

/** Where a table card's QR code lands. */
export function DishPage() {
  const { slug } = useParams()
  const { data: d, error } = useLoad<Dish>(`/menu/${slug}`)
  if (error) return <Page title="Dish"><Problem error={error.status === 404 ? 'This dish is not on the menu right now.' : error} /><Link to="/" className="underline">See the menu</Link></Page>
  if (!d) return null
  return (
    <Page title={d.name} action={<Tag>{d.tier}</Tag>}>
      <div className="grid gap-5 md:grid-cols-2">
        <div className="space-y-4">
          <p className="flex items-center gap-2 text-sm text-neutral-600"><VegMark veg={d.veg} /> {d.servingG} g serving</p>
          {d.description && <p>{d.description}</p>}
          <Macros card={d.nutrition} />
          <div className="flex items-center justify-between"><span className="text-xl font-semibold">{rupees(d.pricePaise)}</span><AddButton dish={d} /></div>
        </div>
        <NutritionLabel card={d.nutrition} />
      </div>
    </Page>
  )
}
