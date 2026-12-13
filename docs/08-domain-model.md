# Modelo de dominio — v1.1
Referencia funcional: BlueCake v1.3. Diseño aprobado con simplificaciones de atributos y tipos numéricos mixtos. No constituye código implementado.

## Convenciones
Clases PascalCase, atributos camelCase, tablas plurales snake_case. Identificadores Long, @Id y @GeneratedValue(strategy = GenerationType.IDENTITY). Todas las entidades usan @Entity y @Table. NN = obligatorio; UQ = único; FK = clave foránea. Atributos no marcados opcionales son NN. Fechas LocalDateTime en America/Bogota; enums @Enumerated(EnumType.STRING).
Dinero BigDecimal / DECIMAL(12,2), construido desde texto o BigDecimal.valueOf, nunca new BigDecimal(double). Cantidades de ingredientes Double / DOUBLE, máximo tres decimales de entrada; unidades de postres Integer / INT. Redondear cantidades de ingredientes a tres decimales antes de comparar o persistir resultados; rechazar NaN, infinitos, valores negativos, cantidades positivas que se redondeen a cero y valores fuera de rango. Usar redondeo consistente HALF_UP (p. ej. BigDecimal.valueOf temporal para normalizar Double, sin cambiar el tipo persistente). Validar límites y acumulaciones; en UNIT se exigen cantidades enteras positivas y stock entero no negativo, mientras GRAM y MILLILITER admiten hasta tres decimales. Rechazar con 400 un stock normalizado que no se conserve al convertirlo a Double. Dinero se valida con hasta dos decimales y se calcula con BigDecimal, compareTo y escala consistente. No confiar en valores calculados por frontend.

## Entidades (14)
| Clase / tabla | Atributos Java (id Long PK en todas) | Restricciones |
|---|---|---|
| User / users | firstName String(60), lastName String(60), email String(150), password String(255), phone String(20), role Role | email UQ normalizado, password hash BCrypt; registro público CLIENT |
| Address / addresses | user User FK, streetAddress String(200), neighborhood String(100), city String(60), reference String(255) opcional | propietario CLIENT; ciudad Cúcuta |
| Category / categories | name String(100), description String(255) opcional | name UQ; sin active; eliminar solo sin productos |
| Product / products | category Category FK, name String(120), description String(1000), imageUrl String(2048), active Boolean | active inicial true; URL; no borrar historial |
| ProductVariant / product_variants | product Product FK, size String(60), flavor String(80), price BigDecimal, finishedStock Integer, active Boolean | UQ(product_id,size,flavor); price > 0; stock inicial 0 y no negativo; active inicial true |
| Ingredient / ingredients | name String(100), unitOfMeasure UnitOfMeasure, stock Double, active Boolean | name UQ; stock inicial 0 y no negativo; en UNIT entero no negativo; active inicial true; no cambiar unidad si hay receta o historial |
| RecipeDetail / recipe_details | productVariant ProductVariant FK, ingredient Ingredient FK, quantity Double | UQ(product_variant_id,ingredient_id); cantidad positiva en unidad del ingrediente; en UNIT entero positivo |
| IngredientMovement / ingredient_movements | ingredient Ingredient FK, order Order FK opcional, type MovementType, reason IngredientMovementReason, quantity Double, description String(255), createdAt LocalDateTime | cantidad positiva; en UNIT entero positivo; motivo obligatorio; historial inmutable |
| ProductMovement / product_movements | orderItem OrderItem FK, type MovementType, reason ProductMovementReason, quantity Integer, description String(255), createdAt LocalDateTime | unidades positivas; automático e inmutable |
| Cart / carts | user User FK | user_id UQ; crear con registro CLIENT; sin fechas, subtotal ni bloqueo persistentes |
| CartItem / cart_items | cart Cart FK, productVariant ProductVariant FK, quantity Integer | UQ(cart_id,product_variant_id); cantidad positiva; precio vigente consultado |
| Order / orders | user User FK, status OrderStatus, subtotal BigDecimal, deliveryFee BigDecimal, total BigDecimal, createdAt LocalDateTime, confirmedAt LocalDateTime opcional, deliveryDate LocalDateTime, deliveredAt LocalDateTime opcional, cancelledAt LocalDateTime opcional, recipientName String(120), recipientPhone String(20), deliveryAddress String(200), deliveryNeighborhood String(100), deliveryCity String(60), deliveryReference String(255) opcional | estado inicial PENDING; tarifa 5000 COP; datos históricos copiados de usuario/dirección; sin FK a Address |
| OrderItem / order_items | order Order FK, productVariant ProductVariant FK, productName String(120), size String(60), flavor String(80), quantity Integer, unitPrice BigDecimal | UQ(order_id,product_variant_id); cantidad y precio positivos; subtotal calculado (quantity × unitPrice), sin columna |
| Payment / payments | order Order FK, amount BigDecimal, status PaymentStatus, createdAt LocalDateTime, refundedAt LocalDateTime opcional | monto igual a total; máximo un intento aprobado históricamente; reembolso completo cambia estado a REFUNDED |

