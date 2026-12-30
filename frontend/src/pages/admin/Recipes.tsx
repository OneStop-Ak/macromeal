import { useState } from 'react'
import { api, useAction, useLoad, type Tier, type User } from '../../api'
import { Box, Button, Check, Field, Page, Problem, Select, Table, Tag } from '../../ui'
import type { Ingredient } from './Ingredients'

type Item = { ingredientId: number | null; componentRecipeId: number | null; quantityG: number; cooked: boolean; cookingMethod: string | null }
export type Recipe = {
  id: number; slug: string; name: string; menuItem: boolean; tier: Tier | null; yieldG: number; servingG: number | null
  methodNote: string | null; status: 'DRAFT' | 'PENDING_REVIEW' | 'VERIFIED' | 'ARCHIVED'; verifiedBy: string | null
  items: Item[]; perServing: Record<string, number>
}
type Row = { target: string; quantity: string; method: string }   // target is "i:ID" or "c:ID"; empty method = raw weight
const STATUS = { DRAFT: 'Draft', PENDING_REVIEW: 'In review', VERIFIED: 'Verified', ARCHIVED: 'Archived' }
const macro = (r: Recipe) => ['energy_kcal', 'protein_g', 'carbohydrate_g', 'fat_g'].map((c) => Math.round(r.perServing[c] ?? 0)).join(' / ')
export const slugOf = (name: string) => name.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '')

function Editor({ recipe, recipes, done }: { recipe: Recipe | null; recipes: Recipe[]; done: () => void }) {
  const ingredients = useLoad<Ingredient[]>('/admin/nutrition/ingredients')
  const [name, setName] = useState(recipe?.name ?? '')
  const [menuItem, setMenuItem] = useState(recipe?.menuItem ?? true)
  const [tier, setTier] = useState<Tier>(recipe?.tier ?? 'BUILD')
  const [yieldG, setYield] = useState(String(recipe?.yieldG ?? ''))
  const [servingG, setServing] = useState(String(recipe?.servingG ?? ''))
  const [note, setNote] = useState(recipe?.methodNote ?? '')
  const [rows, setRows] = useState<Row[]>(recipe?.items.map((i) => ({
    target: i.ingredientId ? `i:${i.ingredientId}` : `c:${i.componentRecipeId}`, quantity: String(i.quantityG),
    method: i.cooked && i.ingredientId ? i.cookingMethod ?? '' : '',
  })) ?? [{ target: '', quantity: '', method: '' }])
  const { busy, error, run } = useAction()
  const set = (n: number, patch: Partial<Row>) => setRows(rows.map((r, i) => (i === n ? { ...r, ...patch } : r)))
  const yields = (target: string) => Object.entries(ingredients.data?.find((i) => `i:${i.id}` === target)?.yields ?? {})

  const save = () => run(async () => {
    await api(recipe ? `/admin/nutrition/recipes/${recipe.id}` : '/admin/nutrition/recipes', recipe ? 'PUT' : 'POST', {
      slug: recipe?.slug ?? slugOf(name), name, menuItem, tier: menuItem ? tier : null, yieldG: Number(yieldG),
      servingG: menuItem ? Number(servingG) : null, methodNote: note || null,
      items: rows.map((r) => ({
        ingredientId: r.target.startsWith('i:') ? Number(r.target.slice(2)) : null,
        componentRecipeId: r.target.startsWith('c:') ? Number(r.target.slice(2)) : null,
        quantityG: Number(r.quantity), cooked: r.method !== '', cookingMethod: r.method || null,
      })),
    })
    done()
  })

  return (
    <form onSubmit={(e) => { e.preventDefault(); void save() }}>
      <Box className="mb-6 space-y-4">
        <h2 className="font-semibold">{recipe ? `Edit ${recipe.name}` : 'New recipe'}</h2>
        {recipe?.status === 'VERIFIED' && <p className="rounded bg-amber-50 px-3 py-2 text-sm text-amber-900">Saving removes the sign-off, so this dish leaves the menu until it is verified again.</p>}
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Name" required value={name} onChange={(e) => setName(e.target.value)} />
          <Select label="Kind" disabled={!!recipe} value={menuItem ? 'm' : 'c'} onChange={(e) => setMenuItem(e.target.value === 'm')}><option value="m">Menu item</option><option value="c">Component (sauce, base, bowl option)</option></Select>
          <Field label="Finished weight of the batch (g)" type="number" min="0.01" step="0.01" required value={yieldG} onChange={(e) => setYield(e.target.value)} />
          {menuItem && <Field label="One serving (g)" type="number" min="0.01" step="0.01" required value={servingG} onChange={(e) => setServing(e.target.value)} />}
          {menuItem && <Select label="Goal" value={tier} onChange={(e) => setTier(e.target.value as Tier)}>{['CUT', 'BUILD', 'MAINTAIN'].map((t) => <option key={t}>{t}</option>)}</Select>}
        </div>
        <fieldset className="space-y-3">
          <legend className="mb-2 text-sm font-medium">Contents of one batch</legend>
          {rows.map((r, n) => (
            <div key={n} className="grid items-end gap-2 sm:grid-cols-[2fr_1fr_1.5fr_auto]">
              <Select label="Item" required value={r.target} onChange={(e) => set(n, { target: e.target.value, method: '' })}>
                <option value="">Choose</option>
                <optgroup label="Ingredients">{ingredients.data?.map((i) => <option key={i.id} value={`i:${i.id}`}>{i.name}</option>)}</optgroup>
                <optgroup label="Components">{recipes.filter((x) => !x.menuItem && x.id !== recipe?.id && x.status !== 'ARCHIVED').map((x) => <option key={x.id} value={`c:${x.id}`}>{x.name}</option>)}</optgroup>
              </Select>
              <Field label="Grams" type="number" min="0.01" step="0.01" required value={r.quantity} onChange={(e) => set(n, { quantity: e.target.value })} />
              <Select label="Weighed" disabled={!r.target.startsWith('i:')} value={r.method} onChange={(e) => set(n, { method: e.target.value })}>
                <option value="">Raw</option>{yields(r.target).map(([m, f]) => <option key={m} value={m}>Cooked: {m} (×{f})</option>)}
              </Select>
              <Button quiet aria-label={`Remove item ${n + 1}`} onClick={() => setRows(rows.filter((_, i) => i !== n))}>Remove</Button>
            </div>
          ))}
          <Button quiet onClick={() => setRows([...rows, { target: '', quantity: '', method: '' }])}>Add item</Button>
        </fieldset>
        <Field label="Method note" value={note} onChange={(e) => setNote(e.target.value)} />
        <Problem error={error ?? ingredients.error} />
        <div className="flex gap-2"><Button type="submit" disabled={busy}>Save draft</Button><Button quiet onClick={done}>Close</Button></div>
      </Box>
    </form>
  )
}

