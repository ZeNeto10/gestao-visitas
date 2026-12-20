import { useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { useLocation, useNavigate } from 'react-router'
import { ChecklistFields } from '@/features/visits/ChecklistFields'
import { PromoterField, StoreField } from '@/features/visits/ChoiceFields'
import { formatDate } from '@/features/visits/formatDate'
import {
  emptySchedule,
  firstOnScreen,
  toFormField,
  toScheduleRequest,
  type ScheduleField,
  type ScheduleFormValues,
} from '@/features/visits/scheduleFields'
import { useScheduleVisit } from '@/features/visits/useScheduleVisit'
import type { ApiError } from '@/shared/api/errors'
import { readLinkState, type LinkState } from '@/shared/linkState'
import { Alert } from '@/shared/ui/Alert'
import { BackLink } from '@/shared/ui/BackLink'
import { Button } from '@/shared/ui/Button'
import type { Choice } from '@/shared/ui/Combobox'
import { PageHeader } from '@/shared/ui/PageHeader'
import { TextAreaField } from '@/shared/ui/TextAreaField'
import { TextField } from '@/shared/ui/TextField'

const SEARCH = 'Busque pelo nome'

export function ScheduleVisitPage() {
  const { backTo } = readLinkState(useLocation().state, '/visitas')
  const navigate = useNavigate()
  const schedule = useScheduleVisit()
  const form = useForm<ScheduleFormValues>({
    defaultValues: emptySchedule,
    shouldFocusError: false,
  })
  const { errors } = form.formState
  /** Recusa que não é de nenhum campo. */
  const [refusal, setRefusal] = useState('')

  // Na ordem da tela, e não na de registro dos campos, que é a do formulário
  const focusFirst = (fields: ScheduleField[]) => {
    const first = firstOnScreen(fields)
    if (first) form.setFocus(first)
  }

  const showErrors = (error: ApiError, values: ScheduleFormValues) => {
    const located = Object.entries(error.fieldErrors).map(([field, message]) => ({
      name: toFormField(field, values),
      message,
    }))
    const inFields = located.flatMap(({ name, message }) => (name ? [{ name, message }] : []))
    inFields.forEach(({ name, message }) => {
      form.setError(name, { message })
    })
    focusFirst(inFields.map(({ name }) => name))
    const allInFields = located.length > 0 && inFields.length === located.length
    setRefusal(allInFields ? '' : error.message)
  }

  return (
    <>
      <PageHeader
        title="Agendar visita"
        action={<BackLink to={backTo}>Voltar às visitas</BackLink>}
      />
      <form
        noValidate
        className="grid max-w-5xl gap-x-10 gap-y-6 lg:grid-cols-2"
        onSubmit={(event) => {
          if (schedule.isPending) {
            event.preventDefault()
            return
          }
          void form.handleSubmit(
            (values) => {
              setRefusal('')
              schedule.mutate(toScheduleRequest(values), {
                onSuccess: ({ store, promoter, scheduledDate }) => {
                  const notice = `Visita agendada: ${store.name}, ${promoter.name}, ${formatDate(scheduledDate)}.`
                  // Sem os filtros de antes, que poderiam esconder a nova visita
                  const state: LinkState = { backTo: '/visitas', notice }
                  void navigate('/visitas', { replace: true, state })
                },
                onError: (error) => {
                  showErrors(error, values)
                },
              })
            },
            (invalid) => {
              focusFirst(Object.keys(invalid) as ScheduleField[])
            },
          )(event)
        }}
      >
        <div className="grid content-start gap-4">
          <Controller
            control={form.control}
            name="storeId"
            rules={{ validate: chosen('Escolha uma loja da lista.') }}
            render={({ field: { ref, value, onChange }, fieldState }) => (
              <StoreField
                ref={ref}
                value={value}
                onChange={onChange}
                chosenName=""
                placeholder={SEARCH}
                error={fieldState.error?.message}
              />
            )}
          />
          <Controller
            control={form.control}
            name="promoterId"
            rules={{ validate: chosen('Escolha um promotor da lista.') }}
            render={({ field: { ref, value, onChange }, fieldState }) => (
              <PromoterField
                ref={ref}
                value={value}
                onChange={onChange}
                chosenName=""
                placeholder={SEARCH}
                error={fieldState.error?.message}
              />
            )}
          />
          <div className="max-w-56">
            <TextField
              label="Data"
              type="date"
              max="9999-12-31"
              error={errors.scheduledDate?.message}
              {...form.register('scheduledDate', { required: 'Informe a data.' })}
            />
          </div>
          <TextAreaField
            label="Observações"
            hint="Opcional. O promotor as vê na visita."
            maxLength={1000}
            error={errors.notes?.message}
            {...form.register('notes')}
          />
        </div>

        <ChecklistFields
          control={form.control}
          register={form.register}
          errors={errors.checklist}
        />

        <div className="lg:col-span-2">
          {refusal && <Alert tone="danger">{refusal}</Alert>}
          <Button type="submit" pending={schedule.isPending}>
            {schedule.isPending ? 'Agendando…' : 'Agendar visita'}
          </Button>
        </div>
      </form>
    </>
  )
}

const chosen =
  (message: string) =>
  ({ id }: Choice) =>
    id !== '' || message
