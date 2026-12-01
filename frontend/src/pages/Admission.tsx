import { ActionIcon, Alert, Button, Checkbox, Group, NumberInput, Select, SimpleGrid, Stack, Text, Textarea,
  TextInput } from '@mantine/core'
import { DateInput } from '@mantine/dates'
import { IconPlus, IconTrash } from '@tabler/icons-react'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api } from '../api'
import { PageHeader, Sheet, useAction } from '../components'
import { isoDay } from '../format'
import type { Diet, Medication, Physician, Resident, Room } from '../types'

/** CUN "Alojar residente" / CUS "Registrar nuevo residente" (RSW 1.1.1 to 1.1.6). */
export default function Admission() {
  const navigate = useNavigate()
  const rooms = useQuery({ queryKey: ['rooms'], queryFn: () => api.get<Room[]>('/rooms') })
  const physicians = useQuery({ queryKey: ['physicians'], queryFn: () => api.get<Physician[]>('/physicians') })
  const diets = useQuery({ queryKey: ['diets'], queryFn: () => api.get<Diet[]>('/diets') })

  const [person, setPerson] = useState({ firstName: '', lastName: '', dni: '', phone: '', address: '', emergencyContact: '', emergencyPhone: '' })
  const [birthDate, setBirthDate] = useState<string | null>(null)
  const [roomId, setRoomId] = useState<string | null>(null)
  const [physicianId, setPhysicianId] = useState<string | null>(null)
  const [dietId, setDietId] = useState<string | null>(null)
  const [dietObjective, setDietObjective] = useState('')
  const [monthlyFee, setMonthlyFee] = useState<number | string>(480000)
  const [docs, setDocs] = useState({ dniCopy: false, medicalHistory: false, takesNoMedication: false })
  const [clinical, setClinical] = useState({ bloodType: '', diagnoses: '', allergies: '', mobility: '' })
  const [meds, setMeds] = useState<Medication[]>([{ name: '', dose: '', schedule: '' }])

  const set = (key: keyof typeof person) => (e: React.ChangeEvent<HTMLInputElement>) => setPerson({ ...person, [key]: e.currentTarget.value })

  const save = useAction(() => api.post<Resident>('/residents', {
    ...person,
    birthDate: birthDate ? isoDay(birthDate) : null,
    roomId: roomId ? Number(roomId) : null,
    physicianId: physicianId ? Number(physicianId) : null,
    dietId: dietId ? Number(dietId) : null,
    dietObjective,
    monthlyFee: Number(monthlyFee),
    documents: docs,
    clinical: {
      ...Object.fromEntries(Object.entries(clinical).map(([k, v]) => [k, v.trim() || null])),
      clinicalSummary: null, observations: null,
      medications: docs.takesNoMedication ? [] : meds.filter((m) => m.name.trim()),
    },
  }), {
    success: (r) => `${r.firstName} ${r.lastName} quedó registrado. Falta que la gerencia confirme el ingreso.`,
    invalidate: [['residents'], ['rooms']],
    onSuccess: (r) => navigate(`/residentes/${r.id}`),
  })

  const freeRooms = (rooms.data ?? []).map((r) => ({
    value: String(r.id), label: `${r.number} (piso ${r.floor}): ${r.free} cama(s) libre(s)`, disabled: r.free <= 0,
  }))

  return (
    <>
      <PageHeader title="Registrar ingreso"
        description="Cargá los datos de la persona, la habitación y la documentación. El ingreso queda pendiente hasta que la gerencia lo revise." />
      <Stack gap="lg" maw={980}>
        <Sheet title="Datos personales">
          <SimpleGrid cols={{ base: 1, sm: 2 }}>
            <TextInput label="Nombre" required value={person.firstName} onChange={set('firstName')} />
            <TextInput label="Apellido" required value={person.lastName} onChange={set('lastName')} />
            <TextInput label="DNI" required value={person.dni} onChange={set('dni')} inputMode="numeric" description="Sin puntos" />
            <DateInput label="Fecha de nacimiento" required value={birthDate} onChange={setBirthDate} valueFormat="DD/MM/YYYY"
              maxDate={new Date()} defaultLevel="decade" />
            <TextInput label="Teléfono" value={person.phone} onChange={set('phone')} />
            <TextInput label="Domicilio anterior" value={person.address} onChange={set('address')} />
            <TextInput label="Contacto de emergencia" required placeholder="Hija: Ana Pérez" value={person.emergencyContact} onChange={set('emergencyContact')} />
            <TextInput label="Teléfono de emergencia" required value={person.emergencyPhone} onChange={set('emergencyPhone')} />
          </SimpleGrid>
        </Sheet>

        <Sheet title="Habitación, médico y alimentación">
          <SimpleGrid cols={{ base: 1, sm: 2 }}>
            <Select label="Habitación" required data={freeRooms} value={roomId} onChange={setRoomId}
              description="Si no hay camas libres, anotalo en la lista de espera" />
            <Select label="Médico de cabecera" data={(physicians.data ?? []).map((p) => ({ value: String(p.id), label: `${p.fullName}${p.specialty ? ` (${p.specialty})` : ''}` }))}
              value={physicianId} onChange={setPhysicianId} searchable />
            <Select label="Tipo de alimentación" data={(diets.data ?? []).map((d) => ({ value: String(d.id), label: d.name }))}
              value={dietId} onChange={setDietId} />
            <TextInput label="Objetivo de la alimentación" value={dietObjective} onChange={(e) => setDietObjective(e.currentTarget.value)} />
            <NumberInput label="Cuota mensual" required prefix="$ " thousandSeparator="." decimalSeparator="," value={monthlyFee} onChange={setMonthlyFee} min={1} />
          </SimpleGrid>
        </Sheet>

        <Sheet title="Datos clínicos iniciales">
          <SimpleGrid cols={{ base: 1, sm: 2 }}>
            <TextInput label="Grupo sanguíneo" value={clinical.bloodType} onChange={(e) => setClinical({ ...clinical, bloodType: e.currentTarget.value })} />
            <TextInput label="Movilidad" placeholder="Camina sola, andador, silla de ruedas…" value={clinical.mobility} onChange={(e) => setClinical({ ...clinical, mobility: e.currentTarget.value })} />
            <Textarea label="Diagnósticos" autosize minRows={2} value={clinical.diagnoses} onChange={(e) => setClinical({ ...clinical, diagnoses: e.currentTarget.value })} />
            <Textarea label="Alergias" autosize minRows={2} value={clinical.allergies} onChange={(e) => setClinical({ ...clinical, allergies: e.currentTarget.value })} />
          </SimpleGrid>
          <Text fw={700} mt="md" mb={6}>Medicación que toma</Text>
          <Checkbox label="No toma medicación" checked={docs.takesNoMedication} mb="sm"
            onChange={(e) => setDocs({ ...docs, takesNoMedication: e.currentTarget.checked })} />
          {!docs.takesNoMedication && (
            <Stack gap="xs">
              {meds.map((m, i) => (
                <Group key={i} gap="xs" wrap="nowrap" align="flex-end">
                  <TextInput label={i === 0 ? 'Medicamento' : undefined} placeholder="Enalapril" value={m.name} style={{ flex: 2 }}
                    onChange={(e) => setMeds(meds.map((x, j) => (j === i ? { ...x, name: e.currentTarget.value } : x)))} />
                  <TextInput label={i === 0 ? 'Dosis' : undefined} placeholder="10 mg" value={m.dose} style={{ flex: 1 }}
                    onChange={(e) => setMeds(meds.map((x, j) => (j === i ? { ...x, dose: e.currentTarget.value } : x)))} />
                  <TextInput label={i === 0 ? 'Horario' : undefined} placeholder="8 y 20 h" value={m.schedule} style={{ flex: 1 }}
                    onChange={(e) => setMeds(meds.map((x, j) => (j === i ? { ...x, schedule: e.currentTarget.value } : x)))} />
                  <ActionIcon variant="subtle" color="cardio" size="lg" aria-label="Quitar medicamento"
                    onClick={() => setMeds(meds.filter((_, j) => j !== i))} disabled={meds.length === 1}>
                    <IconTrash size={16} />
                  </ActionIcon>
                </Group>
              ))}
              <Button variant="subtle" size="xs" w="fit-content" leftSection={<IconPlus size={14} />}
                onClick={() => setMeds([...meds, { name: '', dose: '', schedule: '' }])}>Agregar medicamento</Button>
            </Stack>
          )}
        </Sheet>

        <Sheet title="Documentación entregada">
          <Stack gap="xs">
            <Checkbox label="Copia del DNI" checked={docs.dniCopy} onChange={(e) => setDocs({ ...docs, dniCopy: e.currentTarget.checked })} />
            <Checkbox label="Historial médico" checked={docs.medicalHistory} onChange={(e) => setDocs({ ...docs, medicalHistory: e.currentTarget.checked })} />
          </Stack>
          <Alert color="slate" variant="light" mt="md">
            Si falta algo, el sistema te dice qué es y no registra el ingreso hasta completarlo.
          </Alert>
        </Sheet>

        <Group justify="flex-end">
          <Button variant="subtle" color="slate" onClick={() => navigate('/residentes')}>Cancelar</Button>
          <Button size="md" onClick={() => save.mutate(undefined)} loading={save.isPending}>Registrar ingreso</Button>
        </Group>
      </Stack>
    </>
  )
}
