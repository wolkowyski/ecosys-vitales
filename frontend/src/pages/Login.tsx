import { Alert, Box, Button, Group, PasswordInput, PinInput, Stack, Table, Text, TextInput, Title, UnstyledButton } from '@mantine/core'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { api, type LoginResult } from '../api'
import { PulseMark } from '../components'

const DEMO = [
  ['gerente', 'Gerente'],
  ['jefa', 'Jefa de enfermería'],
  ['enfermera', 'Enfermera'],
  ['cocina', 'Jefe de cocina'],
  ['recepcion', 'Recepcionista'],
  ['administracion', 'Administración'],
]

export default function Login({ onLogin, expired }: { onLogin: (token: string) => void; expired: boolean }) {
  const health = useQuery({ queryKey: ['health'], queryFn: () => api.get<{ demo: boolean }>('/health'), staleTime: Infinity })
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [mfaToken, setMfaToken] = useState<string | null>(null)
  const [code, setCode] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const finish = (result: LoginResult) => {
    if (result.mfaRequired && result.mfaToken) {
      setMfaToken(result.mfaToken)
      return
    }
    onLogin(result.accessToken!)
  }

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      finish(mfaToken
        ? await api.post<LoginResult>('/auth/login/2fa', { mfaToken, code })
        : await api.post<LoginResult>('/auth/login', { username, password }))
    } catch (err) {
      setError((err as Error).message)
      if (mfaToken) setCode('')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Box mih="100vh" style={{ display: 'grid', placeItems: 'center', padding: 20 }}>
      <Stack w="100%" maw={420} gap="lg">
        <Group gap="sm">
          <PulseMark size={40} />
          <Stack gap={0}>
            <Title order={1} fz={26}>EcoSys Vitales</Title>
            <Text c="slate.7" size="sm">Gestión diaria de la residencia</Text>
          </Stack>
        </Group>
        <form onSubmit={submit} className="sheet" style={{ padding: 22 }}>
          <Stack gap="md">
            {!mfaToken ? (
              <>
                <TextInput label="Usuario" value={username} onChange={(e) => setUsername(e.currentTarget.value)}
                  autoComplete="username" required autoFocus />
                <PasswordInput label="Contraseña" value={password} onChange={(e) => setPassword(e.currentTarget.value)}
                  autoComplete="current-password" required />
              </>
            ) : (
              <Stack gap={6}>
                <Text fw={700}>Código de tu app de autenticación</Text>
                <Text size="sm" c="slate.7">Abrí Google Authenticator (o la que uses) y escribí los 6 números de EcoSys Vitales.</Text>
                <PinInput length={6} type="number" oneTimeCode value={code} onChange={setCode} autoFocus
                  aria-label="Código de 6 dígitos" />
              </Stack>
            )}
            {expired && !error && <Alert color="marigold" variant="light">Tu sesión terminó. Volvé a ingresar para seguir.</Alert>}
            {error && <Alert color="cardio" variant="light">{error}</Alert>}
            <Button type="submit" loading={busy} disabled={!!mfaToken && code.length !== 6}>
              {mfaToken ? 'Verificar código' : 'Ingresar'}
            </Button>
            {mfaToken && (
              <Button variant="subtle" color="slate" onClick={() => { setMfaToken(null); setCode('') }}>
                Volver a la contraseña
              </Button>
            )}
          </Stack>
        </form>
        {health.data?.demo && (
          <Stack gap={4}>
            <Text size="sm" c="slate.7">Usuarios de demostración (contraseña <b>vitales</b>):</Text>
            <Table fz="sm" verticalSpacing={2} withRowBorders={false}>
              <Table.Tbody>
                {DEMO.map(([user, role]) => (
                  <Table.Tr key={user} style={{ cursor: 'pointer' }} onClick={() => { setUsername(user); setPassword('vitales') }}>
                    <Table.Td w={140}><UnstyledButton ff="monospace" fz="sm">{user}</UnstyledButton></Table.Td>
                    <Table.Td c="slate.7">{role}</Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </Stack>
        )}
      </Stack>
    </Box>
  )
}
