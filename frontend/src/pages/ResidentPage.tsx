import { ActionIcon, Alert, Anchor, Badge, Button, Group, Modal, NumberInput, Select, SimpleGrid, Stack, Table, Tabs,
  Text, Textarea, TextInput, Timeline } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'
import { modals } from '@mantine/modals'
import { IconPlus, IconTrash, IconUserMinus } from '@tabler/icons-react'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api'
import { Empty, Facts, PageHeader, Sheet, StatusBadge, useAction } from '../components'
import { APPOINTMENT_STATUS, fdate, fdatetime, FIELD_LABEL, money, NOTE_KIND, RESIDENT_STATUS } from '../format'
import { useSession } from '../session'
import type { Applied, Appointment, CareNote, ClinicalData, Diet, DietHistory, Invoice, MedicalRecord, NoteKind,
  NurseOut, RecordVersion, Resident } from '../types'
import { ChangeList } from './Approvals'

const SENSITIVE = ['bloodType', 'diagnoses', 'allergies', 'medications']

function Overview({ r }: { r: Resident }) {
  const { can, me } = useSession()
  const [opened, { open, close }] = useDisclosure()
  const [reason, setReason] = useState('')
  const confirm = useAction(() => api.post(`/residents/${r.id}/confirm`), {
    success: 'Ingreso confirmado', invalidate: [['resident', String(r.id)], ['residents'], ['rooms']],
  })
  const discharge = useAction(() => api.post(`/residents/${r.id}/discharge`, { reason }), {
    success: 'Egreso registrado', invalidate: [['resident', String(r.id)], ['residents'], ['rooms']], onSuccess: close,
  })
  return (
    <SimpleGrid cols={{ base: 1, md: 2 }} spacing="lg">
      <Sheet title="Datos personales">
        <Facts items={[
          ['DNI', r.dni], ['Nacimiento', `${fdate(r.birthDate)} (${r.age} años)`], ['Teléfono', r.phone],
          ['Domicilio anterior', r.address], ['Contacto de emergencia', r.emergencyContact],
          ['Teléfono de emergencia', r.emergencyPhone],
        ]} />
      </Sheet>
      <Sheet title="Estadía">
        <Facts items={[
          ['Habitación', r.room], ['Ingresó', fdate(r.admittedOn)],
          ['Médico de cabecera', r.physician ? `${r.physician}${r.physicianPhone ? `, tel. ${r.physicianPhone}` : ''}` : null],
          ['Cuota mensual', money(r.monthlyFee)],
          ['Confirmado por', r.confirmedBy ? `${r.confirmedBy}, ${fdatetime(r.confirmedAt)}` : null],
          ...(r.dischargedOn ? [['Egreso', `${fdate(r.dischargedOn)}: ${r.dischargeReason}`] as [string, string]] : []),
        ]} />
        <Group mt="md" gap="sm">
          {r.status === 'PENDING_REVIEW' && can('residents.confirm') && (
            <Button color="marigold" onClick={() => confirm.mutate(undefined)} loading={confirm.isPending}>
              Revisé los datos: confirmar ingreso
            </Button>
          )}
          {r.status !== 'DISCHARGED' && can('residents.write') && me.role !== 'NURSE' && (
            <Button variant="light" color="slate" leftSection={<IconUserMinus size={16} />} onClick={open}>Registrar egreso</Button>
          )}
        </Group>
        {r.status === 'PENDING_REVIEW' && !can('residents.confirm') && (
          <Alert color="marigold" variant="light" mt="md">La gerencia todavía no confirmó este ingreso.</Alert>
        )}
      </Sheet>
      <Modal opened={opened} onClose={close} title={`Egreso de ${r.firstName} ${r.lastName}`}>
        <Stack>
          <Textarea label="Motivo" required value={reason} onChange={(e) => setReason(e.currentTarget.value)}
            description="Se libera la cama y, si hay alguien en lista de espera, se avisa a recepción." />
          <Button color="cardio" onClick={() => discharge.mutate(undefined)} loading={discharge.isPending} disabled={!reason.trim()}>
            Registrar egreso
          </Button>
        </Stack>
      </Modal>
      <Nurses r={r} />
    </SimpleGrid>
  )
}

