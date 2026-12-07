# Instrucciones para asistentes de código

Leer README.md, CONTRIBUTING.md y docs/ antes de trabajar. La documentación v1.4 es la referencia funcional; no cambiar alcance ni reglas sin autorización del equipo.

- Proyecto académico de tres personas. Usar soluciones sencillas que puedan explicar en clase.
- Monorepo: backend/ como único proyecto Maven; frontend en backend/src/main/resources/static/ servido por Tomcat integrado; arquitectura monolítica por capas: controller, service, repository, entity, dto, security, config, exception, enums.
- Java 21, Spring Boot, Maven, Spring Beans, JPA/Hibernate, MySQL, REST, DTO con conversiones manuales, excepciones, OpenAPI/Swagger, Security JWT, CORS, Tomcat.
- Frontend HTML/CSS/JS nativo con fetch a /api en contexto raíz (centralizar base si hay context path). No servidor frontend separado ni CORS permisivo; API y estáticos comparten origen. Respetar docs/11-api-contracts.md y docs/12-frontend-design.md: MPA, módulos ES, CSS compartido, JWT en sessionStorage, cliente HTTP común, autorización real en backend. No React, Vue, Angular, Docker, Flyway, Liquibase, MapStruct, Redis, microservicios ni infraestructura avanzada.
- Validar permisos y propiedad de recursos en backend. No exponer hashes ni secretos. Usar BigDecimal para dinero, Double para ingredientes e Integer para unidades de postres. Normalizar cantidades Double según docs/08-domain-model.md; no comparar resultados de punto flotante sin normalización. Category no tiene active; solo eliminar si no tiene productos.
- Mantener coherencia entre pedidos, pagos e inventario; respetar transiciones y evitar descuentos duplicados.
- Trabajar solo sobre el Issue asignado y su rama develop-{numeroIssue}-{tarea}. PR hacia develop. No hacer merge a main.
- No implementar código antes de que el equipo apruebe el diseño técnico. Java 21 aprobado; demás versiones pendientes de acuerdo con el profesor. Seguir docs/13-sprint-planning.md.
