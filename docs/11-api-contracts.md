# Contratos API REST y DTO — v1.0

Aprobado. Referencias: requisitos v1.3 (ajuste de despliegue v1.4), dominio v1.1, arquitectura v1.1. No constituye código implementado. 57 endpoints, 13 controladores, 43 DTO (incluido ErrorResponseDTO) y nueve módulos.

## Convenciones

Base /api dentro del contexto de la aplicación. Frontend estático servido por el mismo Tomcat integrado; desde contexto raíz fetch("/api/products"), sin servidor frontend ni CORS necesario. Si el despliegue tiene context path, centralizar la base incluyendo dicho contexto. JSON en solicitudes/respuestas; nombres camelCase y enums en mayúsculas; fechas LocalDateTime ISO 8601 sin offset, interpretadas en America/Bogota. Filtros LocalDate YYYY-MM-DD, inclusivos por día (límite superior exclusivo al comienzo del día siguiente). Authorization: Bearer <token> para API protegida. PUBLIC = público, AUTH = CLIENT o ADMIN, CLIENT = propietario de recursos propios, ADMIN = administración. IDs Long positivos. Rutas de las tablas omiten el prefijo /api. Listados devuelven arrays JSON (vacíos si no hay resultados); sin paginación inicial. Campos de solicitud obligatorios salvo indicación; validar longitudes y tipos del dominio. Cuerpos ausentes cuando se indica —. Respuestas directas sin envoltorio general. Los DTO se mapean manualmente.

HTTP: 200 consulta/actualización; 201 creación o intento de pago registrado; 204 eliminación sin cuerpo; 400 entrada inválida; 401 autenticación inválida/ausente; 403 permisos/propiedad insuficientes; 404 recurso inexistente; 409 conflicto de negocio (duplicidad, inventario insuficiente, estado incompatible, carrito bloqueado, fecha de entrega vencida); 500 error interno sin detalles sensibles. ErrorResponseDTO: status Integer, message String. Ejemplo {"status":409,"message":"Ingredientes insuficientes"}. Para 401/403 usar mecanismos de Spring Security; restantes mediante manejo centralizado de excepciones. Los errores de tipos, enums, fechas y validación se normalizan a 400. Nunca exponer hash, contraseña ni secretos.

## MOD-01 — Usuarios y autenticación (RF-001–008; HU-001–005)

Controladores AuthController y UserController; servicios AuthService y UserService.

| Método | Ruta | Acceso | RequestDTO | ResponseDTO / HTTP |
|---|---|---|---|---|
| POST | /auth/register | PUBLIC | RegisterRequestDTO | UserResponseDTO / 201 |
| POST | /auth/login | PUBLIC | LoginRequestDTO | LoginResponseDTO / 200 |
| GET | /users/me | AUTH | — | UserResponseDTO / 200 |
| PUT | /users/me | AUTH | UpdateProfileRequestDTO | UserResponseDTO / 200 |
| GET | /admin/users | ADMIN | — | List<UserResponseDTO> / 200 |

- RegisterRequestDTO: firstName String(60), lastName String(60), email String(150), password String (mín. 8; respetar límite BCrypt de 72 bytes), phone String(20).
- LoginRequestDTO: email String, password String.
- LoginResponseDTO: token String, user UserResponseDTO.
- UpdateProfileRequestDTO: firstName String(60), lastName String(60), email String(150), phone String(20).
- UserResponseDTO: id Long, firstName String, lastName String, email String, phone String, role Role.

Normalizar correo y verificar unicidad; registro asigna CLIENT y crea Cart en transacción. ADMIN inicial por carga de datos. GET /admin/users lista solo clientes. No aceptar rol, hash, id de propietario ni contraseña en perfil. Logout elimina token del frontend (RF-004), sin endpoint ni revocación. Login incorrecto 401; correo duplicado 409.

Ejemplo registro: {"firstName":"Laura","lastName":"Torres","email":"laura@example.com","password":"Ejemplo123","phone":"3001234567"}.
Ejemplo login: {"email":"laura@example.com","password":"Ejemplo123"}.
Respuesta: {"token":"JWT_ILUSTRATIVO","user":{"id":1,"firstName":"Laura","lastName":"Torres","email":"laura@example.com","phone":"3001234567","role":"CLIENT"}}.

