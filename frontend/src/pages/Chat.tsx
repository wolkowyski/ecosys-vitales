import { Badge, Button, Grid, Group, ScrollArea, Stack, Text, Textarea, UnstyledButton } from '@mantine/core'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { useAction } from '../action'
import { api } from '../api'
import { PageHeader, Results, Sheet } from '../components'
import { fdatetime } from '../format'
import type { Channel, ChatMessage } from '../types'

/** RU7: internal chat by area, so shift changes don't depend on paper notes. */
export default function Chat() {
  const queryClient = useQueryClient()
  const channels = useQuery({ queryKey: ['chat'], queryFn: () => api.get<Channel[]>('/chat'), refetchInterval: 15_000 })
  const [channel, setChannel] = useState('GENERAL')
  const [text, setText] = useState('')
  const viewport = useRef<HTMLDivElement>(null)
  const messages = useQuery({
    queryKey: ['chat', channel], queryFn: () => api.get<ChatMessage[]>(`/chat/${channel}`), refetchInterval: 8_000,
  })
  useEffect(() => {
    // Only the list moves: scrollIntoView would also drag the whole page on a phone.
    viewport.current?.scrollTo({ top: viewport.current.scrollHeight })
    queryClient.invalidateQueries({ queryKey: ['chat'], exact: true })
  }, [messages.data, queryClient])
  const send = useAction(() => api.post(`/chat/${channel}`, { body: text }), {
    invalidate: [['chat', channel]], onSuccess: () => setText(''),
  })
  const current = (channels.data ?? []).find((c) => c.channel === channel)
  return (
    <>
      <PageHeader title="Chat del equipo" description="Cada área tiene su canal; el general lo ve todo el personal." />
      <Grid gap="lg">
        <Grid.Col span={{ base: 12, sm: 4, md: 3 }}>
          <Sheet pad={false}>
            {(channels.data ?? []).map((c) => (
              <UnstyledButton key={c.channel} w="100%" p="sm" onClick={() => setChannel(c.channel)}
                style={{ borderBottom: '1px solid var(--vital-line)', background: c.channel === channel ? '#eaf4f1' : undefined }}>
                <Group justify="space-between" wrap="nowrap">
                  <Text fw={700} size="sm">{c.label}</Text>
                  {c.unread > 0 && c.channel !== channel && <Badge color="cardio" size="sm" circle>{c.unread}</Badge>}
                </Group>
                <Text size="xs" c="slate.6" lineClamp={1}>{c.lastMessage ?? 'Sin mensajes'}</Text>
              </UnstyledButton>
            ))}
          </Sheet>
        </Grid.Col>
        <Grid.Col span={{ base: 12, sm: 8, md: 9 }}>
          <Sheet title={current?.label ?? ''}>
            <ScrollArea h={460} offsetScrollbars viewportRef={viewport}>
              <Stack gap="sm" pr="xs">
                <Results query={messages} empty="Todavía no hay mensajes en este canal.">{(rows) => rows.map((m) => (
                  <div key={m.id} className={m.mine ? 'chat-bubble mine' : 'chat-bubble'}>
                    {!m.mine && <Text size="xs" fw={700} c="eucalyptus.8">{m.author}</Text>}
                    <Text size="sm">{m.body}</Text>
                    <Text size="xs" c="slate.6" ta="right">{fdatetime(m.sentAt)}</Text>
                  </div>
                ))}</Results>
              </Stack>
            </ScrollArea>
            <form onSubmit={(e) => { e.preventDefault(); if (text.trim()) send.mutate(undefined) }}>
              <Group mt="sm" align="flex-end" gap="sm">
                <Textarea style={{ flex: 1 }} autosize minRows={1} maxRows={4} placeholder="Escribí un mensaje" value={text}
                  onChange={(e) => setText(e.currentTarget.value)} aria-label="Mensaje"
                  onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); if (text.trim()) send.mutate(undefined) } }} />
                <Button type="submit" loading={send.isPending} disabled={!text.trim()}>Enviar</Button>
              </Group>
            </form>
          </Sheet>
        </Grid.Col>
      </Grid>
    </>
  )
}
