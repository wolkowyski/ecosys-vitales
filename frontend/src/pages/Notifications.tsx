import { Anchor, Button, Group, Stack, Text } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { useAction } from '../action'
import { api } from '../api'
import { PageHeader, Results, Sheet } from '../components'
import { fdatetime } from '../format'
import type { Notification } from '../types'

export default function Notifications() {
  const list = useQuery({ queryKey: ['notifications', 'all'], queryFn: () => api.get<Notification[]>('/notifications', { limit: 200 }) })
  const readAll = useAction(() => api.post('/notifications/read-all'), { invalidate: [['notifications']] })
  const read = useAction((id: number) => api.post(`/notifications/${id}/read`), { invalidate: [['notifications']] })
  return (
    <>
      <PageHeader title="Avisos" description="Lo que el sistema te avisó: stock bajo, aprobaciones, ingresos para revisar, turnos de mañana."
        actions={list.data?.some((n) => !n.read) && <Button variant="light" onClick={() => readAll.mutate(undefined)}>Marcar todos como leídos</Button>} />
      <Sheet pad={false}>
        <Results query={list} empty="No tenés avisos.">{(rows) => rows.map((n) => (
          <Group key={n.id} p="md" justify="space-between" wrap="nowrap" align="flex-start"
            style={{ borderBottom: '1px solid var(--vital-line)', background: n.read ? undefined : '#f6faf9' }}>
            <Stack gap={2}>
              <Text fw={n.read ? 500 : 800} size="sm">{n.link ? <Anchor component={Link} to={n.link} c="inherit" onClick={() => !n.read && read.mutate(n.id)}>{n.title}</Anchor> : n.title}</Text>
              {n.body && <Text size="sm" c="slate.7">{n.body}</Text>}
            </Stack>
            <Text size="xs" c="slate.6" style={{ whiteSpace: 'nowrap' }}>{fdatetime(n.createdAt)}</Text>
          </Group>
        ))}</Results>
      </Sheet>
    </>
  )
}
