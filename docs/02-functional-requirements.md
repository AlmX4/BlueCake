# Requisitos funcionales — v1.3

## MOD-01 — Usuarios y autenticación

- RF-001: Registrar nuevos clientes.
- RF-002: Iniciar sesión con correo y contraseña.
- RF-003: Generar JWT al autenticar correctamente.
- RF-004: Cerrar sesión.
- RF-005: Consultar perfil propio.
- RF-006: Actualizar información personal.
- RF-007: Consultar clientes registrados (ADMIN).
- RF-008: Restringir funcionalidades según rol y propiedad.

## MOD-02 — Catálogo

- RF-009: Registrar, consultar, actualizar y eliminar categorías únicamente cuando no tengan productos asociados.
- RF-010: Registrar productos con nombre, descripción, categoría y URL de imagen.
- RF-011: Actualizar productos.
- RF-012: Activar y desactivar productos.
- RF-013: Registrar variantes con tamaño, sabor y precio.
- RF-014: Consultar, actualizar y desactivar variantes.
- RF-015: Consultar catálogo activo públicamente.
- RF-016: Filtrar por categoría y buscar por nombre.
- RF-017: Consultar detalles, variantes, precios y disponibilidad.

## MOD-03 — Recetas e ingredientes

- RF-018: Registrar ingredientes con nombre y unidad.
- RF-019: Consultar y actualizar ingredientes.
- RF-020: Desactivar ingredientes.
- RF-021: Configurar una receta por variante.
- RF-022: Agregar, modificar y retirar ingredientes de recetas con cantidades positivas; en GRAM y MILLILITER se admiten fracciones de hasta tres decimales y en UNIT se exigen enteros positivos.
- RF-023: Consultar ingredientes y cantidades por variante.

## MOD-04 — Inventario

- RF-024: Registrar entradas manuales de ingredientes con cantidad positiva y motivo; en GRAM y MILLILITER se admiten fracciones de hasta tres decimales y en UNIT se exigen enteros positivos.
- RF-025: Consultar existencias de ingredientes.
- RF-026: Calcular disponibilidad según recetas y stock, sin límite diario.
- RF-027: Descontar ingredientes al confirmar pedido con pago aprobado.
- RF-028: Restituir ingredientes al cancelar pedido confirmado antes de preparación.
- RF-029: Registrar entrada de productos terminados al finalizar preparación.
- RF-030: Registrar salida al despachar pedido.
- RF-031: Consultar existencias de productos terminados.
- RF-032: Consultar historial de movimientos.

## MOD-05 — Carrito

- RF-033: Agregar variantes a carrito persistente en MySQL.
- RF-034: Consultar productos, cantidades y precios y recuperar carrito entre sesiones.
- RF-035: Modificar cantidades.
- RF-036: Eliminar variantes.
- RF-037: Calcular subtotal.
- RF-038: Validar consumo acumulado de ingredientes.
- RF-039: Vaciar carrito.

## MOD-06 — Pedidos y producción

- RF-040: Generar pedido desde carrito válido.
- RF-041: Consultar resumen antes de pagar.
- RF-042: Calcular total incluyendo domicilio.
- RF-043: Conservar cantidades y precios unitarios históricos.
- RF-044: Consultar historial propio.
- RF-045: Consultar detalle y estado de pedido propio.
- RF-046: Cancelar directamente pedidos pendientes o confirmados (cliente propietario o ADMIN).
- RF-047: Consultar todos los pedidos (ADMIN).
- RF-048: Filtrar pedidos por estado y fecha.
- RF-049: Actualizar estado según transiciones permitidas.
- RF-050: Consultar productos y cantidades por preparar.

## MOD-07 — Pagos

- RF-051: Simular pago de pedido pendiente.
- RF-052: Simular aprobación o rechazo.
- RF-053: Registrar monto, fecha y resultado de intentos.
- RF-054: Confirmar pedido con pago aprobado y stock suficiente.
- RF-055: Conservar pedido pendiente tras rechazo y permitir reintentos.
- RF-056: Registrar reembolso simulado al cancelar pedido pagado.
- RF-057: Consultar pagos asociados a pedidos.

## MOD-08 — Domicilios

- RF-058: Registrar direcciones en Cúcuta.
- RF-059: Consultar, actualizar y eliminar direcciones propias.
- RF-060: Seleccionar dirección al generar pedido.
- RF-061: Seleccionar fecha y hora con mínimo 48 horas de anticipación.
- RF-062: Aplicar tarifa fija COP 5000.
- RF-063: Consultar datos de entrega (ADMIN).
- RF-064: Conservar datos históricos de dirección.

## MOD-09 — Reportes

- RF-065: Calcular ventas de pedidos entregados, pagados y no reembolsados.
- RF-066: Consultar cantidad de pedidos registrados.
- RF-067: Consultar productos más vendidos por unidades de pedidos entregados, pagados y no reembolsados.
- RF-068: Filtrar reportes por rango de fechas.

## Adiciones v1.1
- RF-069 (MOD-04): Registrar salidas manuales de ingredientes con cantidad positiva y justificación; en GRAM y MILLILITER se admiten fracciones de hasta tres decimales y en UNIT se exigen enteros positivos.
- RF-070 (MOD-08): Validar que la dirección seleccionada corresponda a Cúcuta.

Los permisos específicos se detallan en reglas e historias. Total: 70 requisitos.
