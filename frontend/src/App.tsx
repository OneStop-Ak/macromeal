/**
 * Phase 0 shell. MVP 1 replaces this with the public menu: the nutrition card
 * per dish, tier filters (CUT / BUILD / MAINTAIN), and the QR landing page.
 */
export default function App() {
  return (
    <main className="min-h-dvh bg-white text-neutral-900">
      <header className="border-b border-brand-100 px-6 py-5">
        <h1 className="text-2xl font-semibold text-brand-600">MacroMeal</h1>
        <p className="text-sm text-neutral-500">Know what you eat. Hit your goals.</p>
      </header>

      <section className="px-6 py-10">
        <p className="text-sm text-neutral-600">
          Phase 0 shell. The API is expected at <code>/api</code>.
        </p>
      </section>
    </main>
  )
}
