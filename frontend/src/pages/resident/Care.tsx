import { Button, Group, NumberInput, Select, SimpleGrid, Stack, Text, Textarea } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useAction } from '../../action'
import { api } from '../../api'
import { Results, Sheet, StatusBadge } from '../../components'
import { fdatetime, NOTE_KIND } from '../../format'
import { useSession } from '../../session'
import type { CareNote, NoteKind } from '../../types'

/** "Presión 120/80, pulso 72, temperatura 36,5 °C", with the ones that were taken. */
function vitalSigns(n: CareNote) {
  const signs = [
    (n.systolic || n.diastolic) && `presión ${n.systolic ?? '—'}/${n.diastolic ?? '—'}`,
    n.heartRate && `pulso ${n.heartRate}`,
    n.temperature && `temperatura ${String(n.temperature).replace('.', ',')} °C`,
  ].filter(Boolean).join(', ')
  return signs.charAt(0).toUpperCase() + signs.slice(1)
}

export default function CareTab({ residentId }: { residentId: number }) {
  const { can } = useSession()
  const notes = useQuery({ queryKey: ['care-notes', String(residentId)], queryFn: () => api.get<CareNote[]>(`/residents/${residentId}/care-notes`) })
  const [kind, setKind] = useState<NoteKind>('CONTROL')
  const [description, setDescription] = useState('')
  const [vitals, setVitals] = useState<{ systolic?: number; diastolic?: number; heartRate?: number; temperature?: number }>({})
  const add = useAction(() => api.post(`/residents/${residentId}/care-notes`, { kind, description, ...vitals }), {
    success: 'Registro guardado', invalidate: [['care-notes', String(residentId)]],
    onSuccess: () => { setDescription(''); setVitals({}) },
  })
  const num = (k: keyof typeof vitals, label: string, min: number, max: number, step = 1) => (
    <NumberInput label={label} min={min} max={max} step={step} value={vitals[k] ?? ''} decimalSeparator=","
      onChange={(v) => setVitals({ ...vitals, [k]: v === '' ? undefined : Number(v) })} />
  )
  return (
    <SimpleGrid cols={{ base: 1, md: 3 }} spacing="lg">
      <div className="span-two">
        <Sheet title="Registros de cuidado">
          <Results query={notes} empty="Todavía no hay registros.">{(rows) => (
            <Stack gap="sm">
              {rows.map((n) => (
                <Stack key={n.id} gap={2} pb="xs" style={{ borderBottom: '1px solid var(--vital-line)' }}>
                  <Group gap="xs">
                    <StatusBadge map={NOTE_KIND} value={n.kind} />
                    <Text size="xs" c="slate.6">{fdatetime(n.at)}, {n.author}</Text>
                  </Group>
                  <Text size="sm">{n.description}</Text>
                  <Text size="sm" c="slate.7">{vitalSigns(n)}</Text>
                </Stack>
              ))}
            </Stack>
          )}</Results>
        </Sheet>
      </div>
      {can('records.edit') && (
        <Sheet title="Nuevo registro">
          <Stack gap="sm">
            <Select label="Tipo" value={kind} onChange={(v) => setKind((v ?? 'CONTROL') as NoteKind)} allowDeselect={false}
              data={Object.entries(NOTE_KIND).map(([value, { label }]) => ({ value, label }))} />
            <Textarea label="Qué se hizo u observó" autosize minRows={3} required value={description} onChange={(e) => setDescription(e.currentTarget.value)} />
            <SimpleGrid cols={2} spacing="xs">
              {num('systolic', 'Presión máx.', 50, 260)}
              {num('diastolic', 'Presión mín.', 30, 160)}
              {num('heartRate', 'Pulso', 20, 220)}
              {num('temperature', 'Temperatura', 33, 43, 0.1)}
            </SimpleGrid>
            <Button onClick={() => add.mutate(undefined)} loading={add.isPending} disabled={!description.trim()}>Guardar registro</Button>
          </Stack>
        </Sheet>
      )}
    </SimpleGrid>
  )
}
