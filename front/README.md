# Frontend de RAG Assistant

Interfaz de chat desarrollada con React, TypeScript, Vite y assistant-ui. Consulta el [README principal](../README.md) para iniciar el sistema completo y la [documentación del frontend](docs/frontend.md) para conocer su estructura y contrato con la API.

## Desarrollo

```bash
pnpm install --frozen-lockfile
pnpm dev
```

La aplicación se abre en `http://localhost:5173` y redirige `/api` a `http://localhost:8090`.

## Comandos

```bash
pnpm lint       # analiza el código
pnpm build      # comprueba TypeScript y genera dist/
pnpm preview    # sirve localmente el build de producción
```

Para usar un backend en otro origen, define `VITE_API_BASE_URL` antes de compilar o iniciar Vite.

