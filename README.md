# RAG Assistant UI

Asistente conversacional con memoria persistente y recuperación de contexto (RAG). Combina una interfaz React con una API Spring Boot, PostgreSQL para el historial y Qdrant para memoria semántica y búsqueda vectorial.

## Arquitectura

- `front/`: React 19, TypeScript, Vite y assistant-ui.
- `back/`: Spring Boot, Spring AI, PostgreSQL, Flyway y Qdrant.
- PostgreSQL conserva chats y el historial completo de mensajes.
- Qdrant usa colecciones separadas para memoria conversacional y contexto documental.
- Groq expone el modelo de chat mediante una API compatible con OpenAI.

## Cómo funciona la memoria conversacional

La memoria se puede entender con la analogía de un cuaderno de la universidad:

- **PostgreSQL es el historial oficial:** conserva la conversación completa y ordenada para poder mostrarla nuevamente en la interfaz.
- **Qdrant y el `VectorStore` son el cuaderno de memoria:** cada mensaje del usuario y del asistente se guarda como texto y como vector en la colección `chat-memory`. Por el momento se guardan todos los mensajes, no solamente los considerados importantes.
- **El modelo ONNX es el índice del cuaderno:** convierte los mensajes y la consulta actual en vectores de 384 dimensiones. No decide qué hecho es importante; únicamente permite comparar textos por su significado.
- **Qdrant hace la búsqueda:** compara los vectores mediante similitud coseno y encuentra los mensajes semánticamente más cercanos dentro del mismo `chatId`.
- **`VectorStoreChatMemoryAdvisor` actúa como el recuerdo:** antes de consultar a Groq, recupera hasta 2 mensajes relacionados con el tema actual y los agrega al contexto. Después guarda en Qdrant el nuevo mensaje y la respuesta. Este límite mantiene la conversación dentro de la cuota de contexto del modelo configurado.
- **Groq usa lo recordado:** recibe la consulta junto con los recuerdos recuperados y genera la respuesta final.

### Historial y memoria no son lo mismo

El historial es el registro íntegro de lo ocurrido, mientras que la memoria es el contexto seleccionado que se entrega nuevamente al modelo para responder:

```text
PostgreSQL
└── Historial completo y ordenado
    └── Se utiliza para mostrar y reconstruir el chat en el frontend

Qdrant
└── Mensajes completos convertidos en vectores
    └── El advisor recupera los relacionados con la consulta actual
```

Aunque los mensajes se escriben en ambos sistemas, cumplen propósitos diferentes. PostgreSQL es la fuente confiable del historial: conserva el texto, el rol, el `chatId`, la fecha y el orden. Qdrant es la fuente de memoria semántica: permite encontrar mensajes anteriores por significado, aunque hayan ocurrido hace mucho tiempo.

En el flujo actual, Groq **no recibe directamente el historial almacenado en PostgreSQL**. El contexto de conversaciones anteriores que recibe proviene de los resultados recuperados por el advisor desde Qdrant. Tampoco se genera actualmente un resumen periódico ni se adjuntan automáticamente los últimos N mensajes de PostgreSQL; esas estrategias podrían añadirse como complemento para mejorar la continuidad inmediata en conversaciones extensas.

### Ejemplo: recordar a alguien en la universidad

Supongamos que durante el primer semestre una compañera comenta:

```text
Me llamo Daniela y estoy haciendo mi tesis sobre seguridad informática.
```

Semanas después se habla sobre proyectos de graduación. Una persona normalmente no repasa mentalmente todas las conversaciones que ha tenido en la universidad; el tema actual activa recuerdos relacionados. El advisor funciona de forma parecida:

1. El mensaje sobre Daniela quedó anotado en el `VectorStore`, como en un cuaderno de memoria total.
2. El modelo ONNX transforma la nueva consulta en un vector.
3. Qdrant encuentra que la tesis, Daniela y seguridad informática son recuerdos semánticamente relacionados.
4. El advisor recupera esos recuerdos y se los entrega a Groq.
5. Groq puede responder teniendo presente lo mencionado anteriormente.

La expresión **“recuperar lo más importante”** significa actualmente **recuperar lo más relacionado con la consulta**, no evaluar la importancia humana de cada hecho. El sistema todavía no clasifica ni resume automáticamente preferencias, decisiones u objetivos antes de guardarlos. Para una memoria selectiva futura, Groq podría extraer esos hechos importantes, consolidarlos y almacenarlos como recuerdos independientes en Qdrant.

En resumen:

```text
Todos los mensajes → ONNX → vectores → Qdrant (cuaderno)
                                           ↓
Nueva consulta → ONNX → búsqueda → Advisor (recuerdo relacionado) → Groq
```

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

## Procesamiento de documentos RAG

El backend observa únicamente archivos PDF ubicados directamente en la carpeta de ingesta:

```text
C:\Users\andre\OneDrive\Escritorio\RAG asistant UI\back\ingesta
```

No se recorren subcarpetas. Cuando la lectura, fragmentación y almacenamiento vectorial terminan correctamente, el PDF se mueve a:

```text
C:\Users\andre\OneDrive\Escritorio\RAG asistant UI\back\procesados
```

Si el procesamiento falla, el archivo permanece en `back/ingesta/` para poder corregir el problema o reintentarlo. Los archivos guardados en `back/ingesta/` y `back/procesados/` son locales y no se versionan.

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
| `GROQ_MODEL` | Modelo de chat disponible en Groq | `openai/gpt-oss-120b` |
| `RAG_INPUT_DIR` | Carpeta observada para recibir PDF | `back/ingesta` dentro de este proyecto |
| `RAG_PROCESSED_DIR` | Destino de los PDF procesados correctamente | `back/procesados` dentro de este proyecto |
| `VITE_API_BASE_URL` | URL del backend si frontend y API están en orígenes distintos | Vacío; usa el proxy de Vite |

La configuración local usa credenciales deliberadamente simples para PostgreSQL. Cámbialas antes de cualquier despliegue público.

## Documentación adicional

- [Frontend](front/docs/frontend.md)
- [Backend](back/docs/backend.md)
