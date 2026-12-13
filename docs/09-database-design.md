# Diseño de base de datos — v1.0

Aprobado: dominio v1.1, requisitos v1.3. 14 tablas, 90 columnas, 15 FK, 8 restricciones únicas. MySQL 8.0.16+; InnoDB; utf8mb4; collation utf8mb4_0900_ai_ci (propuesta para MySQL 8). Sin índices adicionales (DD-022 descartada); se conservan los implícitos de PK, UNIQUE y FK.

## Entregables
- [Esquema SQL](../database/schema.sql)
- [UML visual PNG](diagrams/class-diagram.png)
- [MER PNG](diagrams/database-diagram.png)

![Diagrama de clases](diagrams/class-diagram.png)

![Modelo entidad-relación](diagrams/database-diagram.png)

## Convenciones
PK = clave primaria; AI = autoincremental; FK = clave foránea; NN = NOT NULL; UQ = UNIQUE. Importes BigDecimal/DECIMAL(12,2), ingredientes Double/DOUBLE, postres Integer/INT; fechas DATETIME en America/Bogota; enums como VARCHAR. Validar cantidades finitas y normalizar a tres decimales en Java; en UNIT las cantidades y el stock se validan como enteros (RN-093) y se rechaza con 400 un stock que no se conserve al convertir a Double. La ciudad se fija en backend. Los valores iniciales no definidos como DEFAULT se asignan en el servicio.

## Diccionario de datos

### users — User

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `first_name` | VARCHAR(60) | String | NN | Nombres |
| `last_name` | VARCHAR(60) | String | NN | Apellidos |
| `email` | VARCHAR(150) | String | NN | Correo normalizado |
| `password` | VARCHAR(255) | String | NN | Hash BCrypt |
| `phone` | VARCHAR(20) | String | NN | Teléfono |
| `role` | VARCHAR(10) | Role | NN | Rol |

UNIQUE: `(email)`.

CHECK: `role IN ('CLIENT','ADMIN')`.


### addresses — Address

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `user_id` | BIGINT | User | NN, FK | Propietario |
| `street_address` | VARCHAR(200) | String | NN | Dirección |
| `neighborhood` | VARCHAR(100) | String | NN | Barrio |
| `city` | VARCHAR(60) | String | NN | Ciudad |
| `reference` | VARCHAR(255) | String | NULL | Referencia |


### categories — Category

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `name` | VARCHAR(100) | String | NN | Nombre |
| `description` | VARCHAR(255) | String | NULL | Descripción |

UNIQUE: `(name)`.


### products — Product

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `category_id` | BIGINT | Category | NN, FK | Categoría |
| `name` | VARCHAR(120) | String | NN | Nombre |
| `description` | VARCHAR(1000) | String | NN | Descripción |
| `image_url` | VARCHAR(2048) | String | NN | URL de imagen |
| `active` | BOOLEAN | Boolean | NN, TRUE | Estado comercial |

CHECK: `active IN (0,1)`.


### product_variants — ProductVariant

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `product_id` | BIGINT | Product | NN, FK | Producto |
| `size` | VARCHAR(60) | String | NN | Tamaño |
| `flavor` | VARCHAR(80) | String | NN | Sabor |
| `price` | DECIMAL(12,2) | BigDecimal | NN | Precio COP |
| `finished_stock` | INT | Integer | NN, 0 | Existencias terminadas |
| `active` | BOOLEAN | Boolean | NN, TRUE | Estado comercial |

UNIQUE: `(product_id,size,flavor)`.

CHECK: `price > 0`; `finished_stock >= 0`; `active IN (0,1)`.


### ingredients — Ingredient

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `name` | VARCHAR(100) | String | NN | Nombre |
| `unit_of_measure` | VARCHAR(15) | UnitOfMeasure | NN | Unidad |
| `stock` | DOUBLE | Double | NN, 0 | Existencias (entero no negativo para UNIT) |
| `active` | BOOLEAN | Boolean | NN, TRUE | Estado |

UNIQUE: `(name)`.

CHECK: `stock >= 0`; `active IN (0,1)`; `unit_of_measure IN ('GRAM','MILLILITER','UNIT')`.


### carts — Cart

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `user_id` | BIGINT | User | NN, FK | Propietario |

UNIQUE: `(user_id)`.


