import {
  ThreadListItemPrimitive,
  ThreadListPrimitive,
} from '@assistant-ui/react'

type ChatSidebarProps = {
  selectedChatId: number | null
  chatCount: number
  isLoading: boolean
  isStreaming: boolean
}

export function ChatSidebar({
  selectedChatId,
  chatCount,
  isLoading,
  isStreaming,
}: ChatSidebarProps) {
  return (
    <aside className="sidebar">
      <ThreadListPrimitive.Root className="thread-list-root">
        <div className="sidebar-header">
          <div>
            <p className="eyebrow">Memoria por chat</p>
            <h1>Chats</h1>
          </div>
          <ThreadListPrimitive.New type="button" className="new-chat" disabled={isStreaming}>
            Nuevo chat
          </ThreadListPrimitive.New>
        </div>

        <div className="chat-list" aria-label="Historial de chats">
          {isLoading && <p className="muted">Cargando historial...</p>}
          {!isLoading && chatCount === 0 && <p className="muted">Aun no hay chats.</p>}
          <ThreadListPrimitive.Items>
            {({ threadListItem }) => (
              <ThreadListItemPrimitive.Root>
                <ThreadListItemPrimitive.Trigger
                  className={
                    threadListItem.remoteId === String(selectedChatId)
                      ? 'chat-item active'
                      : 'chat-item'
                  }
                >
                  <ThreadListItemPrimitive.Title fallback="Nuevo chat" />
                  <small>#{threadListItem.remoteId ?? threadListItem.id}</small>
                </ThreadListItemPrimitive.Trigger>
              </ThreadListItemPrimitive.Root>
            )}
          </ThreadListPrimitive.Items>
        </div>
      </ThreadListPrimitive.Root>
    </aside>
  )
}
