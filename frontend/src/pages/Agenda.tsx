import { Badge, Button, Group, Modal, NumberInput, Select, SimpleGrid, Stack, Table, Tabs, Text, Textarea, TextInput } from '@mantine/core'
import { DateTimePicker } from '@mantine/dates'
import { useDisclosure } from '@mantine/hooks'
import { useQuery } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { useState } from 'react'
import { useAction } from '../action'
import { api } from '../api'
import { PageHeader, Results, Sheet, StatusBadge } from '../components'
import { APPOINTMENT_STATUS, fdatetime, ftime, isoDay, today } from '../format'
import { useSession } from '../session'
import type { Activity, Appointment, Physician, ResidentRow } from '../types'

const toIso = (value: string | null) => (value ? dayjs(value).toISOString() : null)

function useResidents() {
  // The kitchen sees the activities but has no access to the resident list.
  const { can } = useSession()
  return useQuery({ queryKey: ['residents', 'current', ''], queryFn: () => api.get<ResidentRow[]>('/residents'),
    enabled: can('residents.read') })
}

function NewAppointment({ onClose }: { onClose: () => void }) {
  const residents = useResidents()
  const physicians = useQuery({ queryKey: ['physicians'], queryFn: () => api.get<Physician[]>('/physicians') })
  const [residentId, setResidentId] = useState<string | null>(null)
  const [physicianId, setPhysicianId] = useState<string | null>(null)
  const [startsAt, setStartsAt] = useState<string | null>(null)
  const [reason, setReason] = useState('')
  const save = useAction(() => api.post('/appointments', { residentId: Number(residentId), physicianId: physicianId ? Number(physicianId) : null, startsAt: toIso(startsAt), reason }), {
    success: 'Turno agendado', invalidate: [['appointments']], onSuccess: onClose,
  })
  return (
    <Stack>
      <Select label="Residente" searchable required value={residentId} onChange={setResidentId}
        data={(residents.data ?? []).map((r) => ({ value: String(r.id), label: `${r.lastName}, ${r.firstName} (hab. ${r.room})` }))} />
      <Select label="Médico" clearable value={physicianId} onChange={setPhysicianId}
        data={(physicians.data ?? []).map((p) => ({ value: String(p.id), label: p.fullName }))} />
      <DateTimePicker label="Fecha y hora" required value={startsAt} onChange={setStartsAt} valueFormat="DD/MM/YYYY HH:mm" minDate={today()} />
      <TextInput label="Motivo" required value={reason} onChange={(e) => setReason(e.currentTarget.value)} />
      <Button onClick={() => save.mutate(undefined)} loading={save.isPending} disabled={!residentId || !startsAt || !reason.trim()}>Agendar</Button>
    </Stack>
  )
}

