import { Badge, Button, Checkbox, Group, Modal, NumberInput, Stack, Table, Text, Textarea, TextInput, UnstyledButton } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'
import { IconChevronLeft, IconChevronRight } from '@tabler/icons-react'
import { useQuery } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { useState } from 'react'
import { useAction } from '../action'
import { api } from '../api'
import { Columns, PageHeader, Sheet } from '../components'
import { isoDay, MEAL_LABEL, MEALS } from '../format'
import { useSession } from '../session'
import type { Diet, Meal, MenuOut } from '../types'

type DietForm = { name: string; description: string; restrictions: string; dailyCalories: number | string; special: boolean }
const EMPTY: DietForm = { name: '', description: '', restrictions: '', dailyCalories: '', special: false }

function Diets() {
  const { can } = useSession()
  const diets = useQuery({ queryKey: ['diets'], queryFn: () => api.get<Diet[]>('/diets') })
  const [opened, { open, close }] = useDisclosure()
  const [editing, setEditing] = useState<number | null>(null)
  const [form, setForm] = useState<DietForm>(EMPTY)
  const save = useAction(() => {
    const body = { ...form, dailyCalories: form.dailyCalories === '' ? null : Number(form.dailyCalories) }
    return editing ? api.put(`/diets/${editing}`, body) : api.post('/diets', body)
  }, { success: 'Dieta guardada', invalidate: [['diets'], ['kitchen']], onSuccess: close })
  const edit = (d?: Diet) => {
    setEditing(d?.id ?? null)
    setForm(d ? { name: d.name, description: d.description ?? '', restrictions: d.restrictions ?? '', dailyCalories: d.dailyCalories ?? '', special: d.special } : EMPTY)
    open()
  }
  return (
    <Sheet title="Tipos de alimentación" aside={can('diets.manage') && <Button size="xs" onClick={() => edit()}>Nueva dieta</Button>} pad={false}>
      <Columns minWidth={640} titles={['Dieta', 'Restricciones', 'Calorías', 'Residentes', '']}>
        {(diets.data ?? []).map((d) => (
          <Table.Tr key={d.id}>
            <Table.Td><Text fw={700} size="sm">{d.name} {d.special && <Badge size="xs" color="marigold" variant="light">especial</Badge>}</Text><Text size="xs" c="slate.6">{d.description}</Text></Table.Td>
            <Table.Td><Text size="sm">{d.restrictions}</Text></Table.Td>
            <Table.Td>{d.dailyCalories ?? '—'}</Table.Td>
            <Table.Td>{d.residents}</Table.Td>
            <Table.Td>{can('diets.manage') && <Button size="xs" variant="subtle" onClick={() => edit(d)}>Editar</Button>}</Table.Td>
          </Table.Tr>
        ))}
      </Columns>
      <Modal opened={opened} onClose={close} title={editing ? 'Editar dieta' : 'Nueva dieta'}>
        <Stack>
          <TextInput label="Nombre" required value={form.name} onChange={(e) => setForm({ ...form, name: e.currentTarget.value })} />
          <Textarea label="Descripción" value={form.description} onChange={(e) => setForm({ ...form, description: e.currentTarget.value })} />
          <Textarea label="Restricciones" description="Lo que cocina tiene que evitar" value={form.restrictions} onChange={(e) => setForm({ ...form, restrictions: e.currentTarget.value })} />
          <NumberInput label="Calorías diarias" min={500} value={form.dailyCalories} onChange={(v) => setForm({ ...form, dailyCalories: v })} />
          <Checkbox label="Es una necesidad especial (se resalta en cocina)" checked={form.special} onChange={(e) => setForm({ ...form, special: e.currentTarget.checked })} />
          <Button onClick={() => save.mutate(undefined)} loading={save.isPending} disabled={!form.name.trim()}>Guardar</Button>
        </Stack>
      </Modal>
    </Sheet>
  )
}

