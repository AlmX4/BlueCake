# Diseño formal del frontend — v1.0

Estado: aprobado (FE-001–018). Referencias: requisitos v1.4, dominio v1.1, arquitectura integrada v1.1 y API REST v1.0. No implica implementación.

## Arquitectura y convenciones
MPA (21 páginas HTML5), CSS3, JavaScript nativo con módulos ES, fetch/async-await, eventos addEventListener y DOM. Archivos kebab-case, funciones/variables camelCase, constantes UPPER_SNAKE_CASE. Sin frameworks, motores de plantillas, npm, bibliotecas CSS, Axios ni bibliotecas de gráficos. Todo en backend/src/main/resources/static/, servido por Tomcat integrado de Spring Boot (mismo origen, API /api). Sin Live Server; si cambia el context path, centralizar rutas base y navegación. IntelliJ IDEA; un proyecto Maven. Código en inglés, interfaz en español.

## Identidad visual
Paleta: azul principal #2563EB, azul oscuro #1E3A8A, azul claro #DBEAFE, crema #FFF9F2, blanco #FFFFFF, gris texto #1F2937. Funcionales: éxito #15803D, advertencia #B45309, error #DC2626, neutral #64748B. Arial/sans-serif, títulos jerárquicos, tarjetas blancas, botones ligeramente redondeados, espaciados 4/8 px, etiquetas visibles, SVG locales o símbolos sencillos. Imágenes de productos mediante URL configurada por administrador y recurso local de respaldo si falla. Identidad inicial, no diseño pixel-perfect.

## Navegación
Tienda: encabezado marca, catálogo, login/registro o perfil/pedidos/direcciones, carrito y logout según rol; pie con Cúcuta y 48h. Inicio → producto → carrito → checkout → pago → detalle. Historial → detalle → pago o cancelación si procede. Login compartido; ADMIN va a dashboard; perfil compartido; direcciones CLIENT.
ADMIN: sidebar y encabezado común, dashboard, categorías, productos → variantes → receta, ingredientes → inventario, inventario, pedidos → detalle, clientes, perfil y logout. Formularios CRUD en misma página. Reportes en dashboard, producción en pedidos. Query string id/productId/variantId para detalles; validar IDs, no autorizar por parámetros; retorno exclusivamente interno y autorizado.

## Páginas y endpoints
Rutas REST sin prefijo /api; HTML relativo a static/. JS de página en js/store o js/admin. AUTH = CLIENT o ADMIN. HU identifica historias de usuario. Las páginas protegidas pueden consultar GET /users/me para validar identidad. Los parámetros id y orderId identifican el mismo pedido en sus respectivos contratos; respetar nombre de ruta de API.

