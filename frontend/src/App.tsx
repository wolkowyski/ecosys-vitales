import { Alert, Button, Center, Loader, Stack } from '@mantine/core'
import { lazy, Suspense, type ReactNode } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import Layout from './Layout'
import Login from './pages/Login'
import { SessionContext, useCurrentSession, useSession } from './session'

const Home = lazy(() => import('./pages/Home'))
const Residents = lazy(() => import('./pages/Residents'))
const Admission = lazy(() => import('./pages/Admission'))
const ResidentPage = lazy(() => import('./pages/ResidentPage'))
const Approvals = lazy(() => import('./pages/Approvals'))
const Agenda = lazy(() => import('./pages/Agenda'))
const Kitchen = lazy(() => import('./pages/Kitchen'))
const Nutrition = lazy(() => import('./pages/Nutrition'))
const Inventory = lazy(() => import('./pages/Inventory'))
const Orders = lazy(() => import('./pages/Orders'))
const Fees = lazy(() => import('./pages/Fees'))
const Reports = lazy(() => import('./pages/Reports'))
const Users = lazy(() => import('./pages/Users'))
const Audit = lazy(() => import('./pages/Audit'))
const Chat = lazy(() => import('./pages/Chat'))
const Account = lazy(() => import('./pages/Account'))
const NotificationsPage = lazy(() => import('./pages/Notifications'))

/** Hides a page from users without any of the permissions (the API refuses them anyway). */
function Guard({ any, children }: { any: string[]; children: ReactNode }) {
  const { can } = useSession()
  if (!any.some(can)) return <Navigate to="/" replace />
  return children
}

function Pages() {
  const { me } = useSession()
  // With a temporary password the API only lets the person change it.
  if (me.mustChangePassword) return <Account />
  return (
    <Routes>
      <Route path="/" element={<Home />} />
      <Route path="/residentes" element={<Guard any={['residents.read']}><Residents /></Guard>} />
      <Route path="/residentes/nuevo" element={<Guard any={['residents.write']}><Admission /></Guard>} />
      <Route path="/residentes/:id" element={<Guard any={['residents.read']}><ResidentPage /></Guard>} />
      <Route path="/aprobaciones" element={<Guard any={['records.approve']}><Approvals /></Guard>} />
      <Route path="/agenda" element={<Guard any={['appointments.read', 'activities.read']}><Agenda /></Guard>} />
      <Route path="/cocina" element={<Guard any={['kitchen.read']}><Kitchen /></Guard>} />
      <Route path="/alimentacion" element={<Guard any={['diets.manage', 'menus.write']}><Nutrition /></Guard>} />
      <Route path="/inventario" element={<Guard any={['inventory.read']}><Inventory /></Guard>} />
      <Route path="/pedidos" element={<Guard any={['orders.read']}><Orders /></Guard>} />
      <Route path="/cuotas" element={<Guard any={['billing.read']}><Fees /></Guard>} />
      <Route path="/informes" element={<Guard any={['reports.read']}><Reports /></Guard>} />
      <Route path="/usuarios" element={<Guard any={['users.manage']}><Users /></Guard>} />
      <Route path="/auditoria" element={<Guard any={['audit.read']}><Audit /></Guard>} />
      <Route path="/chat" element={<Chat />} />
      <Route path="/avisos" element={<NotificationsPage />} />
      <Route path="/mi-cuenta" element={<Account />} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}

export default function App() {
  const { session, loading, error, retry, expired, enter } = useCurrentSession()
  if (loading) return <Center h="100vh"><Loader /></Center>
  if (error) {
    return (
      <Center h="100vh" p="md">
        <Stack maw={420}>
          <Alert color="cardio" variant="light" title="No se pudo abrir el sistema">{error.message}</Alert>
          <Button onClick={retry}>Reintentar</Button>
        </Stack>
      </Center>
    )
  }
  if (!session) return <Login onLogin={enter} expired={expired} />
  return (
    <SessionContext value={session}>
      <Layout>
        <Suspense fallback={<Center py="xl"><Loader /></Center>}><Pages /></Suspense>
      </Layout>
    </SessionContext>
  )
}
