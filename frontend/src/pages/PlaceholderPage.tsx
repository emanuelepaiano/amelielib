/** Placeholder per le pagine non ancora implementate (FE2). */
export function PlaceholderPage({ title, note }: { title: string; note: string }) {
  return (
    <div className="rounded-card border border-line bg-card p-8 text-center shadow-card">
      <h2 className="text-[15px] font-bold">{title}</h2>
      <p className="mt-2 text-[13px] text-muted">{note}</p>
    </div>
  )
}
