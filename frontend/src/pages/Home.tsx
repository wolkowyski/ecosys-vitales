import { Anchor, Badge, Group, SimpleGrid, Stack, Text, Tooltip } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { Link } from 'react-router-dom'
import { api } from '../api'
import { Empty, PageHeader, Sheet } from '../components'
import { fago, ftime, initials } from '../format'
import { useSession } from '../session'
import type { Appointment, ChangeRequest, Item, KitchenBoard, Notification, Order, ResidentRow, Room } from '../types'

/** The bed map: every room as a small plan, one circle per bed. */
function BedMap() {
  const rooms = useQuery({ queryKey: ['rooms'], queryFn: () => api.get<Room[]>('/rooms') })
  const pending = useQuery({
    queryKey: ['residents', 'pending'], queryFn: () => api.get<ResidentRow[]>('/residents', { status: 'pending' }),
  })
  const reviewNames = new Set((pending.data ?? []).map((r) => `${r.firstName} ${r.lastName}`))
  const data = rooms.data ?? []
  const beds = data.reduce((s, r) => s + r.beds, 0)
  const free = data.reduce((s, r) => s + r.free, 0)
  return (
    <Sheet title="Camas" aside={<Text size="sm" c="slate.7">{beds - free} ocupadas de {beds}, {free} libres</Text>}>
      <div className="bed-map">
        {data.map((room) => (
          <div key={room.id} className="room">
            <Group justify="space-between" gap={4}>
              <span className="room-number">{room.number}</span>
              <Text size="xs" c="slate.6">Piso {room.floor}</Text>
            </Group>
            <div className="beds">
              {Array.from({ length: room.beds }, (_, i) => {
                const name = room.occupants[i]
                if (!name) return <Tooltip key={i} label="Cama libre"><span className="bed free">libre</span></Tooltip>
                const review = reviewNames.has(name)
                return (
                  <Tooltip key={i} label={review ? `${name} (falta confirmar el ingreso)` : name}>
                    <span className={review ? 'bed review' : 'bed'}>{initials(name)}</span>
                  </Tooltip>
                )
              })}
            </div>
          </div>
        ))}
      </div>
      <Group gap="lg" mt="sm">
        <Group gap={6}><span className="bed" style={{ width: 14, height: 14 }} /><Text size="xs">Ocupada</Text></Group>
        <Group gap={6}><span className="bed review" style={{ width: 14, height: 14 }} /><Text size="xs">Ingreso por confirmar</Text></Group>
        <Group gap={6}><span className="bed free" style={{ width: 14, height: 14, fontSize: 0 }} /><Text size="xs">Libre</Text></Group>
      </Group>
    </Sheet>
  )
}

function Approvals() {
  const q = useQuery({ queryKey: ['change-requests'], queryFn: () => api.get<ChangeRequest[]>('/change-requests') })
  const list = q.data ?? []
  return (
    <Sheet title="Cambios clínicos para aprobar" aside={<Anchor component={Link} to="/aprobaciones" size="sm">Ver todos</Anchor>}>
      {list.length === 0 ? <Empty>No hay pedidos esperando.</Empty> : (
        <Stack gap="xs">
          {list.slice(0, 4).map((r) => (
            <Group key={r.id} justify="space-between" wrap="nowrap">
              <Stack gap={0}>
                <Text fw={700} size="sm">{r.residentName}</Text>
                <Text size="sm" c="slate.7">{r.requestedBy}: {r.reason}</Text>
              </Stack>
              <Text size="xs" c="slate.6">{fago(r.requestedAt)}</Text>
            </Group>
          ))}
        </Stack>
      )}
    </Sheet>
  )
}

function TodayAppointments() {
  const today = dayjs().format('YYYY-MM-DD')
  const q = useQuery({
    queryKey: ['appointments', today, today],
    queryFn: () => api.get<Appointment[]>('/appointments', { from: today, to: dayjs().add(1, 'day').format('YYYY-MM-DD') }),
  })
  const list = (q.data ?? []).filter((a) => a.status === 'SCHEDULED')
  return (
    <Sheet title="Turnos médicos de hoy y mañana" aside={<Anchor component={Link} to="/agenda" size="sm">Agenda</Anchor>}>
      {list.length === 0 ? <Empty>No hay turnos.</Empty> : (
        <Stack gap={6}>
          {list.map((a) => (
            <Group key={a.id} gap="sm" wrap="nowrap">
              <Text fw={700} w={110} size="sm" style={{ flexShrink: 0 }}>{dayjs(a.startsAt).isSame(dayjs(), 'day') ? 'Hoy' : 'Mañana'} {ftime(a.startsAt)}</Text>
              <Text size="sm">{a.resident} <Text span c="slate.6">(hab. {a.room}), {a.reason.toLowerCase()}</Text></Text>
            </Group>
          ))}
        </Stack>
      )}
    </Sheet>
  )
}

