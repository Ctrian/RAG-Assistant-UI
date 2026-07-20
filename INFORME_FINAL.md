# Asistente RAG para normativa de titulación y examen complexivo

## Universidad Central del Ecuador

| Campo | Información |
| --- | --- |
| Integrantes | **Angelo Pujota, Cristian Olivares, Edgar Tipan** |

---

## Resumen

Este proyecto implementa un asistente conversacional con generación aumentada por recuperación (RAG) para consultar normativa relacionada con la titulación de grado de la Universidad Central del Ecuador (UCE). El sistema recibe documentos PDF, extrae y divide su contenido, genera representaciones vectoriales y las almacena en Qdrant. Cuando el estudiante realiza una consulta, el backend recupera los fragmentos semánticamente relacionados y los incorpora como contexto para el modelo de lenguaje.

La solución se complementa con memoria conversacional vectorial y persistencia relacional. PostgreSQL conserva los chats y mensajes completos, mientras que una colección independiente de Qdrant permite recuperar mensajes anteriores por similitud semántica. El frontend ofrece una interfaz de chat con historial, respuesta progresiva y administración de conversaciones.

La prueba documentada utilizó tres PDF reales de la UCE. Los archivos generaron 53 fragmentos nuevos y la colección documental `spring-ai` aumentó de 17 a 70 puntos sin eliminar información previamente almacenada.

> **Advertencia académica:** el asistente es una herramienta informativa. Fechas, requisitos, ponderaciones, temarios y procedimientos deben confirmarse con la secretaría o coordinación de titulación de la carrera y con la convocatoria vigente.

## 1. Planteamiento del problema

La información de titulación puede encontrarse distribuida entre instructivos institucionales y guías particulares de facultades o carreras. Esta separación dificulta identificar qué disposiciones son generales para toda la universidad y cuáles se aplican únicamente a una unidad académica o período determinado.

El sistema propuesto permite formular preguntas en lenguaje natural y recuperar información desde los documentos cargados. Su diseño evita tratar una guía particular como si fuera normativa general: el informe y las pruebas identifican expresamente el alcance de cada fuente.

## 2. Objetivos

### 2.1 Objetivo general

Implementar y validar un asistente RAG que facilite la consulta de normativa de titulación de grado y examen complexivo de la UCE a partir de documentos institucionales y guías académicas.

### 2.2 Objetivos específicos

- Automatizar la ingesta de documentos PDF mediante una carpeta observada.
- Convertir el contenido normativo en fragmentos y vectores consultables.
- Recuperar contexto documental relacionado con cada pregunta.
- Mantener memoria semántica independiente para cada conversación.
- Persistir el historial completo de chats y mensajes.
- Diferenciar el alcance institucional del alcance específico de facultad o carrera.
- Documentar el funcionamiento con pruebas y evidencias gráficas reproducibles.

## 3. Alcance normativo

Los documentos cargados no tienen el mismo nivel de aplicación:

| Documento | Año o período | Unidad emisora | Alcance utilizado en el sistema |
| --- | --- | --- | --- |
| `2023-10-24-INSTRUCTIVO GENERAL DE TITULACIÓN DE GRADO-signed.pdf` | 2023 | Honorable Consejo Universitario / Secretaría General UCE | Proceso general de titulación de carreras de tercer nivel de grado de la UCE. |
| `Guia_Metodologia_Examen_Complexivo.pdf` | 2025-2026 | Carrera de Computación, Facultad de Ingeniería y Ciencias Aplicadas | Metodología particular del examen complexivo teórico-práctico de Computación. |
| `Guia_Metodologia_Proyecto_Integrador - Aprobada.pdf` | 2024 | Facultad de Ingeniería y Ciencias Aplicadas | Orientación particular para la modalidad de proyecto integrador. |

El Instructivo General establece, en su artículo 31, la finalidad integradora del examen complexivo y su relación con el perfil de egreso. También dispone que existen componentes teórico y práctico, cuya ponderación es definida por cada carrera sin que un componente represente menos del 40 %. El artículo 41 regula el examen de gracia o recuperación.

Las guías de Computación y de proyecto integrador se utilizan como ejemplos particulares. Sus cronogramas, temarios, rúbricas y requisitos no se generalizan a otras carreras.

![Documentos normativos originales](docs/evidencias/01-documentos-originales.png)

*Figura 1. Inventario verificado de los tres PDF antes de ejecutar la ingesta.*

## 4. Arquitectura

