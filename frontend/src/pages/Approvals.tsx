import { Anchor, Button, Group, SegmentedControl, Stack, Table, Text, TextInput } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api'
import { Empty, PageHeader, Sheet, useAction } from '../components'
import { fdatetime, FIELD_LABEL } from '../format'
import type { ChangeRequest, FieldChange, Medication } from '../types'

function show(value: unknown): string {
  if (value === null || value === undefined || value === '') return '(vacío)'
  if (Array.isArray(value)) {
    return (value as Medication[]).map((m) => `${m.name} ${m.dose} (${m.schedule})`).join('; ') || '(ninguna)'
  }
  return String(value)
}

/** Before/after of each field of a clinical change. */
export function ChangeList({ changes }: { changes: FieldChange[] }) {
  return (
    <Table fz="sm" withRowBorders={false} verticalSpacing={3}>
      <Table.Tbody>
        {changes.map((c) => (
          <Table.Tr key={c.field}>
            <Table.Td w={150} c="slate.7" valign="top">{FIELD_LABEL[c.field] ?? c.field}</Table.Td>
            <Table.Td>
              <div className="diff-before">{show(c.before)}</div>
              <div className="diff-after">{show(c.after)}</div>
            </Table.Td>
          </Table.Tr>
        ))}
      </Table.Tbody>
    </Table>
  )
}

function RequestCard({ r }: { r: ChangeRequest }) {
  const [note, setNote] = useState('')
  const opts = { invalidate: [['change-requests'], ['record', String(r.residentId)], ['versions', String(r.residentId)], ['notifications']] }
  const approve = useAction(() => api.post(`/change-requests/${r.id}/approve`, { note }), { ...opts, success: 'Cambio aprobado: ya está en la ficha' })
  const reject = useAction(() => api.post(`/change-requests/${r.id}/reject`, { note }), { ...opts, success: 'Pedido rechazado; se le avisó a quien lo cargó' })
  return (
    <Sheet title={<Anchor component={Link} to={`/residentes/${r.residentId}`} c="inherit">{r.residentName}</Anchor>}
      aside={<Text size="sm" c="slate.6">Pedido #{r.id}, sobre la versión {r.baseVersion}</Text>}>
      <Text size="sm" mb="xs"><b>{r.requestedBy}</b>, {fdatetime(r.requestedAt)}. Motivo: {r.reason}</Text>
      <ChangeList changes={r.changes} />
      {r.status === 'PENDING' ? (
        <Group mt="md" align="flex-end" gap="sm">
          <TextInput label="Nota para quien lo pidió" placeholder="Opcional" value={note} onChange={(e) => setNote(e.currentTarget.value)} style={{ flex: 1 }} />
          <Button variant="light" color="cardio" onClick={() => reject.mutate(undefined)} loading={reject.isPending}>Rechazar</Button>
          <Button onClick={() => approve.mutate(undefined)} loading={approve.isPending}>Aprobar</Button>
        </Group>
      ) : (
        <Text size="sm" mt="sm" c="slate.7">
          {r.status === 'APPROVED' ? 'Aprobado' : 'Rechazado'} por {r.decidedBy}, {fdatetime(r.decidedAt)}{r.decisionNote ? `: ${r.decisionNote}` : ''}
        </Text>
      )}
    </Sheet>
  )
}

/** RU5: the head nurse or the manager approves the sensitive clinical changes made by nurses. */
export default function Approvals() {
  const [status, setStatus] = useState('PENDING')
  const list = useQuery({ queryKey: ['change-requests', status], queryFn: () => api.get<ChangeRequest[]>('/change-requests', { status }) })
  return (
    <>
      <PageHeader title="Aprobaciones"
        description="Cuando un enfermero cambia diagnósticos, alergias, grupo sanguíneo o medicación, el cambio espera acá hasta que lo revises." />
      <SegmentedControl mb="md" value={status} onChange={setStatus} data={[
        { value: 'PENDING', label: 'Pendientes' }, { value: 'APPROVED', label: 'Aprobados' }, { value: 'REJECTED', label: 'Rechazados' },
      ]} />
      <Stack gap="lg">
        {(list.data ?? []).length === 0 && !list.isLoading && <Empty>No hay pedidos en esta lista.</Empty>}
        {(list.data ?? []).map((r) => <RequestCard key={r.id} r={r} />)}
      </Stack>
    </>
  )
}
