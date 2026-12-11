# 0001. Estructura del repositorio y herramientas

- **Estado:** aceptada
- **Fecha:** 11 de diciembre de 2026

## Contexto

CFinance combina Java, Python y TypeScript. Una sola persona lo desarrolla y debe poder arrancarlo en local con `docker compose up`.

## Decisión

- Un único repositorio con `backend/`, `collector/`, `frontend/` y `docs/`.
- Java 21 (LTS) como versión mínima y Maven con wrapper (`./mvnw`) para el backend. Spring Boot 4.2.0, generado con Spring Initializr el 11 de diciembre de 2026 (Maven 3.10.3 en el wrapper). Se añaden springdoc y el resto de dependencias cuando haga falta, comprobando entonces que su versión sea compatible con Spring Boot 4.
- PostgreSQL 17 en Docker Compose, con un volumen con nombre. El puerto solo se publica en `127.0.0.1`.
- Python 3.11 o superior para el recolector, con `pyproject.toml` y pruebas con pytest.
- Node 22 (LTS) en integración continua; Vite, React y TypeScript en el front.
- Finales de línea LF en todo el repositorio (`.gitattributes`), también en Windows.

## Consecuencias

- Con Maven wrapper no hace falta instalar Maven, solo un JDK 21 o superior accesible desde `JAVA_HOME`.
- La integración continua de GitHub Actions ejecuta tres trabajos independientes (backend, front y recolector) y no usa tareas programadas.