function Nurses({ r }: { r: Resident }) {
  const { can } = useSession()
  const all = useQuery({ queryKey: ['nurses'], queryFn: () => api.get<NurseOut[]>('/nurses'), enabled: can('nurses.assign') })
  const [nurseId, setNurseId] = useState<string | null>(null)
  const key = [['resident', String(r.id)], ['nurses'], ['residents']]
  const assign = useAction(() => api.post(`/residents/${r.id}/nurses/${nurseId}`), { success: 'Asignado', invalidate: key, onSuccess: () => setNurseId(null) })
  const unassign = useAction((id: number) => api.delete(`/residents/${r.id}/nurses/${id}`), { invalidate: key })
  const options = (all.data ?? []).filter((n) => !r.nurses.some((x) => x.id === n.id))
    .map((n) => ({ value: String(n.id), label: `${n.name} (${n.residents} a cargo)` }))
  return (
    <Sheet title="Enfermería a cargo">
      <Text size="sm" c="slate.7" mb="sm">Solo el personal asignado ve la ficha médica de este residente.</Text>
      <Stack gap={6}>
        {r.nurses.length === 0 && <Text size="sm">Sin asignar.</Text>}
        {r.nurses.map((n) => (
          <Group key={n.id} justify="space-between">
            <Text size="sm">{n.name} <Text span c="slate.6">({n.role})</Text></Text>
            {can('nurses.assign') && (
              <ActionIcon variant="subtle" color="cardio" aria-label={`Quitar a ${n.name}`} onClick={() => unassign.mutate(n.id)}>
                <IconTrash size={16} />
              </ActionIcon>
            )}
          </Group>
        ))}
      </Stack>
      {can('nurses.assign') && r.status !== 'DISCHARGED' && (
        <Group mt="md" gap="xs" align="flex-end">
          <Select placeholder="Elegí a quién" data={options} value={nurseId} onChange={setNurseId} style={{ flex: 1 }} />
          <Button onClick={() => assign.mutate(undefined)} disabled={!nurseId} loading={assign.isPending}>Asignar</Button>
        </Group>
      )}
    </Sheet>
  )
}

