# Backend

## Objetivo

El backend expone una API Spring para manejar múltiples chats sin login. Cada chat tiene un `chatId` numérico generado por PostgreSQL, mensajes persistidos y una memoria resumida propia.

La memoria conversacional vive en PostgreSQL como resumen acumulado. Qdrant se mantiene como fuente opcional de contexto documental/RAG.

## Servicios

`docker-compose.yml` levanta:

- PostgreSQL en `localhost:55432`
- Qdrant en `localhost:6333` y `localhost:6334`

Base PostgreSQL:

```text
database: chat_memory
user: chat
password: chat
```

## Modelo De Datos

Tabla `chats`:

- `id`: identificador numerico del chat.
- `title`: titulo visible en historial.
- `memory_summary`: resumen acumulado de lo importante.
- `created_at`: fecha de creacion.
- `updated_at`: ultima actualizacion.
- `archived`: archivado logico.
- `exchanges_since_summary`: contador para refrescar memoria.

Tabla `chat_messages`:

- `id`: identificador del mensaje.
- `chat_id`: chat al que pertenece.
- `role`: `USER` o `ASSISTANT`.
- `content`: texto del mensaje.
- `created_at`: fecha de creacion.

## Endpoints

```text
POST   /api/chats
GET    /api/chats
GET    /api/chats/{chatId}
PATCH  /api/chats/{chatId}
DELETE /api/chats/{chatId}
GET    /api/chats/{chatId}/messages
POST   /api/chats/{chatId}/messages/stream
```

`POST /api/chats/{chatId}/messages/stream` recibe:

```json
{
  "message": "Texto del usuario"
}
```

Y responde por SSE:

```text
event: token
data: <chunk-base64>

event: done
data: [DONE]
```

## Flujo De Memoria

Al enviar un mensaje:

1. Se valida que el chat exista y no este archivado.
2. Se guarda el mensaje del usuario.
3. Se carga `memory_summary` del chat.
4. Se cargan solo los ultimos 6 mensajes del mismo `chatId`.
5. Se busca contexto documental en Qdrant si esta disponible.
6. Se llama al modelo con Spring AI.
7. Se guarda la respuesta del asistente.
8. Cada 4 intercambios se actualiza `memory_summary`.

Qdrant esta aislado con manejo de errores: si no responde, el chat sigue funcionando con memoria de PostgreSQL.

## Ejecutar

```bash
cd back
docker compose up -d
$env:GROQ_API_KEY="tu_clave" # PowerShell
gradle bootRun
```

El backend corre en:

```text
http://localhost:8090
```

Se requiere JDK 21, Gradle 8.14 o posterior y `GROQ_API_KEY` si se usa la configuración actual de Groq.
