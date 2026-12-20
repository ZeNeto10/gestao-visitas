import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { hasFilters, maxLength, type StoreFilters } from '@/features/stores/storeSearch'
import { Button } from '@/shared/ui/Button'
import { SelectField } from '@/shared/ui/SelectField'
import { TextField } from '@/shared/ui/TextField'

interface FormValues {
  name: string
  city: string
  region: string
  status: 'ativas' | 'inativas'
}

const FULL_NAME_HINT = 'Nome completo, com acentos.'

interface StoreFilterFormProps {
  filters: StoreFilters
  onApply: (filters: StoreFilters) => void
}

/** `filters` vem do endereço: o botão "voltar" do navegador também atualiza os campos. */
export function StoreFilterForm({ filters, onApply }: StoreFilterFormProps) {
  const { name, city, region, active } = filters
  const form = useForm<FormValues>({
    values: { name, city, region, status: active ? 'ativas' : 'inativas' },
  })

  return (
    <form
      role="search"
      aria-label="Filtrar lojas"
      className="mb-6 grid gap-x-4 gap-y-3 sm:grid-cols-2 lg:grid-cols-[2fr_1.5fr_1.5fr_1fr_auto]"
      onSubmit={(event) => {
        void form.handleSubmit(({ status, ...texts }) => {
          onApply({ ...texts, active: status === 'ativas' })
        })(event)
      }}
    >
      <TextField label="Nome" maxLength={maxLength.name} {...form.register('name')} />
      <TextField
        label="Cidade"
        hint={FULL_NAME_HINT}
        maxLength={maxLength.city}
        {...form.register('city')}
      />
      <TextField
        label="Região"
        hint={FULL_NAME_HINT}
        maxLength={maxLength.region}
        {...form.register('region')}
      />
      <SelectField
        label="Situação"
        options={[
          { value: 'ativas', label: 'Ativas' },
          { value: 'inativas', label: 'Inativas' },
        ]}
        {...form.register('status')}
      />
      <div className="flex items-center gap-4 sm:col-span-2 lg:col-span-1 lg:mt-6.5 lg:min-w-34 lg:self-start">
        <Button type="submit">Filtrar</Button>
        {hasFilters(filters) && (
          <Link to="/lojas" className="font-medium text-brand underline-offset-4 hover:underline">
            Limpar
          </Link>
        )}
      </div>
    </form>
  )
}
