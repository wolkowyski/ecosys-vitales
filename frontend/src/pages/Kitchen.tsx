import { Badge, Checkbox, Group, Select, SimpleGrid, Stack, Table, Text, TextInput } from '@mantine/core'
import { DateInput } from '@mantine/dates'
import { useDebouncedValue } from '@mantine/hooks'
import { IconAlertTriangle, IconSearch } from '@tabler/icons-react'
import { useQuery } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { useState } from 'react'
import { api } from '../api'
import { Empty, PageHeader, Sheet } from '../components'
import { isoDay, MEAL_LABEL, MEALS } from '../format'
import type { Diet, KitchenBoard } from '../types'

/** RU4: what to cook for whom. Diets and restrictions only, never clinical data. */
export default function Kitchen() {
  const [day, setDay] = useState<string | null>(isoDay(new Date()))
  const [q, setQ] = useState('')
  const [term] = useDebouncedValue(q, 250)
  const [dietId, setDietId] = useState<string | null>(null)
  const [specialOnly, setSpecialOnly] = useState(false)
  const diets = useQuery({ queryKey: ['diets'], queryFn: () => api.get<Diet[]>('/diets') })
  const board = useQuery({
    queryKey: ['kitchen', day, term, dietId, specialOnly],
    queryFn: () => api.get<KitchenBoard>('/kitchen', { day, q: term, dietId, specialOnly }),
  })
  const b = board.data
  const counts = new Map<string, number>()
  b?.residents.forEach((r) => counts.set(r.diet, (counts.get(r.diet) ?? 0) + 1))
  return (
    <>
      <PageHeader title="Cocina del día"
        description={`Lo que hay que preparar el ${dayjs(day).format('dddd D [de] MMMM')} y para quién.`} />
      {b && b.dietsWithoutMenu.length > 0 && (
        <Group gap="xs" mb="md" c="cardio.7">
          <IconAlertTriangle size={18} />
          <Text size="sm" fw={600}>Falta cargar el menú de: {b.dietsWithoutMenu.join(', ')}.</Text>
        </Group>
      )}
      <Stack gap="lg">
        <Sheet title="Menú por dieta">
          {!b || b.menus.length === 0 ? <Empty>No hay menús cargados para este día.</Empty> : (
            <Table.ScrollContainer minWidth={760}>
              <Table>
                <Table.Thead>
                  <Table.Tr><Table.Th>Dieta</Table.Th>{MEALS.map((m) => <Table.Th key={m}>{MEAL_LABEL[m]}</Table.Th>)}</Table.Tr>
                </Table.Thead>
                <Table.Tbody>
                  {[...new Set(b.menus.map((m) => m.diet))].map((diet) => (
                    <Table.Tr key={diet}>
                      <Table.Td fw={700}>{diet} <Text span c="slate.6" size="sm">({counts.get(diet) ?? 0})</Text></Table.Td>
                      {MEALS.map((meal) => {
                        const m = b.menus.find((x) => x.diet === diet && x.meal === meal)
                        return <Table.Td key={meal}><Text size="sm">{m?.dishes ?? '—'}</Text>{m?.notes && <Text size="xs" c="slate.6">{m.notes}</Text>}</Table.Td>
                      })}
                    </Table.Tr>
                  ))}
                </Table.Tbody>
              </Table>
            </Table.ScrollContainer>
          )}
        </Sheet>
        <Sheet title="Residentes y su alimentación" pad={false}>
          <SimpleGrid cols={{ base: 1, sm: 2, md: 4 }} p="md">
            <DateInput label="Día" value={day} onChange={setDay} valueFormat="DD/MM/YYYY" />
            <TextInput label="Buscar" placeholder="Nombre o habitación" leftSection={<IconSearch size={16} />} value={q} onChange={(e) => setQ(e.currentTarget.value)} />
            <Select label="Dieta" clearable placeholder="Todas" data={(diets.data ?? []).map((d) => ({ value: String(d.id), label: d.name }))} value={dietId} onChange={setDietId} />
            <Checkbox label="Solo necesidades especiales" mt={30} checked={specialOnly} onChange={(e) => setSpecialOnly(e.currentTarget.checked)} />
          </SimpleGrid>
          <Table.ScrollContainer minWidth={700}>
            <Table>
              <Table.Thead><Table.Tr><Table.Th>Hab.</Table.Th><Table.Th>Residente</Table.Th><Table.Th>Dieta</Table.Th><Table.Th>Restricciones</Table.Th><Table.Th>Objetivo</Table.Th></Table.Tr></Table.Thead>
              <Table.Tbody>
                {(b?.residents ?? []).map((r) => (
                  <Table.Tr key={r.residentId}>
                    <Table.Td fw={700}>{r.room}</Table.Td>
                    <Table.Td>{r.resident}</Table.Td>
                    <Table.Td>{r.diet} {r.special && <Badge size="xs" color="marigold" variant="light">especial</Badge>}</Table.Td>
                    <Table.Td><Text size="sm">{r.restrictions ?? '—'}</Text></Table.Td>
                    <Table.Td><Text size="sm" c="slate.7">{r.objective ?? '—'}</Text></Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </Table.ScrollContainer>
          {b && b.residents.length === 0 && <Empty>Nadie coincide con el filtro.</Empty>}
        </Sheet>
      </Stack>
    </>
  )
}
