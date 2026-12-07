# Restricciones técnicas — v1.3

- RT-001: Backend Java y Spring Boot.
- RT-002: Maven para dependencias.
- RT-003: Spring Beans e inyección de dependencias.
- RT-004: Spring Data JPA e Hibernate.
- RT-005: MySQL.
- RT-006: API REST.
- RT-007: DTO de entrada y salida con conversión manual.
- RT-008: Excepciones según mecanismos vistos en clase.
- RT-009: OpenAPI/Swagger.
- RT-010: Spring Security y JWT.
- RT-011: CORS para frontend.
- RT-012: HTML, CSS y JavaScript nativo.
- RT-013: Consumo de API con fetch.
- RT-014: Despliegue Apache Tomcat.
- RT-015: Monorepo frontend/backend.
- RT-016: No introducir tecnologías fuera del temario autorizado.

## Arquitectura
Monolito por capas: controller, service, repository, entity, dto, security, exception, config, enums. DTO manuales; BigDecimal para dinero (DECIMAL(12,2)), Double para ingredientes (DOUBLE), Integer para unidades de postres (INT). Normalización y validación de cantidades según modelo de dominio. frontend/ separado de backend/ dentro del monorepo. Versiones exactas y empaquetado Tomcat según clase.

## Exclusiones
Docker, Kubernetes, Flyway, Liquibase, MapStruct, microservicios, arquitectura hexagonal, React/Angular/Vue, Redis, RabbitMQ/Kafka, pagos reales y mensajería externa. JUnit/Mockito no obligatorios mientras no se estudien. No publicar endpoints administrativos sin seguridad.