## MOD-02 — Catálogo (RF-009–017, 026; HU-006–010)

CategoryController/CategoryService, ProductController/ProductService, ProductVariantController/ProductVariantService.

| Método | Ruta | Acceso | RequestDTO | ResponseDTO / HTTP |
|---|---|---|---|---|
| GET | /categories | PUBLIC | — | List<CategoryResponseDTO> / 200 |
| GET | /admin/categories/{id} | ADMIN | — | CategoryResponseDTO / 200 |
| POST | /admin/categories | ADMIN | CategoryRequestDTO | CategoryResponseDTO / 201 |
| PUT | /admin/categories/{id} | ADMIN | CategoryRequestDTO | CategoryResponseDTO / 200 |
| DELETE | /admin/categories/{id} | ADMIN | — | — / 204 |
| GET | /products | PUBLIC | — | List<ProductSummaryResponseDTO> / 200 |
| GET | /products/{id} | PUBLIC | — | ProductDetailResponseDTO / 200 |
| GET | /admin/products | ADMIN | — | List<ProductResponseDTO> / 200 |
| GET | /admin/products/{id} | ADMIN | — | ProductResponseDTO / 200 |
| POST | /admin/products | ADMIN | ProductRequestDTO | ProductResponseDTO / 201 |
| PUT | /admin/products/{id} | ADMIN | ProductRequestDTO | ProductResponseDTO / 200 |
| PATCH | /admin/products/{id}/status | ADMIN | ActiveStatusRequestDTO | ProductResponseDTO / 200 |
| GET | /admin/products/{productId}/variants | ADMIN | — | List<VariantResponseDTO> / 200 |
| POST | /admin/products/{productId}/variants | ADMIN | VariantRequestDTO | VariantResponseDTO / 201 |
| PUT | /admin/variants/{id} | ADMIN | VariantRequestDTO | VariantResponseDTO / 200 |
| PATCH | /admin/variants/{id}/status | ADMIN | ActiveStatusRequestDTO | VariantResponseDTO / 200 |

- CategoryRequestDTO: name String(100), description String(255) opcional.
- CategoryResponseDTO: id Long, name String, description String opcional.
- ProductRequestDTO: categoryId Long, name String(120), description String(1000), imageUrl String(2048) URL HTTP/HTTPS válida.
- ProductResponseDTO: id Long, categoryId Long, categoryName String, name String, description String, imageUrl String, active Boolean.
- ProductDetailResponseDTO: mismos campos ProductResponseDTO + variants List<VariantResponseDTO>; sin herencia obligatoria.
- ProductSummaryResponseDTO: id Long, name String, categoryId Long, categoryName String, imageUrl String, minPrice BigDecimal nullable, available Boolean.
- VariantRequestDTO: size String(60), flavor String(80), price BigDecimal positivo hasta 2 decimales.
- VariantResponseDTO: id Long, productId Long, size String, flavor String, price BigDecimal, active Boolean, available Boolean, availableQuantity Integer.
- ActiveStatusRequestDTO: active Boolean obligatorio.

GET /products filtros opcionales categoryId Long, name String (búsqueda parcial). Solo productos activos y variantes activas en vista pública; agotados visibles como no disponibles. minPrice menor precio de variantes activas con receta válida, aunque no tengan stock; null si ninguna. availableQuantity = capacidad individual según receta y existencias, cero si no es comercializable; no implica reserva ni límite diario. Administrador ve inactivos. Categorías sin active; eliminar solo sin productos asociados (409 si los tiene). No borrar productos/variantes. Unicidad de categoría y combinación tamaño/sabor; precio y FK válidos. Nuevos productos/variantes activos; finishedStock inicial cero; no se recibe desde cliente.

Ejemplos: GET /api/products?categoryId=1&name=chocolate; POST /api/admin/products/10/variants {"size":"Mediana","flavor":"Chocolate","price":55000.00}; PATCH /api/admin/variants/101/status {"active":false}.

