import { useState, type ReactNode } from 'react'
import { usePromoterOptions, useStoreOptions } from '@/features/visits/useOptions'
import { Combobox, type Choice } from '@/shared/ui/Combobox'

interface ChoiceFieldProps extends Pick<
  Parameters<typeof Combobox>[0],
  'ref' | 'value' | 'onChange' | 'chosenName' | 'error' | 'placeholder'
> {
  /** Mostra a caixa que inclui os inativos na busca. */
  inactiveOption?: boolean
}

export function PromoterField({ inactiveOption = false, ...props }: ChoiceFieldProps) {
  const [open, setOpen] = useState(false)
  const [includeInactive, setIncludeInactive] = useState(false)
  const result = usePromoterOptions(searchText(props.value), includeInactive, open)

  return (
    <div>
      <Combobox {...props} label="Promotor" result={result} open={open} onOpenChange={setOpen} />
      {inactiveOption && (
        <InactiveOption checked={includeInactive} onChange={setIncludeInactive}>
          Incluir promotores inativos
        </InactiveOption>
      )}
    </div>
  )
}

export function StoreField({ inactiveOption = false, ...props }: ChoiceFieldProps) {
  const [open, setOpen] = useState(false)
  const [includeInactive, setIncludeInactive] = useState(false)
  const result = useStoreOptions(searchText(props.value), includeInactive, open)

  return (
    <div>
      <Combobox {...props} label="Loja" result={result} open={open} onOpenChange={setOpen} />
      {inactiveOption && (
        <InactiveOption checked={includeInactive} onChange={setIncludeInactive}>
          Incluir lojas inativas
        </InactiveOption>
      )}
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
