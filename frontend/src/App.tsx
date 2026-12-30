import { lazy, Suspense, useEffect, useState, type ReactNode } from 'react'
import { BrowserRouter, Navigate, NavLink, Route, Routes, useLocation } from 'react-router-dom'
import { readSession, writeSession, type Role } from './api'
import { useCart } from './cart'
import { Page } from './ui'
import Bowl from './pages/Bowl'
import Cart from './pages/Cart'
import Login from './pages/Login'
import { DishPage, Menu } from './pages/Menu'
import Orders from './pages/Orders'
import Plan, { Goals } from './pages/Plan'

// Staff screens load on demand, so a customer scanning a QR code never downloads them.
const Kitchen = lazy(() => import('./pages/Kitchen').then((m) => ({ default: m.Kitchen })))
const PrepList = lazy(() => import('./pages/Kitchen').then((m) => ({ default: m.PrepList })))
const Recipes = lazy(() => import('./pages/admin/Recipes'))
const Ingredients = lazy(() => import('./pages/admin/Ingredients'))
const MenuAdmin = lazy(() => import('./pages/admin/MenuAdmin'))
const QrCards = lazy(() => import('./pages/admin/MenuAdmin').then((m) => ({ default: m.QrCards })))
const Inventory = lazy(() => import('./pages/admin/Back').then((m) => ({ default: m.Inventory })))
const Reports = lazy(() => import('./pages/admin/Back').then((m) => ({ default: m.Reports })))
const Team = lazy(() => import('./pages/admin/Back').then((m) => ({ default: m.Team })))

function useSession() {
  const [session, setSession] = useState(readSession)
  useEffect(() => {
    const update = () => setSession(readSession())
    window.addEventListener('session', update)
    window.addEventListener('storage', update)
    return () => { window.removeEventListener('session', update); window.removeEventListener('storage', update) }
  }, [])
  return session
}

/** Only hides screens. The server enforces every permission itself. */
function Only({ roles, role, children }: { roles?: Role[]; role: Role | undefined; children: ReactNode }) {
  const { pathname } = useLocation()
  if (!role) return <Navigate to={`/login?next=${pathname}`} replace />
  if (roles && !roles.includes(role)) return <Page title="Not available">Your account does not have access to this page.</Page>
  return children
}

const STAFF: Role[] = ['STAFF', 'ADMIN']
const FOOD: Role[] = ['NUTRITIONIST', 'ADMIN']
const OWNER: Role[] = ['ADMIN']
const STAFF_LINKS: [string, string, Role[]][] = [
  ['/kitchen', 'Kitchen', STAFF], ['/prep', 'Prep', STAFF], ['/admin/recipes', 'Recipes', FOOD], ['/admin/ingredients', 'Ingredients', FOOD],
  ['/admin/menu', 'Menu and prices', OWNER], ['/admin/qr', 'QR cards', OWNER], ['/admin/inventory', 'Inventory', OWNER], ['/admin/sales', 'Sales', OWNER], ['/admin/team', 'Team', OWNER],
]

function Shell() {
  const session = useSession()
  const role = session?.user.role
  const count = useCart().lines.reduce((n, l) => n + l.quantity, 0)
  const link = ({ isActive }: { isActive: boolean }) => `whitespace-nowrap py-1 ${isActive ? 'font-semibold text-brand-800' : 'text-neutral-700 hover:text-brand-800'}`
  const staffLinks = STAFF_LINKS.filter(([, , roles]) => role && roles.includes(role))
  return (
    <div className="min-h-dvh bg-neutral-50 text-neutral-900">
      <header className="border-b border-brand-100 bg-white print:hidden">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center justify-between gap-x-6 gap-y-2 px-4 py-3">
          <NavLink to="/" className="text-xl font-semibold text-brand-600">MacroMeal</NavLink>
          <nav aria-label="Main" className="flex flex-wrap gap-x-5 text-sm">
            <NavLink to="/" end className={link}>Menu</NavLink>
            <NavLink to="/goals" className={link}>Macro ranges</NavLink>
            {session && <NavLink to="/plan" className={link}>Meal plan</NavLink>}
            {session && <NavLink to="/orders" className={link}>Orders</NavLink>}
            <NavLink to="/cart" className={link}>Cart{count > 0 && ` (${count})`}</NavLink>
            {session ? <button type="button" className="py-1 text-neutral-700" onClick={() => writeSession(null)}>Log out</button> : <NavLink to="/login" className={link}>Log in</NavLink>}
          </nav>
        </div>
        {staffLinks.length > 0 && <nav aria-label="Staff" className="mx-auto flex max-w-5xl gap-x-5 overflow-x-auto border-t border-neutral-100 px-4 py-1 text-sm">{staffLinks.map(([to, label]) => <NavLink key={to} to={to} className={link}>{label}</NavLink>)}</nav>}
      </header>
      <main>
        <Suspense fallback={null}>
          <Routes>
            <Route path="/" element={<Menu />} />
            <Route path="/dish/:slug" element={<DishPage />} />
            <Route path="/bowl" element={<Bowl />} />
            <Route path="/goals" element={<Goals />} />
            <Route path="/cart" element={<Cart />} />
            <Route path="/login" element={<Login />} />
            <Route path="/orders" element={<Only role={role}><Orders /></Only>} />
            <Route path="/plan" element={<Only role={role}><Plan /></Only>} />
            <Route path="/kitchen" element={<Only role={role} roles={STAFF}><Kitchen /></Only>} />
            <Route path="/prep" element={<Only role={role} roles={STAFF}><PrepList /></Only>} />
            <Route path="/admin/recipes" element={<Only role={role} roles={FOOD}>{session && <Recipes user={session.user} />}</Only>} />
            <Route path="/admin/ingredients" element={<Only role={role} roles={FOOD}><Ingredients /></Only>} />
            <Route path="/admin/menu" element={<Only role={role} roles={OWNER}><MenuAdmin /></Only>} />
            <Route path="/admin/qr" element={<Only role={role} roles={OWNER}><QrCards /></Only>} />
            <Route path="/admin/inventory" element={<Only role={role} roles={OWNER}><Inventory /></Only>} />
            <Route path="/admin/sales" element={<Only role={role} roles={OWNER}><Reports /></Only>} />
            <Route path="/admin/team" element={<Only role={role} roles={OWNER}><Team /></Only>} />
            <Route path="*" element={<Page title="Page not found"><NavLink to="/" className="underline">See the menu</NavLink></Page>} />
          </Routes>
        </Suspense>
      </main>
    </div>
  )
}

export default function App() {
  return <BrowserRouter><Shell /></BrowserRouter>
}
