import { lazy } from 'react'

/*
 * Cada tela é baixada só quando alguém com permissão a abre. Ao navegar, a anterior continua visível até a nova chegar.
 */

export const LoginPage = lazy(async () => ({
  default: (await import('@/features/auth/LoginPage')).LoginPage,
}))

export const StoresPage = lazy(async () => ({
  default: (await import('@/features/stores/StoresPage')).StoresPage,
}))

export const VisitsPage = lazy(async () => ({
  default: (await import('@/features/visits/VisitsPage')).VisitsPage,
}))

export const ScheduleVisitPage = lazy(async () => ({
  default: (await import('@/features/visits/ScheduleVisitPage')).ScheduleVisitPage,
}))

export const VisitDetailPage = lazy(async () => ({
  default: (await import('@/features/visits/VisitDetailPage')).VisitDetailPage,
}))

export const MyVisitsPage = lazy(async () => ({
  default: (await import('@/features/execution/MyVisitsPage')).MyVisitsPage,
}))

export const MyVisitPage = lazy(async () => ({
  default: (await import('@/features/execution/MyVisitPage')).MyVisitPage,
}))

export const CreateStorePage = lazy(async () => ({
  default: (await import('@/features/stores/CreateStorePage')).CreateStorePage,
}))

export const EditStorePage = lazy(async () => ({
  default: (await import('@/features/stores/EditStorePage')).EditStorePage,
}))
