import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { startSession, useSessionState } from '@/features/auth/session'
import { api, request } from '@/shared/api/client'
import type { ApiError } from '@/shared/api/errors'
import { Alert } from '@/shared/ui/Alert'
import { Brand } from '@/shared/ui/Brand'
import { Button } from '@/shared/ui/Button'
import { TextField } from '@/shared/ui/TextField'

const schema = z.object({
  email: z.string().trim().min(1, 'Informe o e-mail.').pipe(z.email('Informe um e-mail válido.')),
  password: z.string().min(1, 'Informe a senha.'),
})

type Credentials = z.infer<typeof schema>

export function LoginPage() {
  const { notice } = useSessionState()
  const form = useForm<Credentials>({
    resolver: zodResolver(schema),
    defaultValues: { email: '', password: '' },
  })
  const login = useMutation<unknown, ApiError, Credentials>({
    mutationFn: async (body) => {
      startSession(await request(api.POST('/api/v1/auth/login', { body })))
    },
    onError: ({ fieldErrors }) => {
      for (const field of ['email', 'password'] as const) {
        if (fieldErrors[field]) {
          form.setError(field, { message: fieldErrors[field] })
        }
      }
    },
  })
  const { errors } = form.formState

  return (
    <main className="mx-auto flex min-h-dvh w-full max-w-sm flex-col px-5 pt-12 pb-8 md:pt-28">
      <title>Entrar · Gestão de Visitas</title>
      <div className="-ml-1">
        <Brand />
      </div>
      <h1 className="mt-10 mb-5 text-xl font-semibold tracking-tight">Entrar</h1>

      {login.error ? (
        <Alert tone="danger">{login.error.message}</Alert>
      ) : (
        notice && <Alert tone="info">{notice}</Alert>
      )}

      <form
        noValidate
        className="grid gap-4"
        onSubmit={(event) => {
          void form.handleSubmit((credentials) => {
            login.mutate(credentials)
          })(event)
        }}
      >
        <TextField
          label="E-mail"
          type="email"
          autoComplete="username"
          error={errors.email?.message}
          {...form.register('email')}
        />
        <TextField
          label="Senha"
          type="password"
          autoComplete="current-password"
          error={errors.password?.message}
          {...form.register('password')}
        />
        <Button type="submit" pending={login.isPending}>
          {login.isPending ? 'Entrando…' : 'Entrar'}
        </Button>
      </form>
    </main>
  )
}
