import { useEffect, useMemo, useRef, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import {
  AssistantRuntimeProvider,
  useLocalRuntime,
  type ChatModelAdapter,
} from '@assistant-ui/react'
import './App.css'
import {
  archiveChat,
  createChat,
  listChats,
  listMessages,
  renameChat,
  streamMessage,
} from './api'
import type { Chat, ChatMessage } from './types'

const assistantUiAdapter: ChatModelAdapter = {
  async run() {
    return {
      content: [
        {
          type: 'text',
          text: '',
        },
      ],
    }
  },
}

function AssistantRuntimeBridge({ children }: { children: ReactNode }) {
  const runtime = useLocalRuntime(assistantUiAdapter)
  return <AssistantRuntimeProvider runtime={runtime}>{children}</AssistantRuntimeProvider>
}

function App() {
  const [chats, setChats] = useState<Chat[]>([])
  const [selectedChatId, setSelectedChatId] = useState<number | null>(null)
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [draft, setDraft] = useState('')
  const [error, setError] = useState('')
  const [isLoading, setIsLoading] = useState(true)
  const [isStreaming, setIsStreaming] = useState(false)
  const scrollRef = useRef<HTMLDivElement | null>(null)

  const selectedChat = useMemo(
    () => chats.find((chat) => chat.id === selectedChatId) ?? null,
    [chats, selectedChatId],
  )

  useEffect(() => {
    async function loadInitialChats() {
      setIsLoading(true)
      setError('')
      try {
        const data = await listChats()
        setChats(data)
        if (data.length > 0) {
          setSelectedChatId(data[0].id)
          setMessages(await listMessages(data[0].id))
        }
      } catch (currentError) {
        setError(
          currentError instanceof Error ? currentError.message : 'No se pudo cargar el historial',
        )
      } finally {
        setIsLoading(false)
      }
    }

    void loadInitialChats()
  }, [])

  useEffect(() => {
    scrollRef.current?.scrollTo({
      top: scrollRef.current.scrollHeight,
      behavior: 'smooth',
    })
  }, [messages])

  async function selectChat(chatId: number) {
    if (isStreaming || chatId === selectedChatId) return
    setSelectedChatId(chatId)
    setError('')
    try {
      setMessages(await listMessages(chatId))
    } catch (currentError) {
      setError(currentError instanceof Error ? currentError.message : 'No se pudo abrir el chat')
    }
  }

  async function handleNewChat() {
    if (isStreaming) return
    setError('')
    try {
      const chat = await createChat()
      setChats((current) => [chat, ...current])
      setSelectedChatId(chat.id)
      setMessages([])
    } catch (currentError) {
      setError(currentError instanceof Error ? currentError.message : 'No se pudo crear el chat')
    }
  }

  async function handleRename(chat: Chat) {
    const title = window.prompt('Nuevo nombre del chat', chat.title)
    if (!title || title.trim() === chat.title) return

    try {
      const updated = await renameChat(chat.id, title.trim())
      setChats((current) => current.map((item) => (item.id === updated.id ? updated : item)))
    } catch (currentError) {
      setError(currentError instanceof Error ? currentError.message : 'No se pudo renombrar el chat')
    }
  }

  async function handleArchive(chatId: number) {
    if (isStreaming) return

    try {
      await archiveChat(chatId)
      const nextChats = chats.filter((chat) => chat.id !== chatId)
      setChats(nextChats)
      if (selectedChatId === chatId) {
        const nextChat = nextChats[0]
        setSelectedChatId(nextChat?.id ?? null)
        setMessages(nextChat ? await listMessages(nextChat.id) : [])
      }
    } catch (currentError) {
      setError(currentError instanceof Error ? currentError.message : 'No se pudo archivar el chat')
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const content = draft.trim()
    if (!content || isStreaming) return

    setDraft('')
    setError('')
    setIsStreaming(true)

    try {
      let chatId = selectedChatId
      if (!chatId) {
        const chat = await createChat()
        setChats((current) => [chat, ...current])
        setSelectedChatId(chat.id)
        chatId = chat.id
      }

      const now = new Date().toISOString()
      const optimisticUser: ChatMessage = {
        id: Date.now(),
        chatId,
        role: 'USER',
        content,
        createdAt: now,
      }
      const optimisticAssistant: ChatMessage = {
        id: Date.now() + 1,
        chatId,
        role: 'ASSISTANT',
        content: '',
        createdAt: now,
      }

      setMessages((current) => [...current, optimisticUser, optimisticAssistant])

      await streamMessage(chatId, content, (token) => {
        setMessages((current) =>
          current.map((message) =>
            message.id === optimisticAssistant.id
              ? { ...message, content: message.content + token }
              : message,
          ),
        )
      })

      setMessages(await listMessages(chatId))
      setChats(await listChats())
    } catch (currentError) {
      setError(currentError instanceof Error ? currentError.message : 'No se pudo enviar el mensaje')
    } finally {
      setIsStreaming(false)
    }
  }

  return (
    <AssistantRuntimeBridge>
      <main className="app-shell">
        <aside className="sidebar">
          <div className="sidebar-header">
            <div>
              <p className="eyebrow">Memoria por chat</p>
              <h1>Chats</h1>
            </div>
            <button type="button" className="new-chat" onClick={handleNewChat}>
              Nuevo chat
            </button>
          </div>

          <div className="chat-list" aria-label="Historial de chats">
            {isLoading && <p className="muted">Cargando historial...</p>}
            {!isLoading && chats.length === 0 && <p className="muted">Aun no hay chats.</p>}
            {chats.map((chat) => (
              <button
                type="button"
                className={chat.id === selectedChatId ? 'chat-item active' : 'chat-item'}
                key={chat.id}
                onClick={() => void selectChat(chat.id)}
              >
                <span>{chat.title}</span>
                <small>#{chat.id}</small>
              </button>
            ))}
          </div>
        </aside>

        <section className="chat-panel">
          <header className="chat-header">
            <div>
              <p className="eyebrow">Chat actual</p>
              <h2>{selectedChat?.title ?? 'Selecciona o crea un chat'}</h2>
            </div>
            {selectedChat && (
              <div className="header-actions">
                <button type="button" onClick={() => void handleRename(selectedChat)}>
                  Renombrar
                </button>
                <button type="button" onClick={() => void handleArchive(selectedChat.id)}>
                  Archivar
                </button>
              </div>
            )}
          </header>

          {error && <div className="error-banner">{error}</div>}

          <div className="messages" ref={scrollRef}>
            {messages.length === 0 ? (
              <div className="empty-state">
                <h3>Empieza una conversacion</h3>
                <p>El backend guardara el chat por ID y mantendra una memoria resumida propia.</p>
              </div>
            ) : (
              messages.map((message) => (
                <article
                  className={message.role === 'USER' ? 'message user' : 'message assistant'}
                  key={`${message.id}-${message.role}`}
                >
                  <span>{message.role === 'USER' ? 'Tu' : 'Asistente'}</span>
                  <p>{message.content || '...'}</p>
                </article>
              ))
            )}
          </div>

          <form className="composer" onSubmit={(event) => void handleSubmit(event)}>
            <textarea
              aria-label="Mensaje"
              placeholder="Escribe en el chat actual..."
              value={draft}
              onChange={(event) => setDraft(event.target.value)}
              disabled={isStreaming}
              rows={2}
            />
            <button type="submit" disabled={!draft.trim() || isStreaming}>
              {isStreaming ? 'Enviando' : 'Enviar'}
            </button>
          </form>
        </section>
      </main>
    </AssistantRuntimeBridge>
  )
}

export default App
