import { Alert, Anchor, Badge, Button, Group, Modal, SimpleGrid, Stack, Table, Text, Textarea, TextInput, Timeline } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'
import { modals } from '@mantine/modals'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAction } from '../../action'
import { api } from '../../api'
import ChangeList from '../../ChangeList'
import { Columns, Facts, Sheet } from '../../components'
import { fdatetime, FIELD_LABEL } from '../../format'
import MedicationRows from '../../MedicationRows'
import { useSession } from '../../session'
import type { Applied, ClinicalData, MedicalRecord, RecordVersion } from '../../types'

const SENSITIVE = ['bloodType', 'diagnoses', 'allergies', 'medications']

function RecordEditor({ residentId, record, onClose }: { residentId: number; record: MedicalRecord; onClose: () => void }) {
  const { me } = useSession()
  // The version this edit started from: if the record is loaded again meanwhile, saving must still be a conflict.
  const [version] = useState(record.version)
  const [data, setData] = useState<ClinicalData>(record.data)
  const [reason, setReason] = useState('')
  const save = useAction(() => api.put<Applied>(`/residents/${residentId}/record`, { expectedVersion: version, reason, data }), {
    success: (a) => a.pendingFields.length
      ? `Se guardó ${a.appliedFields.length ? 'lo general' : 'el pedido'}; ${a.pendingFields.map((f) => FIELD_LABEL[f].toLowerCase()).join(', ')} espera aprobación.`
      : a.appliedFields.length ? `Ficha actualizada (versión ${a.version})` : 'No había cambios para guardar',
    invalidate: [['record', String(residentId)], ['versions', String(residentId)], ['change-requests']],
    onSuccess: onClose,
  })
  const text = (field: keyof ClinicalData, label: string, area = false) => {
    const props = {
      label: <>{label} {SENSITIVE.includes(field) && me.role === 'NURSE' && <Badge size="xs" color="marigold" variant="light">requiere aprobación</Badge>}</>,
      value: (data[field] as string | null) ?? '',
      onChange: (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => setData({ ...data, [field]: e.currentTarget.value || null }),
    }
    return area ? <Textarea autosize minRows={2} {...props} /> : <TextInput {...props} />
  }
  return (
    <Stack>
      <SimpleGrid cols={{ base: 1, sm: 2 }}>
        {text('bloodType', 'Grupo sanguíneo')}
        {text('mobility', 'Movilidad')}
        {text('diagnoses', 'Diagnósticos', true)}
        {text('allergies', 'Alergias', true)}
        {text('clinicalSummary', 'Resumen clínico', true)}
        {text('observations', 'Observaciones', true)}
      </SimpleGrid>
      <Text fw={700}>Medicación {me.role === 'NURSE' && <Badge size="xs" color="marigold" variant="light">requiere aprobación</Badge>}</Text>
      <MedicationRows value={data.medications} onChange={(medications) => setData({ ...data, medications })} />
      <TextInput label="Motivo del cambio" placeholder="Indicación del Dr. Ruiz del 12/11" value={reason} onChange={(e) => setReason(e.currentTarget.value)} />
      <Group justify="flex-end">
        <Button variant="subtle" color="slate" onClick={onClose}>Cancelar</Button>
        <Button onClick={() => save.mutate(undefined)} loading={save.isPending}>Guardar cambios</Button>
      </Group>
    </Stack>
  )
}

export default function MedicalTab({ residentId }: { residentId: number }) {
  const { can } = useSession()
  const [editing, { open, close }] = useDisclosure()
  const record = useQuery({ queryKey: ['record', String(residentId)], queryFn: () => api.get<MedicalRecord>(`/residents/${residentId}/record`) })
  const versions = useQuery({ queryKey: ['versions', String(residentId)], queryFn: () => api.get<RecordVersion[]>(`/residents/${residentId}/record/versions`) })
  const revert = useAction((version: number) => api.post<Applied>(`/residents/${residentId}/record/revert`, { version, reason: 'Restaurada desde el historial' }), {
    success: (a) => `Se restauró la ficha (ahora versión ${a.version})`,
    invalidate: [['record', String(residentId)], ['versions', String(residentId)]],
  })
  const r = record.data
  if (record.error) return <Alert color="cardio" variant="light">{record.error.message}</Alert>
  if (!r) return null
  const d = r.data
  return (
    <SimpleGrid cols={{ base: 1, md: 3 }} spacing="lg">
      <Stack gap="lg" className="span-two">
        {r.pendingRequests.length > 0 && (
          <Alert color="marigold" variant="light" title="Hay cambios esperando aprobación">
            {r.pendingRequests.map((p) => (
              <Stack key={p.id} gap={4} mt={6}>
                <Text size="sm">{p.requestedBy}, {fdatetime(p.requestedAt)}: {p.reason}</Text>
                <ChangeList changes={p.changes} />
              </Stack>
            ))}
            {can('records.approve') && <Anchor component={Link} to="/aprobaciones" size="sm">Ir a aprobaciones</Anchor>}
          </Alert>
        )}
        <Sheet title={`Ficha médica, versión ${r.version}`}
          aside={can('records.edit') && <Button size="xs" onClick={open}>Editar ficha</Button>}>
          <Facts items={[
            ['Grupo sanguíneo', d.bloodType], ['Diagnósticos', d.diagnoses], ['Alergias', d.allergies],
            ['Movilidad', d.mobility], ['Resumen clínico', d.clinicalSummary], ['Observaciones', d.observations],
          ]} />
          <Text fw={700} mt="md" mb={4}>Medicación</Text>
          {d.medications.length === 0 ? <Text size="sm">No toma medicación.</Text> : (
            <Columns fz="sm" minWidth={320} titles={['Medicamento', 'Dosis', 'Horario']}>
              {d.medications.map((m, i) => (
                <Table.Tr key={i}><Table.Td fw={600}>{m.name}</Table.Td><Table.Td>{m.dose}</Table.Td><Table.Td>{m.schedule}</Table.Td></Table.Tr>
              ))}
            </Columns>
          )}
          <Text size="xs" c="slate.6" mt="sm">Última modificación: {r.updatedBy ?? '—'}, {fdatetime(r.updatedAt)}</Text>
        </Sheet>
      </Stack>
      <Sheet title="Historial de cambios">
        <Timeline bulletSize={14} lineWidth={2} active={0}>
          {(versions.data ?? []).map((v, i) => (
            <Timeline.Item key={v.version} title={<Text size="sm" fw={700}>Versión {v.version}</Text>}>
              <Text size="xs" c="slate.6">{v.changedBy}, {fdatetime(v.changedAt)}</Text>
              <Text size="sm">{v.reason}</Text>
              {v.changedFields.length > 0 && (
                <Text size="xs" c="slate.7">Cambió: {v.changedFields.map((f) => FIELD_LABEL[f]?.toLowerCase() ?? f).join(', ')}</Text>
              )}
              {i > 0 && can('records.approve') && (
                <Anchor size="xs" component="button" onClick={() => modals.openConfirmModal({
                  title: `Restaurar la versión ${v.version}`,
                  children: <Text size="sm">Se crea una versión nueva con el contenido de la {v.version}. El historial no se borra.</Text>,
                  labels: { confirm: 'Restaurar', cancel: 'Volver' },
                  onConfirm: () => revert.mutate(v.version),
                })}>Restaurar esta versión</Anchor>
              )}
            </Timeline.Item>
          ))}
        </Timeline>
      </Sheet>
      <Modal opened={editing} onClose={close} title="Editar ficha médica" size="xl">
        <RecordEditor residentId={residentId} record={r} onClose={close} />
      </Modal>
    </SimpleGrid>
  )
}