| ID | HTML | Acceso | JS | HU | Endpoints | Funcionalidad |
|---|---|---|---|---|---|---|
| FR-01 | index.html | Público | catalog.js | 009 | GET /categories; GET /products | Catálogo activo, búsqueda name y categoryId, precio desde minPrice, disponibilidad y enlace a detalle. |
| FR-02 | pages/product.html | Público; compra CLIENT | product.js | 010,018 | GET /products/{id}; POST /cart/items | id en URL; variantes activas, cantidad entera positiva, precio y disponibilidad; visitante debe iniciar sesión. |
| FR-03 | pages/login.html | Público | login.js | 002 | POST /auth/login | Email y contraseña; guardar JWT; CLIENT vuelve a ruta interna autorizada o catálogo, ADMIN a dashboard. |
| FR-04 | pages/register.html | Público | register.js | 001 | POST /auth/register | Nombres, apellidos, email, teléfono, contraseña y confirmación local; éxito dirige a login. |
| FR-05 | pages/cart.html | CLIENT | cart.js | 018–020 | GET /cart; PUT /cart/items/{id}; DELETE /cart/items/{id}; DELETE /cart/items | Cantidades, precios vigentes, subtotal, disponibilidad; respuesta actualizada; tarifa estimada; locked impide modificar, enlace a pendingOrderId. |
| FR-06 | pages/checkout.html | CLIENT | checkout.js | 021,030 | GET /cart; GET /addresses; POST /orders | Seleccionar dirección propia y fecha/hora Colombia mínimo 48h; resumen estimado; crear PENDING sin reserva; ir a pago; enlace a direcciones. |
| FR-07 | pages/payment.html | CLIENT | payment.js | 026–028 | GET /orders/{id}; POST /orders/{orderId}/payments; GET /orders/{orderId}/payments | id de pedido en URL; total histórico; simular aprobado/rechazado sin datos bancarios; rechazo permite reintento; aprobación lleva a detalle; 409 muestra conflicto. |
| FR-08 | pages/orders.html | CLIENT | orders.js | 022 | GET /orders | Historial propio, número, fecha, estado, total, detalle. |
| FR-09 | pages/order-detail.html | CLIENT | order-detail.js | 022,024,028 | GET /orders/{id}; GET /orders/{orderId}/payments; POST /orders/{id}/cancel | Detalle histórico, entrega, pagos, seguimiento; pagar si PENDING; confirmar cancelación solo PENDING/CONFIRMED. |
| FR-10 | pages/profile.html | AUTH | profile.js | 004 | GET /users/me; PUT /users/me | Consultar y editar nombres, apellidos, email, teléfono; no rol ni contraseña; actualizar identidad; contemplar reautenticación si cambia email. |
| FR-11 | pages/addresses.html | CLIENT | addresses.js | 029 | GET /addresses; GET /addresses/{id}; POST /addresses; PUT /addresses/{id}; DELETE /addresses/{id} | CRUD en misma página; dirección, barrio, referencia opcional, Cúcuta fija; confirmar eliminación. |
| FR-12 | admin/index.html | ADMIN | dashboard.js | 031,032 | GET /admin/reports/summary; GET /admin/reports/top-products | Ventas efectivas, conteo pedidos y top 5; startDate/endDate; tabla y barras CSS opcionales. |
| FR-13 | admin/categories.html | ADMIN | categories.js | 006 | GET /categories; GET /admin/categories/{id}; POST /admin/categories; PUT /admin/categories/{id}; DELETE /admin/categories/{id} | Tabla y formulario CRUD, confirmar eliminación; 409 si productos asociados. |
| FR-14 | admin/products.html | ADMIN | products.js | 007,008 | GET /categories; GET /admin/products; GET /admin/products/{id}; POST /admin/products; PUT /admin/products/{id}; PATCH /admin/products/{id}/status | Tabla activos/inactivos, nombre, descripción, categoría, URL; búsqueda local, editar, activar/desactivar, variantes. |
| FR-15 | admin/variants.html | ADMIN | variants.js | 008 | GET /admin/products/{id}; GET /admin/products/{productId}/variants; POST /admin/products/{productId}/variants; PUT /admin/variants/{id}; PATCH /admin/variants/{id}/status | productId en URL; tamaño/sabor/precio/estado, enlace receta; stock no editable. |
| FR-16 | admin/ingredients.html | ADMIN | ingredients.js | 011,015 | GET /admin/ingredients; GET /admin/ingredients/{id}; POST /admin/ingredients; PUT /admin/ingredients/{id}; PATCH /admin/ingredients/{id}/status | Nombre, unidad, stock lectura, estado; edición, desactivación y enlace a movimiento. |
| FR-17 | admin/recipe.html | ADMIN | recipe.js | 012,013 | GET /admin/ingredients; GET /admin/variants/{variantId}/recipe; POST /admin/variants/{variantId}/recipe; PUT /admin/recipe-details/{id}; DELETE /admin/recipe-details/{id} | variantId en URL; ingredientes, cantidades, unidad; agregar/editar/retirar; si vacía no comercializable. |
| FR-18 | admin/inventory.html | ADMIN | inventory.js | 014,015,017 | GET /admin/ingredients; GET /admin/inventory/finished-products; GET /admin/inventory/ingredient-movements; GET /admin/inventory/product-movements; POST /admin/inventory/ingredient-movements | Pestañas ingredientes, postres por pedido, historial ambos tipos, movimiento manual con tipo/motivo/cantidad/justificación; historial inmutable. |
| FR-19 | admin/orders.html | ADMIN | orders.js | 023,025 | GET /admin/orders | Todos los pedidos; filtros status/startDate/endDate por creación; confirmados por preparar; detalle. |
| FR-20 | admin/order-detail.html | ADMIN | order-detail.js | 023–025,028 | GET /admin/orders/{id}; GET /admin/orders/{orderId}/payments; PATCH /admin/orders/{id}/status; POST /admin/orders/{id}/cancel | Detalle, cantidades, destinatario, entrega, pagos; acciones permitidas según estado; confirmar acción, refrescar; no confirmar pago manual. |
| FR-21 | admin/customers.html | ADMIN | customers.js | 005 | GET /admin/users | Consulta solo clientes, datos autorizados; no editar roles ni eliminar. |

