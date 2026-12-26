import { ActionIcon, AppShell, Avatar, Badge, Burger, Group, Indicator, Menu, NavLink, Popover, ScrollArea, Stack, Text,
  UnstyledButton } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'
import { IconBed, IconBell, IconCalendarEvent, IconChartBar, IconChecklist, IconHistory, IconHome, IconLogout,
  IconMessages, IconPill, IconReceipt2, IconSalad, IconSettings, IconToolsKitchen2, IconTruckDelivery,
  IconUserShield } from '@tabler/icons-react'
import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { api } from './api'
import { PulseMark } from './components'
import { fago, initials } from './format'
import { useSession } from './session'
import type { Channel, Notification } from './types'

interface NavItem { to: string; label: string; icon: typeof IconHome; can?: string[] }

const NAV: { group?: string; items: NavItem[] }[] = [
  { items: [{ to: '/', label: 'Hoy', icon: IconHome }] },
  {
    group: 'Residentes',
    items: [
      { to: '/residentes', label: 'Residentes', icon: IconBed, can: ['residents.read'] },
      { to: '/aprobaciones', label: 'Aprobaciones', icon: IconChecklist, can: ['records.approve'] },
      { to: '/agenda', label: 'Turnos y actividades', icon: IconCalendarEvent, can: ['appointments.read', 'activities.read'] },
    ],
  },
  {
    group: 'Cocina',
    items: [
      { to: '/cocina', label: 'Cocina del día', icon: IconToolsKitchen2, can: ['kitchen.read'] },
      { to: '/alimentacion', label: 'Dietas y menús', icon: IconSalad, can: ['diets.manage', 'menus.write'] },
    ],
  },
  {
    group: 'Insumos',
    items: [
      { to: '/inventario', label: 'Inventario', icon: IconPill, can: ['inventory.read'] },
      { to: '/pedidos', label: 'Pedidos', icon: IconTruckDelivery, can: ['orders.read'] },
    ],
  },
  {
    group: 'Administración',
    items: [
      { to: '/cuotas', label: 'Cuotas', icon: IconReceipt2, can: ['billing.read'] },
      { to: '/informes', label: 'Informes', icon: IconChartBar, can: ['reports.read'] },
      { to: '/usuarios', label: 'Usuarios', icon: IconUserShield, can: ['users.manage'] },
      { to: '/auditoria', label: 'Auditoría', icon: IconHistory, can: ['audit.read'] },
    ],
  },
]

function NotificationBell() {
  const navigate = useNavigate()
  const [opened, { toggle, close }] = useDisclosure()
  const go = (to: string) => { close(); navigate(to) }
  const notes = useQuery({
    queryKey: ['notifications'], queryFn: () => api.get<Notification[]>('/notifications', { limit: 40 }),
    refetchInterval: 60_000,
  })
  const unread = (notes.data ?? []).filter((n) => !n.read)
  return (
    <Popover width={390} position="bottom-end" shadow="md" opened={opened} onDismiss={close}>
      <Popover.Target>
        <Indicator label={unread.length} size={17} disabled={!unread.length} color="cardio" offset={5}>
          <ActionIcon variant="subtle" color="slate" size="lg" onClick={toggle} aria-label={`Avisos: ${unread.length} sin leer`}>
            <IconBell size={21} />
          </ActionIcon>
        </Indicator>
      </Popover.Target>
      <Popover.Dropdown p={0}>
        <ScrollArea.Autosize mah={440}>
          {unread.length === 0 && <Text c="slate.6" p="md" size="sm">No tenés avisos sin leer.</Text>}
          {unread.slice(0, 12).map((n) => (
            <UnstyledButton key={n.id} w="100%" p="sm" style={{ borderBottom: '1px solid var(--vital-line)' }}
              onClick={() => {
                api.post(`/notifications/${n.id}/read`).then(() => notes.refetch())
                if (n.link) go(n.link)
              }}>
              <Text size="sm" fw={700}>{n.title}</Text>
              {n.body && <Text size="sm" c="slate.7" lineClamp={2}>{n.body}</Text>}
              <Text size="xs" c="slate.6">{fago(n.createdAt)}</Text>
            </UnstyledButton>
          ))}
        </ScrollArea.Autosize>
        <Group p="xs" justify="space-between">
          <UnstyledButton fz="sm" c="eucalyptus.7" onClick={() => go('/avisos')}>Ver todos los avisos</UnstyledButton>
          {unread.length > 0 && (
            <UnstyledButton fz="sm" c="slate.7" onClick={() => api.post('/notifications/read-all').then(() => notes.refetch())}>
              Marcar como leídos
            </UnstyledButton>
          )}
        </Group>
      </Popover.Dropdown>
    </Popover>
  )
}

