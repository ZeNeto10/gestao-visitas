import { useEffect, useRef } from 'react'

/** Resultado de uma ação. Recebe o foco ao aparecer, para ser visto e lido onde quer que a pessoa esteja na página. */
export function Notice({ children }: { children: string }) {
  const element = useRef<HTMLParagraphElement>(null)

  useEffect(() => {
    element.current?.focus()
  }, [])

  return (
    <p
      ref={element}
      tabIndex={-1}
      className="mb-5 border-l-2 border-brand bg-brand-soft px-3 py-2.5 outline-none"
    >
      {children}
    </p>
  )
}
