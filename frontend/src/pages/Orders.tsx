import { ActionIcon, Badge, Button, Group, Modal, NumberInput, SegmentedControl, Select, Stack, Stepper, Table, Text,
  TextInput } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'
import { IconCheck, IconPlus, IconTrash, IconX } from '@tabler/icons-react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useAction } from '../action'
import { api } from '../api'
import { Columns, PageHeader, Results, Sheet, StatusBadge } from '../components'
import { fdatetime, KIND_LABEL, money, ORDER_STATUS } from '../format'
import { useSession } from '../session'
import type { Item, Kind, Order, Supplier } from '../types'

/** Orders are shown in groups: after some years there are too many to draw at once. */
const PAGE = 50
const REFRESH = { invalidate: [['orders'], ['inventory'], ['notifications']] }
const STEPS = ['REQUESTED', 'PENDING_APPROVAL', 'APPROVED', 'SENT', 'RECEIVED']

function NewOrder({ kind, onClose }: { kind: Kind; onClose: () => void }) {
  const items = useQuery({ queryKey: ['inventory'], queryFn: () => api.get<Item[]>('/inventory') })
  const options = (items.data ?? []).filter((i) => i.kind === kind)
  const [lines, setLines] = useState<{ itemId: string | null; quantity: number | string }[]>(
    () => [{ itemId: null, quantity: 10 }])
  const [priority, setPriority] = useState('LOW')
  const [notes, setNotes] = useState('')
  const lowOnes = options.filter((i) => i.low)
  const save = useAction(() => api.post<Order>('/orders', {
    kind, priority, notes, lines: lines.filter((l) => l.itemId).map((l) => ({ itemId: Number(l.itemId), quantity: Number(l.quantity) })),
  }), { success: (o) => `Pedido #${o.id} enviado a administración`, invalidate: [['orders']], onSuccess: onClose })
  return (
    <Stack>
      {lowOnes.length > 0 && (
        <Button variant="light" color="marigold" size="xs" w="fit-content"
          onClick={() => setLines(lowOnes.map((i) => ({ itemId: String(i.id), quantity: Math.max(i.minQuantity * 2 - i.quantity, 1) })))}>
          Cargar los {lowOnes.length} artículos con stock bajo
        </Button>
      )}
      {lines.map((l, i) => (
        <Group key={i} gap="xs" wrap="nowrap" align="flex-end">
          <Select label={i === 0 ? 'Artículo' : undefined} searchable style={{ flex: 1 }} value={l.itemId}
            onChange={(v) => setLines(lines.map((x, j) => (j === i ? { ...x, itemId: v } : x)))}
            data={options.map((o) => ({ value: String(o.id), label: `${o.name} (hay ${o.quantity})` }))} />
          <NumberInput label={i === 0 ? 'Cantidad' : undefined} min={1} w={110} value={l.quantity}
            onChange={(v) => setLines(lines.map((x, j) => (j === i ? { ...x, quantity: v } : x)))} />
          <ActionIcon variant="subtle" color="cardio" size="lg" aria-label="Quitar" disabled={lines.length === 1}
            onClick={() => setLines(lines.filter((_, j) => j !== i))}><IconTrash size={16} /></ActionIcon>
        </Group>
      ))}
      <Button variant="subtle" size="xs" w="fit-content" leftSection={<IconPlus size={14} />} onClick={() => setLines([...lines, { itemId: null, quantity: 10 }])}>Otro artículo</Button>
      <SegmentedControl value={priority} onChange={setPriority} data={[{ value: 'LOW', label: 'Prioridad normal' }, { value: 'URGENT', label: 'Urgente' }]} />
      <TextInput label="Notas" value={notes} onChange={(e) => setNotes(e.currentTarget.value)} />
      <Button onClick={() => save.mutate(undefined)} loading={save.isPending} disabled={!lines.some((l) => l.itemId)}>Enviar pedido</Button>
    </Stack>
  )
}