## Relaciones JPA (15)
Todas las FK NN salvo IngredientMovement.order. En lado dependiente @ManyToOne(optional=false) + @JoinColumn(nullable=false), excepto Cart.user @OneToOne con unique=true y movimiento de ingrediente con pedido opcional. No @ManyToMany.
| Padre | Dependiente | Cardinalidad padre : dependientes | FK |
|---|---|---|---|
| User | Address | 1 : 0..N | user_id |
| User | Cart | 1 : 0..1 | user_id |
| User | Order | 1 : 0..N | user_id |
| Category | Product | 1 : 0..N | category_id |
| Product | ProductVariant | 1 : 0..N | product_id |
| ProductVariant | RecipeDetail | 1 : 0..N | product_variant_id |
| Ingredient | RecipeDetail | 1 : 0..N | ingredient_id |
| Ingredient | IngredientMovement | 1 : 0..N | ingredient_id |
| Order | IngredientMovement | 0..1 : 0..N | order_id |
| Cart | CartItem | 1 : 0..N | cart_id |
| ProductVariant | CartItem | 1 : 0..N | product_variant_id |
| Order | OrderItem | 1 : 1..N | order_id |
| ProductVariant | OrderItem | 1 : 0..N | product_variant_id |
| Order | Payment | 1 : 0..N | order_id |
| OrderItem | ProductMovement | 1 : 0..N | order_item_id |

Colecciones inversas recomendadas solo Product.variants, ProductVariant.recipeDetails, Cart.items y Order.items (@OneToMany(mappedBy=...)); restantes unidireccionales desde FK. Mantener ambos lados al modificar colección. CascadeType.PERSIST para creación de pedido y detalles; orphanRemoval solo donde proceda en carrito. No cascada de eliminación de historial. Usar DTO, no serializar entidades directamente.

## Enumeraciones (7)
- Role: CLIENT, ADMIN.
- OrderStatus: PENDING, CONFIRMED, IN_PREPARATION, READY, SHIPPED, DELIVERED, CANCELLED.
- PaymentStatus: APPROVED, REJECTED, REFUNDED (simulación inmediata).
- UnitOfMeasure: GRAM, MILLILITER, UNIT.
- MovementType: IN, OUT.
- IngredientMovementReason: RESTOCK, ADJUSTMENT, WASTE, ORDER_CONFIRMATION, ORDER_CANCELLATION.
- ProductMovementReason: PRODUCTION_COMPLETED, ORDER_SHIPMENT.

