import { Link } from 'react-router'
import type { StoreLinkState } from '@/features/stores/storeLinkState'
import type { Store } from '@/features/stores/useStores'

const headings = 'px-3 py-2 text-left text-xs font-medium text-ink-muted'

interface StoreTableProps {
  stores: Store[]
  /** Para quem pode editar, o nome leva à loja com este estado, que traz a pessoa de volta à mesma lista. */
  linkState?: StoreLinkState
}

/** No celular, cidade e região ficam junto do endereço, para a tabela caber sem rolagem lateral. */
export function StoreTable({ stores, linkState }: StoreTableProps) {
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
              {linkState ? (
                <Link
                  to={`/lojas/${store.id}`}
                  state={linkState}
                  className="font-medium text-brand underline-offset-4 hover:underline"
                >
                  {store.name}
                </Link>
              ) : (
                <span className="font-medium">{store.name}</span>
              )}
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
