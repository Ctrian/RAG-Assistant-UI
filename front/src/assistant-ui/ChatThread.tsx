import {
  ComposerPrimitive,
  MessagePrimitive,
  ThreadPrimitive,
} from '@assistant-ui/react'

function UserMessage() {
  return (
    <MessagePrimitive.Root className="message user">
      <span>Tu</span>
      <div className="message-content">
        <MessagePrimitive.Content />
      </div>
    </MessagePrimitive.Root>
  )
}

function AssistantMessage() {
  return (
    <MessagePrimitive.Root className="message assistant">
      <span>Asistente</span>
      <div className="message-content">
        <MessagePrimitive.Content />
      </div>
    </MessagePrimitive.Root>
  )
}

export function ChatThread({ isStreaming }: { isStreaming: boolean }) {
  return (
    <ThreadPrimitive.Root className="assistant-thread">
      <ThreadPrimitive.Viewport className="messages">
        <ThreadPrimitive.Empty>
          <div className="empty-state">
            <h3>Empieza una conversacion</h3>
            <p>El backend guardara el chat por ID y mantendra una memoria resumida propia.</p>
          </div>
        </ThreadPrimitive.Empty>

        <ThreadPrimitive.Messages
          components={{
            UserMessage,
            AssistantMessage,
          }}
        />
      </ThreadPrimitive.Viewport>

      <ComposerPrimitive.Root className="composer">
        <ComposerPrimitive.Input
          aria-label="Mensaje"
          placeholder="Escribe en el chat actual..."
          rows={2}
        />
        <ComposerPrimitive.Send>{isStreaming ? 'Enviando' : 'Enviar'}</ComposerPrimitive.Send>
      </ComposerPrimitive.Root>
    </ThreadPrimitive.Root>
  )
}