function RecordEditor({ residentId, record, onClose }: { residentId: number; record: MedicalRecord; onClose: () => void }) {
  const { me } = useSession()
  const [data, setData] = useState<ClinicalData>(record.data)
  const [reason, setReason] = useState('')
  const save = useAction(() => api.put<Applied>(`/residents/${residentId}/record`, { expectedVersion: record.version, reason, data }), {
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
      {data.medications.map((m, i) => (
        <Group key={i} gap="xs" wrap="nowrap">
          {(['name', 'dose', 'schedule'] as const).map((k) => (
            <TextInput key={k} placeholder={{ name: 'Medicamento', dose: 'Dosis', schedule: 'Horario' }[k]} value={m[k]} style={{ flex: k === 'name' ? 2 : 1 }}
              aria-label={{ name: 'Medicamento', dose: 'Dosis', schedule: 'Horario' }[k]}
              onChange={(e) => setData({ ...data, medications: data.medications.map((x, j) => (j === i ? { ...x, [k]: e.currentTarget.value } : x)) })} />
          ))}
          <ActionIcon variant="subtle" color="cardio" size="lg" aria-label="Quitar medicamento"
            onClick={() => setData({ ...data, medications: data.medications.filter((_, j) => j !== i) })}><IconTrash size={16} /></ActionIcon>
        </Group>
      ))}
      <Button variant="subtle" size="xs" w="fit-content" leftSection={<IconPlus size={14} />}
        onClick={() => setData({ ...data, medications: [...data.medications, { name: '', dose: '', schedule: '' }] })}>Agregar medicamento</Button>
      <TextInput label="Motivo del cambio" placeholder="Indicación del Dr. Ruiz del 12/11" value={reason} onChange={(e) => setReason(e.currentTarget.value)} />
      <Group justify="flex-end">
        <Button variant="subtle" color="slate" onClick={onClose}>Cancelar</Button>
        <Button onClick={() => save.mutate(undefined)} loading={save.isPending}>Guardar cambios</Button>
      </Group>
    </Stack>
  )
}

function MedicalTab({ residentId }: { residentId: number }) {
  const { can } = useSession()
  const [editing, { open, close }] = useDisclosure()
  const record = useQuery({ queryKey: ['record', String(residentId)], queryFn: () => api.get<MedicalRecord>(`/residents/${residentId}/record`) })
  const versions = useQuery({ queryKey: ['versions', String(residentId)], queryFn: () => api.get<RecordVersion[]>(`/residents/${residentId}/record/versions`) })
  const revert = useAction((version: number) => api.post<Applied>(`/residents/${residentId}/record/revert`, { version, reason: 'Restaurada desde el historial' }), {
    success: (a) => `Se restauró la ficha (ahora versión ${a.version})`,
    invalidate: [['record', String(residentId)], ['versions', String(residentId)]],
  })
  const r = record.data
  if (record.error) return <Alert color="cardio" variant="light">{(record.error as Error).message}</Alert>
  if (!r) return null
  const d = r.data
  return (
    <SimpleGrid cols={{ base: 1, md: 3 }} spacing="lg">
      <Stack gap="lg" style={{ gridColumn: 'span 2' }}>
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
            <Table fz="sm">
              <Table.Thead><Table.Tr><Table.Th>Medicamento</Table.Th><Table.Th>Dosis</Table.Th><Table.Th>Horario</Table.Th></Table.Tr></Table.Thead>
              <Table.Tbody>{d.medications.map((m, i) => (
                <Table.Tr key={i}><Table.Td fw={600}>{m.name}</Table.Td><Table.Td>{m.dose}</Table.Td><Table.Td>{m.schedule}</Table.Td></Table.Tr>
              ))}</Table.Tbody>
            </Table>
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

function CareTab({ residentId }: { residentId: number }) {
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
      <div style={{ gridColumn: 'span 2' }}>
        <Sheet title="Registros de cuidado">
          {(notes.data ?? []).length === 0 ? <Empty>Todavía no hay registros.</Empty> : (
            <Stack gap="sm">
              {(notes.data ?? []).map((n) => (
                <Stack key={n.id} gap={2} pb="xs" style={{ borderBottom: '1px solid var(--vital-line)' }}>
                  <Group gap="xs">
                    <StatusBadge map={NOTE_KIND} value={n.kind} />
                    <Text size="xs" c="slate.6">{fdatetime(n.at)}, {n.author}</Text>
                  </Group>
                  <Text size="sm">{n.description}</Text>
                  {(n.systolic || n.heartRate || n.temperature) && (
                    <Text size="sm" c="slate.7">
                      {n.systolic && `Presión ${n.systolic}/${n.diastolic ?? '—'}`}{n.heartRate && `, pulso ${n.heartRate}`}
                      {n.temperature && `, temperatura ${String(n.temperature).replace('.', ',')} °C`}
                    </Text>
                  )}
                </Stack>
              ))}
            </Stack>
          )}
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

function DietTab({ r }: { r: Resident }) {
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
        <Table fz="sm">
          <Table.Thead><Table.Tr><Table.Th>Dieta</Table.Th><Table.Th>Desde</Table.Th><Table.Th>Hasta</Table.Th><Table.Th>Objetivo</Table.Th></Table.Tr></Table.Thead>
          <Table.Tbody>{(history.data ?? []).map((h) => (
            <Table.Tr key={h.id}>
              <Table.Td fw={600}>{h.diet}</Table.Td><Table.Td>{fdate(h.startDate)}</Table.Td>
              <Table.Td>{h.endDate ? fdate(h.endDate) : <Badge size="sm" variant="light">actual</Badge>}</Table.Td>
              <Table.Td>{h.objective}</Table.Td>
            </Table.Tr>
          ))}</Table.Tbody>
        </Table>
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

function AppointmentsTab({ residentId }: { residentId: number }) {
  const list = useQuery({ queryKey: ['appointments', 'resident', residentId], queryFn: () => api.get<Appointment[]>(`/residents/${residentId}/appointments`) })
  return (
    <Sheet title="Turnos médicos">
      {(list.data ?? []).length === 0 ? <Empty>No tiene turnos registrados.</Empty> : (
        <Table fz="sm">
          <Table.Thead><Table.Tr><Table.Th>Fecha</Table.Th><Table.Th>Motivo</Table.Th><Table.Th>Médico</Table.Th><Table.Th>Estado</Table.Th><Table.Th>Notas</Table.Th></Table.Tr></Table.Thead>
          <Table.Tbody>{(list.data ?? []).map((a) => (
            <Table.Tr key={a.id}>
              <Table.Td>{fdatetime(a.startsAt)}</Table.Td><Table.Td>{a.reason}</Table.Td><Table.Td>{a.physician ?? '—'}</Table.Td>
              <Table.Td><StatusBadge map={APPOINTMENT_STATUS} value={a.status} /></Table.Td><Table.Td>{a.notes}</Table.Td>
            </Table.Tr>
          ))}</Table.Tbody>
        </Table>
      )}
    </Sheet>
  )
}

function FeesTab({ residentId }: { residentId: number }) {
  const list = useQuery({ queryKey: ['fees', 'resident', residentId], queryFn: () => api.get<Invoice[]>(`/residents/${residentId}/fees`) })
  return (
    <Sheet title="Cuotas">
      <Table fz="sm">
        <Table.Thead><Table.Tr><Table.Th>Mes</Table.Th><Table.Th>Monto</Table.Th><Table.Th>Estado</Table.Th><Table.Th>Cobrada</Table.Th></Table.Tr></Table.Thead>
        <Table.Tbody>{(list.data ?? []).map((f) => (
          <Table.Tr key={f.id}>
            <Table.Td>{fdate(f.period).slice(3)}</Table.Td><Table.Td>{money(f.amount)}</Table.Td>
            <Table.Td>{f.status === 'PAID' ? <Badge variant="light">Pagada</Badge> : <Badge color="marigold" variant="light">Pendiente</Badge>}</Table.Td>
            <Table.Td>{f.paidAt ? `${fdate(f.paidAt)}, ${f.receivedBy}` : '—'}</Table.Td>
          </Table.Tr>
        ))}</Table.Tbody>
      </Table>
    </Sheet>
  )
}

export default function ResidentPage() {
  const { id } = useParams()
  const { can } = useSession()
  const resident = useQuery({ queryKey: ['resident', id], queryFn: () => api.get<Resident>(`/residents/${id}`) })
  const r = resident.data
  if (resident.error) return <Alert color="cardio" variant="light">{(resident.error as Error).message}</Alert>
  if (!r) return null
  return (
    <>
      <PageHeader title={`${r.firstName} ${r.lastName}`}
        description={<Group gap="xs" component="span"><StatusBadge map={RESIDENT_STATUS} value={r.status} />
          <span>Habitación {r.room ?? '—'}, {r.age} años{r.diet ? `, dieta ${r.diet.toLowerCase()}` : ''}</span></Group>}
        actions={<Anchor component={Link} to="/residentes" size="sm">Volver al listado</Anchor>} />
      <Tabs defaultValue="overview" keepMounted={false}>
        <Tabs.List mb="md">
          <Tabs.Tab value="overview">Datos y estadía</Tabs.Tab>
          {can('records.read') && <Tabs.Tab value="record">Ficha médica</Tabs.Tab>}
          {can('records.read') && <Tabs.Tab value="care">Cuidados</Tabs.Tab>}
          <Tabs.Tab value="diet">Alimentación</Tabs.Tab>
          {can('appointments.read') && <Tabs.Tab value="appointments">Turnos</Tabs.Tab>}
          {can('billing.read') && <Tabs.Tab value="fees">Cuotas</Tabs.Tab>}
        </Tabs.List>
        <Tabs.Panel value="overview"><Overview r={r} /></Tabs.Panel>
        <Tabs.Panel value="record"><MedicalTab residentId={r.id} /></Tabs.Panel>
        <Tabs.Panel value="care"><CareTab residentId={r.id} /></Tabs.Panel>
        <Tabs.Panel value="diet"><DietTab r={r} /></Tabs.Panel>
        <Tabs.Panel value="appointments"><AppointmentsTab residentId={r.id} /></Tabs.Panel>
        <Tabs.Panel value="fees"><FeesTab residentId={r.id} /></Tabs.Panel>
      </Tabs>
    </>
  )
}
