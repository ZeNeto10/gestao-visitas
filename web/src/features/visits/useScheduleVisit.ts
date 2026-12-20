import { useMutation, useQueryClient } from '@tanstack/react-query'
import { keepVisit, type Visit } from '@/features/visits/useVisit'
import { api, request } from '@/shared/api/client'
import type { ApiError } from '@/shared/api/errors'
import type { components } from '@/shared/api/schema'

export type ScheduleVisitRequest = components['schemas']['ScheduleVisitRequest']

export function useScheduleVisit() {
  const queryClient = useQueryClient()
  return useMutation<Visit, ApiError, ScheduleVisitRequest>({
    mutationFn: (body) => request(api.POST('/api/v1/visits', { body })),
    onSuccess: (visit) => {
      keepVisit(queryClient, visit)
    },
  })
}
