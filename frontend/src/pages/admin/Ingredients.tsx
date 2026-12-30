import { useState } from 'react'
import { api, useAction, useLoad } from '../../api'
import { Box, Button, Field, Page, Problem, Select, Table, Tag } from '../../ui'
import { slugOf } from './Recipes'

export type Ingredient = {
  id: number; slug: string; name: string; foodGroup: string | null; source: string; sourceRef: string | null
  verifiedBy: string | null; nutrients: Record<string, number>; yields: Record<string, number>
}
export type Reference = {
  nutrients: { code: string; displayName: string; unit: string }[]; cookingMethods: string[]
  rdaProfile: { displayName: string }; rda: { nutrientCode: string; amount: number; source: string }[]
}
const SOURCES: Record<string, string> = { IFCT_2017: 'IFCT 2017', PRODUCT_LABEL: 'Product label', LAB_REPORT: 'Lab report', ESTIMATE: 'Estimate' }
const REQUIRED = ['energy_kcal', 'protein_g', 'carbohydrate_g', 'fat_g']
const text = (values: Record<string, number> = {}) => Object.fromEntries(Object.entries(values).map(([k, v]) => [k, String(v)]))
const numbers = (values: Record<string, string>) => Object.fromEntries(Object.entries(values).filter(([, v]) => v !== '').map(([k, v]) => [k, Number(v)]))

