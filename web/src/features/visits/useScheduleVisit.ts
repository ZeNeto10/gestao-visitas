import { useMutation, useQueryClient } from '@tanstack/react-query'
import { visitKeys } from '@/features/visits/useVisits'
import { api, request } from '@/shared/api/client'
import type { ApiError } from '@/shared/api/errors'
import type { components } from '@/shared/api/schema'

export type ScheduleVisitRequest = components['schemas']['ScheduleVisitRequest']
type Visit = components['schemas']['VisitResponse']

export function useScheduleVisit() {
  const queryClient = useQueryClient()
  return useMutation<Visit, ApiError, ScheduleVisitRequest>({
    mutationFn: (body) => request(api.POST('/api/v1/visits', { body })),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: visitKeys.lists })
    },
  })
}
