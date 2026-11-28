import { NavLink } from 'react-router'
import { cn } from '@/lib/utils'

/** Link tabs for sub-pages (account risk, stress, signals; security tabs). */
export function SubNav({ items }: { items: { to: string; label: string; end?: boolean }[] }) {
  return (
    <nav className="-mx-1 flex gap-1 overflow-x-auto border-b px-1">
      {items.map((i) => (
        <NavLink
          key={i.to}
          to={i.to}
          end={i.end}
          className={({ isActive }) =>
            cn('-mb-px shrink-0 border-b-2 px-3 py-2 text-sm', isActive ? 'border-primary text-foreground' : 'border-transparent text-muted-foreground hover:text-foreground')
          }
        >
          {i.label}
        </NavLink>
      ))}
    </nav>
  )
}
