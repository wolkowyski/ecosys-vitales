import { Group, Pagination, Select, Table, Text } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../api'
import { PageHeader, Sheet } from '../components'
import { ACTION_LABEL, ENTITY_LABEL, fdatetime } from '../format'
import type { AuditEntry, UserOut } from '../types'

const SIZE = 40

function detail(text: string | null) {
  if (!text) return ''
  try {
    const obj = JSON.parse(text) as Record<string, unknown>
    return Object.entries(obj).map(([k, v]) => `${k}: ${typeof v === 'object' ? JSON.stringify(v) : String(v)}`).join(', ')
  } catch {
    return text
  }
}

/** RSW 1.6.7: who did what and when. */
export default function Audit() {
  const [entity, setEntity] = useState<string | null>(null)
  const [userId, setUserId] = useState<string | null>(null)
  const [page, setPage] = useState(1)
  const users = useQuery({ queryKey: ['users'], queryFn: () => api.get<UserOut[]>('/users') })
  const q = useQuery({
    queryKey: ['audit', entity, userId, page],
    queryFn: () => api.get<{ items: AuditEntry[]; total: number }>('/audit', { entity, userId, page: page - 1, size: SIZE }),
  })
  return (
    <>
      <PageHeader title="Auditoría" description="Cada cambio importante queda registrado con quién lo hizo y cuándo. No se puede editar ni borrar." />
      <Sheet pad={false}>
        <Group p="md" gap="md">
          <Select placeholder="Todo" label="Sobre" clearable value={entity} onChange={(v) => { setEntity(v); setPage(1) }}
            data={Object.entries(ENTITY_LABEL).map(([value, label]) => ({ value, label }))} />
          <Select placeholder="Todas las personas" label="Persona" clearable searchable value={userId} onChange={(v) => { setUserId(v); setPage(1) }}
            data={(users.data ?? []).map((u) => ({ value: String(u.id), label: u.fullName }))} />
          <Text ml="auto" size="sm" c="slate.6">{q.data?.total ?? 0} registros</Text>
        </Group>
        <Table.ScrollContainer minWidth={820}>
          <Table fz="sm">
            <Table.Thead><Table.Tr><Table.Th>Cuándo</Table.Th><Table.Th>Quién</Table.Th><Table.Th>Qué</Table.Th><Table.Th>Sobre</Table.Th><Table.Th>Detalle</Table.Th></Table.Tr></Table.Thead>
            <Table.Tbody>
              {(q.data?.items ?? []).map((a) => (
                <Table.Tr key={a.id}>
                  <Table.Td style={{ whiteSpace: 'nowrap' }}>{fdatetime(a.at)}</Table.Td>
                  <Table.Td>{a.user ?? 'Sistema'}</Table.Td>
                  <Table.Td>{ACTION_LABEL[a.action] ?? a.action}</Table.Td>
                  <Table.Td>{ENTITY_LABEL[a.entity] ?? a.entity}{a.entityId ? ` #${a.entityId}` : ''}</Table.Td>
                  <Table.Td><Text size="xs" c="slate.7" lineClamp={2}>{detail(a.detail)}</Text></Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </Table.ScrollContainer>
        <Group justify="center" p="md">
          <Pagination total={Math.max(1, Math.ceil((q.data?.total ?? 0) / SIZE))} value={page} onChange={setPage} size="sm" />
        </Group>
      </Sheet>
    </>
  )
}