```mermaid
flowchart LR
    PDF["PDF normativos"] --> ING["back/ingesta"]
    ING --> CAMEL["Apache Camel"]
    CAMEL --> TIKA["Apache Tika"]
    TIKA --> SPLIT["Fragmentos de 800 tokens"]
    SPLIT --> ONNX["Embeddings ONNX - 384 dimensiones"]
    ONNX --> DOCS["Qdrant: spring-ai"]
    DOCS --> API["Spring Boot / Spring AI"]
    API --> GROQ["Modelo de chat en Groq"]
    GROQ --> FRONT["React + assistant-ui"]
    FRONT --> API
    API --> PG["PostgreSQL: historial completo"]
    API --> MEM["Qdrant: chat-memory"]
    CAMEL --> PROC["back/procesados"]
```

### 4.1 Componentes

| Capa | Tecnología | Responsabilidad |
| --- | --- | --- |
| Frontend | React 19, TypeScript, Vite, assistant-ui | Interfaz de chat, historial y respuesta progresiva. |
| Backend | Java 21, Spring Boot 4, Spring AI | API, recuperación documental, memoria y orquestación del modelo. |
| Ingesta | Apache Camel, Apache Tika | Detección, lectura y movimiento automático de PDF. |
| Embeddings | Modelo ONNX local | Conversión de texto a vectores de 384 dimensiones. |
| Base relacional | PostgreSQL 17 | Chats, mensajes, roles, fechas y orden del historial. |
| Base vectorial | Qdrant | Contexto documental y memoria semántica. |
| Modelo generativo | Groq, API compatible con OpenAI | Generación de respuestas a partir de pregunta y contexto. |

## 5. Configuración de carpetas

Las rutas predeterminadas del backend son:

```text
Entrada:    back/ingesta
Procesados: back/procesados
```

Pueden reemplazarse sin modificar código:

| Variable | Función |
| --- | --- |
| `RAG_INPUT_DIR` | Carpeta observada para recibir PDF. |
| `RAG_PROCESSED_DIR` | Destino de los PDF procesados correctamente. |

La ruta de Camel acepta únicamente `*.pdf`, no recorre subcarpetas, consulta la entrada cada segundo y mueve el archivo solo después de finalizar todas las etapas. Si una etapa falla, el PDF permanece en la entrada para permitir su revisión.

## 6. Ejecución de la ingesta

El procedimiento validado fue:

1. Registrar el estado inicial de la colección `spring-ai`.
2. Mover los tres PDF desde `docs/` hacia `back/ingesta`.
3. Esperar la detección automática de Camel.
4. Leer cada archivo mediante Tika.
5. Dividir el contenido mediante `TokenTextSplitter`.
6. Generar embeddings con el modelo ONNX local.
7. Almacenar los fragmentos en `spring-ai`.
8. Mover automáticamente los PDF a `back/procesados`.

![Flujo de ingesta completado](docs/evidencias/02-flujo-ingesta.png)

*Figura 2. Etapas y resultado del flujo de ingesta.*

### 6.1 Resultados por documento

| Documento | Secciones leídas | Fragmentos almacenados | Resultado |
| --- | ---: | ---: | --- |
| Instructivo General de Titulación de Grado | 1 | 27 | Procesado y movido. |
| Guía Metodológica del Examen Complexivo | 1 | 12 | Procesado y movido. |
| Guía Metodológica del Proyecto Integrador | 1 | 14 | Procesado y movido. |
| **Total** | **3** | **53** | **3 de 3 correctos** |

![Registro del procesamiento](docs/evidencias/03-registro-procesamiento.png)

*Figura 3. Eventos reales del backend y variación del número de puntos.*

## 7. Recuperación documental y memoria

El backend usa los metadatos `source` almacenados en Qdrant para seleccionar el documento apropiado antes de generar la respuesta. Las consultas que citan un artículo o el Instructivo General se limitan al PDF institucional; las preguntas sobre Computación o proyecto integrador se dirigen a su guía correspondiente. En las comparaciones se recuperan fragmentos de ambas fuentes y cada bloque se entrega al modelo con la etiqueta `[FUENTE: nombre-del-archivo]`.

Para evitar que una búsqueda semántica omita un artículo solicitado expresamente, el backend detecta referencias como `Art. 31` o `Art. 41`, recupera los fragmentos del Instructivo y selecciona el que contiene literalmente ese encabezado. Esta estrategia corrigió durante la prueba la mezcla inicial entre una guía particular y la norma institucional.

