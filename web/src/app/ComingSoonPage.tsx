import { PageHeader } from '@/shared/ui/PageHeader'

/** Ocupa o lugar das telas das próximas sprints. */
export function ComingSoonPage({ title }: { title: string }) {
  return <PageHeader title={title} description="Esta tela está em construção." />
}
