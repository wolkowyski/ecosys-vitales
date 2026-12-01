import { Badge, Button, Group, Modal, NumberInput, SegmentedControl, Select, Stack, Table, Tabs, Text, TextInput } from '@mantine/core'
import { DateInput } from '@mantine/dates'
import { useDisclosure } from '@mantine/hooks'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../api'
import { Empty, PageHeader, Sheet, useAction } from '../components'
import { fdate, fdatetime, isoDay, KIND_LABEL, MOVEMENT_LABEL } from '../format'
import { useSession } from '../session'
import type { Item, Kind, Movement, ResidentRow } from '../types'

function ConsumeModal({ item, onClose }: { item: Item; onClose: () => void }) {
  const [quantity, setQuantity] = useState<number | string>(1)
  const [residentId, setResidentId] = useState<string | null>(null)
  const [notes, setNotes] = useState('')
  const residents = useQuery({ queryKey: ['residents', 'current', ''], queryFn: () => api.get<ResidentRow[]>('/residents'), enabled: item.kind === 'MEDICATION' })
  const consume = useAction(() => api.post(`/inventory/${item.id}/consume`, { quantity: Number(quantity), residentId: residentId ? Number(residentId) : null, notes }), {
    success: `Se descontó del stock de ${item.name}`, invalidate: [['inventory'], ['movements']], onSuccess: onClose,
  })
  return (
    <Stack>
      <Text size="sm">Hay <b>{item.quantity} {item.unit}</b>.</Text>
      <NumberInput label="Cantidad usada" min={1} max={item.quantity} value={quantity} onChange={setQuantity} />
      {item.kind === 'MEDICATION' && (
        <Select label="Para qué residente" searchable clearable value={residentId} onChange={setResidentId}
          data={(residents.data ?? []).map((r) => ({ value: String(r.id), label: `${r.lastName}, ${r.firstName} (hab. ${r.room})` }))} />
      )}
      <TextInput label="Nota" value={notes} onChange={(e) => setNotes(e.currentTarget.value)} />
      <Button onClick={() => consume.mutate(undefined)} loading={consume.isPending}>Registrar uso</Button>
    </Stack>
  )
}

function NewItemModal({ kind, onClose }: { kind: Kind; onClose: () => void }) {
  const [form, setForm] = useState({ name: '', unit: kind === 'MEDICATION' ? 'comprimidos' : 'kg', details: '' })
  const [quantity, setQuantity] = useState<number | string>(0)
  const [minQuantity, setMin] = useState<number | string>(10)
  const [expiresOn, setExpires] = useState<string | null>(null)
  const save = useAction(() => api.post('/inventory', { kind, ...form, quantity: Number(quantity), minQuantity: Number(minQuantity), expiresOn: expiresOn ? isoDay(expiresOn) : null }), {
    success: 'Artículo agregado', invalidate: [['inventory'], ['movements']], onSuccess: onClose,
  })
  return (
    <Stack>
      <TextInput label="Nombre" required value={form.name} onChange={(e) => setForm({ ...form, name: e.currentTarget.value })} />
      <Group grow>
        <TextInput label="Unidad" value={form.unit} onChange={(e) => setForm({ ...form, unit: e.currentTarget.value })} />
        <NumberInput label="Cantidad inicial" min={0} value={quantity} onChange={setQuantity} />
        <NumberInput label="Mínimo" description="Avisa por debajo" min={0} value={minQuantity} onChange={setMin} />
      </Group>
      <DateInput label="Vencimiento" clearable value={expiresOn} onChange={setExpires} valueFormat="DD/MM/YYYY" />
      <TextInput label="Detalle" value={form.details} onChange={(e) => setForm({ ...form, details: e.currentTarget.value })} />
      <Button onClick={() => save.mutate(undefined)} loading={save.isPending} disabled={!form.name.trim()}>Agregar</Button>
    </Stack>
  )
}