La colección `chat-memory` tiene un propósito diferente. Cada mensaje se convierte en vector y se asocia con el identificador de su chat. `VectorStoreChatMemoryAdvisor` recupera hasta dos recuerdos semánticamente relacionados del mismo chat. El valor se ajustó para conservar el seguimiento conversacional sin superar el límite de contexto del servicio de Groq.

| Almacén | Información | Uso principal |
| --- | --- | --- |
| PostgreSQL | Historial completo y ordenado | Reconstruir la conversación en el frontend. |
| `spring-ai` | Fragmentos de los PDF | Recuperar normativa relacionada con la pregunta. |
| `chat-memory` | Mensajes vectorizados | Recordar información relevante dentro de cada chat. |

![Colecciones de Qdrant](docs/evidencias/04-qdrant-dashboard.png)

*Figura 4. Colecciones en estado verde después de la ingesta: 70 puntos documentales y 17 de memoria.*

## 8. API y frontend

El backend expone el siguiente contrato:

| Método | Ruta | Función |
| --- | --- | --- |
| `POST` | `/api/chats` | Crear un chat. |
| `GET` | `/api/chats` | Listar chats activos. |
| `GET` | `/api/chats/{chatId}` | Consultar un chat. |
| `PATCH` | `/api/chats/{chatId}` | Cambiar el título. |
| `DELETE` | `/api/chats/{chatId}` | Archivar el chat. |
| `GET` | `/api/chats/{chatId}/messages` | Recuperar el historial. |
| `POST` | `/api/chats/{chatId}/messages/stream` | Enviar una pregunta y recibir la respuesta por SSE. |

El streaming utiliza eventos `token`, `done` y `error`. Los fragmentos de respuesta se codifican en Base64 y el frontend los decodifica antes de actualizar el mensaje visible.

![Backend API operativo](docs/evidencias/05-backend-api.png)

*Figura 5. Respuesta verificada de la API y creación del chat académico de prueba.*

![Frontend inicial](docs/evidencias/06-frontend-chat-limpio.png)

*Figura 6. Interfaz con un chat académico limpio y sin datos personales.*

## 9. Prueba funcional ejecutada

La conversación final se realizó en el chat `#16`, titulado **Prueba RAG - Titulación UCE**, y validó:

1. Definición y finalidad del examen complexivo según el artículo 31.
2. Componentes teórico y práctico y límite general de ponderación.
3. Examen de gracia o recuperación según el artículo 41.
4. Metodología específica de la Carrera de Computación.
5. Diferencias entre examen complexivo y proyecto integrador.
6. Reconocimiento del alcance institucional y del alcance particular.
7. Una pregunta de seguimiento que compruebe memoria conversacional.

| Prueba | Resultado observado |
| --- | --- |
| Art. 31: definición y finalidad | Identificó la relación con el perfil de egreso y la aplicación efectiva de conocimientos para resolver problemas profesionales. |
| Componentes y ponderación | Reconoció componentes teórico y práctico, mínimo de 40 % para cada uno y suma total de 100 %. |
| Art. 41: examen de gracia | Conservó la nota de un componente cuando es igual o superior a 16/20, exigió rendir únicamente el componente pendiente y explicó la consecuencia de reprobar la recuperación. |
| Guía de Computación | La identificó como guía 2025-2026 y describió la prueba teórica, el caso práctico, el laboratorio y la rúbrica. |
| Examen frente a proyecto integrador | Diferenció una evaluación teórico-práctica puntual de un proceso con informe y defensa oral. |
| Alcance de las fuentes | Separó el Instructivo institucional, la guía de la Carrera de Computación y la guía de la Facultad de Ingeniería y Ciencias Aplicadas. |
| Memoria conversacional | Una pregunta que decía “con base en lo que acabas de explicarme” recuperó correctamente los dos documentos que debería consultar un estudiante de Computación. |

![Respuestas del artículo 31](docs/evidencias/07-conversacion-rag-articulos.png)

*Figura 7. Definición, finalidad, componentes y ponderación recuperados desde el Instructivo General.*

![Respuesta del artículo 41](docs/evidencias/07b-conversacion-rag-recuperacion.png)

*Figura 8. Reglas del examen de gracia o recuperación sin mezclar disposiciones del artículo 42.*

![Alcance y memoria conversacional](docs/evidencias/08-conversacion-rag-alcance-memoria.png)

