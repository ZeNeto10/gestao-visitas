import { useState, type ReactNode } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { usePromoterOptions, useStoreOptions } from '@/features/visits/useOptions'
import { hasFilters, type VisitFilters } from '@/features/visits/visitSearch'
import { visitStatuses } from '@/features/visits/visitStatus'
import { Button } from '@/shared/ui/Button'
import { Combobox, type Choice } from '@/shared/ui/Combobox'
import { SelectField } from '@/shared/ui/SelectField'
import { TextField } from '@/shared/ui/TextField'

interface FormValues {
  from: string
  to: string
  promoter: Choice
  store: Choice
  status: VisitFilters['status']
}

interface VisitFilterFormProps {
  filters: VisitFilters
  /** Nomes do promotor e da loja de `filters`, que só tem os ids. */
  names: Record<'promoter' | 'store', string>
  /** `chosen` tem os nomes do que foi escolhido agora, por id. */
  onApply: (filters: VisitFilters, chosen: Record<string, string>) => void
}

const statusOptions = [
  { value: '', label: 'Todas' },
  ...Object.entries(visitStatuses).map(([value, { label }]) => ({ value, label })),
]

/** Anos de quatro dígitos, como a API exige. */
const dateLimits = { min: '1000-01-01', max: '9999-12-31' }

/** `filters` vem do endereço: o botão "voltar" do navegador também atualiza os campos. */
export function VisitFilterForm({ filters, names, onApply }: VisitFilterFormProps) {
  const { from, to, promoterId, storeId, status } = filters
  const form = useForm<FormValues>({
    values: {
      from,
      to,
      status,
      promoter: { id: promoterId, text: '' },
      store: { id: storeId, text: '' },
    },
  })
  const { errors } = form.formState

  return (
    <form
      role="search"
      aria-label="Filtrar visitas"
      className="mb-6 grid gap-x-4 gap-y-3 sm:grid-cols-2 lg:grid-cols-[auto_auto_1.9fr_1.7fr_1fr_auto]"
      onSubmit={(event) => {
        void form.handleSubmit(({ promoter, store, ...rest }) => {
          onApply(
            { ...rest, promoterId: promoter.id, storeId: store.id },
            { [promoter.id]: promoter.text, [store.id]: store.text },
          )
        })(event)
      }}
    >
      <TextField label="De" type="date" {...dateLimits} {...form.register('from')} />
      <TextField
        label="Até"
        type="date"
        {...dateLimits}
        error={errors.to?.message}
        {...form.register('to', {
          validate: (value, { from: start }) =>
            !value || value >= start || 'A data final não pode ser anterior à inicial.',
        })}
      />
      <Controller
        control={form.control}
        name="promoter"
        rules={{ validate: chosenOr('Escolha um promotor da lista.') }}
        render={({ field: { ref, value, onChange }, fieldState }) => (
          <PromoterField
            ref={ref}
            value={value}
            onChange={onChange}
            chosenName={names.promoter}
            error={fieldState.error?.message}
          />
        )}
      />
      <Controller
        control={form.control}
        name="store"
        rules={{ validate: chosenOr('Escolha uma loja da lista.') }}
        render={({ field: { ref, value, onChange }, fieldState }) => (
          <StoreField
            ref={ref}
            value={value}
            onChange={onChange}
            chosenName={names.store}
            error={fieldState.error?.message}
          />
        )}
      />
      <SelectField label="Situação" options={statusOptions} {...form.register('status')} />
      <div className="flex items-center gap-4 sm:col-span-2 lg:col-span-1 lg:mt-6.5 lg:min-w-34 lg:self-start">
        <Button type="submit">Filtrar</Button>
        {hasFilters(filters) && (
          <Link to="/visitas" className="font-medium text-brand underline-offset-4 hover:underline">
            Limpar
          </Link>
        )}
      </div>
    </form>
  )
}

/** Um texto digitado sem escolher nada da lista não filtraria: melhor avisar do que ignorar. */
const chosenOr =
  (message: string) =>
  ({ id, text }: Choice) =>
    id !== '' || text.trim() === '' || message

type ChoiceFieldProps = Pick<
  Parameters<typeof Combobox>[0],
  'ref' | 'value' | 'onChange' | 'chosenName' | 'error'
>

function PromoterField(props: ChoiceFieldProps) {
  const [open, setOpen] = useState(false)
  const [includeInactive, setIncludeInactive] = useState(false)
  const result = usePromoterOptions(searchText(props.value), includeInactive, open)

  return (
    <div>
      <Combobox
        {...props}
        label="Promotor"
        placeholder="Todos"
        result={result}
        open={open}
        onOpenChange={setOpen}
      />
      <InactiveOption checked={includeInactive} onChange={setIncludeInactive}>
        Incluir promotores inativos
      </InactiveOption>
    </div>
  )
}

function StoreField(props: ChoiceFieldProps) {
  const [open, setOpen] = useState(false)
  const [includeInactive, setIncludeInactive] = useState(false)
  const result = useStoreOptions(searchText(props.value), includeInactive, open)

  return (
    <div>
      <Combobox
        {...props}
        label="Loja"
        placeholder="Todas"
        result={result}
        open={open}
        onOpenChange={setOpen}
      />
      <InactiveOption checked={includeInactive} onChange={setIncludeInactive}>
        Incluir lojas inativas
      </InactiveOption>
    </div>
  )
}

interface InactiveOptionProps {
  checked: boolean
  onChange: (checked: boolean) => void
  children: ReactNode
}

/** Vale só para a busca: um item inativo já escolhido continua no filtro. */
function InactiveOption({ checked, onChange, children }: InactiveOptionProps) {
  return (
    <label className="mt-1 flex min-h-11 w-fit cursor-pointer items-center gap-2 md:min-h-7">
      <input
        type="checkbox"
        checked={checked}
        onChange={(event) => {
          onChange(event.target.checked)
        }}
        className="size-4 accent-brand"
      />
      <span>{children}</span>
    </label>
  )
}

/** Com um item já escolhido, a lista abre completa, para facilitar a troca. */
function searchText({ id, text }: Choice): string {
  return id ? '' : text
}
