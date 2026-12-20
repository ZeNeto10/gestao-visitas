import type { ReactNode } from 'react'

const tones = {
  info: 'border-brand bg-brand-soft',
  danger: 'border-danger bg-danger-soft text-danger',
}

interface AlertProps {
  tone: keyof typeof tones
  children: ReactNode
}

/** Aviso lido em voz alta pelo leitor de tela assim que aparece. */
export function Alert({ tone, children }: AlertProps) {
  return (
    <p role="alert" className={`mb-5 border-l-2 px-3 py-2.5 ${tones[tone]}`}>
      {children}
    </p>
  )
}
