import { Anchor, Badge, Button, Group, Modal, SegmentedControl, Stack, Table, Tabs, Text, Textarea, TextInput } from '@mantine/core'
import { useDebouncedValue, useDisclosure } from '@mantine/hooks'
import { IconPlus, IconSearch } from '@tabler/icons-react'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api } from '../api'
import { Empty, PageHeader, Sheet, StatusBadge, useAction } from '../components'
import { fdate, fdatetime, RESIDENT_STATUS } from '../format'
import { useSession } from '../session'
import type { ResidentRow, WaitlistEntry } from '../types'

function ResidentTable() {
  const navigate = useNavigate()
  const [q, setQ] = useState('')
  const [status, setStatus] = useState('current')
  const [term] = useDebouncedValue(q, 250)
  const list = useQuery({
    queryKey: ['residents', status, term], queryFn: () => api.get<ResidentRow[]>('/residents', { status, q: term }),
  })
  const rows = list.data ?? []
  return (
    <Sheet pad={false}>
      <Group p="md" gap="md" wrap="wrap">
        <TextInput placeholder="Apellido, nombre, DNI o habitación" leftSection={<IconSearch size={16} />} value={q}
          onChange={(e) => setQ(e.currentTarget.value)} w={320} aria-label="Buscar residente" />
        <SegmentedControl value={status} onChange={setStatus} data={[
          { value: 'current', label: 'Alojados' }, { value: 'pending', label: 'Por confirmar' },
          { value: 'discharged', label: 'Egresados' }, { value: 'all', label: 'Todos' },
        ]} />
        <Text size="sm" c="slate.6" ml="auto">{rows.length} residente(s)</Text>
      </Group>
      <Table.ScrollContainer minWidth={820}>
        <Table>
          <Table.Thead>
            <Table.Tr>
              <Table.Th>Residente</Table.Th><Table.Th>Edad</Table.Th><Table.Th>Hab.</Table.Th>
              <Table.Th>Alimentación</Table.Th><Table.Th>Médico de cabecera</Table.Th><Table.Th>Enfermería</Table.Th>
              <Table.Th>Estado</Table.Th>
            </Table.Tr>
          </Table.Thead>
          <Table.Tbody>
            {rows.map((r) => (
              <Table.Tr key={r.id} style={{ cursor: 'pointer' }} onClick={() => navigate(`/residentes/${r.id}`)}>
                <Table.Td>
                  <Anchor component={Link} to={`/residentes/${r.id}`} fw={700} c="slate.9">{r.lastName}, {r.firstName}</Anchor>
                  <Text size="xs" c="slate.6">DNI {r.dni}, ingresó el {fdate(r.admittedOn)}</Text>
                </Table.Td>
                <Table.Td>{r.age}</Table.Td>
                <Table.Td fw={700}>{r.room}</Table.Td>
                <Table.Td>
                  {r.diet ?? '—'} {r.specialDiet && <Badge size="xs" color="marigold" variant="light">especial</Badge>}
                </Table.Td>
                <Table.Td>{r.physician ?? '—'}</Table.Td>
                <Table.Td><Text size="sm">{r.nurses.join(', ') || '—'}</Text></Table.Td>
                <Table.Td><StatusBadge map={RESIDENT_STATUS} value={r.status} /></Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </Table.ScrollContainer>
      {!list.isLoading && rows.length === 0 && <Empty>No hay residentes con ese criterio.</Empty>}
    </Sheet>
  )
}

function Waitlist() {
  const { can } = useSession()
  const [opened, { open, close }] = useDisclosure()
  const [form, setForm] = useState({ fullName: '', contact: '', notes: '' })
  const list = useQuery({ queryKey: ['waitlist'], queryFn: () => api.get<WaitlistEntry[]>('/waitlist') })
  const add = useAction(() => api.post('/waitlist', form), {
    success: 'Quedó anotado en la lista de espera', invalidate: [['waitlist']],
    onSuccess: () => { close(); setForm({ fullName: '', contact: '', notes: '' }) },
  })
  const notified = useAction((id: number) => api.post(`/waitlist/${id}/notified`), { invalidate: [['waitlist']] })
  return (
    <Sheet title="Lista de espera" aside={can('residents.write') && <Button size="xs" onClick={open}>Anotar</Button>}>
      {(list.data ?? []).length === 0 ? <Empty>No hay nadie esperando una cama.</Empty> : (
        <Table>
          <Table.Thead><Table.Tr><Table.Th>Persona</Table.Th><Table.Th>Contacto</Table.Th><Table.Th>Notas</Table.Th><Table.Th>Anotado</Table.Th><Table.Th /></Table.Tr></Table.Thead>
          <Table.Tbody>
            {(list.data ?? []).map((w) => (
              <Table.Tr key={w.id}>
                <Table.Td fw={700}>{w.fullName}</Table.Td><Table.Td>{w.contact}</Table.Td><Table.Td>{w.notes}</Table.Td>
                <Table.Td>{fdate(w.createdAt)}</Table.Td>
                <Table.Td>
                  {w.notifiedAt ? <Text size="xs" c="slate.6">Avisado el {fdatetime(w.notifiedAt)}</Text>
                    : can('residents.write') && <Button size="xs" variant="light" onClick={() => notified.mutate(w.id)}>Marcar avisado</Button>}
                </Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      )}
      <Modal opened={opened} onClose={close} title="Anotar en la lista de espera">
        <Stack>
          <TextInput label="Nombre y apellido" required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.currentTarget.value })} />
          <TextInput label="Contacto" placeholder="Familiar y teléfono" value={form.contact} onChange={(e) => setForm({ ...form, contact: e.currentTarget.value })} />
          <Textarea label="Notas" value={form.notes} onChange={(e) => setForm({ ...form, notes: e.currentTarget.value })} />
          <Button onClick={() => add.mutate(undefined)} loading={add.isPending} disabled={!form.fullName.trim()}>Anotar</Button>
        </Stack>
      </Modal>
    </Sheet>
  )
}

export default function Residents() {
  const { can } = useSession()
  return (
    <>
      <PageHeader title="Residentes" description="Quiénes viven en la residencia, en qué habitación y quién los atiende."
        actions={can('residents.write') && (
          <Button component={Link} to="/residentes/nuevo" leftSection={<IconPlus size={16} />}>Registrar ingreso</Button>
        )} />
      <Tabs defaultValue="list" keepMounted={false}>
        <Tabs.List mb="md">
          <Tabs.Tab value="list">Listado</Tabs.Tab>
          <Tabs.Tab value="waitlist">Lista de espera</Tabs.Tab>
        </Tabs.List>
        <Tabs.Panel value="list"><ResidentTable /></Tabs.Panel>
        <Tabs.Panel value="waitlist"><Waitlist /></Tabs.Panel>
      </Tabs>
    </>
  )
}