function Process({ order, onClose }: { order: Order; onClose: () => void }) {
  const suppliers = useQuery({ queryKey: ['suppliers'], queryFn: () => api.get<Supplier[]>('/suppliers') })
  const [supplierId, setSupplierId] = useState<string | null>(null)
  const [prices, setPrices] = useState<Record<number, number | string>>({})
  const total = order.lines.reduce((s, l) => s + Number(prices[l.id] ?? 0) * l.quantity, 0)
  const save = useAction(() => api.post(`/orders/${order.id}/process`, {
    supplierId: Number(supplierId), prices: order.lines.map((l) => ({ lineId: l.id, unitPrice: Number(prices[l.id] ?? 0) })),
  }), { success: 'Pedido completo: la gerencia ya puede aprobarlo', invalidate: [['orders']], onSuccess: onClose })
  return (
    <Stack>
      <Select label="Proveedor" value={supplierId} onChange={setSupplierId}
        data={(suppliers.data ?? []).filter((s) => s.kind === order.kind).map((s) => ({ value: String(s.id), label: s.name }))} />
      <Columns fz="sm" minWidth={420} titles={['Artículo', 'Cantidad', 'Precio unitario']}>
        {order.lines.map((l) => (
          <Table.Tr key={l.id}>
            <Table.Td>{l.item}</Table.Td><Table.Td>{l.quantity} {l.unit}</Table.Td>
            <Table.Td><NumberInput size="xs" prefix="$ " min={0} decimalScale={2} thousandSeparator="." decimalSeparator="," value={prices[l.id] ?? ''}
              onChange={(v) => setPrices({ ...prices, [l.id]: v })} aria-label={`Precio de ${l.item}`} /></Table.Td>
          </Table.Tr>
        ))}
      </Columns>
      <Text ta="right" fw={700}>Total estimado: {money(total)}</Text>
      <Button onClick={() => save.mutate(undefined)} disabled={!supplierId} loading={save.isPending}>Enviar a aprobación</Button>
    </Stack>
  )
}

/** What was asked for; while it is on its way, administration marks what arrived (RSW 1.8.2). */
function OrderLines({ o }: { o: Order }) {
  const { can } = useSession()
  const sent = o.status === 'SENT'
  const mark = useAction(({ lineId, obtained }: { lineId: number; obtained: boolean }) => api.patch(`/orders/${o.id}/lines/${lineId}`, { obtained }), REFRESH)
  return (
    <Columns fz="sm" minWidth={460} titles={['Artículo', 'Cantidad', 'Stock actual', 'Precio', ...(sent ? ['¿Se obtuvo?'] : [])]}>
      {o.lines.map((l) => (
        <Table.Tr key={l.id}>
          <Table.Td>{l.item}</Table.Td><Table.Td>{l.quantity} {l.unit}</Table.Td><Table.Td>{l.stock}</Table.Td>
          <Table.Td>{l.unitPrice != null ? money(l.unitPrice) : '—'}</Table.Td>
          {sent && (
            <Table.Td>
              {can('orders.process') ? (
                <Group gap={4} wrap="nowrap">
                  <ActionIcon variant={l.obtained === true ? 'filled' : 'light'} aria-label="Se obtuvo" onClick={() => mark.mutate({ lineId: l.id, obtained: true })}><IconCheck size={15} /></ActionIcon>
                  <ActionIcon variant={l.obtained === false ? 'filled' : 'light'} color="cardio" aria-label="No se obtuvo" onClick={() => mark.mutate({ lineId: l.id, obtained: false })}><IconX size={15} /></ActionIcon>
                </Group>
              ) : l.obtained == null ? '—' : l.obtained ? 'Sí' : 'No'}
            </Table.Td>
          )}
        </Table.Tr>
      ))}
    </Columns>
  )
}

/** The next step of an order, for whoever has to take it. */
function OrderActions({ o }: { o: Order }) {
  const { can } = useSession()
  const [processing, { open, close }] = useDisclosure()
  const [note, setNote] = useState('')
  const approve = useAction(() => api.post(`/orders/${o.id}/approve`, { note }), { ...REFRESH, success: 'Pedido aprobado' })
  const reject = useAction(() => api.post(`/orders/${o.id}/reject`, { note }), { ...REFRESH, success: 'Pedido rechazado' })
  const send = useAction(() => api.post(`/orders/${o.id}/send`), { ...REFRESH, success: 'Marcado como enviado al proveedor' })
  const receive = useAction(() => api.post(`/orders/${o.id}/receive`), { ...REFRESH, success: 'Pedido cerrado: lo obtenido ya está en el stock' })
  const step = { REQUESTED: 'orders.process', PENDING_APPROVAL: 'orders.approve', APPROVED: 'orders.process', SENT: 'orders.process', REJECTED: null, RECEIVED: null }[o.status]
  if (!step || !can(step)) return null
  return (
    <Group mt="md" justify="flex-end" gap="sm">
      {o.status === 'REQUESTED' && <Button onClick={open}>Completar proveedor y precios</Button>}
      {o.status === 'PENDING_APPROVAL' && (
        <>
          <TextInput placeholder="Nota (opcional)" value={note} onChange={(e) => setNote(e.currentTarget.value)} aria-label="Nota de la decisión" />
          <Button variant="light" color="cardio" onClick={() => reject.mutate(undefined)} loading={reject.isPending}>Rechazar</Button>
          <Button onClick={() => approve.mutate(undefined)} loading={approve.isPending}>Aprobar</Button>
        </>
      )}
      {o.status === 'APPROVED' && <Button onClick={() => send.mutate(undefined)} loading={send.isPending}>Marcar enviado al proveedor</Button>}
      {o.status === 'SENT' && (
        <Button onClick={() => receive.mutate(undefined)} loading={receive.isPending} disabled={o.lines.some((l) => l.obtained == null)}>Cerrar y cargar al stock</Button>
      )}
      <Modal opened={processing} onClose={close} title={`Completar pedido #${o.id}`} size="lg"><Process order={o} onClose={close} /></Modal>
    </Group>
  )
}

