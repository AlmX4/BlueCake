# BlueCake

Ecommerce académico de postres preparados bajo pedido, desarrollado por tres integrantes como proyecto de clase y portafolio.

## Tecnologías
Java 21, Spring Boot, Maven, Spring Data JPA, MySQL, API REST, DTO, Spring Security JWT, CORS, OpenAPI/Swagger, HTML, CSS, JavaScript nativo y Apache Tomcat.

## Documentación v1.4
- [Visión y alcance](docs/01-vision-and-scope.md)
- [Requisitos funcionales](docs/02-functional-requirements.md)
- [Requisitos no funcionales](docs/03-non-functional-requirements.md)
- [Reglas de negocio](docs/04-business-rules.md)
- [Historias de usuario](docs/05-user-stories.md)
- [Trazabilidad](docs/06-traceability-matrix.md)
- [Restricciones técnicas](docs/07-technical-constraints.md)
- [Modelo de dominio v1.1](docs/08-domain-model.md)
- [Diseño de base de datos y diccionario](docs/09-database-design.md)
- [Esquema SQL](database/schema.sql)
- [UML](docs/diagrams/class-diagram.png) · [MER](docs/diagrams/database-diagram.png)

- [Arquitectura de software v1.1](docs/10-software-architecture.md) · [Diagrama PNG](docs/diagrams/architecture.png)
- [Contratos API REST y DTO](docs/11-api-contracts.md)
- [Diseño formal del frontend v1.0](docs/12-frontend-design.md)
- [Planificación y backlog](docs/13-sprint-planning.md)

## Estado
Sprint 0: requisitos, dominio, base de datos, arquitectura integrada, contratos REST/DTO y diseño frontend aprobados. Planificación aprobada y 47 Issues creados y asignados; Sprint 0 documental completado. Configuración de GitHub Projects, versiones de dependencias y arranque de S1 pendientes.

[Backlog de Issues](https://github.com/AlmX4/BlueCake/issues) No existe aún código Java de la aplicación.

## Organización y ejecución prevista
Proyecto Maven en backend/, abrirlo en IntelliJ IDEA una vez generado pom.xml. Frontend HTML/CSS/JS en backend/src/main/resources/static/ (index.html futuro); Tomcat integrado sirve páginas y /api en el mismo origen (normalmente localhost:8080). MySQL independiente (3306). Sin Live Server ni puerto frontend separado. La carpeta backend todavía es un esqueleto, no ejecutable.

## Colaboración
Consultar [CONTRIBUTING.md](CONTRIBUTING.md) y [AGENTS.md](AGENTS.md). La rama develop integra el trabajo; main queda reservada para la entrega final.