## Integridad y comportamiento
- Category solo clasifica; borrar físicamente solo sin productos asociados (incluidos inactivos); reasignar antes. Product, ProductVariant e Ingredient conservan active. Variante comercializable requiere producto y variante activos, receta no vacía, ingredientes activos y stock suficiente.
- RecipeDetail representa receta vigente sin entidad Recipe. Los movimientos de confirmación conservan consumo agregado por ingrediente; cancelación restituye exactamente lo descontado, no la receta actual. No equivale a versionamiento de receta por variante.
- IngredientMovement: RESTOCK IN, ADJUSTMENT IN/OUT, WASTE OUT (manuales sin pedido); ORDER_CONFIRMATION OUT y ORDER_CANCELLATION IN (automáticos con pedido). ProductMovement: PRODUCTION_COMPLETED IN al READY, ORDER_SHIPMENT OUT al SHIPPED; cantidad igual a OrderItem.quantity. Stock actual y movimiento se actualizan en misma transacción.
- CartItem usa precio vigente. Cart subtotal calculado; un PENDING por cliente bloquea modificaciones. Cancelar PENDING conserva carrito; confirmar lo vacía. Si plazo ya no cumple 48 h, cancelar y crear nuevo.
- Order conserva precio, cantidades, nombre, tamaño, sabor y entrega históricos; subtotal del detalle se calcula, subtotal/total del pedido se guardan. Domicilio fijo 5000 COP. Fecha de entrega mínima 48 h desde confirmación; revalidar al pagar.
- Pago rechazado deja PENDING, sin inventario. Aprobación valida existencias acumuladas, descuenta ingredientes, registra movimientos y pago, confirma y vacía carrito en una transacción. Cancelación CONFIRMED restituye y registra REFUNDED con refundedAt. Solo cancelar PENDING/CONFIRMED. Estados según RN-057.
- Control de concurrencia pendiente de diseño técnico: transacciones y mecanismo JPA compatible con clase que serialice operaciones sobre cliente/pedido e ingredientes afectados, evitando stock negativo, dos pendientes o descuentos/pagos duplicados. Transacción sola no basta.
- Reportes por fecha efectiva de entrega y fecha de creación de pedidos; ventas entregadas, pagadas, no reembolsadas; top cinco por unidades agrupadas por producto.
- Eliminación física: Address propia, Category sin productos, RecipeDetail al editar receta, CartItem cuando no bloqueado. User, Cart, Order, OrderItem, Payment y movimientos se conservan; Product, ProductVariant, Ingredient se desactivan.

## Decisiones de diseño
DD-001 nombres/apellidos separados; DD-002 teléfono obligatorio; DD-003 nombres únicos de categorías e ingredientes; DD-004 unidad inmutable con historial; DD-005 stock actual y movimientos; DD-006 copia histórica de domicilio; DD-007 copia histórica de datos comerciales; DD-008 ProductMovement vinculado a OrderItem; DD-009 reembolso en Payment; DD-010 carrito sin subtotal ni bloqueo persistente; DD-011 crear carrito al registrar cliente; DD-012 enums de motivos separados; DD-013 relaciones simples; DD-014 fecha de entrega efectiva; DD-015 ajustes manuales solo de ingredientes.
Ajustes v1.1 aprobados: eliminar User.createdAt, Product.createdAt, Cart.createdAt, Cart.updatedAt, Category.active y OrderItem.subtotal; BigDecimal dinero, Double ingredientes, Integer postres. Se mantienen fechas de pedidos, pagos y movimientos. Las precisiones de redondeo y validación, longitudes y estrategia JPA son criterios técnicos propuestos para revisión en el diseño relacional/API.

## Próximos entregables
UML formal y modelo relacional: [diseño de base de datos](09-database-design.md), [UML PNG](diagrams/class-diagram.png), [MER PNG](diagrams/database-diagram.png) y [esquema SQL](../database/schema.sql). Arquitectura y contratos REST/DTO aprobados: [arquitectura](10-software-architecture.md), [API](11-api-contracts.md). Pendientes: diseño frontend y planificación de sprints. No implementar código todavía.