function Stock() {
  const { can, me } = useSession()
  const defaultKind: Kind = me.area === 'KITCHEN' ? 'FOOD' : 'MEDICATION'
  const [kind, setKind] = useState<Kind>(defaultKind)
  const [q, setQ] = useState('')
  const [consuming, setConsuming] = useState<Item | null>(null)
  const [adding, { open, close }] = useDisclosure()
  const list = useQuery({ queryKey: ['inventory'], queryFn: () => api.get<Item[]>('/inventory') })
  const manage = can(kind === 'MEDICATION' ? 'inventory.medication' : 'inventory.food')
  const rows = (list.data ?? []).filter((i) => i.kind === kind && i.name.toLowerCase().includes(q.toLowerCase()))
  return (
    <Sheet pad={false}>
      <Group p="md" gap="md">
        <SegmentedControl value={kind} onChange={(v) => setKind(v as Kind)} data={[{ value: 'MEDICATION', label: 'Medicamentos' }, { value: 'FOOD', label: 'Alimentos' }]} />
        <TextInput placeholder="Buscar" value={q} onChange={(e) => setQ(e.currentTarget.value)} aria-label="Buscar artículo" />
        {manage && <Button ml="auto" variant="light" onClick={open}>Agregar artículo</Button>}
      </Group>
      <Table.ScrollContainer minWidth={700}>
        <Table>
          <Table.Thead><Table.Tr><Table.Th>Artículo</Table.Th><Table.Th>Stock</Table.Th><Table.Th>Mínimo</Table.Th><Table.Th>Vence</Table.Th><Table.Th /></Table.Tr></Table.Thead>
          <Table.Tbody>
            {rows.map((i) => (
              <Table.Tr key={i.id}>
                <Table.Td><Text fw={700} size="sm">{i.name}</Text>{i.details && <Text size="xs" c="slate.6">{i.details}</Text>}</Table.Td>
                <Table.Td>
                  <Text span fw={700} c={i.low ? 'cardio.7' : undefined}>{i.quantity}</Text> <Text span size="sm" c="slate.6">{i.unit}</Text>
                  {i.low && <Badge ml={6} size="sm" color="cardio" variant="light">bajo</Badge>}
                </Table.Td>
                <Table.Td>{i.minQuantity}</Table.Td>
                <Table.Td>{fdate(i.expiresOn)} {i.expiring && <Badge size="sm" color="marigold" variant="light">pronto</Badge>}</Table.Td>
                <Table.Td>{manage && <Button size="xs" variant="subtle" onClick={() => setConsuming(i)} disabled={i.quantity === 0}>Registrar uso</Button>}</Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </Table.ScrollContainer>
      {rows.length === 0 && !list.isLoading && <Empty>No hay artículos.</Empty>}
      <Modal opened={!!consuming} onClose={() => setConsuming(null)} title={consuming ? `Uso de ${consuming.name}` : ''}>
        {consuming && <ConsumeModal item={consuming} onClose={() => setConsuming(null)} />}
      </Modal>
      <Modal opened={adding} onClose={close} title={`Nuevo artículo: ${KIND_LABEL[kind].toLowerCase()}`}>
        <NewItemModal kind={kind} onClose={close} />
      </Modal>
    </Sheet>
  )
}

function Movements() {
  const list = useQuery({ queryKey: ['movements'], queryFn: () => api.get<Movement[]>('/inventory/movements') })
  return (
    <Sheet pad={false}>
      <Table.ScrollContainer minWidth={760}>
        <Table fz="sm">
          <Table.Thead><Table.Tr><Table.Th>Cuándo</Table.Th><Table.Th>Artículo</Table.Th><Table.Th>Cantidad</Table.Th><Table.Th>Motivo</Table.Th><Table.Th>Residente</Table.Th><Table.Th>Quién</Table.Th></Table.Tr></Table.Thead>
          <Table.Tbody>
            {(list.data ?? []).map((m) => (
              <Table.Tr key={m.id}>
                <Table.Td>{fdatetime(m.at)}</Table.Td><Table.Td>{m.item}</Table.Td>
                <Table.Td fw={700} c={m.quantity < 0 ? 'cardio.7' : 'eucalyptus.7'}>{m.quantity > 0 ? `+${m.quantity}` : m.quantity}</Table.Td>
                <Table.Td>{MOVEMENT_LABEL[m.reason] ?? m.reason}</Table.Td><Table.Td>{m.resident ?? '—'}</Table.Td><Table.Td>{m.user}</Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </Table.ScrollContainer>
    </Sheet>
  )
}

export default function Inventory() {
  return (
    <>
      <PageHeader title="Inventario" description="Enfermería maneja los medicamentos y cocina los alimentos. Cuando algo baja del mínimo, avisa a la jefatura del área." />
      <Tabs defaultValue="stock" keepMounted={false}>
        <Tabs.List mb="md"><Tabs.Tab value="stock">Stock</Tabs.Tab><Tabs.Tab value="movements">Movimientos</Tabs.Tab></Tabs.List>
        <Tabs.Panel value="stock"><Stock /></Tabs.Panel>
        <Tabs.Panel value="movements"><Movements /></Tabs.Panel>
      </Tabs>
    </>
  )
}
