import { notifications } from '@mantine/notifications'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ApiError } from './api'

/** Runs a request, shows a success or error toast and refreshes the given queries. */
export function useAction<TVars, TResult>(fn: (vars: TVars) => Promise<TResult>, options: {
  success?: string | ((result: TResult) => string)
  invalidate?: string[][]
  onSuccess?: (result: TResult) => void
} = {}) {
  const queryClient = useQueryClient()
  const refresh = () => options.invalidate?.forEach((key) => queryClient.invalidateQueries({ queryKey: key }))
  return useMutation({
    mutationFn: fn,
    onSuccess: (result) => {
      refresh()
      const message = typeof options.success === 'function' ? options.success(result) : options.success
      if (message) notifications.show({ color: 'eucalyptus', message })
      options.onSuccess?.(result)
    },
    onError: (error: Error) => {
      // A conflict means that what is on the screen is no longer true.
      if (error instanceof ApiError && error.status === 409) refresh()
      notifications.show({ color: 'cardio', title: 'No se pudo completar', message: error.message })
    },
  })
}
