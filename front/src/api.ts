import type { Chat, ChatMessage } from './types'

// Use Vite's /api proxy in development. Set VITE_API_BASE_URL only when the
// frontend and backend are intentionally deployed on different origins.
const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '')

async function request<T>(path: string, options?: RequestInit): Promise<T> {
  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...options?.headers,
    },
  })

  if (!response.ok) {
    const error = await response.json().catch(() => null)
    throw new Error(error?.message ?? `Error HTTP ${response.status}`)
  }

  if (response.status === 204) {
    return undefined as T
  }

  return response.json() as Promise<T>
}

export function listChats() {
  return request<Chat[]>('/api/chats')
}

export function createChat() {
  return request<Chat>('/api/chats', { method: 'POST' })
}

export function renameChat(chatId: number, title: string) {
  return request<Chat>(`/api/chats/${chatId}`, {
    method: 'PATCH',
    body: JSON.stringify({ title }),
  })
}

export function archiveChat(chatId: number) {
  return request<void>(`/api/chats/${chatId}`, { method: 'DELETE' })
}

export function listMessages(chatId: number) {
  return request<ChatMessage[]>(`/api/chats/${chatId}/messages`)
}

function decodeBase64Chunk(value: string) {
  const binary = atob(value)
  const bytes = Uint8Array.from(binary, (char) => char.charCodeAt(0))
  return new TextDecoder().decode(bytes)
}

export async function streamMessage(
  chatId: number,
  message: string,
  onToken: (token: string) => void,
) {
  const response = await fetch(`${API_BASE_URL}/api/chats/${chatId}/messages/stream`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ message }),
  })

  if (!response.ok || !response.body) {
    throw new Error(`No se pudo enviar el mensaje (${response.status})`)
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''

  while (true) {
    const { value, done } = await reader.read()
    if (done) break

    buffer += decoder.decode(value, { stream: true })
    const events = buffer.split('\n\n')
    buffer = events.pop() ?? ''

    for (const rawEvent of events) {
      const eventName = rawEvent
        .split('\n')
        .find((line) => line.startsWith('event:'))
        ?.replace('event:', '')
        .trim()
      const data = rawEvent
        .split('\n')
        .find((line) => line.startsWith('data:'))
        ?.replace('data:', '')
        .trim()

      if (!eventName || !data || eventName === 'done') {
        continue
      }

      if (eventName === 'error') {
        throw new Error(data)
      }

      if (eventName === 'token') {
        onToken(decodeBase64Chunk(data))
      }
    }
  }
}
