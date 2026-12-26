import { Badge, Table } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { api } from '../../api'
import { Columns, Results, Sheet, StatusBadge } from '../../components'
import { APPOINTMENT_STATUS, fdate, fdatetime, money } from '../../format'
import type { Appointment, Invoice } from '../../types'

export function AppointmentsTab({ residentId }: { residentId: number }) {
  const list = useQuery({ queryKey: ['appointments', 'resident', residentId], queryFn: () => api.get<Appointment[]>(`/residents/${residentId}/appointments`) })
  return (
    <Sheet title="Turnos médicos">
      <Results query={list} empty="No tiene turnos registrados.">{(rows) => (
        <Columns fz="sm" minWidth={560} titles={['Fecha', 'Motivo', 'Médico', 'Estado', 'Notas']}>
          {rows.map((a) => (
            <Table.Tr key={a.id}>
              <Table.Td>{fdatetime(a.startsAt)}</Table.Td><Table.Td>{a.reason}</Table.Td><Table.Td>{a.physician ?? '—'}</Table.Td>
              <Table.Td><StatusBadge map={APPOINTMENT_STATUS} value={a.status} /></Table.Td><Table.Td>{a.notes}</Table.Td>
            </Table.Tr>
          ))}
        </Columns>
      )}</Results>
    </Sheet>
  )
}

export function FeesTab({ residentId }: { residentId: number }) {
  const list = useQuery({ queryKey: ['fees', 'resident', residentId], queryFn: () => api.get<Invoice[]>(`/residents/${residentId}/fees`) })
  return (
    <Sheet title="Cuotas">
      <Results query={list} empty="Todavía no tiene cuotas.">{(rows) => (
        <Columns fz="sm" minWidth={440} titles={['Mes', 'Monto', 'Estado', 'Cobrada']}>
          {rows.map((f) => (
            <Table.Tr key={f.id}>
              <Table.Td>{fdate(f.period).slice(3)}</Table.Td><Table.Td>{money(f.amount)}</Table.Td>
              <Table.Td>{f.status === 'PAID' ? <Badge variant="light">Pagada</Badge> : <Badge color="marigold" variant="light">Pendiente</Badge>}</Table.Td>
              <Table.Td>{f.paidAt ? `${fdate(f.paidAt)}, ${f.receivedBy}` : '—'}</Table.Td>
            </Table.Tr>
          ))}
        </Columns>
      )}</Results>
    </Sheet>
  )
}