export default function Layout({ children }: { children: ReactNode }) {
  const { me, can, logout } = useSession()
  const [opened, { toggle, close }] = useDisclosure()
  const location = useLocation()
  const ready = !me.mustChangePassword
  const chat = useQuery({ queryKey: ['chat'], queryFn: () => api.get<Channel[]>('/chat'), refetchInterval: 30_000, enabled: ready })
  const unreadChat = (chat.data ?? []).reduce((sum, c) => sum + c.unread, 0)
  const isActive = (to: string) => (to === '/' ? location.pathname === '/' : location.pathname.startsWith(to))

  const link = ({ to, label, icon: Icon }: NavItem, right?: ReactNode) => (
    <NavLink key={to} component={Link} to={to} label={label} onClick={close} active={isActive(to)}
      leftSection={<Icon size={19} stroke={1.7} />} rightSection={right} color="eucalyptus" variant="light"
      styles={{ root: { borderRadius: 8 }, label: { fontSize: 15, fontWeight: isActive(to) ? 700 : 500 } }} />
  )

  return (
    <AppShell header={{ height: 58 }} navbar={{ width: 248, breakpoint: 'sm', collapsed: { mobile: !opened } }} padding="lg">
      <AppShell.Header px="md" style={{ borderBottom: '1px solid var(--vital-line)' }}>
        <Group h="100%" justify="space-between" wrap="nowrap">
          <Group gap="sm" wrap="nowrap">
            <Burger opened={opened} onClick={toggle} hiddenFrom="sm" size="sm" aria-label="Abrir menú" />
            <PulseMark />
            <Text fw={800} fz={20} c="slate.9" style={{ letterSpacing: '-0.01em', whiteSpace: 'nowrap' }}>EcoSys Vitales</Text>
          </Group>
          <Group gap="md" wrap="nowrap">
            {ready && <NotificationBell />}
            <Menu position="bottom-end" width={230}>
              <Menu.Target>
                <UnstyledButton aria-label="Menú de usuario">
                  <Stack gap={0} align="flex-end" visibleFrom="sm">
                    <Text size="sm" fw={700} lh={1.2}>{me.fullName}</Text>
                    <Text size="xs" c="slate.6" lh={1.2}>{me.roleLabel}</Text>
                  </Stack>
                  <Avatar hiddenFrom="sm" color="eucalyptus" radius="xl" size={34}>{initials(me.fullName)}</Avatar>
                </UnstyledButton>
              </Menu.Target>
              <Menu.Dropdown>
                <Menu.Item component={Link} to="/mi-cuenta" leftSection={<IconSettings size={16} />}>Mi cuenta</Menu.Item>
                <Menu.Item color="cardio" leftSection={<IconLogout size={16} />} onClick={logout}>Cerrar sesión</Menu.Item>
              </Menu.Dropdown>
            </Menu>
          </Group>
        </Group>
      </AppShell.Header>

      <AppShell.Navbar p="sm" style={{ borderRight: '1px solid var(--vital-line)' }}>
        <AppShell.Section grow component={ScrollArea}>
          {ready && NAV.map(({ group, items }) => {
            const visible = items.filter((item) => !item.can || item.can.some(can))
            if (!visible.length) return null
            return (
              <Stack key={group ?? 'top'} gap={2} mb="sm">
                {group && <Text size="sm" c="slate.6" px="sm" pt={6} pb={2}>{group}</Text>}
                {visible.map((item) => link(item))}
              </Stack>
            )
          })}
          {ready && link({ to: '/chat', label: 'Chat del equipo', icon: IconMessages },
            unreadChat ? <Badge size="sm" color="cardio" circle>{unreadChat}</Badge> : undefined)}
        </AppShell.Section>
        <AppShell.Section>
          {!ready && (
            <Badge color="marigold" variant="filled" fullWidth component={Link} to="/mi-cuenta" style={{ cursor: 'pointer' }}>
              Cambiá tu contraseña temporal
            </Badge>
          )}
        </AppShell.Section>
      </AppShell.Navbar>

      <AppShell.Main>
        <div style={{ maxWidth: 1240, margin: '0 auto' }}>{children}</div>
      </AppShell.Main>
    </AppShell>
  )
}