## MOD-03 — Recetas e ingredientes (RF-018–023; HU-011–013)

IngredientController/IngredientService; RecipeController/RecipeService.

| Método | Ruta | Acceso | RequestDTO | ResponseDTO / HTTP |
|---|---|---|---|---|
| GET | /admin/ingredients | ADMIN | — | List<IngredientResponseDTO> / 200 |
| GET | /admin/ingredients/{id} | ADMIN | — | IngredientResponseDTO / 200 |
| POST | /admin/ingredients | ADMIN | IngredientRequestDTO | IngredientResponseDTO / 201 |
| PUT | /admin/ingredients/{id} | ADMIN | IngredientRequestDTO | IngredientResponseDTO / 200 |
| PATCH | /admin/ingredients/{id}/status | ADMIN | ActiveStatusRequestDTO | IngredientResponseDTO / 200 |
| GET | /admin/variants/{variantId}/recipe | ADMIN | — | RecipeResponseDTO / 200 |
| POST | /admin/variants/{variantId}/recipe | ADMIN | RecipeDetailRequestDTO | RecipeDetailResponseDTO / 201 |
| PUT | /admin/recipe-details/{id} | ADMIN | RecipeQuantityRequestDTO | RecipeDetailResponseDTO / 200 |
| DELETE | /admin/recipe-details/{id} | ADMIN | — | — / 204 |

- IngredientRequestDTO: name String(100), unitOfMeasure UnitOfMeasure (GRAM, MILLILITER, UNIT).
- IngredientResponseDTO: id Long, name String, unitOfMeasure UnitOfMeasure, stock Double, active Boolean.
- RecipeDetailRequestDTO: ingredientId Long, quantity Double.
- RecipeQuantityRequestDTO: quantity Double.
- RecipeDetailResponseDTO: id Long, ingredientId Long, ingredientName String, unitOfMeasure UnitOfMeasure, quantity Double.
- RecipeResponseDTO: variantId Long, ingredients List<RecipeDetailResponseDTO>.

Nombre ingrediente único, stock inicial 0, active true. No editar stock directamente. No modificar unidad si existen recetas o historial. Cantidades finitas y positivas; GRAM y MILLILITER admiten hasta tres decimales, mientras UNIT exige entero positivo y stock entero no negativo (RN-093). No duplicar ingrediente en una receta. Receta vacía se devuelve con lista vacía; no comercializable. Desactivar ingrediente afecta disponibilidad. Ejemplo POST /api/admin/variants/101/recipe {"ingredientId":2,"quantity":125.5}.

## MOD-04 — Inventario (RF-024–032,069; HU-014–017,024,025,027)

InventoryController/InventoryService.

| Método | Ruta | Acceso | RequestDTO | ResponseDTO / HTTP |
|---|---|---|---|---|
| POST | /admin/inventory/ingredient-movements | ADMIN | IngredientMovementRequestDTO | IngredientMovementResponseDTO / 201 |
| GET | /admin/inventory/ingredient-movements | ADMIN | — | List<IngredientMovementResponseDTO> / 200 |
| GET | /admin/inventory/product-movements | ADMIN | — | List<ProductMovementResponseDTO> / 200 |
| GET | /admin/inventory/finished-products | ADMIN | — | List<FinishedStockResponseDTO> / 200 |

- IngredientMovementRequestDTO: ingredientId Long, type MovementType, reason IngredientMovementReason, quantity Double (GRAM/MILLILITER hasta tres decimales; UNIT entero positivo), description String(255).
- IngredientMovementResponseDTO: id Long, ingredientId Long, ingredientName String, unitOfMeasure UnitOfMeasure, orderId Long nullable, type MovementType, reason IngredientMovementReason, quantity Double, description String, createdAt LocalDateTime.
- ProductMovementResponseDTO: id Long, orderItemId Long, orderId Long, variantId Long, productName String, size String, flavor String, type MovementType, reason ProductMovementReason, quantity Integer, description String, createdAt LocalDateTime.
- FinishedStockResponseDTO: variantId Long, productName String, size String, flavor String, finishedStock Integer, orders List<FinishedOrderResponseDTO>.
- FinishedOrderResponseDTO: orderId Long, quantity Integer.

