# AINNOVAQ: metrado y presupuesto con IA

Prototipo de un sistema web que lee los planos en DXF, identifica sus elementos con un modelo de IA, calcula el metrado y arma el presupuesto, con exportación a Excel y PDF.

## Estructura

| Carpeta | Contenido |
|---|---|
| `frontend/` | Interfaz web (Next.js, TypeScript, Tailwind CSS, shadcn/ui) |
| `backend/` | API y lógica de negocio (Java 17, Spring Boot, Spring Modulith, JPA, Flyway, PostgreSQL) |
| `ai-service/` | Servicio de IA (Python 3.11, FastAPI, ezdxf, LightGBM). En `notebooks/` están los cuadernos del entrenamiento, ya ejecutados |
| `infra/` | Docker Compose local y despliegue en AWS (CloudFormation) |

## Levantarlo en local

Hace falta Docker.

```bash
cp infra/.env.example infra/.env   # cambiar las contraseñas y JWT_SECRET
docker compose -f infra/docker-compose.yml --env-file infra/.env up --build
```

- Interfaz: http://localhost:3000
- Usuario inicial: el `ADMIN_EMAIL` y el `ADMIN_PASSWORD` de `infra/.env`

## Pruebas

```bash
cd backend && ./mvnw test                                   # necesita Docker (Testcontainers)
cd ai-service && pip install -r requirements-dev.txt && pytest
cd frontend && npm ci && npx tsc --noEmit && npm run lint
```
