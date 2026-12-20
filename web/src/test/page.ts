import { HttpResponse } from 'msw'

/** Página no formato da API, com 20 itens por página. */
export function pageOf(content: unknown[], totalElements = content.length) {
  return HttpResponse.json({
    content,
    page: { number: 0, size: 20, totalElements, totalPages: Math.ceil(totalElements / 20) },
  })
}