export default function Recipes({ user }: { user: User }) {
  const { data, error, reload } = useLoad<Recipe[]>('/admin/nutrition/recipes')
  const [editing, setEditing] = useState<Recipe | 'new' | null>(null)
  const [archived, setArchived] = useState(false)
  const action = useAction()
  const step = (r: Recipe, verb: string) => action.run(async () => { await api(`/admin/nutrition/recipes/${r.id}/${verb}`, 'POST'); reload() })
  return (
    <Page title="Recipes" action={<Button onClick={() => setEditing('new')}>New recipe</Button>}>
      <Problem error={error ?? action.error} />
      {editing && data && <Editor key={editing === 'new' ? 'new' : editing.id} recipe={editing === 'new' ? null : editing} recipes={data} done={() => { setEditing(null); reload() }} />}
      <div className="mb-3"><Check label="Show archived" checked={archived} onChange={(e) => setArchived(e.target.checked)} /></div>
      <Table head={['Recipe', 'Status', 'kcal / protein / carbs / fat', '']}>
        {data?.filter((r) => archived || r.status !== 'ARCHIVED').map((r) => (
          <tr key={r.id}>
            <td>{r.name}<br /><span className="text-xs text-neutral-600">{r.menuItem ? r.tier : 'Component'}</span></td>
            <td><Tag>{STATUS[r.status]}</Tag>{r.verifiedBy && <span className="block text-xs text-neutral-600">{r.verifiedBy}</span>}</td>
            <td className="tabular-nums">{macro(r)}{!r.menuItem && <span className="block text-xs text-neutral-600">whole batch</span>}</td>
            <td><div className="flex flex-wrap gap-2">
              <Button quiet onClick={() => setEditing(r)}>Edit</Button>
              {r.status === 'DRAFT' && <Button quiet disabled={action.busy} onClick={() => step(r, 'submit')}>Send for review</Button>}
              {r.status === 'PENDING_REVIEW' && user.role === 'NUTRITIONIST' && <Button disabled={action.busy} onClick={() => window.confirm(`Sign off the figures for ${r.name} as ${user.name ?? 'yourself'}?`) && step(r, 'verify')}>Verify</Button>}
              {r.status !== 'ARCHIVED' && <Button quiet disabled={action.busy} onClick={() => window.confirm(`Archive ${r.name}?`) && step(r, 'archive')}>Archive</Button>}
            </div></td>
          </tr>
        ))}
      </Table>
    </Page>
  )
}
