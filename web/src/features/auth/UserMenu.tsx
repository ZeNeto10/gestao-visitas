import { roleLabels } from '@/features/auth/roles'
import { signOut, type Session } from '@/features/auth/session'
import { useCurrentUser } from '@/features/auth/useCurrentUser'

/** Quem está logado e o botão de sair. Sem o nome, por falha ou demora, o perfil e o botão continuam disponíveis. */
export function UserMenu({ session }: { session: Session }) {
  const { data: user, isPending } = useCurrentUser(session)

  return (
    <div className="flex min-w-0 items-center justify-between gap-3">
      <div className="min-w-0 text-right leading-tight md:text-left">
        {user && (
          <p className="truncate font-medium" title={user.name}>
            {user.name}
          </p>
        )}
        {isPending && (
          <p
            role="status"
            aria-label="Carregando seus dados"
            className="my-1 h-3 w-24 rounded-sm bg-line"
          />
        )}
        <p className="text-xs text-ink-muted">{roleLabels[session.role]}</p>
      </div>
      <button
        type="button"
        onClick={signOut}
        className="min-h-11 shrink-0 cursor-pointer rounded-sm px-2 font-medium text-brand underline-offset-4 hover:underline md:min-h-9"
      >
        Sair
      </button>
    </div>
  )
}