function Editor({ item, reference, done }: { item: Ingredient | null; reference: Reference; done: () => void }) {
  const [name, setName] = useState(item?.name ?? '')
  const [group, setGroup] = useState(item?.foodGroup ?? '')
  const [source, setSource] = useState(item?.source ?? 'IFCT_2017')
  const [sourceRef, setSourceRef] = useState(item?.sourceRef ?? '')
  const [nutrients, setNutrients] = useState(text(item?.nutrients))
  const [yields, setYields] = useState(text(item?.yields))
  const { busy, error, run } = useAction()
  const save = () => run(async () => {
    await api(`/admin/nutrition/ingredients/${item?.slug ?? slugOf(name)}`, 'PUT', {
      name, foodGroup: group || null, source, sourceRef: sourceRef || null, nutrients: numbers(nutrients), yields: numbers(yields),
    })
    done()
  })
  return (
    <form onSubmit={(e) => { e.preventDefault(); void save() }}>
      <Box className="mb-6 space-y-4">
        <h2 className="font-semibold">{item ? `Edit ${item.name}` : 'New ingredient'}</h2>
        <p className="text-sm text-neutral-600">Enter every value per 100 g of edible raw weight. Changing a value recalculates every dish that uses it and sends verified dishes back to review.</p>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field label="Name" required value={name} onChange={(e) => setName(e.target.value)} />
          <Field label="Food group" value={group} onChange={(e) => setGroup(e.target.value)} />
          <Select label="Source" value={source} onChange={(e) => setSource(e.target.value)}>{Object.entries(SOURCES).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</Select>
          <Field label="Reference (IFCT code, label or report)" required={source !== 'ESTIMATE'} value={sourceRef} onChange={(e) => setSourceRef(e.target.value)} />
        </div>
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
          {reference.nutrients.map((n) => <Field key={n.code} label={`${n.displayName} (${n.unit})`} type="number" min={0} step="any" required={REQUIRED.includes(n.code)} value={nutrients[n.code] ?? ''} onChange={(e) => setNutrients({ ...nutrients, [n.code]: e.target.value })} />)}
        </div>
        <p className="text-sm text-neutral-600">Cooked weight ÷ raw weight. Leave blank where it does not apply.</p>
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
          {reference.cookingMethods.map((m) => <Field key={m} label={m} type="number" min="0.001" max={4} step="0.001" value={yields[m] ?? ''} onChange={(e) => setYields({ ...yields, [m]: e.target.value })} />)}
        </div>
        <Problem error={error} />
        <div className="flex gap-2"><Button type="submit" disabled={busy}>Save</Button><Button quiet onClick={done}>Close</Button></div>
      </Box>
    </form>
  )
}

function Rda({ reference, changed }: { reference: Reference; changed: (r: Reference) => void }) {
  const [code, setCode] = useState('')
  const [amount, setAmount] = useState('')
  const [source, setSource] = useState('ICMR_NIN_2020')
  const { busy, error, run } = useAction()
  return (
    <div className="mt-8 space-y-3">
      <h2 className="font-semibold">Daily allowances: {reference.rdaProfile.displayName}</h2>
      <Table head={['Nutrient', 'Amount', 'Source']}>
        {reference.rda.map((r) => <tr key={r.nutrientCode}><td>{r.nutrientCode}</td><td>{r.amount}</td><td>{r.source === 'PLACEHOLDER_VERIFY' ? <span className="text-amber-800">Placeholder, needs a real value</span> : r.source}</td></tr>)}
      </Table>
      <form className="grid items-end gap-3 sm:grid-cols-4" onSubmit={(e) => { e.preventDefault(); void run(async () => changed(await api<Reference>(`/admin/nutrition/rda/${code}`, 'PUT', { amount: Number(amount), source }))) }}>
        <Select label="Nutrient" required value={code} onChange={(e) => setCode(e.target.value)}><option value="">Choose</option>{reference.nutrients.map((n) => <option key={n.code} value={n.code}>{n.displayName} ({n.unit})</option>)}</Select>
        <Field label="Amount per day" type="number" min="0.0001" step="any" required value={amount} onChange={(e) => setAmount(e.target.value)} />
        <Field label="Source document" required value={source} onChange={(e) => setSource(e.target.value)} />
        <Button type="submit" disabled={busy}>Save allowance</Button>
      </form>
      <Problem error={error} />
    </div>
  )
}

export default function Ingredients() {
  const list = useLoad<Ingredient[]>('/admin/nutrition/ingredients')
  const reference = useLoad<Reference>('/admin/nutrition/reference')
  const [editing, setEditing] = useState<Ingredient | 'new' | null>(null)
  const [imported, setImported] = useState<number | null>(null)
  const action = useAction()
  const upload = (file: File | undefined) => file && action.run(async () => {
    setImported((await api<{ imported: number }>('/admin/nutrition/ingredients/import', 'POST', { csv: await file.text() })).imported)
    list.reload()
  })
  return (
    <Page title="Ingredients" action={<Button onClick={() => setEditing('new')}>New ingredient</Button>}>
      <Problem error={list.error ?? reference.error ?? action.error} />
      {editing && reference.data && <Editor key={editing === 'new' ? 'new' : editing.id} item={editing === 'new' ? null : editing} reference={reference.data} done={() => { setEditing(null); list.reload() }} />}
      <Box className="mb-4 space-y-2">
        <Field label="Import CSV (columns: slug, name, food_group, source, source_ref, nutrient codes, yield:method)" type="file" accept=".csv,text/csv" disabled={action.busy} onChange={(e) => { void upload(e.target.files?.[0]); e.target.value = '' }} />
        <p className="text-xs text-neutral-600">IFCT 2017 lists energy in kJ. Divide by 4.184 before filling energy_kcal.</p>
        {imported !== null && !action.error && <p className="text-sm text-brand-800">Imported {imported} ingredients.</p>}
      </Box>
      <Table head={['Ingredient', 'Source', 'kcal', 'Protein', 'Carbs', 'Fat', '']}>
        {list.data?.map((i) => (
          <tr key={i.id}><td>{i.name}</td><td><Tag>{SOURCES[i.source]}</Tag></td>{REQUIRED.map((c) => <td key={c} className="tabular-nums">{i.nutrients[c] ?? ''}</td>)}<td><Button quiet onClick={() => setEditing(i)}>Edit</Button></td></tr>
        ))}
      </Table>
      {reference.data && <Rda reference={reference.data} changed={reference.setData} />}
    </Page>
  )
}
