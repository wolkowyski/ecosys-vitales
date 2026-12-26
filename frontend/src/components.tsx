import { Badge, Group, Stack, Table, Text, Title, type TableProps } from '@mantine/core'
import type { UseQueryResult } from '@tanstack/react-query'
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

/** The rows of a query, or why there are none: an error must not look like an empty list. */
export function Results<T>({ query, empty, children }: {
  query: UseQueryResult<T[]>; empty: string; children: (rows: T[]) => ReactNode
}) {
  if (query.error) return <Empty>No se pudo cargar: {query.error.message}</Empty>
  if (!query.data) return null
  return query.data.length > 0 ? children(query.data) : <Empty>{empty}</Empty>
}

/** A table with its titles. Narrower than `minWidth` it scrolls sideways; without one, on a phone each row becomes a few lines. */
export function Columns({ titles, minWidth, children, ...props }: { titles: string[]; minWidth?: number; children: ReactNode } & TableProps) {
  const table = (
    <Table {...props} className={minWidth ? undefined : 'stacks'}>
      <Table.Thead><Table.Tr>{titles.map((title, i) => <Table.Th key={i}>{title}</Table.Th>)}</Table.Tr></Table.Thead>
      <Table.Tbody>{children}</Table.Tbody>
    </Table>
  )
  return minWidth ? <Table.ScrollContainer minWidth={minWidth}>{table}</Table.ScrollContainer> : table
}

export function StatusBadge({ map, value }: { map: Record<string, { label: string; color: string }>; value: string }) {
  const item = map[value] ?? { label: value, color: 'slate' }
  return <Badge color={item.color} variant="light">{item.label}</Badge>
}

/** Label/value pairs, used in the resident file. */
export function Facts({ items }: { items: [string, ReactNode][] }) {
  return (
    <dl style={{ display: 'grid', gridTemplateColumns: 'minmax(140px, max-content) minmax(0, 1fr)', gap: '6px 18px', margin: 0 }}>
      {items.map(([label, value]) => (
        <div key={label} style={{ display: 'contents' }}>
          <dt><Text c="slate.7" size="sm">{label}</Text></dt>
          <dd style={{ margin: 0, overflowWrap: 'anywhere' }}><Text size="sm">{value || '—'}</Text></dd>
        </div>
      ))}
    </dl>
  )
}