## Estructura objetivo
```text
static/
├── index.html
├── pages/
│   ├── product.html
│   ├── login.html
│   ├── register.html
│   ├── cart.html
│   ├── checkout.html
│   ├── payment.html
│   ├── orders.html
│   ├── order-detail.html
│   ├── profile.html
│   └── addresses.html
├── admin/
│   ├── index.html
│   ├── categories.html
│   ├── products.html
│   ├── variants.html
│   ├── ingredients.html
│   ├── recipe.html
│   ├── inventory.html
│   ├── orders.html
│   ├── order-detail.html
│   └── customers.html
├── css/
│   ├── base.css
│   ├── components.css
│   ├── store.css
│   └── admin.css
├── js/
│   ├── common/
│   │   ├── api.js
│   │   ├── auth.js
│   │   ├── utils.js
│   │   └── layout.js
│   ├── store/ (11 JS: catalog.js, product.js, login.js, register.js, cart.js, checkout.js, payment.js, orders.js, order-detail.js, profile.js, addresses.js)
│   └── admin/ (10 JS: dashboard.js, categories.js, products.js, variants.js, ingredients.js, recipe.js, inventory.js, orders.js, order-detail.js, customers.js)
└── assets/
    ├── images/
    └── icons/
```
21 HTML, 25 JS (21 de página y 4 comunes), 4 CSS. Solo carpetas vacías en Sprint 0; archivos se crean durante desarrollo.
CSS: base.css variables, tipografía, reset; components.css botones, formularios, tablas, tarjetas, mensajes; store.css tienda; admin.css sidebar/dashboard.
JS: common/api.js centraliza base, métodos, JSON, JWT, errores y 204 sin cuerpo; common/auth.js sesión, identidad, rol, logout y guardas visuales; common/utils.js formato COP, fechas, estados y validaciones; common/layout.js encabezado, sidebar y navegación. Los JS de página consumen módulos comunes; no duplicar cliente HTTP.

## Flujos críticos
Compra: agregar, recuperar carrito persistente, verificar available y locked, dirección y fecha (48h Colombia), crear PENDING, mostrar total histórico, simular pago. Rechazo registrado 201 no es error HTTP; reintento mientras PENDING y plazo válido. Confirmación descuenta stock y vacía carrito en backend. Si respuesta se pierde, consultar pedido/pagos antes de reenviar. 409 por plazo vencido: cancelar pendiente y recrear; cancelación PENDING conserva carrito. No enviar precio, subtotal, monto, tarifa, usuario ni stock como autoridad.
Producción: CONFIRMED → IN_PREPARATION → READY → SHIPPED → DELIVERED. PENDING y CONFIRMED cancelables; confirmar solo mediante pago; cancelar confirmado restituye cantidades originales y reembolsa. Inventario: IN RESTOCK/ADJUSTMENT, OUT ADJUSTMENT/WASTE; stock solo lectura, movimientos inmutables, postres terminados por pedido. Reportes: venta incluye domicilio, ventas por entrega efectiva, conteo por creación, top cinco por unidades.

