# Arquitectura de software — v1.0

Estado: aprobada. Referencias: requisitos v1.3, modelo de dominio v1.1 y diseño de base de datos v1.0. Sprint 0.

## 1. Estilo y alcance

BlueCake adopta una arquitectura monolítica por capas y comunicación cliente-servidor mediante API REST (HTTP/JSON). Un backend Spring Boot centraliza los nueve módulos funcionales y accede a una única base MySQL. El frontend HTML, CSS y JavaScript nativo es independiente del backend y consume la API mediante fetch. No accede directamente a MySQL.

Tecnologías: Java, Maven, Spring Web, Spring Data JPA/Hibernate, MySQL Driver, Spring Security/JWT, BCrypt, CORS, DTO con mapeo manual, OpenAPI/Swagger y Apache Tomcat. Spring Validation se contempla según el temario. No se incorporan microservicios, arquitectura hexagonal, frameworks frontend, Docker, migraciones, Lombok ni infraestructura distribuida.

## 2. Diagrama

Formato aprobado: exclusivamente PNG para el diagrama de arquitectura. Ubicación prevista: docs/diagrams/architecture.png. No se almacenarán variantes SVG ni Draw.io de este diagrama. Los diagramas UML y MER conservan su organización independiente.

## 3. Capas y responsabilidades

| Componente | Responsabilidad |
|---|---|
| Frontend | Interfaces responsive de cliente y administrador, formularios, validaciones básicas, consumo REST, gestión del token y mensajes. No decide permisos, precios, inventario ni transiciones. |
| Controller | Recibir solicitudes, DTO y parámetros, invocar servicios y devolver HTTP/JSON; documentar endpoints con OpenAPI. |
| Service | Reglas de negocio, validaciones, autorización por propietario, cálculos, coordinación de repositorios, conversiones DTO y transacciones. |
| Repository | Interfaces JpaRepository y consultas JPA; no contiene reglas de negocio. |
| MySQL | Persistencia de las 14 tablas y restricciones de schema.sql; sin procedimientos, triggers ni índices adicionales. |

Paquetes auxiliares: entity (14 entidades), enums (7 enumeraciones), dto (solicitudes y respuestas), security (JWT, autenticación/autorización), exception (errores), config (beans, CORS y OpenAPI). No son componentes de despliegue independientes.

Dependencias: Controller → Service → Repository → persistencia. Service puede usar otros servicios sin ciclos, entidades y DTO; Repository usa entidades. No Controller → Repository, Repository → Service ni Entity → Controller. Inyección mediante constructores. No serializar entidades directamente; nunca exponer hashes, contraseñas o secretos.

Servicios candidatos: UserService, AuthService, CategoryService, ProductService, ProductVariantService, RecipeService, InventoryService, CartService, OrderService, PaymentService, AddressService y ReportService. Nombres y métodos se concretan en contratos REST.

## 4. Seguridad

Registro público asigna CLIENT. Login verifica correo/contraseña mediante BCrypt y genera JWT firmado con expiración. Solicitudes protegidas: Authorization: Bearer <token>. Spring Security valida firma, vigencia y rol; Service verifica propiedad de pedidos, direcciones y demás recursos. Catálogo público; CLIENT gestiona compra y perfil propios; ADMIN gestiona catálogo, ingredientes, recetas, inventario, producción, pedidos y reportes. No almacenar tarjetas ni datos de pago reales.

CORS restringido a orígenes autorizados; secretos y credenciales fuera de GitHub; HTTPS en despliegue público. Logout elimina token local; no implica revocación en servidor. Duración, biblioteca JWT y almacenamiento de token pendientes de definir. Sin refresh tokens inicialmente.

## 5. Errores

Manejo centralizado mediante RestControllerAdvice y ExceptionHandler. Los errores de filtros de seguridad se manejan con mecanismos de Spring Security. Formato JSON propuesto: status numérico y message descriptivo.

