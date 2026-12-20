import { useParams } from 'react-router'
import { Fact, Facts, Section } from '@/features/visits/DetailParts'
import { formatDate, formatMoment } from '@/features/visits/formatDate'
import { useVisit, type Visit } from '@/features/visits/useVisit'
import { VisitChecklist } from '@/features/visits/VisitChecklist'
import { statusClass, visitStatuses } from '@/features/visits/visitStatus'
import { BackLink } from '@/shared/ui/BackLink'
import { LoadError } from '@/shared/ui/LoadError'
import { Loading } from '@/shared/ui/Loading'
import { PageHeader } from '@/shared/ui/PageHeader'
import { useArrival } from '@/shared/useArrival'

/** Uma visita do promotor logado. A API responde 404 para a de outro promotor. */
export function MyVisitPage() {
  const { id = '' } = useParams()
  const { backTo } = useArrival('/minhas-visitas')
  const { data: visit, error, isFetching, refetch } = useVisit(id)

  return (
    <>
      <PageHeader
        title={visit?.store.name ?? 'Visita'}
        action={<BackLink to={backTo}>Voltar às minhas visitas</BackLink>}
      />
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
      {visit && <MyVisit visit={visit} />}
    </>
  )
}

function MyVisit({ visit }: { visit: Visit }) {
  const { store, status, checkIn, checkOut, closure } = visit

  return (
    <div className="grid gap-x-10 gap-y-8 lg:grid-cols-2">
      <Section title="Dados">
        <Facts>
          <Fact name="Situação">
            <span className={`font-medium ${statusClass[status]}`}>
              {visitStatuses[status].label}
            </span>
          </Fact>
          <Fact name="Data">{formatDate(visit.scheduledDate)}</Fact>
          <Fact name="Endereço">
            {store.address}
            <span className="block text-ink-muted">
              {store.city}/{store.state}
            </span>
          </Fact>
          {visit.notes && (
            <Fact name="Observações">
              <span className="whitespace-pre-line">{visit.notes}</span>
            </Fact>
          )}
          {checkIn && <Fact name="Check-in">{formatMoment(checkIn.at)}</Fact>}
          {checkOut && <Fact name="Check-out">{formatMoment(checkOut.at)}</Fact>}
          {closure && (
            <Fact name="Encerramento">{`Pelo supervisor, em ${formatMoment(closure.at)}`}</Fact>
          )}
          {visit.statusReason && <Fact name="Motivo">{visit.statusReason}</Fact>}
        </Facts>
      </Section>
      <Section title="Checklist">
        <VisitChecklist visit={visit} />
      </Section>
    </div>
  )
}
