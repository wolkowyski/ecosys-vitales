import { Alert, Button, Code, Group, Image, List, PasswordInput, PinInput, SimpleGrid, Stack, Text } from '@mantine/core'
import { useQueryClient } from '@tanstack/react-query'
import QRCode from 'qrcode'
import { useState } from 'react'
import { useAction } from '../action'
import { api, type LoginResult } from '../api'
import { Facts, PageHeader, Sheet } from '../components'
import { useSession } from '../session'
import type { Me } from '../types'

function SecondFactor() {
  const { me } = useSession()
  const queryClient = useQueryClient()
  const [setup, setSetup] = useState<{ secret: string; qr: string } | null>(null)
  const [code, setCode] = useState('')
  const [password, setPassword] = useState('')
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['me'] })
  const start = useAction(async () => {
    const s = await api.post<{ secret: string; otpauthUri: string }>('/auth/2fa/setup')
    return { secret: s.secret, qr: await QRCode.toDataURL(s.otpauthUri, { margin: 1, width: 220, color: { dark: '#1F2A30' } }) }
  }, { onSuccess: setSetup })
  const enable = useAction(() => api.post<Me>('/auth/2fa/enable', { code }), {
    success: 'Segundo factor activado: la próxima vez te va a pedir el código', onSuccess: () => { setSetup(null); refresh() },
  })
  const disable = useAction(() => api.post<Me>('/auth/2fa/disable', { password }), {
    success: 'Segundo factor desactivado', onSuccess: () => { setPassword(''); refresh() },
  })
  if (me.totpEnabled) {
    return (
      <Sheet title="Segundo factor">
        <Text size="sm" mb="sm">Está activado: además de la contraseña, al entrar te pide el código de tu app.</Text>
        <Group align="flex-end">
          <PasswordInput label="Contraseña para desactivarlo" value={password} onChange={(e) => setPassword(e.currentTarget.value)} />
          <Button variant="light" color="cardio" onClick={() => disable.mutate(undefined)} disabled={!password}>Desactivar</Button>
        </Group>
      </Sheet>
    )
  }
  return (
    <Sheet title="Segundo factor">
      {!setup ? (
        <Stack gap="sm" align="flex-start">
          <Text size="sm">Protegé tu cuenta con un código que cambia cada 30 segundos, generado por una app del celular (Google Authenticator, Microsoft Authenticator u otra).</Text>
          <Button onClick={() => start.mutate(undefined)} loading={start.isPending}>Activar segundo factor</Button>
        </Stack>
      ) : (
        <SimpleGrid cols={{ base: 1, sm: 2 }}>
          <Stack gap="xs" align="center">
            <Image src={setup.qr} w={220} h={220} alt="Código QR para la app de autenticación" />
            <Text size="xs" c="slate.6">¿No podés escanear? Cargá esta clave:</Text>
            <Code>{setup.secret.match(/.{1,4}/g)?.join(' ')}</Code>
          </Stack>
          <Stack gap="sm">
            <List type="ordered" size="sm" spacing={4}>
              <List.Item>Abrí la app de autenticación en el celular.</List.Item>
              <List.Item>Agregá una cuenta escaneando el código QR.</List.Item>
              <List.Item>Escribí los 6 números que aparecen para EcoSys Vitales.</List.Item>
            </List>
            <PinInput length={6} type="number" value={code} onChange={setCode} oneTimeCode aria-label="Código de 6 dígitos" />
            <Button onClick={() => enable.mutate(undefined)} disabled={code.length !== 6} loading={enable.isPending}>Confirmar y activar</Button>
          </Stack>
        </SimpleGrid>
      )}
    </Sheet>
  )
}

export default function Account() {
  const { me, renew } = useSession()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [repeat, setRepeat] = useState('')
  const change = useAction(() => api.post<LoginResult>('/auth/password', { currentPassword: current, newPassword: next }), {
    success: 'Contraseña cambiada. Se cerraron tus otras sesiones.',
    onSuccess: (r) => { setCurrent(''); setNext(''); setRepeat(''); renew(r.accessToken!) },
  })
  return (
    <>
      <PageHeader title="Mi cuenta" />
      <SimpleGrid cols={{ base: 1, md: 2 }} spacing="lg">
        <Stack gap="lg">
          <Sheet title="Datos">
            <Facts items={[['Nombre', me.fullName], ['Usuario', me.username], ['Rol', me.roleLabel], ['Email', me.email]]} />
          </Sheet>
          <SecondFactor />
        </Stack>
        <Sheet title="Cambiar contraseña">
          {me.mustChangePassword && <Alert color="marigold" variant="light" mb="md">Estás usando una contraseña temporal. Cambiala antes de seguir.</Alert>}
          <Stack gap="sm">
            <PasswordInput label="Contraseña actual" value={current} onChange={(e) => setCurrent(e.currentTarget.value)} autoComplete="current-password" />
            <PasswordInput label="Nueva contraseña" description="Mínimo 8 caracteres" value={next} onChange={(e) => setNext(e.currentTarget.value)} autoComplete="new-password" />
            <PasswordInput label="Repetila" value={repeat} onChange={(e) => setRepeat(e.currentTarget.value)} autoComplete="new-password"
              error={repeat && repeat !== next ? 'No coincide' : undefined} />
            <Button onClick={() => change.mutate(undefined)} loading={change.isPending} disabled={!current || next.length < 8 || next !== repeat}>Cambiar contraseña</Button>
          </Stack>
        </Sheet>
      </SimpleGrid>
    </>
  )
}
