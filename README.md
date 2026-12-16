# BlueCake

BlueCake es un ecommerce académico de postres preparados bajo pedido, desarrollado por tres integrantes como proyecto de clase y portafolio. Permite gestionar la venta, el inventario, la producción y la entrega a domicilio de postres en Cúcuta, Colombia.

## Estado del proyecto

**Implementación funcional integrada en `develop`; fase de pruebas y estabilización (Sprint 6).**

Al 16 de diciembre de 2026, los sprints de implementación S1–S5 cuentan con sus 37 Issues cerrados: 32 historias de usuario y 5 tareas técnicas. Quedan las 10 tareas de S6 y S7 (pruebas, correcciones de integración, documentación de instalación, validación de despliegue, preparación de datos y demostración).

El backend y el frontend son ejecutables. La implementación de las funcionalidades no implica que se hayan superado todas las pruebas de aceptación: la validación integral y la entrega final siguen pendientes.

Consulta el [estado de los Issues](https://github.com/AlmX4/BlueCake/issues) y la [planificación de sprints](docs/13-sprint-planning.md).

## Funcionalidades

| Cliente | Administrador |
| --- | --- |
| Registro, inicio de sesión, perfil y direcciones | Consulta de clientes registrados |
| Catálogo, búsqueda, variantes y disponibilidad | Gestión de categorías, productos y variantes |
| Carrito persistente y generación de pedidos | Gestión de ingredientes, recetas, existencias y movimientos de inventario |
| Pagos simulados, reintentos e historial de pagos | Consulta de pedidos y pagos |
| Historial y cancelación de pedidos antes de la preparación | Gestión de preparación, despacho, entrega y cancelación de pedidos |
| Selección de dirección y fecha de entrega | Indicadores de ventas y ranking de productos más vendidos |

La entrega se realiza en Cúcuta con una tarifa fija de $5.000 COP y una anticipación mínima de 48 horas. Los pagos son simulados; no se integra una pasarela real.

## Tecnologías y arquitectura

- Java 21, Spring Boot 3.4.5 y Maven.
- Spring Web (API REST), Spring Beans, Spring Data JPA / Hibernate, DTO y Bean Validation.
- MySQL 8.0.16 o superior.
- Spring Security, JWT (JJWT 0.12.6), BCrypt y autorización por rol y propiedad.
- OpenAPI / Swagger UI (springdoc 2.8.6).
- HTML5, CSS3 y JavaScript nativo con módulos ES y Fetch.
- JUnit, Mockito y pruebas de integración con Spring Boot.

Arquitectura monolítica por capas. Apache Tomcat integrado sirve el frontend y la API REST en el mismo origen HTTP: no se necesita un servidor frontend separado, Live Server, Node.js ni instalar Tomcat externamente. MySQL se ejecuta de forma independiente.

```text
BlueCake/
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/bluecake/      # controller, service, repository, entity, dto,
│       │   │                         # security, config, exception y enums
│       │   └── resources/
│       │       ├── application.properties
│       │       ├── application-local.properties.example
│       │       └── static/           # Tienda, panel admin, CSS, JS y recursos
│       └── test/                     # Pruebas unitarias e integración
├── database/
│   ├── schema.sql
│   └── seed.sql
└── docs/
```

## Instalación y ejecución local

### 1. Requisitos

- JDK 21 (configurar también como SDK y JRE de ejecución en IntelliJ IDEA).
- Maven disponible en la terminal o mediante el IDE.
- Instancia MySQL 8.0.16+ en funcionamiento; puerto predeterminado 3306.
- Git y un navegador.

Clonar el repositorio y utilizar la rama de integración:

```bash
git clone https://github.com/AlmX4/BlueCake.git
cd BlueCake
git switch develop
```

### 2. Preparar MySQL

Ejecutar [schema.sql](database/schema.sql) y después [seed.sql](database/seed.sql) en una base nueva. El esquema crea la base `bluecake` y sus 14 tablas; el seed incluye usuarios ficticios, catálogo, variantes, ingredientes, recetas y existencias iniciales.

Desde el cliente MySQL, con una cuenta que tenga los permisos necesarios:

```bash
mysql -h 127.0.0.1 -P 3306 -u USUARIO_MYSQL -p < database/schema.sql
mysql -h 127.0.0.1 -P 3306 -u USUARIO_MYSQL -p < database/seed.sql
```

También se pueden ejecutar los scripts desde el IDE o un cliente gráfico. No volver a ejecutarlos sobre una base ya inicializada: no son migraciones ni scripts idempotentes. Hibernate está configurado con `ddl-auto=none`; los datos se conservan entre reinicios de Spring Boot.

### 3. Configuración local y JWT

Copiar la plantilla [application-local.properties.example](backend/src/main/resources/application-local.properties.example) como `backend/src/main/resources/application-local.properties`. Completar los datos según la instalación de cada integrante:

```properties
server.port=8080
spring.datasource.url=jdbc:mysql://localhost:3306/bluecake?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=America/Bogota
spring.datasource.username=USUARIO_MYSQL
spring.datasource.password=CONTRASENA_MYSQL
app.jwt.secret=REEMPLAZAR_CON_CLAVE_GENERADA
app.jwt.expiration-ms=86400000
```

Generar una clave aleatoria de uso local, por ejemplo:

```bash
openssl rand -hex 32
```

Pegar el resultado en `app.jwt.secret` (mínimo 32 bytes UTF-8; la instrucción genera 64 caracteres hexadecimales). La clave JWT no es la contraseña de MySQL ni la de un usuario de la tienda.

El archivo local está excluido por Git. **No subir credenciales ni claves reales al repositorio.** Como alternativa a la configuración local, se pueden utilizar las variables `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `JWT_EXPIRATION_MS` y `SERVER_PORT` definidas en el archivo principal.

### 4. Iniciar BlueCake

En IntelliJ IDEA, abrir o importar `backend/pom.xml` como proyecto Maven, esperar la descarga de dependencias y ejecutar `com.bluecake.BlueCakeApplication`.

Desde la terminal:

```bash
cd backend
mvn clean compile
mvn spring-boot:run
```

Con la aplicación iniciada y el puerto predeterminado:

| Vista | URL |
| --- | --- |
| Tienda | http://localhost:8080/ |
| Registro | http://localhost:8080/pages/register.html |
| Inicio de sesión | http://localhost:8080/pages/login.html |
| Panel administrativo | http://localhost:8080/admin/index.html |
| Swagger UI | http://localhost:8080/swagger-ui/index.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |

Si IntelliJ muestra errores en clases que compilan correctamente con Maven, recargar el proyecto Maven y, si persisten, reconstruir los índices con **Invalidate Caches / Restart**. Si el arranque falla por una clave JWT ausente o demasiado corta, revisar el archivo de configuración local.

### 5. Cuentas de prueba

El seed incluye estas cuentas exclusivamente para desarrollo local:

| Rol | Correo | Contraseña |
| --- | --- | --- |
| ADMIN | admin@bluecake.local | `Admin123!` |
| CLIENT | laura.torres@example.com | `Client123!` |

También se pueden registrar clientes nuevos desde la tienda; sus datos quedarán almacenados en MySQL. Usar cuentas y datos ficticios, no credenciales personales.

## Pruebas

El repositorio incluye pruebas de controladores, servicios, seguridad y de integración. Desde `backend/`:

```bash
mvn clean test
```

Las pruebas de integración necesitan MySQL con el esquema inicializado y credenciales válidas. Se recomienda usar una base separada de los datos de demostración: las pruebas crean, modifican y eliminan registros. Para una base de pruebas ya preparada con las mismas tablas, puede indicarse su URL mediante `-Dspring.datasource.url`. Los informes Maven se generan en `backend/target/surefire-reports/`.

La fase S6 incluye pruebas manuales en navegador y Swagger, comprobaciones en MySQL, revisión responsive y de seguridad, validación de transacciones e inventario, ciclo completo de pedidos, consistencia de reportes y corrección de regresiones. El resultado de cada prueba debe documentarse antes de cerrar los Issues correspondientes.

## Documentación de diseño (v1.4)

- [Visión y alcance](docs/01-vision-and-scope.md)
- [Requisitos funcionales](docs/02-functional-requirements.md)
- [Requisitos no funcionales](docs/03-non-functional-requirements.md)
- [Reglas de negocio](docs/04-business-rules.md)
- [Historias de usuario](docs/05-user-stories.md)
- [Trazabilidad](docs/06-traceability-matrix.md)
- [Restricciones técnicas](docs/07-technical-constraints.md)
- [Modelo de dominio v1.1](docs/08-domain-model.md)
- [Diseño de base de datos y diccionario](docs/09-database-design.md)
- [Esquema SQL](database/schema.sql) · [Datos iniciales](database/seed.sql)
- [UML](docs/diagrams/class-diagram.png) · [MER](docs/diagrams/database-diagram.png)
- [Arquitectura de software v1.1](docs/10-software-architecture.md) · [Diagrama](docs/diagrams/architecture.png)
- [Contratos API REST y DTO](docs/11-api-contracts.md)
- [Diseño formal del frontend v1.0](docs/12-frontend-design.md)
- [Planificación y backlog](docs/13-sprint-planning.md)

## Equipo y colaboración

- [@AlmX4](https://github.com/AlmX4)
- [@julio7879](https://github.com/julio7879)
- [@Sofi11017](https://github.com/Sofi11017)

La rama `develop` integra el trabajo y `main` está reservada para la entrega final. Cada tarea se realiza desde una rama `develop-{numeroIssue}-{tarea}`, con Pull Request hacia `develop` y revisión por otro integrante.

Consultar [CONTRIBUTING.md](CONTRIBUTING.md), [AGENTS.md](AGENTS.md) y el [backlog de Issues](https://github.com/AlmX4/BlueCake/issues).
