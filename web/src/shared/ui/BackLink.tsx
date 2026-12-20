import { Link } from 'react-router'

export function BackLink({ to, children }: { to: string; children: string }) {
  return (
    <Link to={to} className="font-medium text-brand underline-offset-4 hover:underline">
      {children}
    </Link>
  )
}
