# RAG Assistant UI

Asistente conversacional con memoria persistente y recuperación de contexto (RAG). Combina una interfaz React con una API Spring Boot, PostgreSQL para chats y Qdrant para búsqueda vectorial.

## Arquitectura

- `front/`: React 19, TypeScript, Vite y assistant-ui.
- `back/`: Spring Boot, Spring AI, PostgreSQL, Flyway y Qdrant.
- PostgreSQL conserva chats, mensajes y resúmenes de memoria.
- Qdrant aporta contexto documental; si no está disponible, el chat puede continuar sin RAG.
- Groq expone el modelo de chat mediante una API compatible con OpenAI.

## Requisitos

- Node.js 20 o posterior.
- pnpm 10 o posterior.
- JDK 21.
- Gradle 8.14 o posterior.
- Docker Desktop con Docker Compose.
- Una clave de API de Groq.

> El modelo ONNX de embeddings incluido en `back/src/main/resources/models/model.onnx` ocupa aproximadamente 90 MB. GitHub lo admite, aunque puede advertir que es un archivo grande.

## Puesta en marcha

### 1. Servicios de datos

```bash
cd back
docker compose up -d
```

Esto inicia PostgreSQL en el puerto `55432` y Qdrant en `6333`/`6334`.

### 2. Backend

Define la clave sin guardarla en el repositorio:

```bash
# macOS/Linux
export GROQ_API_KEY="tu_clave"

# PowerShell
$env:GROQ_API_KEY="tu_clave"
```

Después inicia la API:

```bash
cd back
gradle bootRun
```

La API queda disponible en `http://localhost:8090`.

### 3. Frontend

En otra terminal:

```bash
cd front
pnpm install --frozen-lockfile
pnpm dev
```

Abre `http://localhost:5173`. Vite redirige las solicitudes `/api` al backend durante el desarrollo.

## Verificación

```bash
cd front
pnpm lint
pnpm build

cd ../back
gradle test
```

## Configuración

| Variable | Uso | Valor predeterminado |
| --- | --- | --- |
| `GROQ_API_KEY` | Credencial para el modelo de chat | Vacío; necesaria para conversar |
| `VITE_API_BASE_URL` | URL del backend si frontend y API están en orígenes distintos | Vacío; usa el proxy de Vite |

La configuración local usa credenciales deliberadamente simples para PostgreSQL. Cámbialas antes de cualquier despliegue público.

## Documentación adicional

- [Frontend](front/docs/frontend.md)
- [Backend](back/docs/backend.md)
