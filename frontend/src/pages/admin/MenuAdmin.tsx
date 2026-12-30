import { useState } from 'react'
import { QRCodeSVG } from 'qrcode.react'
import { api, rupees, toPaise, useAction, useLoad, type Dish, type Group, type Option } from '../../api'
import { Box, Button, Check, Field, Macros, Page, Problem, Select, Table, Tag } from '../../ui'
import type { Recipe } from './Recipes'

function DishForm({ dish, recipes, saved }: { dish: Dish | null; recipes: Recipe[]; saved: (d: Dish[]) => void }) {
  const [recipeId, setRecipeId] = useState(String(dish?.recipeId ?? ''))
  const [price, setPrice] = useState(dish ? String(dish.pricePaise / 100) : '')
  const [description, setDescription] = useState(dish?.description ?? '')
  const [order, setOrder] = useState(String(dish?.sortOrder ?? 0))
  const [veg, setVeg] = useState(dish?.veg ?? false)
  const [available, setAvailable] = useState(dish?.available ?? true)
  const [published, setPublished] = useState(dish?.published ?? false)
  const { busy, error, run } = useAction()
  return (
    <form onSubmit={(e) => { e.preventDefault(); void run(async () => saved(await api<Dish[]>(`/admin/menu/${recipeId}`, 'PUT', { description: description || null, pricePaise: toPaise(price), veg, available, published, sortOrder: Number(order) }))) }}>
      <Box className="mb-6 space-y-4">
        <h2 className="font-semibold">{dish ? dish.name : 'Add a dish'}</h2>
        <div className="grid gap-4 sm:grid-cols-2">
          {!dish && <Select label="Recipe" required value={recipeId} onChange={(e) => setRecipeId(e.target.value)}><option value="">Choose</option>{recipes.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}</Select>}
          <Field label="Price before GST (₹)" type="number" min="0.01" step="0.01" required value={price} onChange={(e) => setPrice(e.target.value)} />
          <Field label="Description" maxLength={500} value={description} onChange={(e) => setDescription(e.target.value)} />
          <Field label="Position on the menu" type="number" value={order} onChange={(e) => setOrder(e.target.value)} />
        </div>
        <div className="flex flex-wrap gap-4"><Check label="Vegetarian" checked={veg} onChange={(e) => setVeg(e.target.checked)} /><Check label="Available today" checked={available} onChange={(e) => setAvailable(e.target.checked)} /><Check label="Published" checked={published} onChange={(e) => setPublished(e.target.checked)} /></div>
        <Problem error={error} />
        <Button type="submit" disabled={busy}>Save dish</Button>
      </Box>
    </form>
  )
}

const GROUPS: Group[] = ['BASE', 'PROTEIN', 'VEGETABLE', 'SAUCE', 'TOPPING']

function OptionForm({ option, recipes, saved }: { option: Option | null; recipes: Recipe[]; saved: (o: Option[]) => void }) {
  const [recipeId, setRecipeId] = useState(String(option?.recipeId ?? ''))
  const [group, setGroup] = useState<Group>(option?.group ?? 'BASE')
  const [portion, setPortion] = useState(String(option?.portionG ?? ''))
  const [price, setPrice] = useState(option ? String(option.pricePaise / 100) : '')
  const [max, setMax] = useState(String(option?.maxPortions ?? 2))
  const [veg, setVeg] = useState(option?.veg ?? false)
  const [available, setAvailable] = useState(option?.available ?? true)
  const { busy, error, run } = useAction()
  return (
    <form onSubmit={(e) => { e.preventDefault(); void run(async () => saved(await api<Option[]>(`/admin/flex/${recipeId}`, 'PUT', { group, portionG: Number(portion), pricePaise: toPaise(price), maxPortions: Number(max), veg, available }))) }}>
      <Box className="mb-4 space-y-4">
        <h3 className="font-semibold">{option ? option.name : 'Add a bowl option'}</h3>
        <div className="grid gap-4 sm:grid-cols-3">
          {!option && <Select label="Component" required value={recipeId} onChange={(e) => setRecipeId(e.target.value)}><option value="">Choose</option>{recipes.map((r) => <option key={r.id} value={r.id}>{r.name}</option>)}</Select>}
          <Select label="Section" value={group} onChange={(e) => setGroup(e.target.value as Group)}>{GROUPS.map((g) => <option key={g}>{g}</option>)}</Select>
          <Field label="Portion (g)" type="number" min="0.01" step="0.01" required value={portion} onChange={(e) => setPortion(e.target.value)} />
          <Field label="Price per portion (₹)" type="number" min={0} step="0.01" required value={price} onChange={(e) => setPrice(e.target.value)} />
          <Field label="Most portions" type="number" min={1} max={5} required value={max} onChange={(e) => setMax(e.target.value)} />
        </div>
        <div className="flex gap-4"><Check label="Vegetarian" checked={veg} onChange={(e) => setVeg(e.target.checked)} /><Check label="Available today" checked={available} onChange={(e) => setAvailable(e.target.checked)} /></div>
        <Problem error={error} />
        <Button type="submit" disabled={busy}>Save option</Button>
      </Box>
    </form>
  )
}

