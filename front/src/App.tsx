import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import './App.css'
import {
  archiveChat,
  createChat,
  listChats,
  listMessages,
  renameChat,
  streamMessage,
} from './api'
import { AssistantChatRuntime } from './assistant-ui/AssistantChatRuntime'
import { ChatSidebar } from './assistant-ui/ChatSidebar'
import { ChatThread } from './assistant-ui/ChatThread'
import type { Chat, ChatMessage } from './types'

function getErrorMessage(error: unknown, fallback: string) {
  return error instanceof Error ? error.message : fallback
}

function App() {
  const [chats, setChats] = useState<Chat[]>([])
  const [selectedChatId, setSelectedChatId] = useState<number | null>(null)
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [error, setError] = useState('')
  const [isLoading, setIsLoading] = useState(true)
  const [isChatLoading, setIsChatLoading] = useState(false)
  const [isStreaming, setIsStreaming] = useState(false)
  const chatLoadSequence = useRef(0)

  const selectedChat = useMemo(
    () => chats.find((chat) => chat.id === selectedChatId) ?? null,
    [chats, selectedChatId],
  )

  useEffect(() => {
    const sequence = ++chatLoadSequence.current

    async function loadInitialChats() {
      setIsLoading(true)
      setError('')
      try {
        const data = await listChats()
        if (sequence !== chatLoadSequence.current) return

        setChats(data)
        if (data.length > 0) {
          const firstChatId = data[0].id
          setSelectedChatId(firstChatId)
          const initialMessages = await listMessages(firstChatId)
          if (sequence === chatLoadSequence.current) {
            setMessages(initialMessages)
          }
        }
      } catch (currentError) {
        if (sequence === chatLoadSequence.current) {
          setError(getErrorMessage(currentError, 'No se pudo cargar el historial'))
        }
      } finally {
        if (sequence === chatLoadSequence.current) {
          setIsLoading(false)
        }
      }
    }

    void loadInitialChats()

    return () => {
      if (sequence === chatLoadSequence.current) {
        chatLoadSequence.current += 1
      }
    }
  }, [])

  const selectChat = useCallback(
    async (chatId: number) => {
      if (isStreaming || chatId === selectedChatId) return

      const sequence = ++chatLoadSequence.current
      setSelectedChatId(chatId)
      setMessages([])
      setIsChatLoading(true)
      setError('')

      try {
        const nextMessages = await listMessages(chatId)
        if (sequence === chatLoadSequence.current) {
          setMessages(nextMessages)
        }
      } catch (currentError) {
        if (sequence === chatLoadSequence.current) {
          setError(getErrorMessage(currentError, 'No se pudo abrir el chat'))
        }
      } finally {
        if (sequence === chatLoadSequence.current) {
          setIsChatLoading(false)
        }
      }
    },
    [isStreaming, selectedChatId],
  )

  const handleNewChat = useCallback(async () => {
    if (isStreaming) return

    setError('')
    try {
      const chat = await createChat()
      chatLoadSequence.current += 1
      setChats((current) => [chat, ...current])
      setSelectedChatId(chat.id)
      setMessages([])
      setIsChatLoading(false)
    } catch (currentError) {
      setError(getErrorMessage(currentError, 'No se pudo crear el chat'))
    }
  }, [isStreaming])

  const persistChatTitle = useCallback(async (chatId: number, title: string) => {
    const updated = await renameChat(chatId, title.trim())
    setChats((current) => current.map((item) => (item.id === updated.id ? updated : item)))
  }, [])

  const handleRename = useCallback(
    async (chat: Chat) => {
      const title = window.prompt('Nuevo nombre del chat', chat.title)
      if (!title || title.trim() === chat.title) return

      try {
        await persistChatTitle(chat.id, title)
      } catch (currentError) {
        setError(getErrorMessage(currentError, 'No se pudo renombrar el chat'))
      }
    },
    [persistChatTitle],
  )

  const handleArchive = useCallback(
    async (chatId: number) => {
      if (isStreaming) return

      try {
        await archiveChat(chatId)
        const nextChats = chats.filter((chat) => chat.id !== chatId)
        setChats(nextChats)

        if (selectedChatId === chatId) {
          const sequence = ++chatLoadSequence.current
          const nextChat = nextChats[0]
          setSelectedChatId(nextChat?.id ?? null)
          setMessages([])

          if (nextChat) {
            setIsChatLoading(true)
            try {
              const nextMessages = await listMessages(nextChat.id)
              if (sequence === chatLoadSequence.current) {
                setMessages(nextMessages)
              }
            } finally {
              if (sequence === chatLoadSequence.current) {
                setIsChatLoading(false)
              }
            }
          }
        }
      } catch (currentError) {
        setError(getErrorMessage(currentError, 'No se pudo archivar el chat'))
      }
    },
    [chats, isStreaming, selectedChatId],
  )

  const handleNewMessage = useCallback(
    async (content: string) => {
      if (!content || isStreaming) return

      setError('')
      setIsStreaming(true)

      let chatId = selectedChatId
      const optimisticUserId = -Date.now()
      const optimisticAssistantId = optimisticUserId - 1

      try {
        if (!chatId) {
          const chat = await createChat()
          chatLoadSequence.current += 1
          setChats((current) => [chat, ...current])
          setSelectedChatId(chat.id)
          setMessages([])
          chatId = chat.id
        }

        const now = new Date().toISOString()
        const optimisticUser: ChatMessage = {
          id: optimisticUserId,
          chatId,
          role: 'USER',
          content,
          createdAt: now,
        }
        const optimisticAssistant: ChatMessage = {
          id: optimisticAssistantId,
          chatId,
          role: 'ASSISTANT',
          content: '',
          createdAt: now,
        }

        setMessages((current) => [...current, optimisticUser, optimisticAssistant])

        await streamMessage(chatId, content, (token) => {
          setMessages((current) =>
            current.map((message) =>
              message.id === optimisticAssistantId
                ? { ...message, content: message.content + token }
                : message,
            ),
          )
        })

        const [persistedMessages, refreshedChats] = await Promise.all([
          listMessages(chatId),
          listChats(),
        ])
        setMessages(persistedMessages)
        setChats(refreshedChats)
      } catch (currentError) {
        setError(getErrorMessage(currentError, 'No se pudo enviar el mensaje'))
        setMessages((current) =>
          current.filter(
            (message) =>
              message.id !== optimisticUserId && message.id !== optimisticAssistantId,
          ),
        )

        if (chatId) {
          try {
            const [persistedMessages, refreshedChats] = await Promise.all([
              listMessages(chatId),
              listChats(),
            ])
            setMessages(persistedMessages)
            setChats(refreshedChats)
          } catch {
            // Keep the original streaming error visible when reconciliation also fails.
          }
        }
      } finally {
        setIsStreaming(false)
      }
    },
    [isStreaming, selectedChatId],
  )

  return (
    <AssistantChatRuntime
      chats={chats}
      selectedChatId={selectedChatId}
      messages={messages}
      isInitialLoading={isLoading}
      isChatLoading={isChatLoading}
      isStreaming={isStreaming}
      onNewMessage={handleNewMessage}
      onNewChat={handleNewChat}
      onSelectChat={selectChat}
      onRenameChat={persistChatTitle}
      onArchiveChat={handleArchive}
    >
      <main className="app-shell">
        <ChatSidebar
          selectedChatId={selectedChatId}
          chatCount={chats.length}
          isLoading={isLoading}
          isStreaming={isStreaming}
        />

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
                  Eliminar
                </button>
              </div>
            )}
          </header>

          {error && <div className="error-banner">{error}</div>}

          <ChatThread isStreaming={isStreaming} />
        </section>
      </main>
    </AssistantChatRuntime>
  )
}

export default App
