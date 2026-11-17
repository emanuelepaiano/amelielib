import { Outlet } from 'react-router-dom'
import { Sidebar } from './sidebar'
import { Topbar } from './topbar'
import { MobileNav } from './mobile-nav'

/**
 * Layout allineato al mockup: sidebar 248px (72px icona sotto gli 861px,
 * nascosta sotto i 721px con nav bottom), topbar 62px, contenuto scrollabile.
 */
export function Layout() {
  return (
    <div className="grid h-full grid-cols-1 overflow-hidden mob:grid-cols-[72px_1fr] side:grid-cols-[248px_1fr]">
      <Sidebar />
      <div className="flex min-w-0 flex-col overflow-hidden">
        <Topbar />
        <div className="flex-1 overflow-y-auto p-3.5 pb-[84px] mob:pb-0 side:p-6 side:pb-6">
          <Outlet />
        </div>
      </div>
      <MobileNav />
    </div>
  )
}
