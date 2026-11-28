import { useEffect } from 'react'
import { Outlet, useLocation } from 'react-router'
import { Badge } from '@/components/ui/badge'
import { Separator } from '@/components/ui/separator'
import { SidebarInset, SidebarProvider, SidebarTrigger } from '@/components/ui/sidebar'
import { env } from '@/env'
import { AppSidebar } from './AppSidebar'

export function AppLayout() {
  const { pathname } = useLocation()
  // A new page starts at the top, not at the previous page's scroll position.
  useEffect(() => { window.scrollTo(0, 0) }, [pathname])
  return (
    <SidebarProvider>
      <AppSidebar />
      {/* min-w-0: a wide table scrolls inside its card instead of widening the whole page. */}
      <SidebarInset className="min-w-0 bg-background">
        <header className="sticky top-0 z-30 flex h-14 items-center gap-2 border-b bg-background/80 px-4 backdrop-blur-md supports-[backdrop-filter]:bg-background/70">
          <SidebarTrigger className="-ml-1 size-9" aria-label="Toggle sidebar" />
          <Separator orientation="vertical" className="mr-1 h-4" />
          <div className="flex-1" />
          {env.VITE_USE_MOCKS && <Badge variant="outline" className="border-dashed text-muted-foreground">Placeholder data</Badge>}
        </header>
        <main key={pathname} className="page-in mx-auto w-full max-w-[1320px] flex-1 space-y-6 px-4 py-6 sm:px-6 lg:px-8 lg:py-8">
          <Outlet />
        </main>
      </SidebarInset>
    </SidebarProvider>
  )
}
