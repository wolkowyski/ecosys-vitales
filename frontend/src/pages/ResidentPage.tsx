import { Alert, Anchor, Group, Tabs } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api'
import { PageHeader, StatusBadge } from '../components'
import { RESIDENT_STATUS } from '../format'
import { useSession } from '../session'
import type { Resident } from '../types'
import CareTab from './resident/Care'
import DietTab from './resident/Diet'
import { AppointmentsTab, FeesTab } from './resident/Lists'
import MedicalTab from './resident/Medical'
import Overview from './resident/Overview'

export default function ResidentPage() {
  const { id } = useParams()
  const { can } = useSession()
  const resident = useQuery({ queryKey: ['resident', id], queryFn: () => api.get<Resident>(`/residents/${id}`) })
  const r = resident.data
  if (resident.error) return <Alert color="cardio" variant="light">{resident.error.message}</Alert>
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