function Appointments() {
  const { can } = useSession()
  const [opened, { open, close }] = useDisclosure()
  const [closing, setClosing] = useState<Appointment | null>(null)
  const [notes, setNotes] = useState('')
  const from = isoDay(dayjs().subtract(3, 'day'))
  const list = useQuery({ queryKey: ['appointments', from], queryFn: () => api.get<Appointment[]>('/appointments', { from, to: isoDay(dayjs().add(30, 'day')) }) })
  const finish = useAction((status: string) => api.post(`/appointments/${closing!.id}/close`, { status, notes }), {
    success: 'Turno cerrado', invalidate: [['appointments']], onSuccess: () => { setClosing(null); setNotes('') },
  })
  const byDay = new Map<string, Appointment[]>()
  ;(list.data ?? []).forEach((a) => {
    const key = isoDay(a.startsAt)
    byDay.set(key, [...(byDay.get(key) ?? []), a])
  })
  return (
    <Sheet title="Turnos médicos" aside={can('appointments.write') && <Button size="xs" onClick={open}>Agendar turno</Button>}>
      <Results query={list} empty="No hay turnos en las próximas semanas.">{() => <Stack gap="md">
        {[...byDay.entries()].map(([day, items]) => (
          <div key={day}>
            <Text fw={800} mb={4}>{dayjs(day).format('dddd D [de] MMMM')}</Text>
            <Table fz="sm" className="stacks">
              <Table.Tbody>
                {items.map((a) => (
                  <Table.Tr key={a.id}>
                    <Table.Td w={70} fw={700}>{ftime(a.startsAt)}</Table.Td>
                    <Table.Td>{a.resident} <Text span inherit c="slate.6">(hab. {a.room})</Text></Table.Td>
                    <Table.Td>{a.reason}</Table.Td>
                    <Table.Td>{a.physician ?? '—'}</Table.Td>
                    <Table.Td><StatusBadge map={APPOINTMENT_STATUS} value={a.status} /></Table.Td>
                    <Table.Td w={110}>{a.status === 'SCHEDULED' && can('appointments.write') && <Button size="xs" variant="subtle" onClick={() => setClosing(a)}>Cerrar turno</Button>}</Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </div>
        ))}
      </Stack>}</Results>
      <Modal opened={opened} onClose={close} title="Agendar turno médico"><NewAppointment onClose={close} /></Modal>
      <Modal opened={!!closing} onClose={() => setClosing(null)} title={closing ? `Turno de ${closing.resident}, ${fdatetime(closing.startsAt)}` : ''}>
        <Stack>
          <Textarea label="Notas" placeholder="Indicaciones del médico, próximos estudios…" value={notes} onChange={(e) => setNotes(e.currentTarget.value)} />
          <Group grow>
            <Button variant="light" color="slate" onClick={() => finish.mutate('CANCELLED')}>No se realizó</Button>
            <Button onClick={() => finish.mutate('DONE')}>Se realizó</Button>
          </Group>
        </Stack>
      </Modal>
    </Sheet>
  )
}

const EMPTY_ACTIVITY = { title: '', description: '', place: 'Salón de usos múltiples' }

function Activities() {
  const { can } = useSession()
  const residents = useResidents()
  const [opened, { open, close }] = useDisclosure()
  const [form, setForm] = useState(EMPTY_ACTIVITY)
  const [startsAt, setStartsAt] = useState<string | null>(null)
  const [capacity, setCapacity] = useState<number | string>(12)
  const [pick, setPick] = useState<Record<number, string | null>>({})
  const list = useQuery({ queryKey: ['activities'], queryFn: () => api.get<Activity[]>('/activities') })
  const create = useAction(() => api.post('/activities', { ...form, startsAt: toIso(startsAt), capacity: Number(capacity) }), {
    success: 'Actividad creada', invalidate: [['activities']],
    onSuccess: () => { close(); setForm(EMPTY_ACTIVITY); setStartsAt(null) },
  })
  const enroll = useAction(({ id, residentId }: { id: number; residentId: number }) => api.post(`/activities/${id}/residents/${residentId}`), { invalidate: [['activities']] })
  const unenroll = useAction(({ id, residentId }: { id: number; residentId: number }) => api.delete(`/activities/${id}/residents/${residentId}`), { invalidate: [['activities']] })
  return (
    <>
      <Group justify="flex-end" mb="md">{can('activities.write') && <Button onClick={open}>Nueva actividad</Button>}</Group>
      <Results query={list} empty="No hay actividades en estas semanas.">{(rows) => <SimpleGrid cols={{ base: 1, md: 2 }} spacing="lg">
        {rows.map((a) => {
          const past = dayjs(a.startsAt).isBefore(dayjs())
          const full = a.enrolled >= a.capacity
          return (
            <Sheet key={a.id} title={a.title} aside={<Badge variant="light" color={full ? 'marigold' : 'eucalyptus'}>{a.enrolled} de {a.capacity}</Badge>}>
              <Text size="sm" c="slate.7">{dayjs(a.startsAt).format('dddd D/M, HH:mm')} en {a.place}</Text>
              {a.description && <Text size="sm" mt={4}>{a.description}</Text>}
              <Group gap={6} mt="sm">
                {a.residents.map((r) => (
                  <Badge key={r.id} variant="outline" color="slate" rightSection={can('activities.enroll') && !past ? (
                    <Text component="button" fz={11} c="cardio" style={{ border: 0, background: 'none', cursor: 'pointer' }}
                      aria-label={`Quitar a ${r.name}`} onClick={() => unenroll.mutate({ id: a.id, residentId: r.id })}>×</Text>) : undefined}>
                    {r.name}
                  </Badge>
                ))}
              </Group>
              {can('activities.enroll') && !past && !full && (
                <Group mt="sm" gap="xs">
                  <Select size="xs" placeholder="Inscribir residente" searchable style={{ flex: 1 }} value={pick[a.id] ?? null}
                    onChange={(v) => setPick({ ...pick, [a.id]: v })}
                    data={(residents.data ?? []).filter((r) => !a.residents.some((x) => x.id === r.id)).map((r) => ({ value: String(r.id), label: `${r.lastName}, ${r.firstName}` }))} />
                  <Button size="xs" disabled={!pick[a.id]} onClick={() => { enroll.mutate({ id: a.id, residentId: Number(pick[a.id]) }); setPick({ ...pick, [a.id]: null }) }}>Inscribir</Button>
                </Group>
              )}
            </Sheet>
          )
        })}
      </SimpleGrid>}</Results>
      <Modal opened={opened} onClose={close} title="Nueva actividad">
        <Stack>
          <TextInput label="Nombre" required value={form.title} onChange={(e) => setForm({ ...form, title: e.currentTarget.value })} />
          <Textarea label="Descripción" value={form.description} onChange={(e) => setForm({ ...form, description: e.currentTarget.value })} />
          <DateTimePicker label="Fecha y hora" required value={startsAt} onChange={setStartsAt} valueFormat="DD/MM/YYYY HH:mm" minDate={today()} />
          <Group grow>
            <TextInput label="Lugar" value={form.place} onChange={(e) => setForm({ ...form, place: e.currentTarget.value })} />
            <NumberInput label="Cupo" min={1} max={200} value={capacity} onChange={setCapacity} />
          </Group>
          <Button onClick={() => create.mutate(undefined)} loading={create.isPending} disabled={!form.title.trim() || !startsAt}>Crear</Button>
        </Stack>
      </Modal>
    </>
  )
}

export default function Agenda() {
  const { can } = useSession()
  return (
    <>
      <PageHeader title="Turnos y actividades" description="Turnos médicos de los residentes y las actividades recreativas de la semana." />
      <Tabs defaultValue={can('appointments.read') ? 'appointments' : 'activities'} keepMounted={false}>
        <Tabs.List mb="md">
          {can('appointments.read') && <Tabs.Tab value="appointments">Turnos médicos</Tabs.Tab>}
          <Tabs.Tab value="activities">Actividades</Tabs.Tab>
        </Tabs.List>
        <Tabs.Panel value="appointments"><Appointments /></Tabs.Panel>
        <Tabs.Panel value="activities"><Activities /></Tabs.Panel>
      </Tabs>
    </>
  )
}
