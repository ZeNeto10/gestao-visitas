/** O desenho é o mesmo do ícone da aba, em public/favicon.svg. */
export function Brand() {
  return (
    <div className="flex items-center gap-2">
      <svg viewBox="0 0 32 32" aria-hidden="true" className="size-8 shrink-0">
        <path
          d="M16 1.5C9.1 1.5 4 6.6 4 13.2 4 21 12 27 16 31c4-4 12-10 12-17.8C28 6.6 22.9 1.5 16 1.5z"
          className="fill-brand"
        />
        <path
          d="M10.4 13.6l4 4 7.4-8.2"
          className="fill-none stroke-white"
          strokeWidth="3.4"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
      <span className="text-[0.9375rem] font-semibold tracking-tight whitespace-nowrap">
        Gestão de Visitas
      </span>
    </div>
  )
}
