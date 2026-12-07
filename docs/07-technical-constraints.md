# Restricciones técnicas — v1.4

- RT-001: Backend Java 21 y Spring Boot.
- RT-002: Maven para dependencias.
- RT-003: Spring Beans e inyección de dependencias.
- RT-004: Spring Data JPA e Hibernate.
- RT-005: MySQL.
- RT-006: API REST.
- RT-007: DTO de entrada y salida con conversión manual.
- RT-008: Excepciones según mecanismos vistos en clase.
- RT-009: OpenAPI/Swagger.
- RT-010: Spring Security y JWT.
- RT-011: Mismo origen HTTP; CORS solo si se autoriza un origen externo, sin comodines permisivos.
- RT-012: HTML, CSS y JavaScript nativo.
- RT-013: Consumo de API con fetch.
- RT-014: Spring Boot con Apache Tomcat integrado; un servidor web para recursos estáticos y API.
- RT-015: Monorepo con un único proyecto Maven en backend/ y frontend bajo src/main/resources/static/. IDE IntelliJ IDEA.
- RT-016: No introducir tecnologías fuera del temario autorizado.

## Arquitectura
Monolito por capas: controller, service, repository, entity, dto, security, exception, config, enums. DTO manuales; BigDecimal para dinero (DECIMAL(12,2)), Double para ingredientes (DOUBLE), Integer para unidades de postres (INT). Normalización y validación de cantidades según modelo de dominio. Frontend y backend separados lógicamente, integrados en un único artefacto; rutas fetch del mismo origen. Java 21 aprobado; demás versiones exactas y empaquetado Tomcat según clase.

## Exclusiones
Docker, Kubernetes, Flyway, Liquibase, MapStruct, microservicios, arquitectura hexagonal, React/Angular/Vue, Redis, RabbitMQ/Kafka, pagos reales y mensajería externa. JUnit/Mockito no obligatorios mientras no se estudien. No publicar endpoints administrativos sin seguridad.