### orders — Order

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `user_id` | BIGINT | User | NN, FK | Comprador |
| `status` | VARCHAR(20) | OrderStatus | NN, PENDING | Estado |
| `subtotal` | DECIMAL(12,2) | BigDecimal | NN | Subtotal histórico |
| `delivery_fee` | DECIMAL(12,2) | BigDecimal | NN, 5000.00 | Tarifa histórica |
| `total` | DECIMAL(12,2) | BigDecimal | NN | Total histórico |
| `created_at` | DATETIME | LocalDateTime | NN | Creación |
| `confirmed_at` | DATETIME | LocalDateTime | NULL | Confirmación |
| `delivery_date` | DATETIME | LocalDateTime | NN | Entrega solicitada |
| `delivered_at` | DATETIME | LocalDateTime | NULL | Entrega efectiva |
| `cancelled_at` | DATETIME | LocalDateTime | NULL | Cancelación |
| `recipient_name` | VARCHAR(120) | String | NN | Destinatario |
| `recipient_phone` | VARCHAR(20) | String | NN | Teléfono histórico |
| `delivery_address` | VARCHAR(200) | String | NN | Dirección histórica |
| `delivery_neighborhood` | VARCHAR(100) | String | NN | Barrio histórico |
| `delivery_city` | VARCHAR(60) | String | NN | Ciudad histórica |
| `delivery_reference` | VARCHAR(255) | String | NULL | Referencia histórica |

CHECK: `subtotal > 0`; `delivery_fee >= 0`; `total = subtotal + delivery_fee`; `status IN ('PENDING','CONFIRMED','IN_PREPARATION','READY','SHIPPED','DELIVERED','CANCELLED')`.


### recipe_details — RecipeDetail

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `product_variant_id` | BIGINT | ProductVariant | NN, FK | Variante |
| `ingredient_id` | BIGINT | Ingredient | NN, FK | Ingrediente |
| `quantity` | DOUBLE | Double | NN | Cantidad por postre (entero positivo para UNIT) |

UNIQUE: `(product_variant_id,ingredient_id)`.

CHECK: `quantity > 0`.

La integridad de UNIT (cantidad entera positiva y stock entero no negativo) se valida en Service porque las columnas compartidas son DOUBLE; el CHECK del script no puede expresar esa condición por unidad.


### cart_items — CartItem

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `cart_id` | BIGINT | Cart | NN, FK | Carrito |
| `product_variant_id` | BIGINT | ProductVariant | NN, FK | Variante |
| `quantity` | INT | Integer | NN | Cantidad |

UNIQUE: `(cart_id,product_variant_id)`.

CHECK: `quantity > 0`.


### order_items — OrderItem

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `order_id` | BIGINT | Order | NN, FK | Pedido |
| `product_variant_id` | BIGINT | ProductVariant | NN, FK | Variante |
| `product_name` | VARCHAR(120) | String | NN | Nombre histórico |
| `size` | VARCHAR(60) | String | NN | Tamaño histórico |
| `flavor` | VARCHAR(80) | String | NN | Sabor histórico |
| `quantity` | INT | Integer | NN | Unidades |
| `unit_price` | DECIMAL(12,2) | BigDecimal | NN | Precio histórico |

UNIQUE: `(order_id,product_variant_id)`.

CHECK: `quantity > 0`; `unit_price > 0`.


### payments — Payment

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `order_id` | BIGINT | Order | NN, FK | Pedido |
| `amount` | DECIMAL(12,2) | BigDecimal | NN | Monto |
| `status` | VARCHAR(15) | PaymentStatus | NN | Resultado |
| `created_at` | DATETIME | LocalDateTime | NN | Intento |
| `refunded_at` | DATETIME | LocalDateTime | NULL | Reembolso |

CHECK: `amount > 0`; `status IN ('APPROVED','REJECTED','REFUNDED')`.


### ingredient_movements — IngredientMovement

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `ingredient_id` | BIGINT | Ingredient | NN, FK | Ingrediente |
| `order_id` | BIGINT | Order | NULL | Pedido opcional |
| `type` | VARCHAR(10) | MovementType | NN | Tipo |
| `reason` | VARCHAR(30) | IngredientMovementReason | NN | Motivo |
| `quantity` | DOUBLE | Double | NN | Cantidad |
| `description` | VARCHAR(255) | String | NN | Justificación |
| `created_at` | DATETIME | LocalDateTime | NN | Fecha |

CHECK: `quantity > 0`; `type IN ('IN','OUT')`; `reason IN ('RESTOCK','ADJUSTMENT','WASTE','ORDER_CONFIRMATION','ORDER_CANCELLATION')`.


### product_movements — ProductMovement

| Columna | SQL | Java | Nulabilidad / valor inicial | Descripción |
|---|---|---|---|---|
| `id` | BIGINT | Long | NN, PK, AI | Identificador |
| `order_item_id` | BIGINT | OrderItem | NN, FK | Detalle de pedido |
| `type` | VARCHAR(10) | MovementType | NN | Tipo |
| `reason` | VARCHAR(30) | ProductMovementReason | NN | Motivo |
| `quantity` | INT | Integer | NN | Unidades |
| `description` | VARCHAR(255) | String | NN | Descripción |
| `created_at` | DATETIME | LocalDateTime | NN | Fecha |

