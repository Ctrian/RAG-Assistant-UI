# Frontend `assistant`

## Objetivo

El frontend es una app Vite + React + TypeScript que muestra una interfaz de chat sin login. La pantalla trabaja con chats identificados por un `chatId` numérico generado por el backend.

La interfaz incluye:

- Sidebar con historial de chats.
- Boton **Nuevo chat**.
- Vista de mensajes del chat seleccionado.
- Entrada inferior para escribir en el chat actual.
- Respuesta por streaming desde el backend.

## Dependencias

Las dependencias principales son:

- `react` y `react-dom` para la UI.
- `vite` para desarrollo y build.
- `@assistant-ui/react` para el runtime externo y las primitivas accesibles de chat.

El proyecto usa `pnpm`.

## Estructura

- `src/App.tsx`: estado de chats, seleccion, persistencia y coordinacion con la API.
- `src/assistant-ui/AssistantChatRuntime.tsx`: adaptacion del estado existente a `ExternalStoreRuntime`.
- `src/assistant-ui/ChatThread.tsx`: mensajes y composer construidos con primitivas headless.
- `src/assistant-ui/ChatSidebar.tsx`: historial conectado al adaptador externo de threads.
- `src/api.ts`: cliente HTTP para comunicarse con el backend.
- `src/types.ts`: tipos compartidos del frontend.
- `src/App.css`: layout de chat.
- `src/index.css`: estilos globales.
- `vite.config.ts`: proxy `/api` hacia `http://localhost:8090`.

## Conexion Con Backend

En desarrollo, el frontend llama a `/api` y el proxy de Vite reenvía las solicitudes a:

```text
http://localhost:8090
```

Puede cambiarse con:

```text
VITE_API_BASE_URL=http://localhost:8090
```

Endpoints usados:

- `GET /api/chats`
- `POST /api/chats`
- `PATCH /api/chats/{chatId}`
- `DELETE /api/chats/{chatId}`
- `GET /api/chats/{chatId}/messages`
- `POST /api/chats/{chatId}/messages/stream`

## Streaming

El backend responde con Server-Sent Events:

- `event: token`
- `event: done`
- `event: error`

Los tokens llegan en Base64 para evitar problemas con saltos de linea o caracteres especiales dentro del stream. `src/api.ts` decodifica cada token y actualiza el ultimo mensaje del asistente.

## Uso De `assistant-ui`

La pantalla se envuelve con `AssistantRuntimeProvider` y usa `useExternalStoreRuntime`. Este runtime es adecuado porque React y el backend Spring siguen siendo los propietarios del estado, el historial y la persistencia.

Los mensajes `USER` y `ASSISTANT` del backend se convierten a `ThreadMessageLike`. `ThreadPrimitive`, `MessagePrimitive` y `ComposerPrimitive` aportan el render, el envio por teclado, el estado deshabilitado y el autoscroll. Son primitivas headless: las clases y el aspecto continúan definidos en `src/App.css`.

El sidebar utiliza `ExternalStoreThreadListAdapter` y las primitivas de lista. El `selectedChatId` de React es la unica fuente del chat activo y se mantiene sincronizado con el runtime. Crear, seleccionar, renombrar y archivar siguen llamando a los endpoints Spring existentes.

El streaming permanece en el store externo: se insertan mensajes optimistas, cada token SSE actualiza el mismo mensaje del asistente y al terminar se vuelve a consultar PostgreSQL para reconciliar IDs y contenido persistido. Si el stream falla, tambien se intenta reconciliar el historial para no dejar mensajes temporales vacios.

## Ejecutar

```bash
cd front
pnpm install
pnpm dev
```

La app queda disponible normalmente en:

```text
http://localhost:5173
```
