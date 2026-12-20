import { useId, useState, type Ref } from 'react'
import { Field } from '@/shared/ui/Field'

export interface ComboboxOption {
  id: string
  name: string
  /** Complemento que ajuda a distinguir nomes parecidos. */
  detail?: string
}

/** O que está no campo. Sem `id`, o texto foi digitado, mas nada foi escolhido. */
export interface Choice {
  id: string
  text: string
}

export interface ComboboxResult {
  options: ComboboxOption[]
  /** Há mais opções do que as mostradas. */
  hasMore: boolean
  status: 'loading' | 'failed' | 'ready'
}

interface ComboboxProps {
  label: string
  placeholder: string
  error?: string | undefined
  value: Choice
  /** Nome do item escolhido, para quando só o id é conhecido. */
  chosenName: string
  result: ComboboxResult
  open: boolean
  onOpenChange: (open: boolean) => void
  onChange: (choice: Choice) => void
  ref?: Ref<HTMLInputElement>
}

/**
 * Campo de busca com lista de opções, para listas grandes demais para um seletor comum.
 *
 * Segue o padrão "combobox" da ARIA: setas percorrem, Enter escolhe e Esc fecha, com o foco sempre no campo.
 */
export function Combobox({
  label,
  placeholder,
  error,
  value,
  chosenName,
  result,
  open,
  onOpenChange,
  onChange,
  ref,
}: ComboboxProps) {
  const listId = useId()
  const [activeId, setActiveId] = useState<string | null>(null)
  const { options } = result
  const activeIndex = open ? options.findIndex(({ id }) => id === activeId) : -1
  const optionId = (index: number) => `${listId}-${String(index)}`

  const toggle = (next: boolean) => {
    setActiveId(null)
    onOpenChange(next)
  }
  const choose = ({ id, name }: ComboboxOption) => {
    onChange({ id, text: name })
    toggle(false)
  }
  const move = (step: 1 | -1) => {
    if (!open) {
      toggle(true)
      return
    }
    const start = activeIndex === -1 && step === -1 ? options.length : activeIndex
    const next = options[(start + step + options.length) % options.length]
    setActiveId(next?.id ?? null)
  }

  const handleKey = (key: string): boolean => {
    const active = options[activeIndex]
    if (key === 'ArrowDown' || key === 'ArrowUp') {
      move(key === 'ArrowDown' ? 1 : -1)
      return true
    }
    if (key === 'Enter') {
      if (active) {
        choose(active)
        return true
      }
      // O formulário é enviado, e a lista não pode cobrir o resultado
      toggle(false)
      return false
    }
    if (key === 'Escape' && open) {
      toggle(false)
      return true
    }
    return false
  }

  return (
    <div className="relative">
      <Field label={label} error={error}>
        {(control) => (
          <input
            {...control}
            ref={ref}
            role="combobox"
            aria-expanded={open}
            aria-controls={listId}
            aria-autocomplete="list"
            aria-activedescendant={activeIndex === -1 ? undefined : optionId(activeIndex)}
            autoComplete="off"
            maxLength={120}
            placeholder={placeholder}
            value={value.text || (value.id && chosenName)}
            onChange={(event) => {
              onChange({ id: '', text: event.target.value })
              toggle(true)
            }}
            onClick={() => {
              if (!open) toggle(true)
            }}
            onBlur={() => {
              toggle(false)
            }}
            onKeyDown={(event) => {
              if (handleKey(event.key)) {
                event.preventDefault()
              }
            }}
            className={`${control.className} px-3 placeholder:text-ink-muted`}
          />
        )}
      </Field>
      <div
        hidden={!open}
        className="absolute top-17.5 z-10 w-full min-w-64 rounded-sm border border-field bg-surface py-1 shadow-md md:top-16.5"
      >
        <div id={listId} role="listbox" aria-label={label} className="max-h-72 overflow-y-auto">
          {open &&
            options.map((option, index) => (
              // O teclado é tratado no campo, que mantém o foco
              // eslint-disable-next-line jsx-a11y/click-events-have-key-events
              <div
                key={option.id}
                id={optionId(index)}
                ref={(item) => {
                  if (index === activeIndex) item?.scrollIntoView({ block: 'nearest' })
                }}
                role="option"
                tabIndex={-1}
                aria-selected={option.id === value.id}
                onMouseDown={(event) => {
                  // Sem isso, o campo perderia o foco e a lista fecharia antes do clique
                  event.preventDefault()
                }}
                onClick={() => {
                  choose(option)
                }}
                className={`min-h-11 cursor-pointer px-3 py-2 wrap-anywhere hover:bg-brand-soft md:min-h-9 md:py-1.5 ${index === activeIndex ? 'bg-brand-soft' : ''}`}
              >
                {option.name}
                {option.detail && <span className="text-ink-muted"> · {option.detail}</span>}
              </div>
            ))}
        </div>
        <p role="status" className="px-3 py-1.5 text-xs text-ink-muted empty:hidden">
          {open && describe(result)}
        </p>
      </div>
    </div>
  )
}

function describe({ status, options, hasMore }: ComboboxResult): string {
  if (status === 'loading') {
    return 'Buscando…'
  }
  if (status === 'failed') {
    return 'Não foi possível buscar. Mude o texto para tentar de novo.'
  }
  if (options.length === 0) {
    return 'Nada encontrado.'
  }
  return hasMore ? 'Há mais resultados. Continue digitando para encontrá-los.' : ''
}
