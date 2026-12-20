import type { Store } from '@/features/stores/useStores'

const headings = 'px-3 py-2 text-left text-xs font-medium text-ink-muted'

/** No celular, cidade e região ficam junto do endereço, para a tabela caber sem rolagem lateral. */
export function StoreTable({ stores }: { stores: Store[] }) {
  return (
    <table aria-label="Lojas" className="w-full border-y border-line bg-surface md:table-fixed">
      <thead>
        <tr className="border-b border-line">
          <th scope="col" className={headings}>
            Loja
          </th>
          <th scope="col" className={`${headings} w-1/5 max-md:hidden`}>
            Cidade
          </th>
          <th scope="col" className={`${headings} w-1/6 max-md:hidden`}>
            Região
          </th>
          <th scope="col" className={`${headings} w-34 text-right`}>
            Raio de check-in
          </th>
        </tr>
      </thead>
      <tbody>
        {stores.map((store) => (
          <tr key={store.id} className="border-b border-line align-top last:border-b-0">
            <th scope="row" className="px-3 py-2 text-left font-normal wrap-anywhere">
              <span className="block font-medium">{store.name}</span>
              <span className="block text-ink-muted">{store.address}</span>
              <span className="block text-ink-muted md:hidden">
                {store.city}/{store.state} · {store.region}
              </span>
            </th>
            <td className="px-3 py-2 wrap-anywhere max-md:hidden">
              {store.city}/{store.state}
            </td>
            <td className="px-3 py-2 wrap-anywhere max-md:hidden">{store.region}</td>
            <td className="px-3 py-2 text-right whitespace-nowrap tabular-nums">
              {store.effectiveCheckInRadiusMeters} m
              {store.checkInRadiusMeters === null && (
                <span className="block text-xs text-ink-muted">padrão</span>
              )}
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
