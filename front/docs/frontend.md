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
- `@assistant-ui/react` como base de integracion de runtime de assistant-ui.

El proyecto usa `pnpm`.

## Estructura

- `src/App.tsx`: pantalla principal, estado de chats, seleccion, mensajes y envio.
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

La app instala `@assistant-ui/react` y envuelve la pantalla con `AssistantRuntimeProvider` usando `useLocalRuntime`. La UI visual se mantiene controlada por React para adaptarse al contrato propio del backend Spring.

Si se quiere avanzar a una integracion mas profunda, el siguiente paso es reemplazar el estado manual por `useRemoteThreadListRuntime` y `ThreadHistoryAdapter`, manteniendo los mismos endpoints.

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
