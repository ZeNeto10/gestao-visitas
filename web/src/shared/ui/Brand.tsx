export function Brand() {
  return (
    <div className="flex items-center gap-2.5">
      <svg viewBox="0 0 32 32" aria-hidden="true" className="size-7 shrink-0">
        <rect width="32" height="32" rx="6" className="fill-brand" />
        <path
          d="M9 16.5l5 5 9.5-11"
          className="fill-none stroke-white"
          strokeWidth="3.5"
          strokeLinecap="square"
        />
      </svg>
      <span className="text-[0.9375rem] font-semibold tracking-tight">Gestão de Visitas</span>
    </div>
  )
}
