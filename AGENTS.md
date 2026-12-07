# Instrucciones para asistentes de código

Leer README.md, CONTRIBUTING.md y docs/ antes de trabajar. La documentación v1.2 es la referencia funcional; no cambiar alcance ni reglas sin autorización del equipo.

- Proyecto académico de tres personas. Usar soluciones sencillas que puedan explicar en clase.
- Monorepo: backend/ y frontend/; arquitectura monolítica por capas: controller, service, repository, entity, dto, security, config, exception, enums.
- Java, Spring Boot, Maven, Spring Beans, JPA/Hibernate, MySQL, REST, DTO con conversiones manuales, excepciones, OpenAPI/Swagger, Security JWT, CORS, Tomcat.
- Frontend HTML/CSS/JS nativo con fetch. No React, Vue, Angular, Docker, Flyway, Liquibase, MapStruct, Redis, microservicios ni infraestructura avanzada.
- Validar permisos y propiedad de recursos en backend. No exponer hashes ni secretos. Usar BigDecimal para dinero.
- Mantener coherencia entre pedidos, pagos e inventario; respetar transiciones y evitar descuentos duplicados.
- Trabajar solo sobre el Issue asignado y su rama develop-{numeroIssue}-{tarea}. PR hacia develop. No hacer merge a main.
- No implementar código antes de que el equipo apruebe el diseño técnico. Versiones exactas pendientes de acuerdo con el profesor.