Manual: IN/RESTOCK, IN o OUT/ADJUSTMENT, OUT/WASTE; motivo y descripción obligatorios; orderId y fecha se asignan internamente. Cantidad finita y positiva: GRAM y MILLILITER hasta tres decimales, UNIT entero positivo; el stock de UNIT es entero no negativo. Si el stock normalizado con BigDecimal no se conserva al convertirlo a Double, responder 400 sin modificar el stock ni registrar el movimiento. No exceder stock. Actualizar stock y movimiento en transacción; historial inmutable. Movimientos automáticos de pedido no tienen endpoint manual. Stock ingredientes mediante GET /admin/ingredients; disponibilidad mediante catálogo y carrito. Postres terminados asignados a pedidos READY, no venta libre; lista identifica pedido y cantidad. Ejemplo {"ingredientId":1,"type":"IN","reason":"RESTOCK","quantity":2500.0,"description":"Compra de harina"}.

## MOD-05 — Carrito (RF-033–039; HU-018–020)

CartController/CartService.

| Método | Ruta | Acceso | RequestDTO | ResponseDTO / HTTP |
|---|---|---|---|---|
| GET | /cart | CLIENT | — | CartResponseDTO / 200 |
| POST | /cart/items | CLIENT | AddCartItemRequestDTO | CartResponseDTO / 200 |
| PUT | /cart/items/{id} | CLIENT | UpdateCartItemRequestDTO | CartResponseDTO / 200 |
| DELETE | /cart/items/{id} | CLIENT | — | CartResponseDTO / 200 |
| DELETE | /cart/items | CLIENT | — | CartResponseDTO / 200 |

- AddCartItemRequestDTO: variantId Long, quantity Integer.
- UpdateCartItemRequestDTO: quantity Integer.
- CartItemResponseDTO: id Long, variantId Long, productName String, imageUrl String, size String, flavor String, quantity Integer, unitPrice BigDecimal, subtotal BigDecimal.
- CartResponseDTO: id Long, items List<CartItemResponseDTO>, subtotal BigDecimal, locked Boolean, pendingOrderId Long nullable, available Boolean.

Carrito propio por contexto de seguridad; id en PUT/DELETE es CartItem. POST suma cantidad de variante existente, PUT establece cantidad. Validar entero positivo, disponibilidad agregada y estado comercial al agregar/modificar; permitir eliminar/vaciar sin exigir que todos los demás elementos estén disponibles. Sin reserva de stock. Precios vigentes, subtotal calculado. available indica carrito no vacío y apto para compra; vacío devuelve subtotal cero y available=false. Pedido PENDING bloquea todas las mutaciones (409), pero permite lectura. Confirmar vacía; cancelar PENDING conserva y desbloquea. Ejemplo POST {"variantId":101,"quantity":2}.

## MOD-06 — Pedidos y producción (RF-040–050,060–064; HU-021–025,030)

OrderController/OrderService.

| Método | Ruta | Acceso | RequestDTO | ResponseDTO / HTTP |
|---|---|---|---|---|
| POST | /orders | CLIENT | CreateOrderRequestDTO | OrderResponseDTO / 201 |
| GET | /orders | CLIENT | — | List<OrderSummaryResponseDTO> / 200 |
| GET | /orders/{id} | CLIENT | — | OrderResponseDTO / 200 |
| POST | /orders/{id}/cancel | CLIENT | — | OrderResponseDTO / 200 |
| GET | /admin/orders | ADMIN | — | List<OrderSummaryResponseDTO> / 200 |
| GET | /admin/orders/{id} | ADMIN | — | OrderResponseDTO / 200 |
| PATCH | /admin/orders/{id}/status | ADMIN | OrderStatusRequestDTO | OrderResponseDTO / 200 |
| POST | /admin/orders/{id}/cancel | ADMIN | — | OrderResponseDTO / 200 |

