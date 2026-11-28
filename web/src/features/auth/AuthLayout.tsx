import type { ReactNode } from 'react'
import { LogoMark } from '@/components/Logo'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'

export function AuthLayout({ title, description, children, bare }: { title: string; description: string; children: ReactNode; /** Clerk draws its own card, so skip ours */ bare?: boolean }) {
  return (
    <div className="grid min-h-svh place-items-center bg-muted/40 p-6">
      <div className="w-full max-w-sm space-y-6">
        <div className="flex items-center justify-center gap-2.5">
          <LogoMark className="size-7 text-primary" />
          <span className="text-xl font-semibold tracking-tight">FinRisk</span>
        </div>
        {bare ? <div className="grid place-items-center">{children}</div> : (
          <Card>
          <CardHeader>
            <CardTitle className="text-xl font-medium">{title}</CardTitle>
            <CardDescription>{description}</CardDescription>
          </CardHeader>
          <CardContent>{children}</CardContent>
        </Card>
        )}
      </div>
    </div>
  )
}