function MenuWeek() {
  const { can } = useSession()
  const [start, setStart] = useState(dayjs().startOf('week'))
  const days = Array.from({ length: 7 }, (_, i) => start.add(i, 'day'))
  const diets = useQuery({ queryKey: ['diets'], queryFn: () => api.get<Diet[]>('/diets') })
  const menus = useQuery({
    queryKey: ['menus', isoDay(start)],
    queryFn: () => api.get<MenuOut[]>('/menus', { from: isoDay(start), to: isoDay(start.add(6, 'day')) }),
  })
  const [dietId, setDietId] = useState<number | null>(null)
  const [cell, setCell] = useState<{ day: string; meal: Meal; dishes: string; notes: string } | null>(null)
  const save = useAction((body: object) => api.put('/menus', body), {
    success: 'Menú guardado', invalidate: [['menus'], ['kitchen']], onSuccess: () => setCell(null),
  })
  const diet = (diets.data ?? []).find((d) => d.id === dietId) ?? diets.data?.[0]
  const find = (day: string, meal: Meal) => (menus.data ?? []).find((m) => m.dietId === diet?.id && m.day === day && m.meal === meal)
  return (
    <Sheet title="Menú semanal" aside={
      <Group gap={4} wrap="nowrap">
        <Button size="xs" variant="subtle" onClick={() => setStart(start.subtract(7, 'day'))} aria-label="Semana anterior"><IconChevronLeft size={16} /></Button>
        <Text size="sm">Semana del {start.format('D/M')}</Text>
        <Button size="xs" variant="subtle" onClick={() => setStart(start.add(7, 'day'))} aria-label="Semana siguiente"><IconChevronRight size={16} /></Button>
      </Group>
    } pad={false}>
      <Group gap={6} p="md" pb={0}>
        {(diets.data ?? []).map((d) => (
          <Button key={d.id} size="xs" variant={d.id === diet?.id ? 'filled' : 'light'} onClick={() => setDietId(d.id)}>{d.name}</Button>
        ))}
      </Group>
      <Table.ScrollContainer minWidth={900}>
        <Table withColumnBorders mt="sm">
          <Table.Thead><Table.Tr><Table.Th w={100} />{days.map((d) => <Table.Th key={d.toString()}>{d.format('ddd D')}</Table.Th>)}</Table.Tr></Table.Thead>
          <Table.Tbody>
            {MEALS.map((meal) => (
              <Table.Tr key={meal}>
                <Table.Td fw={700}>{MEAL_LABEL[meal]}</Table.Td>
                {days.map((d) => {
                  const m = find(isoDay(d), meal)
                  const dishes = m ? <Text size="sm">{m.dishes}</Text> : <Text size="xs" c="cardio.7">sin cargar</Text>
                  return (
                    <Table.Td key={d.toString()} style={{ verticalAlign: 'top' }}>
                      {can('menus.write') ? (
                        <UnstyledButton className="menu-cell" aria-label={`${MEAL_LABEL[meal]} del ${d.format('dddd D')}: ${m?.dishes ?? 'sin cargar'}`}
                          onClick={() => setCell({ day: isoDay(d), meal, dishes: m?.dishes ?? '', notes: m?.notes ?? '' })}>{dishes}</UnstyledButton>
                      ) : dishes}
                    </Table.Td>
                  )
                })}
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </Table.ScrollContainer>
      <Modal opened={!!cell} onClose={() => setCell(null)}
        title={cell ? `${MEAL_LABEL[cell.meal]} del ${dayjs(cell.day).format('dddd D/M')}, dieta ${diet?.name.toLowerCase()}` : ''}>
        {cell && (
          <Stack>
            {diet?.restrictions && <Text size="sm" c="slate.7">Restricciones: {diet.restrictions}</Text>}
            <Textarea label="Platos" required autosize minRows={2} value={cell.dishes} onChange={(e) => setCell({ ...cell, dishes: e.currentTarget.value })} />
            <TextInput label="Notas" value={cell.notes} onChange={(e) => setCell({ ...cell, notes: e.currentTarget.value })} />
            <Button onClick={() => save.mutate({ dietId: diet!.id, ...cell })} loading={save.isPending} disabled={!cell.dishes.trim()}>Guardar menú</Button>
          </Stack>
        )}
      </Modal>
    </Sheet>
  )
}

export default function Nutrition() {
  return (
    <>
      <PageHeader title="Dietas y menús" description="Enfermería define las dietas; cocina carga qué se sirve en cada comida." />
      <Stack gap="lg">
        <MenuWeek />
        <Diets />
      </Stack>
    </>
  )
}
