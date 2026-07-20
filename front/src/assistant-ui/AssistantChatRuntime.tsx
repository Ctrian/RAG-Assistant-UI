import { useCallback, useMemo } from 'react'
import type { ReactNode } from 'react'
import {
  AssistantRuntimeProvider,
  useExternalStoreRuntime,
  type AppendMessage,
  type ExternalStoreThreadListAdapter,
  type ThreadMessageLike,
} from '@assistant-ui/react'
import type { Chat, ChatMessage } from '../types'

type AssistantChatRuntimeProps = {
  children: ReactNode
  chats: Chat[]
  selectedChatId: number | null
  messages: ChatMessage[]
  isInitialLoading: boolean
  isChatLoading: boolean
  isStreaming: boolean
  onNewMessage: (content: string) => Promise<void>
  onNewChat: () => Promise<void>
  onSelectChat: (chatId: number) => Promise<void>
  onRenameChat: (chatId: number, title: string) => Promise<void>
  onArchiveChat: (chatId: number) => Promise<void>
}

function convertMessage(message: ChatMessage): ThreadMessageLike {
  return {
    id: String(message.id),
    role: message.role === 'USER' ? 'user' : 'assistant',
    content: [{ type: 'text', text: message.content }],
    createdAt: new Date(message.createdAt),
  }
}

function getTextContent(message: AppendMessage) {
  if (message.content.some((part) => part.type !== 'text')) {
    throw new Error('Por ahora solo se admiten mensajes de texto')
  }

  return message.content
    .map((part) => (part.type === 'text' ? part.text : ''))
    .join('')
    .trim()
}

export function AssistantChatRuntime({
  children,
  chats,
  selectedChatId,
  messages,
  isInitialLoading,
  isChatLoading,
  isStreaming,
  onNewMessage,
  onNewChat,
  onSelectChat,
  onRenameChat,
  onArchiveChat,
}: AssistantChatRuntimeProps) {
  const handleNewMessage = useCallback(
    async (message: AppendMessage) => {
      const content = getTextContent(message)
      if (content) {
        await onNewMessage(content)
      }
    },
    [onNewMessage],
  )

  const threadList = useMemo<ExternalStoreThreadListAdapter>(
    () => ({
      threadId: selectedChatId === null ? undefined : String(selectedChatId),
      isLoading: isInitialLoading,
      threads: chats.map((chat) => ({
        id: String(chat.id),
        remoteId: String(chat.id),
        status: 'regular',
        title: chat.title,
        custom: {
          createdAt: chat.createdAt,
          updatedAt: chat.updatedAt,
        },
      })),
      onSwitchToNewThread: onNewChat,
      onSwitchToThread: async (threadId) => {
        const chatId = Number(threadId)
        if (Number.isSafeInteger(chatId)) {
          await onSelectChat(chatId)
        }
      },
      onRename: async (threadId, title) => {
        const chatId = Number(threadId)
        if (Number.isSafeInteger(chatId)) {
          await onRenameChat(chatId, title)
        }
      },
      onArchive: async (threadId) => {
        const chatId = Number(threadId)
        if (Number.isSafeInteger(chatId)) {
          await onArchiveChat(chatId)
        }
      },
    }),
    [
      chats,
      isInitialLoading,
      onArchiveChat,
      onNewChat,
      onRenameChat,
      onSelectChat,
      selectedChatId,
    ],
  )

  const runtime = useExternalStoreRuntime({
    messages,
    convertMessage,
    onNew: handleNewMessage,
    isRunning: isStreaming,
    isDisabled: isInitialLoading || isChatLoading || isStreaming,
    adapters: { threadList },
  })

  return <AssistantRuntimeProvider runtime={runtime}>{children}</AssistantRuntimeProvider>
}