- CreateOrderRequestDTO: addressId Long, deliveryDate LocalDateTime.
- OrderItemResponseDTO: id Long, variantId Long, productName String, size String, flavor String, quantity Integer, unitPrice BigDecimal, subtotal BigDecimal calculado.
- DeliveryResponseDTO: recipientName String, recipientPhone String, deliveryAddress String, deliveryNeighborhood String, deliveryCity String, deliveryReference String nullable, deliveryDate LocalDateTime.
- OrderResponseDTO: id Long, userId Long, status OrderStatus, items List<OrderItemResponseDTO>, subtotal BigDecimal, deliveryFee BigDecimal, total BigDecimal, delivery DeliveryResponseDTO, createdAt LocalDateTime, confirmedAt LocalDateTime nullable, deliveredAt LocalDateTime nullable, cancelledAt LocalDateTime nullable.
- OrderSummaryResponseDTO: id Long, userId Long, status OrderStatus, total BigDecimal, createdAt LocalDateTime, deliveryDate LocalDateTime.
- OrderStatusRequestDTO: status OrderStatus.

GET /admin/orders filtros opcionales status OrderStatus, startDate/endDate LocalDate por creación. CONFIRMED identifica pendientes de preparar, detalle indica productos y cantidades. Crear pedido desde carrito válido y no vacío, un PENDING por cliente, dirección propia Cúcuta y entrega al menos 48h desde momento de creación; revalidar respecto a confirmación. Copiar datos de usuario/dirección y productos, congelar precio unitario, subtotal y total; tarifa 5000 COP; estado PENDING y bloqueo carrito. No descontar stock. No aceptar valores calculados ni editar pedido. PATCH admite exclusivamente CONFIRMED→IN_PREPARATION→READY→SHIPPED→DELIVERED, sin saltos. READY registra entradas de postres; SHIPPED salidas; DELIVERED fecha efectiva. CONFIRMED solo por pago. Cancelación solo PENDING o CONFIRMED; confirmar/cancelar y movimientos/reembolso en transacción; terminales no se reactivan. Ejemplo POST {"addressId":3,"deliveryDate":"2026-12-10T15:00:00"}; PATCH {"status":"IN_PREPARATION"}.

## MOD-07 — Pagos simulados (RF-051–057; HU-026–028)

PaymentController, PaymentService y OrderService (coordinador).

| Método | Ruta | Acceso | RequestDTO | ResponseDTO / HTTP |
|---|---|---|---|---|
| POST | /orders/{orderId}/payments | CLIENT | PaymentRequestDTO | PaymentResultResponseDTO / 201 |
| GET | /orders/{orderId}/payments | CLIENT | — | List<PaymentResponseDTO> / 200 |
| GET | /admin/orders/{orderId}/payments | ADMIN | — | List<PaymentResponseDTO> / 200 |

- PaymentRequestDTO: approved Boolean obligatorio (resultado de simulación, no pago real).
- PaymentResponseDTO: id Long, orderId Long, amount BigDecimal, status PaymentStatus, createdAt LocalDateTime, refundedAt LocalDateTime nullable.
- PaymentResultResponseDTO: payment PaymentResponseDTO, orderStatus OrderStatus.

Solo pedido propio PENDING; validar plazo 48h en todo intento. approved=false registra REJECTED y 201, sin stock ni cambio de estado. approved=true revalida disponibilidad acumulada y estados comerciales, monto desde pedido, descuento/registro de movimientos/pago/confirmación/vaciado en una transacción. Si plazo inválido o stock insuficiente, 409 sin registrar aprobación ni efectos parciales; si fecha vencida cancelar y recrear. Máximo un aprobado histórico. Cancelar CONFIRMED restituye movimientos originales y actualiza APPROVED→REFUNDED y refundedAt; no endpoint de reembolso manual. Ejemplo {"approved":true}. Respuesta {"payment":{"id":45,"orderId":1001,"amount":115000.00,"status":"APPROVED","createdAt":"2026-12-07T10:35:00","refundedAt":null},"orderStatus":"CONFIRMED"}.

## MOD-08 — Domicilios (RF-058–064,070; HU-029–030)

AddressController/AddressService.