## Autenticación y seguridad
sessionStorage guarda JWT y rol/identidad mínima como referencia visual por pestaña; jamás contraseñas ni hashes. Carrito/pedidos/inventario en MySQL. Identidad y rol válidos provienen del backend. Logout limpia datos locales, sin endpoint, conserva carrito/pedidos. 401 protegido limpia sesión y dirige a login; 401 login muestra credenciales incorrectas; 403 informa falta de permisos y permite retorno autorizado. HTML estático no es barrera de seguridad; Spring Security protege API, Service verifica propiedad. Evitar innerHTML con datos no confiables; usar textContent y creación DOM, validar URLs HTTP/HTTPS, no enviar JWT a otros orígenes. HTTPS en despliegue público. Duración/biblioteca JWT pendientes; sessionStorage no elimina XSS ni revoca tokens.

## Validación, estados y responsive
Validar obligatoriedad, longitudes, email, contraseña mínima y confirmación local, precios positivos hasta 2 decimales, postres enteros positivos, ingredientes finitos y positivos (GRAM/MILLILITER hasta 3 decimales; UNIT entero positivo y stock entero no negativo), entrega hora Colombia independiente del dispositivo. Backend decide unicidad, stock, propiedad, permisos, transiciones y fechas definitivas. Filtros YYYY-MM-DD; entrega LocalDateTime ISO sin offset. Formato COP Intl.NumberFormat es-CO; cálculos definitivos backend.
Estados carga, éxito, vacío, error y bloqueo. Deshabilitar envío durante solicitud; recuperar estado ante conflicto o fallo de red. 200 actualizar, 201 creación/intento, 204 no leer JSON, 400 validar, 401 autenticar, 403 permisos, 404 ausente, 409 conflicto y acción posible, 500 error general; fallo de red separado. No datos ficticios como sustitución definitiva.
Responsive: móvil <=767 px (1 columna), tableta 768–1023 (2), escritorio >=1024 (3–4). Grid/Flexbox/media queries. Panel adaptable con sidebar colapsable y tablas con scroll horizontal. HTML semántico, labels, alt, teclado, foco visible, mensajes claros y no depender solo de color. Verificar contraste y Chrome/Firefox/Edge.

## Trazabilidad y aceptación
HU-003 transversal a API y guardas; HU-016 disponibilidad de catálogo/carrito y confirmación. Las 32 HU se cubren por interfaces y procesos internos. Los 57 endpoints existentes se consumen por páginas/acciones; no se agregan endpoints. Verificar integración real Tomcat, rutas correctas, formularios/errores visibles, JWT, permisos, diseño consistente, responsive, ausencia de secretos, separación HTML/CSS/JS. Pruebas manuales Swagger/navegador con casos exitosos y fallidos. Bocetos son ilustrativos, no implementación.

## Decisiones aprobadas
- FE-001 MPA.
- FE-002 HTML/CSS/JS sin frameworks.
- FE-003 21 páginas HTML.
- FE-004 Tienda y administración diferenciadas.
- FE-005 Paleta azul/crema/blanco.
- FE-006 Catálogo en inicio.
- FE-007 Login compartido.
- FE-008 CRUD en misma página.
- FE-009 Reportes en dashboard.
- FE-010 Producción en pedidos.
- FE-011 Cuatro CSS compartidos.
- FE-012 Cliente HTTP centralizado api.js.
- FE-013 JWT en sessionStorage.
- FE-014 Módulos ES.
- FE-015 Grid/Flexbox/Media Queries.
- FE-016 Validaciones complementarias.
- FE-017 Sin librerías gráficas externas.
- FE-018 Accesibilidad y manejo de errores.

Próximo: planificación de sprints e Issues. No implementar HTML, CSS, JavaScript ni Java todavía.