function OrderSheet({ o }: { o: Order }) {
  const step = o.status === 'REJECTED' ? 1 : STEPS.indexOf(o.status)
  return (
    <Sheet title={<>Pedido #{o.id}: {KIND_LABEL[o.kind].toLowerCase()} {o.priority === 'URGENT' && <Badge color="cardio" ml={6}>Urgente</Badge>}</>}
      aside={<StatusBadge map={ORDER_STATUS} value={o.status} />}>
      <Stepper active={step} size="xs" mb="md" color={o.status === 'REJECTED' ? 'cardio' : 'eucalyptus'}>
        <Stepper.Step label="Pedido" description={o.requestedBy} />
        <Stepper.Step label="Proveedor y precios" description={o.supplier ?? ''} />
        <Stepper.Step label={o.status === 'REJECTED' ? 'Rechazado' : 'Aprobado'} description={o.decidedBy ?? ''} />
        <Stepper.Step label="Enviado" />
        <Stepper.Step label="Recibido" />
      </Stepper>
      <Text size="sm" c="slate.7" mb="xs">Pedido el {fdatetime(o.requestedAt)}{o.notes ? `. ${o.notes}` : ''}{o.decisionNote ? `. Nota de gerencia: ${o.decisionNote}` : ''}</Text>
      <OrderLines o={o} />
      {o.total > 0 && <Text ta="right" fw={700} mt="xs">Total: {money(o.total)}</Text>}
      <OrderActions o={o} />
    </Sheet>
  )
}

/** RU8: shopping list from request to reception (CUS "Solicitar pedido", "Realizar pedido"). */
export default function Orders() {
  const { can, me } = useSession()
  const [filter, setFilter] = useState('open')
  const [creating, { open, close }] = useDisclosure()
  const [limit, setLimit] = useState(PAGE)
  const list = useQuery({
    queryKey: ['orders', filter, String(limit)], queryFn: () => api.get<Order[]>('/orders', { filter, limit }),
    placeholderData: keepPreviousData,
  })
  const myKind: Kind = me.role === 'HEAD_COOK' ? 'FOOD' : 'MEDICATION'
  return (
    <>
      <PageHeader title="Pedidos" description="La jefatura pide, administración completa proveedor y precios, la gerencia aprueba y al recibirlo se suma al stock."
        actions={can('orders.request') && <Button onClick={open} leftSection={<IconPlus size={16} />}>Nuevo pedido de {KIND_LABEL[myKind].toLowerCase()}</Button>} />
      <SegmentedControl mb="md" value={filter} onChange={(v) => { setFilter(v); setLimit(PAGE) }} data={[{ value: 'open', label: 'En curso' }, { value: 'closed', label: 'Cerrados' }, { value: 'all', label: 'Todos' }]} />
      <Results query={list} empty="No hay pedidos en esta lista.">{(rows) => (
        <Stack gap="lg">
          {rows.map((o) => <OrderSheet key={o.id} o={o} />)}
          {rows.length >= limit && <Button variant="light" onClick={() => setLimit(limit + PAGE)}>Ver pedidos anteriores</Button>}
        </Stack>
      )}</Results>
      <Modal opened={creating} onClose={close} title={`Pedido de ${KIND_LABEL[myKind].toLowerCase()}`} size="lg">
        <NewOrder kind={myKind} onClose={close} />
      </Modal>
    </>
  )
}
