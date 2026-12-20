/** Página no endereço, a partir de 1. Um valor inválido, editado à mão, vira a primeira. */
export function parsePage(params: URLSearchParams): number {
  const page = params.get('pagina') ?? ''
  return /^[1-9]\d{0,5}$/.test(page) ? Number(page) : 1
}

/** A primeira página fica fora do endereço. */
export function setPage(params: URLSearchParams, page: number) {
  if (page > 1) params.set('pagina', String(page))
}
