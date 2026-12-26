import { Badge, Button, Group, Modal, SegmentedControl, SimpleGrid, Stack, Table, Text } from '@mantine/core'
import { BarChart } from '@mantine/charts'
import { MonthPickerInput } from '@mantine/dates'
import { useQuery } from '@tanstack/react-query'
import dayjs from 'dayjs'
import { useState } from 'react'
import { useAction } from '../action'
import { api } from '../api'
import { Columns, PageHeader, Results, Sheet } from '../components'
import { fdate, fmonth, isoDay, METHOD_LABEL, money } from '../format'
import { useSession } from '../session'
import type { Finance, Invoice } from '../types'

function PayModal({ invoice, onClose }: { invoice: Invoice; onClose: () => void }) {
  const [method, setMethod] = useState('TRANSFER')
  const pay = useAction(() => api.post(`/fees/${invoice.id}/pay`, { method }), {
    success: `Cobro registrado: ${invoice.resident}`, invalidate: [['fees'], ['finance']], onSuccess: onClose,
  })
  return (
    <Stack>
      <Text>{invoice.resident}, {fmonth(invoice.period)}: <b>{money(invoice.amount)}</b></Text>
      <SegmentedControl value={method} onChange={setMethod} data={Object.entries(METHOD_LABEL).map(([value, label]) => ({ value, label }))} />
      <Button onClick={() => pay.mutate(undefined)} loading={pay.isPending}>Registrar cobro</Button>
    </Stack>
  )
}

function FinancePanel() {
  const from = isoDay(dayjs().subtract(5, 'month').startOf('month'))
  const q = useQuery({ queryKey: ['finance', from], queryFn: () => api.get<Finance>('/finance', { from }) })
  const f = q.data
  if (!f) return null
  return (
    <Sheet title="Ingresos y egresos de los últimos seis meses">
      <SimpleGrid cols={{ base: 2, md: 4 }} mb="md">
        {[['Cobrado', f.income], ['Pagado a proveedores', f.expenses], ['Saldo', f.balance], ['Cuotas sin cobrar', f.pendingFees]].map(([label, value]) => (
          <Stack key={label as string} gap={0}>
            <Text size="sm" c="slate.7">{label}</Text>
            <Text fw={800} fz="xl" c={label === 'Saldo' && Number(value) < 0 ? 'cardio.7' : undefined}>{money(value as number)}</Text>
          </Stack>
        ))}
      </SimpleGrid>
      <BarChart h={220} data={f.months.map((m) => ({ ...m, month: fmonth(m.month).split(' ')[0] }))} dataKey="month"
        series={[{ name: 'income', label: 'Cobrado', color: 'eucalyptus.6' }, { name: 'expenses', label: 'Pagado', color: 'marigold.5' }]}
        valueFormatter={(v) => money(v)} yAxisProps={{ width: 92 }} withLegend />
    </Sheet>
  )
}

/** RU9: monthly fees of the residents. */
export default function Fees() {
  const { can } = useSession()
  const [month, setMonth] = useState<string | null>(isoDay(dayjs().startOf('month')))
  const [paying, setPaying] = useState<Invoice | null>(null)
  const key = dayjs(month).format('YYYY-MM')
  const list = useQuery({ queryKey: ['fees', key], queryFn: () => api.get<Invoice[]>('/fees', { month: key }) })
  const pending = (list.data ?? []).filter((r) => r.status === 'PENDING')
  return (
    <>
      <PageHeader title="Cuotas" description="Las cuotas del mes se generan solas para cada residente alojado; acá se registra el cobro." />
      <Stack gap="lg">
        {can('finance.read') && <FinancePanel />}
        <Sheet title={`Cuotas de ${fmonth(key).toLowerCase()}`} aside={
          <Group gap="md">
            <Text size="sm" c="slate.7">{pending.length} sin cobrar, {money(pending.reduce((s, r) => s + r.amount, 0))}</Text>
            <MonthPickerInput size="xs" value={month} onChange={setMonth} valueFormat="MMMM YYYY" aria-label="Mes" />
          </Group>
        } pad={false}>
          <Results query={list} empty="No hay cuotas para este mes.">{(rows) => (
            <Columns minWidth={700} titles={['Residente', 'Hab.', 'Monto', 'Estado', 'Cobro', '']}>
              {rows.map((f) => {
                const overdue = f.status === 'PENDING' && dayjs(f.period).add(10, 'day').isBefore(dayjs())
                return (
                  <Table.Tr key={f.id}>
                    <Table.Td fw={600}>{f.resident}</Table.Td><Table.Td>{f.room}</Table.Td><Table.Td>{money(f.amount)}</Table.Td>
                    <Table.Td>{f.status === 'PAID' ? <Badge variant="light">Pagada</Badge> : <Badge color={overdue ? 'cardio' : 'marigold'} variant="light">{overdue ? 'Vencida' : 'Pendiente'}</Badge>}</Table.Td>
                    <Table.Td><Text size="sm">{f.paidAt ? `${fdate(f.paidAt)}, ${METHOD_LABEL[f.method ?? ''] ?? f.method}, ${f.receivedBy}` : '—'}</Text></Table.Td>
                    <Table.Td>{f.status === 'PENDING' && can('billing.charge') && <Button size="xs" variant="light" onClick={() => setPaying(f)}>Cobrar</Button>}</Table.Td>
                  </Table.Tr>
                )
              })}
            </Columns>
          )}</Results>
        </Sheet>
      </Stack>
      <Modal opened={!!paying} onClose={() => setPaying(null)} title="Registrar cobro">
        {paying && <PayModal invoice={paying} onClose={() => setPaying(null)} />}
      </Modal>
    </>
  )
}
