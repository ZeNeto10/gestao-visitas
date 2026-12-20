import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, type ComponentProps } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { LazyStoreMap } from '@/features/stores/LazyStoreMap'
import { maxLength } from '@/features/stores/storeSearch'
import {
  parseCoordinate,
  parseRadius,
  radiusLimits,
  states,
  storeSchema,
  type StoreData,
  type StoreFormValues,
} from '@/features/stores/storeFields'
import type { ApiError } from '@/shared/api/errors'
import { Alert } from '@/shared/ui/Alert'
import { Button } from '@/shared/ui/Button'
import { SelectField } from '@/shared/ui/SelectField'
import { TextField } from '@/shared/ui/TextField'

interface StoreFormProps {
  /** Ao mudar, por exemplo depois de salvar, os campos passam a mostrar os novos valores. */
  values: StoreFormValues
  /** Raio padrão da API, em metros, quando já é conhecido. */
  defaultRadius?: number
  submitLabel: string
  pending: boolean
  error: ApiError | null
  onSubmit: (data: StoreData) => void
}

const stateOptions = [
  { value: '', label: 'Escolha' },
  ...states.map((state) => ({ value: state, label: state })),
]

export function StoreForm({
  values,
  defaultRadius,
  submitLabel,
  pending,
  error,
  onSubmit,
}: StoreFormProps) {
  const form = useForm<StoreFormValues, unknown, StoreData>({
    resolver: zodResolver(storeSchema),
    values,
  })
  const { register, setError, setValue, control } = form
  const { errors, isSubmitted } = form.formState

  // Os erros da API vão para os campos, que têm os mesmos nomes
  useEffect(() => {
    const names = Object.keys(values) as (keyof StoreFormValues)[]
    const refused = names.filter((name) => error?.fieldErrors[name])
    refused.forEach((name, index) => {
      setError(name, { message: error?.fieldErrors[name] ?? '' }, { shouldFocus: index === 0 })
    })
    // eslint-disable-next-line react-hooks/exhaustive-deps -- só quando chega um novo erro
  }, [error])

  const [latitudeText, longitudeText, radiusMode, ownRadius] = useWatch({
    control,
    name: ['latitude', 'longitude', 'radiusMode', 'checkInRadiusMeters'],
  })
  const latitude = parseCoordinate(latitudeText, 90)
  const longitude = parseCoordinate(longitudeText, 180)
  const position = latitude === null || longitude === null ? null : { latitude, longitude }
  const radius = radiusMode === 'own' ? parseRadius(ownRadius) : (defaultRadius ?? null)

  return (
    <form
      noValidate
      className="grid gap-x-10 gap-y-6 lg:grid-cols-2"
      onSubmit={(event) => {
        void form.handleSubmit(onSubmit)(event)
      }}
    >
      <div className="grid content-start gap-4">
        <TextField
          label="Nome"
          maxLength={maxLength.name}
          error={errors.name?.message}
          {...register('name')}
        />
        <TextField
          label="Endereço"
          maxLength={200}
          error={errors.address?.message}
          {...register('address')}
        />
        <div className="grid grid-cols-[1fr_6rem] gap-4">
          <TextField
            label="Cidade"
            maxLength={maxLength.city}
            error={errors.city?.message}
            {...register('city')}
          />
          <SelectField
            label="UF"
            options={stateOptions}
            error={errors.state?.message}
            {...register('state')}
          />
        </div>
        <TextField
          label="Região"
          maxLength={maxLength.region}
          error={errors.region?.message}
          {...register('region')}
        />
        <div className="grid grid-cols-2 gap-4">
          <TextField
            label="Latitude"
            hint="Ex.: -23.561414"
            autoComplete="off"
            error={errors.latitude?.message}
            {...register('latitude')}
          />
          <TextField
            label="Longitude"
            hint="Ex.: -46.655881"
            autoComplete="off"
            error={errors.longitude?.message}
            {...register('longitude')}
          />
        </div>

        <fieldset>
          <legend className="mb-1.5 font-medium">Raio de check-in</legend>
          <RadioOption value="default" {...register('radiusMode')}>
            {defaultRadius === undefined ? 'Padrão' : `Padrão (${String(defaultRadius)} m)`}
          </RadioOption>
          <RadioOption value="own" {...register('radiusMode')}>
            Próprio desta loja
          </RadioOption>
          {radiusMode === 'own' && (
            <div className="mt-2 max-w-48">
              <TextField
                label="Raio em metros"
                inputMode="numeric"
                autoComplete="off"
                hint={`De ${String(radiusLimits.min)} a ${String(radiusLimits.max)}.`}
                error={errors.checkInRadiusMeters?.message}
                {...register('checkInRadiusMeters')}
              />
            </div>
          )}
        </fieldset>
      </div>

      <section aria-label="Localização" className="min-w-0">
        <p className="mb-2">
          Clique no mapa ou arraste o pino para marcar a loja. Se preferir, digite a latitude e a
          longitude nos campos.
        </p>
        <LazyStoreMap
          position={position}
          radiusMeters={radius}
          onMove={(chosen) => {
            const options = { shouldDirty: true, shouldValidate: isSubmitted }
            setValue('latitude', String(chosen.latitude), options)
            setValue('longitude', String(chosen.longitude), options)
          }}
        />
        <p className="mt-2 text-ink-muted">{describeArea(position !== null, radiusMode, radius)}</p>
      </section>

      <div className="lg:col-span-2">
        {error && <Alert tone="danger">{error.message}</Alert>}
        <Button type="submit" pending={pending}>
          {pending ? 'Salvando…' : submitLabel}
        </Button>
      </div>
    </form>
  )
}

function RadioOption({ children, ...props }: ComponentProps<'input'>) {
  return (
    <label className="flex min-h-11 w-fit cursor-pointer items-center gap-2.5 pr-2 md:min-h-8">
      <input type="radio" {...props} className="size-4 accent-brand" />
      {children}
    </label>
  )
}

/** O mesmo que o mapa mostra, em texto. */
function describeArea(
  located: boolean,
  mode: StoreFormValues['radiusMode'],
  radius: number | null,
): string {
  if (!located) {
    return 'A loja ainda não tem uma posição válida.'
  }
  if (radius !== null) {
    return `O check-in será aceito a até ${radius.toLocaleString('pt-BR')} m do pino.`
  }
  return mode === 'own'
    ? 'O círculo aparece quando o raio for válido.'
    : 'O círculo do raio padrão aparece depois de salvar.'
}
