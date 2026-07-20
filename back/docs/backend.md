# Backend

## Objetivo

El backend expone una API Spring para manejar múltiples chats sin login. Cada chat tiene un `chatId` numérico generado por PostgreSQL, mensajes persistidos y memoria semántica propia.

PostgreSQL conserva el historial completo para la interfaz. La memoria conversacional de largo plazo vive en Qdrant y es gestionada automáticamente por `VectorStoreChatMemoryAdvisor`. El contexto documental/RAG usa otra colección de Qdrant.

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
- `memory_summary`: columna heredada; ya no participa en el flujo de memoria.
- `created_at`: fecha de creacion.
- `updated_at`: ultima actualizacion.
- `archived`: archivado logico.
- `exchanges_since_summary`: columna heredada; ya no participa en el flujo de memoria.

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
3. Se busca contexto documental en la colección `spring-ai` de Qdrant. Las consultas normativas se filtran por el metadato `source` y, cuando incluyen un número de artículo, se prioriza el fragmento que contiene literalmente ese encabezado.
4. `VectorStoreChatMemoryAdvisor` busca en `chat-memory` los recuerdos semanticamente relacionados, filtrados por `chatId`.
5. El advisor agrega esos recuerdos al mensaje de sistema y guarda el mensaje del usuario como vector.
6. Se llama al modelo con Spring AI.
7. El advisor guarda la respuesta del asistente como vector.
8. PostgreSQL guarda la respuesta completa para mostrar el historial.

La búsqueda documental sigue siendo opcional. Qdrant sí es necesario para la memoria conversacional: si no responde, el advisor no puede recuperar ni guardar recuerdos.

El advisor recupera hasta dos recuerdos del mismo `chatId`. El límite evita exceder la ventana disponible del servicio generativo cuando el contexto RAG contiene fragmentos extensos.

Colecciones Qdrant:

- `spring-ai`: fragmentos de documentos para RAG.
- `chat-memory`: mensajes de usuario y asistente usados como memoria semántica.

## Procesamiento De Archivos RAG

El consumidor de archivos revisa cada segundo la carpeta `back/ingesta` y acepta solamente archivos `*.pdf` ubicados directamente en ella. No busca dentro de subcarpetas.

Ruta de entrada predeterminada:

```text
C:\Users\andre\OneDrive\Escritorio\RAG asistant UI\back\ingesta
```

Cada PDF pasa por este flujo:

```text
Tika → fragmentos de 800 tokens → embeddings → colección spring-ai
```

Después de guardar los fragmentos correctamente en Qdrant, el archivo original se mueve a:

```text
C:\Users\andre\OneDrive\Escritorio\RAG asistant UI\back\procesados
```

Si cualquier etapa falla, Camel no mueve el archivo y este permanece en la entrada. Las rutas pueden cambiarse sin editar el código mediante `RAG_INPUT_DIR` y `RAG_PROCESSED_DIR`.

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

Se requiere JDK 21 y `GROQ_API_KEY` si se usa la configuración actual de Groq. El wrapper incluido descarga la versión de Gradle necesaria.
