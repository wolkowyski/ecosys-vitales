import { Button, Group, SimpleGrid, Stack, Table, Text } from '@mantine/core'
import { BarChart } from '@mantine/charts'
import { DatePickerInput } from '@mantine/dates'
import { IconDownload } from '@tabler/icons-react'
import { useQuery } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { useState } from 'react'
import { api } from '../api'
import { PageHeader, Sheet } from '../components'
import { fmonth, isoDay, money } from '../format'
import type { Summary } from '../types'

const DOWNLOADS = [
  ['residents', 'Residentes'], ['inventory', 'Inventario'], ['fees', 'Cuotas'], ['appointments', 'Turnos'],
] as const

/** RU6 / CUS "Generar informes y estadísticas". */
export default function Reports() {
  const [range, setRange] = useState<[string | null, string | null]>([
    dayjs().subtract(6, 'month').startOf('month').format('YYYY-MM-DD'), dayjs().format('YYYY-MM-DD'),
  ])
  const [from, to] = range
  const q = useQuery({
    queryKey: ['summary', from, to], enabled: !!from && !!to,
    queryFn: () => api.get<Summary>('/reports/summary', { from: from && isoDay(from), to: to && isoDay(to) }),
  })
  const s = q.data
  const k = s?.kpis
  return (
    <>
      <PageHeader title="Informes" description="Ocupación, ingresos y egresos de residentes, uso de medicación y cobranzas del período."
        actions={<DatePickerInput type="range" value={range} onChange={setRange} valueFormat="DD/MM/YYYY" aria-label="Período" w={260} />} />
      {k && s && (
        <Stack gap="lg">
          <Sheet>
            <SimpleGrid cols={{ base: 2, sm: 3, md: 6 }}>
              {[
                ['Ocupación', `${k.occupiedBeds} de ${k.beds} camas`],
                ['Ingresos', k.admissions], ['Egresos', k.discharges], ['Registros de cuidado', k.careNotes],
                ['Cobrado', money(k.feesCollected)], ['Sin cobrar', money(k.feesPending)],
              ].map(([label, value]) => (
                <Stack key={label as string} gap={0}>
                  <Text size="sm" c="slate.7">{label}</Text>
                  <Text fw={800} fz="lg">{value}</Text>
                </Stack>
              ))}
            </SimpleGrid>
          </Sheet>
          <SimpleGrid cols={{ base: 1, md: 2 }} spacing="lg">
            <Sheet title="Ingresos y egresos por mes">
              <BarChart h={240} data={s.admissionsByMonth.map((m) => ({ ...m, month: fmonth(m.month).split(' ')[0] }))} dataKey="month"
                series={[{ name: 'admissions', label: 'Ingresos', color: 'eucalyptus.6' }, { name: 'discharges', label: 'Egresos', color: 'slate.4' }]} withLegend yAxisProps={{ allowDecimals: false }} />
            </Sheet>
            <Sheet title="Residentes por edad">
              <BarChart h={240} data={s.ageGroups} dataKey="group" series={[{ name: 'residents', label: 'Residentes', color: 'eucalyptus.6' }]} yAxisProps={{ allowDecimals: false }} />
            </Sheet>
            <Sheet title="Medicación más usada">
              <Table fz="sm">
                <Table.Tbody>{s.medicationUse.map((m) => (
                  <Table.Tr key={String(m.item)}><Table.Td>{m.item}</Table.Td><Table.Td ta="right" fw={700}>{m.units} {m.unit}</Table.Td></Table.Tr>
                ))}</Table.Tbody>
              </Table>
            </Sheet>
            <Sheet title="Actividad del personal">
              <Table fz="sm">
                <Table.Thead><Table.Tr><Table.Th>Persona</Table.Th><Table.Th ta="right">Registros</Table.Th><Table.Th ta="right">Medicación dada</Table.Th></Table.Tr></Table.Thead>
                <Table.Tbody>{s.staffActivity.map((p) => (
                  <Table.Tr key={String(p.name)}><Table.Td>{p.name} <Text span c="slate.6" size="xs">{p.role}</Text></Table.Td>
                    <Table.Td ta="right">{p.careNotes}</Table.Td><Table.Td ta="right">{p.medicationGiven}</Table.Td></Table.Tr>
                ))}</Table.Tbody>
              </Table>
            </Sheet>
          </SimpleGrid>
          <Sheet title="Descargar para Excel">
            <Group gap="sm">
              {DOWNLOADS.map(([kind, label]) => (
                <Button key={kind} variant="light" leftSection={<IconDownload size={16} />} onClick={() => api.download(`/reports/${kind}`)}>{label}</Button>
              ))}
            </Group>
          </Sheet>
        </Stack>
      )}
    </>
  )
}
