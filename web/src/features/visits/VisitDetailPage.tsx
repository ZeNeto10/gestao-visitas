import type { ReactNode } from 'react'
import { useParams } from 'react-router'
import { useSessionState, type Session } from '@/features/auth/session'
import { useCurrentUser } from '@/features/auth/useCurrentUser'
import { formatDate } from '@/features/visits/formatDate'
import { timelineOf } from '@/features/visits/timeline'
import { useVisit, type Visit } from '@/features/visits/useVisit'
import { VisitActions } from '@/features/visits/VisitActions'
import { VisitChecklist } from '@/features/visits/VisitChecklist'
import { VisitLocation } from '@/features/visits/VisitLocation'
import { statusClass, visitStatuses } from '@/features/visits/visitStatus'
import { VisitTimeline } from '@/features/visits/VisitTimeline'
import { BackLink } from '@/shared/ui/BackLink'
import { LoadError } from '@/shared/ui/LoadError'
import { Loading } from '@/shared/ui/Loading'
import { Notice } from '@/shared/ui/Notice'
import { PageHeader } from '@/shared/ui/PageHeader'
import { useArrival } from '@/shared/useArrival'

export function VisitDetailPage() {
  const { id = '' } = useParams()
  const { session } = useSessionState()
  const { backTo, notice, notify } = useArrival('/visitas')
  const { data: visit, error, isFetching, refetch } = useVisit(id)

  return (
    <>
      <PageHeader
        title={visit ? `Visita: ${visit.store.name}` : 'Visita'}
        action={<BackLink to={backTo}>Voltar às visitas</BackLink>}
      />
      {notice.text && <Notice key={notice.count}>{notice.text}</Notice>}
      {/* Também com a visita na tela: se a atualização falhou, o que se vê pode estar velho */}
      {error && (
        <LoadError
          error={error}
          retrying={isFetching}
          onRetry={() => {
            void refetch()
          }}
        />
      )}
      {!visit && !error && <Loading>Carregando a visita…</Loading>}
      {visit && session && (
        <>
          {session.role === 'SUPERVISOR' && (
            <VisitActions
              key={visit.id}
              visit={visit}
              onDone={notify}
              onReload={async () => {
                const { isSuccess } = await refetch()
                if (isSuccess) notify('Dados da visita atualizados.')
              }}
            />
          )}
          <VisitDetail visit={visit} session={session} />
        </>
      )}
    </>
  )
}

function VisitDetail({ visit, session }: { visit: Visit; session: Session }) {
  const { data: user } = useCurrentUser(session)
  const { store, status } = visit

  return (
    <div className="grid gap-x-10 gap-y-8 lg:grid-cols-2">
      <div className="grid min-w-0 content-start gap-8">
        <Section title="Dados">
          <dl className="grid grid-cols-[7rem_minmax(0,1fr)] gap-x-4 gap-y-2.5 wrap-anywhere">
            <Fact name="Situação">
              <span className={`font-medium ${statusClass[status]}`}>
                {visitStatuses[status].label}
              </span>
            </Fact>
            <Fact name="Data">{formatDate(visit.scheduledDate)}</Fact>
            <Fact name="Promotor">{visit.promoter.name}</Fact>
            <Fact name="Endereço">
              {store.address}
              <span className="block text-ink-muted">
                {store.city}/{store.state}
              </span>
            </Fact>
            <Fact name="Observações">
              {visit.notes ? (
                <span className="whitespace-pre-line">{visit.notes}</span>
              ) : (
                <span className="text-ink-muted">Nenhuma</span>
              )}
            </Fact>
          </dl>
        </Section>
        <Section title="Linha do tempo">
          <VisitTimeline steps={timelineOf(visit, { id: user?.id, role: session.role })} />
        </Section>
      </div>
      <div className="grid min-w-0 content-start gap-8">
        <Section title="Checklist">
          <VisitChecklist visit={visit} />
        </Section>
        <Section title="Localização">
          <VisitLocation visit={visit} />
        </Section>
      </div>
    </div>
  )
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section aria-label={title} className="min-w-0">
      <h2 className="mb-3 text-base font-semibold">{title}</h2>
      {children}
    </section>
  )
}

function Fact({ name, children }: { name: string; children: ReactNode }) {
  return (
    <>
      <dt className="text-ink-muted">{name}</dt>
      <dd>{children}</dd>
    </>
  )
}
