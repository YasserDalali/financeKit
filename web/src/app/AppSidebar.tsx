import { NavLink, useLocation, useNavigate } from 'react-router'
import { Briefcase, ChevronsUpDown, Database, Globe, LayoutDashboard, LogOut, ScanSearch, Search, Settings, ShieldAlert, SlidersHorizontal, Wallet, Zap } from 'lucide-react'
import { LogoMark } from '@/components/Logo'
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuLabel, DropdownMenuSeparator, DropdownMenuTrigger } from '@/components/ui/dropdown-menu'
import { Select, SelectContent, SelectItem, SelectSeparator, SelectTrigger, SelectValue } from '@/components/ui/select'
import {
  Sidebar, SidebarContent, SidebarFooter, SidebarGroup, SidebarGroupContent, SidebarGroupLabel,
  SidebarHeader, SidebarMenu, SidebarMenuButton, SidebarMenuItem, SidebarRail,
} from '@/components/ui/sidebar'
import { setSelectedAccount, useActiveAccount } from './account'
import { useMe, useSignOut } from './session'

type Item = { to: string; label: string; icon: typeof Wallet; end?: boolean }

function Group({ label, items }: { label: string; items: Item[] }) {
  return (
    <SidebarGroup>
      <SidebarGroupLabel>{label}</SidebarGroupLabel>
      <SidebarGroupContent>
        <SidebarMenu>
          {items.map((i) => (
            <SidebarMenuItem key={i.label}>
              <NavLink to={i.to} end={i.end}>
                {({ isActive }) => (
                  <SidebarMenuButton isActive={isActive} tooltip={i.label}><i.icon /><span>{i.label}</span></SidebarMenuButton>
                )}
              </NavLink>
            </SidebarMenuItem>
          ))}
        </SidebarMenu>
      </SidebarGroupContent>
    </SidebarGroup>
  )
}

export function AppSidebar() {
  const me = useMe()
  const signOut = useSignOut()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const { account: current, accounts: list } = useActiveAccount()
  const base = current ? `/accounts/${current.id}` : '/accounts'

  const switchTo = (id: string) => {
    if (id === 'manage') return navigate('/accounts')
    setSelectedAccount(Number(id))
    const sub = pathname.match(/^\/accounts\/\d+(\/.*)?$/)?.[1] ?? ''
    if (pathname.startsWith('/accounts/')) navigate(`/accounts/${id}${sub}`)
  }

  return (
    <Sidebar collapsible="icon">
      <SidebarHeader>
        <SidebarMenu>
          <SidebarMenuItem>
            <SidebarMenuButton size="lg" asChild>
              <NavLink to="/"><LogoMark className="size-6 text-primary" /><span className="text-lg font-semibold tracking-tight">FinRisk</span></NavLink>
            </SidebarMenuButton>
          </SidebarMenuItem>
        </SidebarMenu>
        {current && (
          <Select value={String(current.id)} onValueChange={switchTo}>
            <SelectTrigger className="w-full group-data-[collapsible=icon]:hidden" aria-label="Account"><Briefcase className="text-muted-foreground" /><SelectValue /></SelectTrigger>
            <SelectContent>
              {list.map((a) => <SelectItem key={a.id} value={String(a.id)}>{a.accountName}</SelectItem>)}
              <SelectSeparator />
              <SelectItem value="manage">Manage accounts…</SelectItem>
            </SelectContent>
          </Select>
        )}
      </SidebarHeader>

      <SidebarContent>
        <Group label="Portfolio" items={[
          { to: '/', label: 'Overview', icon: LayoutDashboard, end: true },
          { to: base, label: 'Holdings', icon: Wallet, end: true },
          { to: `${base}/risk`, label: 'Risk', icon: ShieldAlert },
          { to: `${base}/stress`, label: 'Stress test', icon: Zap },
          { to: '/xray', label: 'X-Ray', icon: ScanSearch },
          { to: `${base}/settings`, label: 'Account settings', icon: SlidersHorizontal },
        ]} />
        <Group label="Research" items={[
          { to: '/securities', label: 'Securities', icon: Search },
          { to: '/macro', label: 'Macro', icon: Globe },
          { to: '/data', label: 'Data status', icon: Database },
        ]} />
      </SidebarContent>

      <SidebarFooter>
        <SidebarMenu>
          <SidebarMenuItem>
            <DropdownMenu>
              <DropdownMenuTrigger asChild>
                <SidebarMenuButton size="lg">
                  <div className="grid size-8 place-items-center bg-primary text-sm font-medium text-primary-foreground">{me.data?.displayName?.[0] ?? '·'}</div>
                  <div className="grid flex-1 text-left text-sm leading-tight">
                    <span className="truncate font-medium">{me.data?.displayName ?? '…'}</span>
                    <span className="truncate text-xs text-muted-foreground">{me.data?.email}</span>
                  </div>
                  <ChevronsUpDown className="ml-auto" />
                </SidebarMenuButton>
              </DropdownMenuTrigger>
              <DropdownMenuContent side="top" align="start" className="w-56">
                <DropdownMenuLabel>{me.data?.role === 'ADMIN' ? 'Admin' : 'Investor'}</DropdownMenuLabel>
                <DropdownMenuSeparator />
                <DropdownMenuItem asChild><NavLink to="/settings"><Settings /> Settings</NavLink></DropdownMenuItem>
                <DropdownMenuItem onSelect={signOut}><LogOut /> Sign out</DropdownMenuItem>
              </DropdownMenuContent>
            </DropdownMenu>
          </SidebarMenuItem>
        </SidebarMenu>
      </SidebarFooter>
      <SidebarRail />
    </Sidebar>
  )
}