function KitchenToday() {
  const q = useQuery({ queryKey: ['kitchen', 'today'], queryFn: () => api.get<KitchenBoard>('/kitchen') })
  const board = q.data
  if (!board) return null
  const byDiet = new Map<string, number>()
  board.residents.forEach((r) => byDiet.set(r.diet, (byDiet.get(r.diet) ?? 0) + 1))
  const lunch = board.menus.filter((m) => m.meal === 'LUNCH')
  return (
    <Sheet title="Almuerzo de hoy" aside={<Anchor component={Link} to="/cocina" size="sm">Lista completa</Anchor>}>
      <Group gap="xs" mb="sm">
        {[...byDiet.entries()].map(([diet, n]) => <Badge key={diet} variant="light" size="lg">{diet}: {n}</Badge>)}
      </Group>
      <Stack gap={4}>
        {lunch.map((m) => (
          <Text key={m.id} size="sm"><b>{m.diet}:</b> {m.dishes}</Text>
        ))}
      </Stack>
    </Sheet>
  )
}

function StockAlerts() {
  const q = useQuery({ queryKey: ['inventory'], queryFn: () => api.get<Item[]>('/inventory') })
  const items = (q.data ?? []).filter((i) => i.low || i.expiring)
  return (
    <Sheet title="Inventario que necesita atención" aside={<Anchor component={Link} to="/inventario" size="sm">Inventario</Anchor>}>
      {items.length === 0 ? <Empty>Todo el stock está en orden.</Empty> : (
        <Stack gap={4}>
          {items.slice(0, 8).map((i) => (
            <Group key={i.id} justify="space-between">
              <Text size="sm">{i.name}</Text>
              <Group gap={6}>
                {i.low && <Badge color="cardio" variant="light">Quedan {i.quantity}</Badge>}
                {i.expiring && <Badge color="marigold" variant="light">Vence pronto</Badge>}
              </Group>
            </Group>
          ))}
        </Stack>
      )}
    </Sheet>
  )
}

function OpenOrders() {
  const q = useQuery({ queryKey: ['orders', 'open'], queryFn: () => api.get<Order[]>('/orders') })
  const list = q.data ?? []
  return (
    <Sheet title="Pedidos en curso" aside={<Anchor component={Link} to="/pedidos" size="sm">Pedidos</Anchor>}>
      {list.length === 0 ? <Empty>No hay pedidos abiertos.</Empty> : (
        <Stack gap={4}>
          {list.map((o) => (
            <Text key={o.id} size="sm">
              <b>#{o.id}</b> {o.kind === 'MEDICATION' ? 'Medicamentos' : 'Alimentos'}, {o.lines.length} artículo(s)
              {o.priority === 'URGENT' && <Badge ml={6} color="cardio" size="sm">Urgente</Badge>}
            </Text>
          ))}
        </Stack>
      )}
    </Sheet>
  )
}

function Latest() {
  const q = useQuery({ queryKey: ['notifications'], queryFn: () => api.get<Notification[]>('/notifications', { limit: 40 }) })
  const list = (q.data ?? []).filter((n) => !n.read).slice(0, 6)
  return (
    <Sheet title="Avisos sin leer" aside={<Anchor component={Link} to="/avisos" size="sm">Todos</Anchor>}>
      {list.length === 0 ? <Empty>Estás al día.</Empty> : (
        <Stack gap="xs">
          {list.map((n) => (
            <Stack key={n.id} gap={0}>
              <Text size="sm" fw={700}>{n.link ? <Anchor component={Link} to={n.link} c="inherit">{n.title}</Anchor> : n.title}</Text>
              {n.body && <Text size="sm" c="slate.7" lineClamp={2}>{n.body}</Text>}
            </Stack>
          ))}
        </Stack>
      )}
    </Sheet>
  )
}

export default function Home() {
  const { me, can } = useSession()
  const hour = new Date().getHours()
  const hello = hour < 12 ? 'Buen día' : hour < 20 ? 'Buenas tardes' : 'Buenas noches'
  const firstName = me.fullName.replace(/^(Dr\.|Dra\.|Lic\.)\s*/, '').split(' ')[0]
  return (
    <>
      <PageHeader title={`${hello}, ${firstName}`}
        description={`${dayjs().format('dddd D [de] MMMM')}. Esto es lo que tu área tiene pendiente.`} />
      <Stack gap="lg">
        {can('residents.read') && <BedMap />}
        <SimpleGrid cols={{ base: 1, md: 2 }} spacing="lg">
          {can('records.approve') && <Approvals />}
          {can('appointments.read') && <TodayAppointments />}
          {can('kitchen.read') && <KitchenToday />}
          {(can('inventory.medication') || can('inventory.food')) && <StockAlerts />}
          {can('orders.read') && <OpenOrders />}
          <Latest />
        </SimpleGrid>
      </Stack>
    </>
  )
}
