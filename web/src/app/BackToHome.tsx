import { Link } from 'react-router'

export function BackToHome() {
  return (
    <Link
      to="/"
      className="font-medium text-brand underline underline-offset-4 hover:text-brand-strong"
    >
      Voltar ao início
    </Link>
  )
}
