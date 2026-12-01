import { Badge, Group, Stack, Text, Title } from '@mantine/core'
import { notifications } from '@mantine/notifications'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import type { ReactNode } from 'react'

/** The brand mark: a pulse line drawn inside a rounded square. */
export function PulseMark({ size = 30 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 32 32" aria-hidden="true">
      <rect width="32" height="32" rx="8" fill="#2E7466" />
      <path d="M4 17h6l3-7 4 13 3-9 2 3h6" fill="none" stroke="#fff" strokeWidth="2.6" strokeLinecap="round"
        strokeLinejoin="round" />
    </svg>
  )
}

function PulseRule() {
  return (
    <svg className="pulse-rule" viewBox="0 0 600 18" preserveAspectRatio="none" aria-hidden="true">
      <path d="M0 11 H210 L222 11 L230 3 L240 17 L250 6 L258 11 H600" fill="none" stroke="#2E7466"
        strokeWidth="1.6" vectorEffect="non-scaling-stroke" strokeLinejoin="round" />
    </svg>
  )
}

export function PageHeader({ title, description, actions }: { title: ReactNode; description?: ReactNode; actions?: ReactNode }) {
  return (
    <Stack gap={0} mb="lg">
      <Group justify="space-between" align="flex-end" wrap="wrap" gap="sm">
        <Stack gap={2}>
          <Title order={1}>{title}</Title>
          {description && <Text c="slate.7" maw={720}>{description}</Text>}
        </Stack>
        {actions && <Group gap="sm">{actions}</Group>}
      </Group>
      <PulseRule />
    </Stack>
  )
}

/** A white sheet with an optional title row: the basic block of every page. */
export function Sheet({ title, aside, children, pad = true }: { title?: ReactNode; aside?: ReactNode; children: ReactNode; pad?: boolean }) {
  return (
    <section className="sheet">
      {title && (
        <div className="sheet-head">
          <Title order={2} fz="1.1rem">{title}</Title>
          {aside}
        </div>
      )}
      {pad ? <div className="sheet-body">{children}</div> : children}
    </section>
  )
}

export function Empty({ children }: { children: ReactNode }) {
  return <Text c="slate.6" ta="center" py="lg">{children}</Text>
}

export function StatusBadge({ map, value }: { map: Record<string, { label: string; color: string }>; value: string }) {
  const item = map[value] ?? { label: value, color: 'slate' }
  return <Badge color={item.color} variant="light">{item.label}</Badge>
}

/** Label/value pairs, used in the resident file. */
export function Facts({ items }: { items: [string, ReactNode][] }) {
  return (
    <dl style={{ display: 'grid', gridTemplateColumns: 'minmax(140px, max-content) 1fr', gap: '6px 18px', margin: 0 }}>
      {items.map(([label, value]) => (
        <div key={label} style={{ display: 'contents' }}>
          <dt><Text c="slate.7" size="sm">{label}</Text></dt>
          <dd style={{ margin: 0 }}><Text size="sm">{value || '—'}</Text></dd>
        </div>
      ))}
    </dl>
  )
}

/** Runs a request, shows a success or error toast and refreshes the given queries. */
export function useAction<TVars, TResult>(fn: (vars: TVars) => Promise<TResult>, options: {
  success?: string | ((result: TResult) => string)
  invalidate?: string[][]
  onSuccess?: (result: TResult) => void
} = {}) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: fn,
    onSuccess: (result) => {
      options.invalidate?.forEach((key) => queryClient.invalidateQueries({ queryKey: key }))
      const message = typeof options.success === 'function' ? options.success(result) : options.success
      if (message) notifications.show({ color: 'eucalyptus', message })
      options.onSuccess?.(result)
    },
    onError: (error: Error) => notifications.show({ color: 'cardio', title: 'No se pudo completar', message: error.message }),
  })
}
