# Reglas de negocio — v1.3

## Usuarios

- RN-001: Correo electrónico único.
- RN-002: Registro público asigna CLIENT.
- RN-003: Usuario no puede asignar ni modificar su rol.
- RN-004: Solo CLIENT y ADMIN.
- RN-005: Autenticación obligatoria para carrito y compra.
- RN-006: Cliente solo accede a recursos propios.
- RN-007: Contraseña de mínimo ocho caracteres.

## Catálogo

- RN-008: Producto pertenece a una categoría.
- RN-009: Producto comercializable requiere al menos una variante activa.
- RN-010: Variante pertenece a un producto.
- RN-011: Combinación tamaño/sabor única por producto.
- RN-012: Precio de variante mayor que cero, expresado en COP con hasta dos decimales.
- RN-013: Tamaño y sabor libres, configurados por ADMIN.
- RN-014: Productos y variantes inactivos no se usan en compras nuevas; las categorías no tienen estado de activación.
- RN-015: No eliminar físicamente productos/variantes con historial de pedidos.
- RN-016: Solo ADMIN gestiona catálogo.
- RN-017: Imágenes mediante URL, no binarios en MySQL.

## Recetas

- RN-018: Ingrediente tiene unidad definida.
- RN-019: Unidades: gramos, mililitros, unidades.
- RN-020: Cantidad requerida finita y mayor que cero; admite fracciones según unidad y precisión acordada.
- RN-021: Cada variante tiene receta propia.
- RN-022: Receta comercializable contiene al menos un ingrediente.
- RN-023: Ingrediente no repetido dentro de receta.
- RN-024: Receta con cualquier ingrediente inactivo no es comercializable.
- RN-025: Cantidad en unidad definida del ingrediente.

## Inventario

- RN-026: Stock inicial cero y existencias finitas, no negativas; en UNIT el stock es un entero no negativo (RN-093).
- RN-027: Entrada manual finita, positiva y con motivo obligatorio; en GRAM y MILLILITER admite fracciones de hasta tres decimales y en UNIT exige un entero positivo (RN-093).
- RN-028: Descuento automático de ingredientes únicamente al confirmar pedido.
- RN-029: Carrito no descuenta ni reserva ingredientes.
- RN-030: Disponibilidad depende del stock de ingredientes, sin límite diario.
- RN-031: Acumular consumo de ingredientes compartidos por variantes.
- RN-032: No confirmar si algún ingrediente es insuficiente.
- RN-033: No descontar dos veces un mismo pedido.
- RN-034: Cancelar antes de preparación restituye cantidades originales descontadas.
- RN-035: Entrada de postres terminados al pasar a READY.
- RN-036: Salida de postres terminados al pasar a SHIPPED.
- RN-037: Postres terminados asignados a su pedido, no a venta libre.
- RN-038: Movimiento registra cantidad, fecha, tipo y motivo.

## Carrito

- RN-039: Un único carrito activo persistente por cliente.
- RN-040: Cantidades enteras positivas.
- RN-041: Agregar variante existente incrementa cantidad.
- RN-042: Subtotal de elemento = cantidad por precio vigente.
- RN-043: Subtotal del carrito = suma de subtotales.
- RN-044: Verificar precios al crear pedido y conservarlos durante todo su ciclo; antes de aprobar pago revalidar disponibilidad y estado comercial de productos e ingredientes.
- RN-045: Vaciar carrito al confirmar pedido.
- RN-046: Carrito vacío no genera pedido.

## Pedidos

- RN-047: Pedido pertenece a cliente registrado.
- RN-048: Pedido contiene al menos un producto.
- RN-049: Pedido tiene dirección y fecha/hora válidas.
- RN-050: Conservar precios unitarios al crear pedido.
- RN-051: No modificar productos ni cantidades de pedido confirmado.
- RN-052: Total = subtotal + domicilio.
- RN-053: Pedido nuevo en PENDING.
- RN-054: Confirmar solo con pago aprobado e ingredientes descontados correctamente.
- RN-055: Solo ADMIN inicia y finaliza preparación.
- RN-056: Cliente cancela directamente pedidos propios PENDING o CONFIRMED; ADMIN también puede cancelar en esos estados.
- RN-057: Solo transiciones autorizadas.
- RN-058: DELIVERED y CANCELLED terminales, no se reactivan ni eliminan físicamente.
- RN-059: Cambios en recetas, precios, productos o direcciones no alteran historial del pedido.