| HTTP | Uso |
|---|---|
| 400 | Solicitud o datos inválidos |
| 401 | Credenciales/token inválidos o expirados |
| 403 | Acceso no autorizado |
| 404 | Recurso inexistente |
| 409 | Conflicto de negocio, duplicidad, stock o transición inválida |
| 500 | Fallo interno inesperado sin exponer detalles sensibles |

Excepciones candidatas: BadRequestException, ResourceNotFoundException y ConflictException. No jerarquías extensas.

## 6. Transacciones y concurrencia

Operaciones atómicas en Service mediante Transactional: registro User+Cart; movimiento manual de ingrediente y stock; creación Order+OrderItem; confirmación (pedido, pago, stock, movimientos, carrito); cancelación confirmada (pedido, reembolso y restitución); READY y SHIPPED (pedido, stock terminado y movimientos).

OrderService coordina confirmaciones y cancelaciones y evita dependencias circulares. Confirmar: validar propiedad, PENDING, fecha de entrega mínima 48 h, disponibilidad acumulada; descontar ingredientes, registrar movimientos y pago aprobado, cambiar estado y vaciar carrito en una sola transacción. Rechazo conserva PENDING sin alterar stock. Cancelar CONFIRMED restituye cantidades originales y cambia pago a REFUNDED. Los errores deben provocar rollback.

La transacción sola no garantiza ausencia de carreras. Se requiere mecanismo concurrente JPA compatible con el temario para impedir dos PENDING, pagos/descuentos duplicados y stock negativo; bloqueo pesimista como propuesta pendiente de aprobación. No infraestructura externa. Normalización de Double según dominio; dinero BigDecimal y postres Integer.

## 7. Organización objetivo

Monorepo: backend/ (pom.xml, src/main/java/com/bluecake/{config,controller,dto,entity,enums,exception,repository,security,service}, resources/application.properties, src/test), frontend/ (index.html, pages/, admin/, css/, js/, assets/), database/ (schema.sql, seed.sql pendiente), docs/ y docs/diagrams/. Es una estructura objetivo; no implica código implementado.

## 8. Despliegue

Desarrollo local: servidor estático frontend (ejemplo puerto 5500), backend Spring Boot (8080), MySQL (3306). Puertos ilustrativos. Cada integrante utiliza el esquema común y datos iniciales cuando estén preparados. Despliegue final Tomcat según clase; WAR si se usa Tomcat externo. Versiones de Java, Spring Boot, Hibernate, MySQL, Tomcat y dependencias por acordar. No desplegar endpoints administrativos desprotegidos.

## 9. Calidad

Mantenibilidad: separación por capas y convenciones comunes. Seguridad: JWT, BCrypt, autorización y secretos fuera del repo. Integridad: transacciones, restricciones SQL y validaciones. Interoperabilidad: REST/JSON. Usabilidad: interfaces responsive diferenciadas. Portabilidad: Java/Maven/Tomcat. Testabilidad: servicios separados y pruebas funcionales manuales. Rendimiento: consultas sencillas, sin optimización prematura. Sin alta disponibilidad ni escalamiento distribuido.

## 10. Decisiones arquitectónicas aprobadas

- DA-001 Monolito por capas.
- DA-002 Frontend y backend separados por API REST.
- DA-003 Controladores sin acceso directo a repositorios.
- DA-004 Reglas de negocio en Service.
- DA-005 Spring Data JPA.
- DA-006 DTO y conversiones manuales.
- DA-007 JWT y BCrypt.
- DA-008 Manejo centralizado de excepciones.
- DA-009 Transacciones en Service.
- DA-010 Inyección mediante constructores.
- DA-011 Monorepo.
- DA-012 Tomcat.
- DA-013 Tecnologías limitadas a alcance académico.
- DA-014 OrderService coordina confirmaciones y cancelaciones.

Pendientes: versiones, JWT, concurrencia, detalles de despliegue, contratos REST/DTO, diseño frontend y planificación de sprints. No implementar código Java aún.
