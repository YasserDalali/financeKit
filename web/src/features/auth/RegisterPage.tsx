import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { Link } from 'react-router'
import type { z } from 'zod'
import { client } from '@/api/client'
import { zRegisterRequest } from '@/api/zod/zod.gen'
import { Button } from '@/components/ui/button'
import { Field, FieldDescription, FieldError, FieldGroup, FieldLabel } from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { AuthLayout } from './AuthLayout'
import { useAuthSubmit } from './useAuthSubmit'

type Form = z.infer<typeof zRegisterRequest>

export default function RegisterPage() {
  const form = useForm<Form>({ resolver: zodResolver(zRegisterRequest), defaultValues: { displayName: '', email: '', password: '' } })
  const { error, finish } = useAuthSubmit()
  const onSubmit = form.handleSubmit(async (body) => finish(await client.POST('/api/v1/auth/register', { body })))
  const e = form.formState.errors

  return (
    <AuthLayout title="Create your account" description="Track your portfolios and test them against risk.">
      <form onSubmit={onSubmit} noValidate>
        <FieldGroup>
          <Field data-invalid={!!e.displayName}>
            <FieldLabel htmlFor="displayName">Name</FieldLabel>
            <Input id="displayName" autoComplete="name" aria-invalid={!!e.displayName} {...form.register('displayName')} />
            <FieldError errors={[e.displayName]} />
          </Field>
          <Field data-invalid={!!e.email}>
            <FieldLabel htmlFor="email">Email</FieldLabel>
            <Input id="email" type="email" autoComplete="email" aria-invalid={!!e.email} {...form.register('email')} />
            <FieldError errors={[e.email]} />
          </Field>
          <Field data-invalid={!!e.password}>
            <FieldLabel htmlFor="password">Password</FieldLabel>
            <Input id="password" type="password" autoComplete="new-password" aria-invalid={!!e.password} {...form.register('password')} />
            <FieldDescription>At least 12 characters.</FieldDescription>
            <FieldError errors={[e.password]} />
          </Field>
          {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
          <Button type="submit" disabled={form.formState.isSubmitting}>Create account</Button>
          <p className="text-center text-sm text-muted-foreground">
            Have an account? <Link to="/login" className="text-primary underline-offset-4 hover:underline">Sign in</Link>
          </p>
        </FieldGroup>
      </form>
    </AuthLayout>
  )
}