| Método | Ruta | Acceso | RequestDTO | ResponseDTO / HTTP |
|---|---|---|---|---|
| GET | /addresses | CLIENT | — | List<AddressResponseDTO> / 200 |
| GET | /addresses/{id} | CLIENT | — | AddressResponseDTO / 200 |
| POST | /addresses | CLIENT | AddressRequestDTO | AddressResponseDTO / 201 |
| PUT | /addresses/{id} | CLIENT | AddressRequestDTO | AddressResponseDTO / 200 |
| DELETE | /addresses/{id} | CLIENT | — | — / 204 |

- AddressRequestDTO: streetAddress String(200), neighborhood String(100), reference String(255) opcional.
- AddressResponseDTO: id Long, streetAddress String, neighborhood String, city String, reference String nullable.

Propiedad verificada por contexto; ciudad Cúcuta fijada en backend, cobertura declarativa. Eliminar/editar dirección no altera snapshot del pedido. No DeliveryController independiente; selección y consulta mediante OrderController. Ejemplo {"streetAddress":"Calle 10 # 3-25","neighborhood":"Centro","reference":"Casa de fachada blanca"}.

## MOD-09 — Reportes (RF-065–068; HU-031–032)

ReportController/ReportService.

| Método | Ruta | Acceso | RequestDTO | ResponseDTO / HTTP |
|---|---|---|---|---|
| GET | /admin/reports/summary | ADMIN | — | ReportSummaryResponseDTO / 200 |
| GET | /admin/reports/top-products | ADMIN | — | List<TopProductResponseDTO> / 200 |

- ReportSummaryResponseDTO: totalSales BigDecimal, totalOrders Long.
- TopProductResponseDTO: productId Long, productName String, unitsSold Long.

Filtros opcionales startDate/endDate, inicio <= fin. Sin filtro, todo historial. Ventas por deliveredAt, DELIVERED con APPROVED no reembolsado, total histórico con domicilio; conteo de todos los pedidos por createdAt (incluye cancelados). Ranking por entrega efectiva, sumar variantes por productId, nombre actual del producto para identificar grupo, máximo cinco, orden unidades desc e id asc en empate. Sin datos, cero y lista vacía. Ejemplo GET /api/admin/reports/summary?startDate=2026-12-01&endDate=2026-12-31.

## Organización de DTO

Dentro de com.bluecake.dto: auth (3), user (2), category (2), product (6), ingredient (2), recipe (4), inventory (5), cart (4), order (6), payment (3), address (2), report (2), common (2). Total 43. common contiene ActiveStatusRequestDTO y ErrorResponseDTO. No clases genéricas, mapeadores externos ni herencia necesaria.

## Validaciones y documentación

Validar entradas con mecanismos de Spring (NotBlank, NotNull, Email, Size, Positive, Valid si autorizados); negocio, propiedad, estado, relaciones, valores finitos y normalización Double en Service; PK/FK/UQ/CHECK en MySQL. Rechazar cantidades de postres fraccionarias y desbordamientos; no aceptar precios/montos/stock/rol desde solicitudes no autorizadas. Dinero BigDecimal hasta 2 decimales, ingredientes Double normalizados hasta 3, unidades Integer. Control de concurrencia pendiente de concreción compatible con temario. Swagger con 13 tags (uno por controlador), DTO, códigos, parámetros y esquema Bearer JWT. No exponer secretos.

## Decisiones API aprobadas

API-001 /api sin versión inicial; API-002 rutas inglesas plurales; API-003 /admin; API-004 DTO directos; API-005 error status/message; API-006 identidad desde seguridad; API-007 PATCH estado; API-008 logout local; API-009 simulación explícita; API-010 carrito actualizado; API-011 DTO por módulo; API-012 sin paginación; API-013 sin endpoints para movimientos automáticos/reembolsos ni reportes persistentes; API-014 fechas ISO locales y filtros YYYY-MM-DD; API-015 201 incluso REJECTED registrado. Ajuste de despliegue: mismo origen, fetch con ruta base centralizada, sin CORS permisivo. No implementar Java aún.