CHECK: `quantity > 0`; `type IN ('IN','OUT')`; `reason IN ('PRODUCTION_COMPLETED','ORDER_SHIPMENT')`.


## Relaciones

| Padre | Dependiente | Multiplicidad | FK |
|---|---|---|---|
| users | addresses | 1 : 0..* | user_id |
| categories | products | 1 : 0..* | category_id |
| products | product_variants | 1 : 0..* | product_id |
| users | carts | 1 : 0..1 | user_id |
| users | orders | 1 : 0..* | user_id |
| product_variants | recipe_details | 1 : 0..* | product_variant_id |
| ingredients | recipe_details | 1 : 0..* | ingredient_id |
| carts | cart_items | 1 : 0..* | cart_id |
| product_variants | cart_items | 1 : 0..* | product_variant_id |
| orders | order_items | 1 : 1..* | order_id |
| product_variants | order_items | 1 : 0..* | product_variant_id |
| orders | payments | 1 : 0..* | order_id |
| ingredients | ingredient_movements | 1 : 0..* | ingredient_id |
| orders | ingredient_movements | 0..1 : 0..* | order_id |
| order_items | product_movements | 1 : 0..* | order_item_id |

Todas las FK usan ON DELETE RESTRICT y ON UPDATE RESTRICT; solo ingredient_movements.order_id admite NULL. El mínimo de un detalle por pedido y la existencia de carrito para CLIENT se garantizan en Service.

## Integridad funcional
- Categorías eliminables solo sin productos (incluso inactivos). Producto, variante e ingrediente se desactivan. No borrar historial.
- Los movimientos manuales de ingredientes no tienen pedido; RESTOCK IN, ADJUSTMENT IN/OUT, WASTE OUT. Confirmación OUT y cancelación IN requieren pedido. Productos terminados: READY/PRODUCTION_COMPLETED IN, SHIPPED/ORDER_SHIPMENT OUT, vinculados a OrderItem.
- Stock y movimientos se actualizan juntos en transacciones; aplicar normalización Double, límites numéricos y control concurrente. Mecanismo JPA de bloqueo pendiente de validar con temario. La transacción sola no garantiza ausencia de carreras.
- Crear pedido PENDING con al menos un detalle, precio congelado, dirección y datos históricos, tarifa COP 5000 y fecha válida. Un pendiente por cliente. Revalidar 48 h y disponibilidad antes de confirmar. Aprobación, descuento y vaciado del carrito atómicos; rechazo conserva PENDING. Cancelar CONFIRMED restituye movimientos originales y reembolsa; cancelar PENDING conserva carrito. No modificar historial.
- Subtotal de OrderItem calculado, subtotal y total de Order persistidos. Máximo un pago aprobado históricamente. Pago reembolsado conserva fecha original y refunded_at. Reportes por entrega efectiva para ventas/top cinco y creación para conteo; no crear tablas de reportes.
- Las fechas, combinaciones de movimientos, propiedad y roles, estados/transiciones, cantidad de detalles y equivalencia entre pago y total se validan en Service. Los CHECK del script son una segunda barrera. Para UNIT se exige cantidad entera positiva y stock entero no negativo (RN-093), y se rechaza con 400 un stock que no se conserve al convertir a Double.

## Generación del MER
Abrir MySQL Workbench, importar el archivo schema.sql con File > Import > Reverse Engineer MySQL Create Script, o ejecutarlo en una instancia nueva y usar Database > Reverse Engineer. Seleccionar bluecake, ordenar el EER, guardar database-model.mwb y exportar database-model.png. El equipo exportó el MER a PNG y lo incorporó como diagrams/database-diagram.png; no se ha validado un .mwb aquí. El script no incluye DROP ni seed; no ejecutarlo sobre tablas existentes como migración. Versiones JPA/Hibernate y estrategia de generación física pendientes de acuerdo con la asignatura.

## Decisiones
DD-016 nombre bluecake; DD-017 InnoDB/utf8mb4; DD-018 DECIMAL(12,2); DD-019 DOUBLE normalizado; DD-020 RESTRICT; DD-021 CHECK; DD-022 descartada (sin índices explícitos); DD-023 tarifa desde servicio y copia histórica; DD-024 datos iniciales comunes pendientes (admin, clientes, catálogo, recetas y entradas coherentes; sin credenciales reales). No se implementa código Java.
