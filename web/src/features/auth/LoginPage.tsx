import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { Link } from 'react-router'
import type { z } from 'zod'
import { client } from '@/api/client'
import { zLoginRequest } from '@/api/zod/zod.gen'
import { Button } from '@/components/ui/button'
import { Field, FieldError, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { AuthLayout } from './AuthLayout'
import { useAuthSubmit } from './useAuthSubmit'

type Form = z.infer<typeof zLoginRequest>

export default function LoginPage() {
  const form = useForm<Form>({ resolver: zodResolver(zLoginRequest), defaultValues: { email: '', password: '' } })
  const { error, finish } = useAuthSubmit()
  const onSubmit = form.handleSubmit(async (body) => finish(await client.POST('/api/v1/auth/login', { body })))
  const e = form.formState.errors

  return (
    <AuthLayout title="Sign in" description="Your portfolios and the five lenses.">
      <form onSubmit={onSubmit} noValidate>
        <FieldGroup>
          <Field data-invalid={!!e.email}>
            <FieldLabel htmlFor="email">Email</FieldLabel>
            <Input id="email" type="email" autoComplete="email" aria-invalid={!!e.email} {...form.register('email')} />
            <FieldError errors={[e.email]} />
          </Field>
          <Field data-invalid={!!e.password}>
            <FieldLabel htmlFor="password">Password</FieldLabel>
            <Input id="password" type="password" autoComplete="current-password" aria-invalid={!!e.password} {...form.register('password')} />
            <FieldError errors={[e.password]} />
          </Field>
          {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
          <Button type="submit" disabled={form.formState.isSubmitting}>Sign in</Button>
          <p className="text-center text-sm text-muted-foreground">
            No account? <Link to="/register" className="text-primary underline-offset-4 hover:underline">Create one</Link>
          </p>
        </FieldGroup>
      </form>
    </AuthLayout>
  )
}
