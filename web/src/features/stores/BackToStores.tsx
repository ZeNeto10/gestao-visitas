import { Link } from 'react-router'

export function BackToStores({ to }: { to: string }) {
  return (
    <Link to={to} className="font-medium text-brand underline-offset-4 hover:underline">
      Voltar às lojas
    </Link>
  )
}
