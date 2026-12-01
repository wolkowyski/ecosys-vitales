import { Alert, Badge, Button, Code, Group, Modal, PasswordInput, Select, Stack, Switch, Table, Text, TextInput } from '@mantine/core'
import { useDisclosure } from '@mantine/hooks'
import { modals } from '@mantine/modals'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api } from '../api'
import { PageHeader, Sheet, useAction } from '../components'
import { fdate } from '../format'
import { useSession } from '../session'
import type { RoleOut, UserOut } from '../types'

/** RU6: accounts by area (RSW 2.1.2) and temporary passwords (RSW 2.1.3). */
export default function Users() {
  const { me } = useSession()
  const users = useQuery({ queryKey: ['users'], queryFn: () => api.get<UserOut[]>('/users') })
  const roles = useQuery({ queryKey: ['roles'], queryFn: () => api.get<RoleOut[]>('/roles') })
  const [opened, { open, close }] = useDisclosure()
  const [form, setForm] = useState({ username: '', fullName: '', email: '', password: '' })
  const [role, setRole] = useState<string | null>('NURSE')
  const create = useAction(() => api.post('/users', { ...form, email: form.email || null, role }), {
    success: 'Cuenta creada. Dale la contraseña en persona: la tiene que cambiar al entrar.',
    invalidate: [['users']], onSuccess: () => { close(); setForm({ username: '', fullName: '', email: '', password: '' }) },
  })
  const update = useAction(({ id, ...body }: { id: number; active?: boolean; role?: string }) => api.patch(`/users/${id}`, body), {
    success: 'Cuenta actualizada', invalidate: [['users']],
  })
  const reset = useAction((id: number) => api.post<{ temporaryPassword: string }>(`/users/${id}/reset-password`), {
    invalidate: [['users']],
    onSuccess: (r) => modals.open({
      title: 'Contraseña temporal',
      children: <Stack><Text size="sm">Dásela a la persona. Al ingresar tiene que cambiarla; también se le desactivó el segundo factor.</Text><Code fz="lg" ta="center" block>{r.temporaryPassword}</Code></Stack>,
    }),
  })
  const roleOptions = (roles.data ?? []).filter((r) => r.role !== 'MANAGER' || me.role === 'MANAGER').map((r) => ({ value: r.role, label: r.label }))
  return (
    <>
      <PageHeader title="Usuarios" description="Una cuenta por persona. El rol define qué ve y qué puede hacer cada una."
        actions={<Button onClick={open}>Crear cuenta</Button>} />
      <Sheet pad={false}>
        <Table.ScrollContainer minWidth={820}>
          <Table>
            <Table.Thead><Table.Tr><Table.Th>Persona</Table.Th><Table.Th>Rol</Table.Th><Table.Th>Seguridad</Table.Th><Table.Th>Alta</Table.Th><Table.Th>Activa</Table.Th><Table.Th /></Table.Tr></Table.Thead>
            <Table.Tbody>
              {(users.data ?? []).map((u) => {
                const locked = u.role === 'MANAGER' && me.role !== 'MANAGER'
                return (
                  <Table.Tr key={u.id}>
                    <Table.Td><Text fw={700} size="sm">{u.fullName}</Text><Text size="xs" c="slate.6" ff="monospace">{u.username}</Text></Table.Td>
                    <Table.Td>
                      <Select size="xs" w={190} data={roleOptions.length ? roleOptions : [{ value: u.role, label: u.roleLabel }]} value={u.role} disabled={locked || u.id === me.id}
                        onChange={(v) => v && v !== u.role && update.mutate({ id: u.id, role: v })} allowDeselect={false} aria-label={`Rol de ${u.fullName}`} />
                    </Table.Td>
                    <Table.Td>
                      <Group gap={4}>
                        {u.totpEnabled ? <Badge variant="light">Segundo factor</Badge> : <Badge variant="light" color="slate">Solo contraseña</Badge>}
                        {u.mustChangePassword && <Badge variant="light" color="marigold">Contraseña temporal</Badge>}
                      </Group>
                    </Table.Td>
                    <Table.Td>{fdate(u.createdAt)}</Table.Td>
                    <Table.Td><Switch checked={u.active} disabled={locked || u.id === me.id} onChange={(e) => update.mutate({ id: u.id, active: e.currentTarget.checked })} aria-label={`Cuenta de ${u.fullName} activa`} /></Table.Td>
                    <Table.Td>{!locked && <Button size="xs" variant="subtle" onClick={() => reset.mutate(u.id)}>Blanquear contraseña</Button>}</Table.Td>
                  </Table.Tr>
                )
              })}
            </Table.Tbody>
          </Table>
        </Table.ScrollContainer>
      </Sheet>
      <Modal opened={opened} onClose={close} title="Crear cuenta">
        <Stack>
          <TextInput label="Nombre y apellido" required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.currentTarget.value })} />
          <TextInput label="Usuario" required description="Minúsculas, números, punto o guion" value={form.username} onChange={(e) => setForm({ ...form, username: e.currentTarget.value.toLowerCase() })} />
          <TextInput label="Email" value={form.email} onChange={(e) => setForm({ ...form, email: e.currentTarget.value })} />
          <Select label="Rol" data={roleOptions} value={role} onChange={setRole} allowDeselect={false} />
          <PasswordInput label="Contraseña temporal" required description="Mínimo 8 caracteres" value={form.password} onChange={(e) => setForm({ ...form, password: e.currentTarget.value })} />
          <Alert variant="light" color="slate">La persona recibe un aviso de bienvenida y tiene que cambiar la contraseña al entrar.</Alert>
          <Button onClick={() => create.mutate(undefined)} loading={create.isPending}>Crear cuenta</Button>
        </Stack>
      </Modal>
    </>
  )
}
