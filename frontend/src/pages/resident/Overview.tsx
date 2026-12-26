import { ActionIcon, Alert, Button, Group, Modal, Select, SimpleGrid, Stack, Text, Textarea } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'
import { IconTrash, IconUserMinus } from '@tabler/icons-react'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useAction } from '../../action'
import { api } from '../../api'
import { Facts, Sheet } from '../../components'
import { fdate, fdatetime, money } from '../../format'
import { useSession } from '../../session'
import type { NurseOut, Resident } from '../../types'

function Nurses({ r }: { r: Resident }) {
  const { can } = useSession()
  const all = useQuery({ queryKey: ['nurses'], queryFn: () => api.get<NurseOut[]>('/nurses'), enabled: can('nurses.assign') })
  const [nurseId, setNurseId] = useState<string | null>(null)
  const key = [['resident', String(r.id)], ['nurses'], ['residents']]
  const assign = useAction(() => api.post(`/residents/${r.id}/nurses/${nurseId}`), { success: 'Asignado', invalidate: key, onSuccess: () => setNurseId(null) })
  const unassign = useAction((id: number) => api.delete(`/residents/${r.id}/nurses/${id}`), { invalidate: key })
  const options = (all.data ?? []).filter((n) => !r.nurses.some((x) => x.id === n.id))
    .map((n) => ({ value: String(n.id), label: `${n.name} (${n.residents} a cargo)` }))
  return (
    <Sheet title="Enfermería a cargo">
      <Text size="sm" c="slate.7" mb="sm">Solo el personal asignado ve la ficha médica de este residente.</Text>
      <Stack gap={6}>
        {r.nurses.length === 0 && <Text size="sm">Sin asignar.</Text>}
        {r.nurses.map((n) => (
          <Group key={n.id} justify="space-between">
            <Text size="sm">{n.name} <Text span inherit c="slate.6">({n.role})</Text></Text>
            {can('nurses.assign') && (
              <ActionIcon variant="subtle" color="cardio" aria-label={`Quitar a ${n.name}`} onClick={() => unassign.mutate(n.id)}>
                <IconTrash size={16} />
              </ActionIcon>
            )}
          </Group>
        ))}
      </Stack>
      {can('nurses.assign') && r.status !== 'DISCHARGED' && (
        <Group mt="md" gap="xs" align="flex-end">
          <Select placeholder="Elegí a quién" data={options} value={nurseId} onChange={setNurseId} style={{ flex: 1 }} />
          <Button onClick={() => assign.mutate(undefined)} disabled={!nurseId} loading={assign.isPending}>Asignar</Button>
        </Group>
      )}
    </Sheet>
  )
}

export default function Overview({ r }: { r: Resident }) {
  const { can, me } = useSession()
  const [opened, { open, close }] = useDisclosure()
  const [reason, setReason] = useState('')
  const confirm = useAction(() => api.post(`/residents/${r.id}/confirm`), {
    success: 'Ingreso confirmado', invalidate: [['resident', String(r.id)], ['residents'], ['rooms']],
  })
  const discharge = useAction(() => api.post(`/residents/${r.id}/discharge`, { reason }), {
    success: 'Egreso registrado', onSuccess: close,
    invalidate: [['resident', String(r.id)], ['residents'], ['rooms'], ['appointments'], ['activities'], ['nurses']],
  })
  return (
    <SimpleGrid cols={{ base: 1, md: 2 }} spacing="lg">
      <Sheet title="Datos personales">
        <Facts items={[
          ['DNI', r.dni], ['Nacimiento', `${fdate(r.birthDate)} (${r.age} años)`], ['Teléfono', r.phone],
          ['Domicilio anterior', r.address], ['Contacto de emergencia', r.emergencyContact],
          ['Teléfono de emergencia', r.emergencyPhone],
        ]} />
      </Sheet>
      <Sheet title="Estadía">
        <Facts items={[
          ['Habitación', r.room], ['Ingresó', fdate(r.admittedOn)],
          ['Médico de cabecera', r.physician ? `${r.physician}${r.physicianPhone ? `, tel. ${r.physicianPhone}` : ''}` : null],
          ['Cuota mensual', money(r.monthlyFee)],
          ['Confirmado por', r.confirmedBy ? `${r.confirmedBy}, ${fdatetime(r.confirmedAt)}` : null],
          ...(r.dischargedOn ? [['Egreso', `${fdate(r.dischargedOn)}: ${r.dischargeReason}`] as [string, string]] : []),
        ]} />
        <Group mt="md" gap="sm">
          {r.status === 'PENDING_REVIEW' && can('residents.confirm') && (
            <Button color="marigold" onClick={() => confirm.mutate(undefined)} loading={confirm.isPending}>
              Revisé los datos: confirmar ingreso
            </Button>
          )}
          {r.status !== 'DISCHARGED' && can('residents.write') && me.role !== 'NURSE' && (
            <Button variant="light" color="slate" leftSection={<IconUserMinus size={16} />} onClick={open}>Registrar egreso</Button>
          )}
        </Group>
        {r.status === 'PENDING_REVIEW' && !can('residents.confirm') && (
          <Alert color="marigold" variant="light" mt="md">La gerencia todavía no confirmó este ingreso.</Alert>
        )}
      </Sheet>
      <Modal opened={opened} onClose={close} title={`Egreso de ${r.firstName} ${r.lastName}`}>
        <Stack>
          <Textarea label="Motivo" required value={reason} onChange={(e) => setReason(e.currentTarget.value)}
            description="Se liberan la cama, los turnos que faltan y los lugares en actividades. Si hay alguien en lista de espera, se avisa a recepción." />
          <Button color="cardio" onClick={() => discharge.mutate(undefined)} loading={discharge.isPending} disabled={!reason.trim()}>
            Registrar egreso
          </Button>
        </Stack>
      </Modal>
      <Nurses r={r} />
    </SimpleGrid>
  )
}