const visibility = (d: Dish) => (!d.published ? 'Hidden' : !d.publishable ? 'Hidden: needs verification' : d.available ? 'On the menu' : 'Sold out')

export default function MenuAdmin() {
  const dishes = useLoad<Dish[]>('/admin/menu')
  const options = useLoad<Option[]>('/admin/flex')
  const recipes = useLoad<Recipe[]>('/admin/nutrition/recipes')
  const [dish, setDish] = useState<Dish | 'new' | null>(null)
  const [option, setOption] = useState<Option | 'new' | null>(null)
  const free = (menuItem: boolean, used: { recipeId: number }[] | null) =>
    recipes.data?.filter((r) => r.menuItem === menuItem && r.status !== 'ARCHIVED' && !used?.some((u) => u.recipeId === r.id)) ?? []
  return (
    <Page title="Menu and prices" action={<Button onClick={() => setDish('new')}>Add a dish</Button>}>
      <Problem error={dishes.error ?? options.error ?? recipes.error} />
      {dish && <DishForm key={dish === 'new' ? 'new' : dish.id} dish={dish === 'new' ? null : dish} recipes={free(true, dishes.data)} saved={(d) => { dishes.setData(d); setDish(null) }} />}
      <Table head={['Dish', 'Price', 'Customers see', '']}>
        {dishes.data?.map((d) => <tr key={d.id}><td>{d.name}</td><td>{rupees(d.pricePaise)}</td><td><Tag>{visibility(d)}</Tag></td><td><Button quiet onClick={() => setDish(d)}>Edit</Button></td></tr>)}
      </Table>
      <div className="mb-3 mt-8 flex items-center justify-between"><h2 className="font-semibold">Bowl options</h2><Button quiet onClick={() => setOption('new')}>Add an option</Button></div>
      {option && <OptionForm key={option === 'new' ? 'new' : option.id} option={option === 'new' ? null : option} recipes={free(false, options.data)} saved={(o) => { options.setData(o); setOption(null) }} />}
      <Table head={['Option', 'Section', 'Portion', 'Price', '']}>
        {options.data?.map((o) => <tr key={o.id}><td>{o.name}{!o.publishable && <span className="block text-xs text-amber-800">Needs verification</span>}</td><td>{o.group}</td><td>{o.portionG} g</td><td>{rupees(o.pricePaise)}</td><td><Button quiet onClick={() => setOption(o)}>Edit</Button></td></tr>)}
      </Table>
    </Page>
  )
}

/** Codes point at whatever address this page is opened on, so print them from the live site. */
export function QrCards() {
  const { data, error } = useLoad<Dish[]>('/menu')
  const local = ['localhost', '127.0.0.1'].includes(location.hostname)
  return (
    <Page title="QR cards" action={<Button className="print:hidden" onClick={() => window.print()}>Print</Button>}>
      {local && <p className="mb-4 rounded bg-amber-50 px-3 py-2 text-sm text-amber-900 print:hidden">These codes point at this computer. Open this page on your public address before printing.</p>}
      <Problem error={error} />
      <div className="grid gap-4 sm:grid-cols-2">
        {data?.map((d) => (
          <Box key={d.id} className="flex break-inside-avoid gap-4">
            <QRCodeSVG value={`${location.origin}/dish/${d.slug}`} size={112} title={`Nutrition for ${d.name}`} />
            <div className="flex-1 space-y-2"><p className="font-semibold">{d.name}</p><Macros card={d.nutrition} /><p className="text-xs text-neutral-600">{d.servingG} g serving. {d.nutrition.disclosure}</p></div>
          </Box>
        ))}
      </div>
    </Page>
  )
}