## Pagos

- RN-060: Todos los pagos simulados.
- RN-061: Monto igual al total del pedido.
- RN-062: Rechazo no confirma ni afecta inventario.
- RN-063: Varios intentos rechazados, máximo un aprobado.
- RN-064: No nuevos pagos en pedidos no pendientes.
- RN-065: Cancelación de pedido pagado registra reembolso simulado total.
- RN-066: No solicitar ni almacenar tarjetas, códigos ni credenciales financieras reales.

## Domicilios

- RN-067: Solo domicilio, sin recogida.
- RN-068: Cliente selecciona direcciones propias.
- RN-069: Entrega mínimo 48 horas después de confirmación.
- RN-070: Tarifa fija COP 5000.
- RN-071: Conservar tarifa histórica.
- RN-072: Cambios del perfil no alteran dirección histórica del pedido.
- RN-073: Solo ADMIN marca enviado o entregado.

## Reportes

- RN-074: Solo ADMIN consulta reportes.
- RN-075: Ventas efectivas: DELIVERED, pago aprobado y no reembolsado.
- RN-076: Cancelados excluidos de ventas.
- RN-077: Ranking suma unidades de todas las variantes por producto en ventas efectivas.
- RN-078: Usar valores históricos del pedido.
- RN-079: Fecha inicial no posterior a final.

## Adiciones v1.1

- RN-080: ADMIN inicial mediante carga de datos; sin registro público.
- RN-081: Salida manual de ingrediente finita, positiva y con justificación; en GRAM y MILLILITER admite fracciones de hasta tres decimales y en UNIT exige un entero positivo (RN-093).
- RN-082: Salida manual no supera stock disponible.
- RN-083: No modificar stock directamente sin movimiento.
- RN-084: Movimientos inmutables; corregir con nuevo movimiento.
- RN-085: Solo entregas en Cúcuta.
- RN-086: Revalidar 48 horas al confirmar pago, incluidos reintentos.
- RN-087: Cerrar sesión conserva carrito.

## Simplificaciones v1.2

- RN-088: Máximo un pedido PENDING simultáneo por cliente.
- RN-089: Carrito no modificable mientras haya pedido PENDING.
- RN-090: Cancelar PENDING conserva y desbloquea carrito.
- RN-091: Si entrega deja de cumplir 48 horas, cancelar pedido pendiente y crear uno nuevo con fecha válida.

## Ajustes v1.3

- RN-092: Una categoría solo podrá eliminarse físicamente si no tiene productos asociados, incluidos inactivos.

## Acuerdo de unidades

- RN-093: UNIT representa piezas completas. Las cantidades de recetas y de movimientos de ingredientes UNIT deben ser enteros positivos, y su stock debe ser un entero no negativo. GRAM y MILLILITER admiten fracciones de hasta tres decimales. Si el stock normalizado con BigDecimal no puede representarse sin pérdida al convertirlo a Double, la operación se rechaza con 400 y no se modifica el stock ni se registra el movimiento.

## Transiciones

PENDING → CONFIRMED (pago aprobado y descuento atómico); PENDING → CANCELLED (sin restitución); CONFIRMED → CANCELLED (restitución exacta y reembolso); CONFIRMED → IN_PREPARATION → READY → SHIPPED → DELIVERED. READY registra entrada de postres, SHIPPED salida. Rechazo de pago mantiene PENDING. No se permiten otras transiciones.

## Cálculos y precisiones

Subtotal = suma de cantidad × precio unitario; total = subtotal + COP 5000. Disponibilidad individual = mínimo de floor(stock/cantidad por receta) de todos los ingredientes. Para pedidos acumular consumo por ingrediente. Cancelaciones restituyen cantidades de movimientos originales, no recetas actuales. Usar precios, dirección y tarifa históricos. Ventas incluyen domicilio; filtrar por entrega efectiva; conteo de todos los pedidos por creación; top cinco por unidades. Fechas en America/Bogota, cobertura declarativa Cúcuta. Correcciones manuales solo de ingredientes; movimientos de productos terminados automáticos. Estas últimas precisiones son decisiones de diseño para revisión del equipo.

Los importes monetarios se representan con BigDecimal y las cantidades de ingredientes con Double, normalizadas según el modelo de dominio; las unidades de postres son Integer. El stock normalizado se rechaza con 400 si no se conserva al convertirlo a Double. El subtotal de OrderItem se calcula con el precio histórico y cantidad.