*Figura 9. Advertencia de alcance y pregunta de seguimiento resuelta con memoria del chat.*

## 10. Persistencia e infraestructura

Los contenedores se mantuvieron activos durante la prueba:

- PostgreSQL 17 en el puerto local `55432`.
- Qdrant en los puertos locales `6333` y `6334`.

Antes de crear la conversación académica de prueba, PostgreSQL contenía nueve chats y veintiún mensajes históricos, incluidos registros archivados. No se eliminó información previa. La conversación final quedó persistida con catorce mensajes: siete del usuario y siete del asistente.

![Conversación persistida en PostgreSQL](docs/evidencias/09-postgresql-conversacion.png)

*Figura 10. Consulta real a PostgreSQL que confirma la persistencia completa del chat `#16`.*

![Infraestructura de datos](docs/evidencias/08-infraestructura-docker.png)

*Figura 11. Estado verificado de los servicios de datos y sus puertos.*

## 11. Pruebas técnicas

| Prueba | Resultado |
| --- | --- |
| Pruebas automatizadas del backend | Correctas. |
| Recuperación filtrada por archivo fuente | Correcta. |
| Recuperación literal de los artículos 31 y 41 | Correcta. |
| Conversación RAG mediante Groq | Correcta, 7 preguntas y 7 respuestas. |
| Persistencia del chat final en PostgreSQL | Correcta, 14 mensajes. |
| Construcción de URI de Camel con rutas Windows y espacios | Correcta. |
| Procesamiento exclusivo de PDF en la raíz de `back/ingesta` | Correcto. |
| Movimiento posterior a una ejecución exitosa | Correcto. |
| Permanencia del archivo cuando ocurre un error | Correcta. |
| Lint del frontend | Correcto. |
| Compilación TypeScript y build de Vite | Correctos. |
| Estado de `spring-ai` después de la ingesta | Verde, 70 puntos. |
| Movimiento automático de los PDF | Correcto, 3 de 3 archivos. |

## 12. Limitaciones

- La calidad de la respuesta depende de la calidad, actualidad y alcance de los PDF cargados.
- El sistema no sustituye la confirmación administrativa de requisitos y cronogramas.
- Los fragmentos recuperados no se muestran todavía como citas navegables en la interfaz.
- La ingesta actual no elimina versiones anteriores del mismo documento; volver a cargar un PDF puede duplicar fragmentos.
- La memoria semántica recupera mensajes relacionados, pero no genera resúmenes periódicos ni garantiza continuidad cronológica completa.
- Las guías específicas de Computación y de la Facultad no deben aplicarse automáticamente a otras carreras.

## 13. Conclusiones

- El pipeline documental procesó correctamente los tres PDF y almacenó 53 nuevos fragmentos.
- La separación entre `spring-ai` y `chat-memory` permite diferenciar conocimiento normativo y memoria conversacional.
- PostgreSQL actúa como fuente confiable del historial, mientras Qdrant resuelve la búsqueda semántica.
- La configuración `back/ingesta` → `back/procesados` facilita una operación observable y evita que el backend vigile toda la raíz del proyecto.
- El alcance de cada documento debe conservarse como parte esencial de la interpretación de las respuestas.
- El filtrado por metadatos y la búsqueda literal de artículos reducen la mezcla entre normativa institucional y guías particulares.
- La prueba funcional confirmó respuestas normativas, persistencia y memoria conversacional en un mismo flujo de usuario.

## 14. Puesta en marcha

### Servicios de datos

```powershell
cd back
docker compose up -d
```

### Backend

```powershell
$env:GROQ_API_KEY="tu_clave"
cd back
.\gradlew.bat bootRun
```

### Frontend

```powershell
cd front
pnpm install --frozen-lockfile
pnpm dev
```

El frontend se abre en `http://localhost:5173` y el backend escucha en `http://localhost:8090`.

## 15. Fuentes documentales

1. Universidad Central del Ecuador. *Instructivo General de Titulación de Grado*. Aprobado por el Honorable Consejo Universitario, 24 de octubre de 2023.
2. Universidad Central del Ecuador, Facultad de Ingeniería y Ciencias Aplicadas, Carrera de Computación. *Guía Metodológica del Examen Complexivo*, período 2025-2026.
3. Universidad Central del Ecuador, Facultad de Ingeniería y Ciencias Aplicadas. *Guía Metodológica de Titulación - Modalidad Proyecto Integrador*, 2024.
