import { Badge, Button, Select, SimpleGrid, Stack, Table, TextInput } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useAction } from '../../action'
import { api } from '../../api'
import { Columns, Results, Sheet } from '../../components'
import { fdate } from '../../format'
import { useSession } from '../../session'
import type { Diet, DietHistory, Resident } from '../../types'

export default function DietTab({ r }: { r: Resident }) {
  const { can } = useSession()
  const history = useQuery({ queryKey: ['diet-history', String(r.id)], queryFn: () => api.get<DietHistory[]>(`/residents/${r.id}/diet-history`) })
  const diets = useQuery({ queryKey: ['diets'], queryFn: () => api.get<Diet[]>('/diets'), enabled: can('diets.manage') })
  const [dietId, setDietId] = useState<string | null>(null)
  const [objective, setObjective] = useState('')
  const assign = useAction(() => api.post(`/residents/${r.id}/diet`, { dietId: Number(dietId), objective }), {
    success: 'Alimentación actualizada; cocina ya la ve en su lista',
    invalidate: [['diet-history', String(r.id)], ['resident', String(r.id)], ['kitchen']],
    onSuccess: () => { setDietId(null); setObjective('') },
  })
  return (
    <SimpleGrid cols={{ base: 1, md: 2 }} spacing="lg">
      <Sheet title="Historial de alimentación">
        <Results query={history} empty="Todavía no tiene una dieta asignada.">{(rows) => (
          <Columns fz="sm" minWidth={400} titles={['Dieta', 'Desde', 'Hasta', 'Objetivo']}>
            {rows.map((h) => (
              <Table.Tr key={h.id}>
                <Table.Td fw={600}>{h.diet}</Table.Td><Table.Td>{fdate(h.startDate)}</Table.Td>
                <Table.Td>{h.endDate ? fdate(h.endDate) : <Badge size="sm" variant="light">actual</Badge>}</Table.Td>
                <Table.Td>{h.objective}</Table.Td>
              </Table.Tr>
            ))}
          </Columns>
        )}</Results>
      </Sheet>
      {can('diets.manage') && r.status !== 'DISCHARGED' && (
        <Sheet title="Cambiar alimentación">
          <Stack gap="sm">
            <Select label="Nueva dieta" data={(diets.data ?? []).map((d) => ({ value: String(d.id), label: d.name }))} value={dietId} onChange={setDietId} />
            <TextInput label="Objetivo" value={objective} onChange={(e) => setObjective(e.currentTarget.value)} />
            <Button onClick={() => assign.mutate(undefined)} disabled={!dietId} loading={assign.isPending}>Asignar</Button>
          </Stack>
        </Sheet>
      )}
    </SimpleGrid>
  )
}
