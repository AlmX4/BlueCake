# Historias de usuario — v1.3

32 historias. Prioridad alta/media; estimaciones, sprint y responsables en [planificación aprobada](13-sprint-planning.md). Los criterios se verifican manualmente y se aplica la Definition of Done de CONTRIBUTING.md.

## HU-001 — Registrar cuenta de cliente

**Historia:** Como Visitante, quiero registrar una cuenta, para realizar compras.

**RF:** 001 | **RN:** 001–003,007 | **Prioridad:** Alta | **Dependencias HU:** Ninguna.

### Criterios de aceptación

- [ ] Nombres, apellidos, teléfono, correo y contraseña obligatorios
- [ ] correo único
- [ ] mínimo ocho caracteres
- [ ] hash BCrypt
- [ ] rol CLIENT automático
- [ ] respuesta sin contraseña ni hash
- [ ] confirmación de registro.

## HU-002 — Iniciar y cerrar sesión

**Historia:** Como Usuario registrado, quiero iniciar y cerrar sesión, para acceder a mi interfaz de forma segura.

**RF:** 002–004 | **RN:** 004,087 | **Prioridad:** Alta | **Dependencias HU:** 001; carga ADMIN.

### Criterios de aceptación

- [ ] Correo y contraseña
- [ ] rechazar credenciales incorrectas
- [ ] JWT al autenticar
- [ ] dirigir según rol
- [ ] eliminar token local al salir
- [ ] conservar carrito.

## HU-003 — Controlar acceso según rol

**Historia:** Como Usuario, quiero acceder solo a funciones autorizadas, para proteger datos y operaciones.

**RF:** 008 | **RN:** 003–006,080 | **Prioridad:** Alta | **Dependencias HU:** 002.

### Criterios de aceptación

- [ ] Catálogo público
- [ ] endpoints protegidos requieren JWT válido no expirado
- [ ] cliente no accede a administración ni recursos ajenos
- [ ] autorización en backend.

## HU-004 — Gestionar perfil personal

**Historia:** Como Usuario registrado, quiero consultar y actualizar mis datos, para mantener mi perfil actualizado.

**RF:** 005–006 | **RN:** 001,003,006,059 | **Prioridad:** Media | **Dependencias HU:** 003.

### Criterios de aceptación

- [ ] Consultar perfil propio
- [ ] editar campos autorizados
- [ ] correo único
- [ ] rol inmutable
- [ ] persistir cambios
- [ ] no alterar historial.

## HU-005 — Consultar clientes registrados

**Historia:** Como ADMIN, quiero consultar clientes, para conocer usuarios de la tienda.

**RF:** 007 | **RN:** 004,006 | **Prioridad:** Media | **Dependencias HU:** 003.

### Criterios de aceptación

- [ ] Listar clientes
- [ ] mostrar solo datos autorizados
- [ ] sin hashes ni tokens
- [ ] acceso exclusivo ADMIN.

## HU-006 — Gestionar categorías

**Historia:** Como ADMIN, quiero gestionar categorías, para organizar catálogo.

**RF:** 009 | **RN:** 008,014,016,092 | **Prioridad:** Alta | **Dependencias HU:** 003.

### Criterios de aceptación

- [ ] Crear, consultar, actualizar y eliminar categorías sin productos asociados
- [ ] nombre obligatorio y único
- [ ] rechazar eliminación si existen productos asociados, incluso inactivos
- [ ] preservar productos e historial.

## HU-007 — Gestionar productos

**Historia:** Como ADMIN, quiero gestionar postres, para mantener catálogo actualizado.

**RF:** 010–012 | **RN:** 008,014–017 | **Prioridad:** Alta | **Dependencias HU:** 006.

### Criterios de aceptación

- [ ] Crear con nombre, descripción, categoría y URL
- [ ] validar categoría
- [ ] consultar, actualizar, activar y desactivar
- [ ] inactivos no comprables
- [ ] no borrar productos con historial.

## HU-008 — Gestionar variantes

**Historia:** Como ADMIN, quiero configurar tamaños y sabores, para ofrecer presentaciones.

**RF:** 013–014 | **RN:** 009–015,021–024 | **Prioridad:** Alta | **Dependencias HU:** 007.

### Criterios de aceptación

- [ ] Asociar producto existente
- [ ] tamaño y sabor libres
- [ ] precio positivo en COP con hasta dos decimales
- [ ] combinación única
- [ ] consultar, editar, activar y desactivar
- [ ] sin receta válida no comercializable.

## HU-009 — Consultar y buscar catálogo

**Historia:** Como Visitante/CLIENT, quiero consultar y buscar postres, para encontrar productos.

**RF:** 015–016 | **RN:** 009,014 | **Prioridad:** Alta | **Dependencias HU:** 007,008.

### Criterios de aceptación

- [ ] Acceso público
- [ ] mostrar activos con imagen y precio de referencia
- [ ] filtrar categoría y buscar nombre
- [ ] excluir productos y variantes inactivos de oferta; categorías sin estado active
- [ ] mensaje sin resultados.

## HU-010 — Consultar detalles y disponibilidad

**Historia:** Como Visitante/CLIENT, quiero consultar variantes, precios y disponibilidad, para elegir presentación.

**RF:** 017,026 | **RN:** 009,014,022,024,030 | **Prioridad:** Alta | **Dependencias HU:** 008,009,016.

### Criterios de aceptación

- [ ] Mostrar descripción e imagen
- [ ] seleccionar variantes activas
- [ ] precio de variante
- [ ] disponibilidad de producción
- [ ] impedir compra sin receta válida o stock
- [ ] mostrar agotados como no disponibles.

## HU-011 — Gestionar ingredientes

**Historia:** Como ADMIN, quiero gestionar ingredientes, para organizar materia prima.

**RF:** 018–020 | **RN:** 018–019,024,026,083 | **Prioridad:** Alta | **Dependencias HU:** 003.

### Criterios de aceptación

- [ ] Crear con nombre y unidad gramos/mililitros/unidades
- [ ] stock inicial cero
- [ ] consultar y editar datos autorizados
- [ ] activar/desactivar
- [ ] stock no editable directamente
- [ ] recetas con inactivos no comprables.

## HU-012 — Configurar recetas

**Historia:** Como ADMIN, quiero configurar ingredientes y cantidades por variante, para determinar consumo.

**RF:** 021–022 | **RN:** 020–025 | **Prioridad:** Alta | **Dependencias HU:** 008,011.

### Criterios de aceptación

- [ ] Seleccionar variante
- [ ] agregar ingredientes existentes
- [ ] cantidades finitas y positivas; en GRAM/MILLILITER fracciones de hasta tres decimales y en UNIT enteros positivos, en la unidad correspondiente
- [ ] no repetir ingrediente
- [ ] modificar/retirar
- [ ] receta válida contiene al menos uno y ninguno inactivo.

## HU-013 — Consultar recetas

**Historia:** Como ADMIN, quiero consultar composición de variantes, para conocer insumos requeridos.

**RF:** 023 | **RN:** 021–025 | **Prioridad:** Media | **Dependencias HU:** 012.

### Criterios de aceptación

- [ ] Mostrar variante, ingredientes, cantidades y unidades
- [ ] indicar ausencia de receta
- [ ] acceso ADMIN.

## HU-014 — Registrar movimientos manuales

**Historia:** Como ADMIN, quiero registrar entradas y salidas de ingredientes, para actualizar y justificar stock.

**RF:** 024,069 | **RN:** 027,038,081–084 | **Prioridad:** Alta | **Dependencias HU:** 011.

### Criterios de aceptación

- [ ] Seleccionar ingrediente
- [ ] entrada o salida
- [ ] cantidad finita y positiva; en GRAM/MILLILITER fracciones de hasta tres decimales y en UNIT enteros positivos
- [ ] motivo obligatorio
- [ ] salida no supera stock
- [ ] actualizar existencias y registrar fecha, tipo, cantidad, motivo
- [ ] movimientos inmutables.

## HU-015 — Consultar existencias

**Historia:** Como ADMIN, quiero consultar stock de ingredientes y postres, para conocer inventario actual.

**RF:** 025,031 | **RN:** 026,035–038 | **Prioridad:** Alta | **Dependencias HU:** 014; 025 para postres.

### Criterios de aceptación

- [ ] Mostrar stock y unidad de ingredientes
- [ ] cantidades terminadas por variante y pedido
- [ ] consistencia con movimientos
- [ ] no negativos.

## HU-016 — Calcular disponibilidad

**Historia:** Como CLIENT, quiero conocer si pueden prepararse los postres, para evitar pedidos inviables.

**RF:** 026,038 | **RN:** 029–032 | **Prioridad:** Alta | **Dependencias HU:** 012,014.

### Criterios de aceptación

- [ ] Consultar receta
- [ ] calcular máximo por ingrediente limitante
- [ ] considerar cantidades y consumo compartido
- [ ] rechazar exceso
- [ ] no modificar stock
- [ ] sin límite diario.

## HU-017 — Consultar historial de inventario

**Historia:** Como ADMIN, quiero consultar movimientos, para conocer variaciones.

**RF:** 032 | **RN:** 038,084 | **Prioridad:** Media | **Dependencias HU:** 014; 024,025,027 para historial completo.

### Criterios de aceptación

- [ ] Mostrar entradas y salidas con fecha, cantidad, tipo, motivo e ingrediente o variante
- [ ] identificar pedido en movimientos automáticos
- [ ] conservar correcciones
- [ ] no editar ni eliminar.

## HU-018 — Agregar postres al carrito

**Historia:** Como CLIENT, quiero agregar variantes, para seleccionar compra.

**RF:** 033,038 | **RN:** 039–042,089 | **Prioridad:** Alta | **Dependencias HU:** 003,010,016.

### Criterios de aceptación

- [ ] Autenticación
- [ ] variante activa
- [ ] cantidad entera positiva
- [ ] sumar si ya existe
- [ ] validar consumo acumulado
- [ ] persistir MySQL
- [ ] no reservar stock
- [ ] rechazar modificación con pedido PENDING.

## HU-019 — Consultar y modificar carrito

**Historia:** Como CLIENT, quiero consultar y modificar selección, para ajustar compra.

**RF:** 034–038 | **RN:** 039–044,087,089 | **Prioridad:** Alta | **Dependencias HU:** 018.

### Criterios de aceptación

- [ ] Mostrar variantes, cantidad, precio vigente y subtotal
- [ ] aumentar/disminuir/eliminar
- [ ] recalcular y validar disponibilidad
- [ ] recuperar entre sesiones
- [ ] solo lectura si PENDING.

## HU-020 — Vaciar carrito

**Historia:** Como CLIENT, quiero eliminar todos los productos, para reiniciar selección.

**RF:** 039 | **RN:** 039,046,089 | **Prioridad:** Alta | **Dependencias HU:** 018.

### Criterios de aceptación

- [ ] Vaciar si no hay PENDING
- [ ] subtotal cero
- [ ] conservar carrito asociado
- [ ] no alterar stock
- [ ] carrito vacío no genera pedido.

## HU-021 — Generar pedido

**Historia:** Como CLIENT, quiero generar pedido desde carrito, para solicitar postres y entrega.

**RF:** 040–043 | **RN:** 044,046–053,069–071,088–089 | **Prioridad:** Alta | **Dependencias HU:** 019,016,030.

### Criterios de aceptación

- [ ] Autenticado con carrito no vacío y sin otro PENDING
- [ ] dirección Cúcuta
- [ ] entrega mínimo 48 h
- [ ] validar variantes, precios y stock
- [ ] resumen con COP 5000
- [ ] guardar precios y datos históricos
- [ ] crear PENDING sin descontar
- [ ] bloquear carrito.

## HU-022 — Consultar mis pedidos

**Historia:** Como CLIENT, quiero consultar historial y estado, para conocer progreso.

**RF:** 044–045 | **RN:** 006,047,059 | **Prioridad:** Alta | **Dependencias HU:** 021.

### Criterios de aceptación

- [ ] Listar pedidos propios con fecha, total y estado
- [ ] detalle de variantes y cantidades
- [ ] dirección y fecha histórica
- [ ] impedir acceso ajeno.

## HU-023 — Consultar pedidos administrativos

**Historia:** Como ADMIN, quiero consultar pedidos de clientes, para organizar preparación y entrega.

**RF:** 047–048,050,063 | **RN:** 055,073 | **Prioridad:** Alta | **Dependencias HU:** 021.

### Criterios de aceptación

- [ ] Listar todos
- [ ] filtrar estado/fecha
- [ ] ver cliente y entrega, productos y cantidades
- [ ] identificar confirmados por preparar
- [ ] solo ADMIN.

## HU-024 — Cancelar pedido

**Historia:** Como CLIENT/ADMIN, quiero cancelar antes de preparación, para desistir de compra.

**RF:** 028,046,056 | **RN:** 034,056,058,065,090–091 | **Prioridad:** Alta | **Dependencias HU:** 021,027.

### Criterios de aceptación

- [ ] Cliente solo propios
- [ ] ADMIN cualquiera
- [ ] únicamente PENDING o CONFIRMED
- [ ] sin aprobación adicional
- [ ] PENDING sin restitución ni reembolso, conserva y desbloquea carrito
- [ ] CONFIRMED restituye cantidades originales y reembolsa total
- [ ] CANCELLED terminal
- [ ] fecha vencida exige cancelar y crear nuevo.

## HU-025 — Gestionar preparación y entrega

**Historia:** Como ADMIN, quiero actualizar estados, para controlar elaboración y despacho.

**RF:** 029–030,049 | **RN:** 035–038,055,057–058,073 | **Prioridad:** Alta | **Dependencias HU:** 023,027.

### Criterios de aceptación

- [ ] CONFIRMED a IN_PREPARATION a READY a SHIPPED a DELIVERED
- [ ] READY registra entrada de postres
- [ ] SHIPPED salida
- [ ] rechazar transiciones inválidas y duplicados
- [ ] clientes no pueden cambiar estados administrativos.

## HU-026 — Simular pagos y reintentos

**Historia:** Como CLIENT, quiero simular pago y reintentar rechazo, para completar compra.

**RF:** 051–053,055 | **RN:** 060–064,066,086,091 | **Prioridad:** Alta | **Dependencias HU:** 021.

### Criterios de aceptación

- [ ] Solo pedido propio PENDING
- [ ] simular aprobado/rechazado
- [ ] monto igual al total
- [ ] registrar intento y fecha
- [ ] rechazo conserva PENDING y no afecta inventario
- [ ] reintentar si plazo válido
- [ ] sin datos bancarios reales.

## HU-027 — Confirmar compra y descontar ingredientes

**Historia:** Como CLIENT, quiero confirmar pedido tras pago exitoso, para garantizar disponibilidad.

**RF:** 027,053–054 | **RN:** 028,031–033,045,054,063,086,089 | **Prioridad:** Alta | **Dependencias HU:** 026,016,014.

### Criterios de aceptación

- [ ] Verificar PENDING, variantes activas, ingredientes y plazo 48 h
- [ ] sumar consumo
- [ ] descontar stock y registrar movimientos por pedido
- [ ] registrar pago aprobado y CONFIRMED
- [ ] vaciar y desbloquear carrito
- [ ] operación consistente sin efectos parciales
- [ ] impedir pago o descuento duplicado y stock negativo concurrente.

## HU-028 — Consultar historial de pagos

**Historia:** Como CLIENT/ADMIN, quiero consultar intentos y reembolsos, para conocer resultados.

**RF:** 057 | **RN:** 006,063,065 | **Prioridad:** Media | **Dependencias HU:** 026,027,024.

### Criterios de aceptación

- [ ] Mostrar intentos con monto, fecha y estado
- [ ] identificar aprobados, rechazados y reembolsos
- [ ] cliente solo propios, ADMIN cualquiera.

## HU-029 — Gestionar direcciones

**Historia:** Como CLIENT, quiero gestionar direcciones propias, para recibir pedidos en Cúcuta.

**RF:** 058–059,070 | **RN:** 006,068,085 | **Prioridad:** Alta | **Dependencias HU:** 003.

### Criterios de aceptación

- [ ] Registrar dirección, barrio y referencia complementaria
- [ ] ciudad fija Cúcuta
- [ ] consultar, editar y eliminar propias
- [ ] conservar datos históricos
- [ ] impedir acceso ajeno.

## HU-030 — Configurar entrega

**Historia:** Como CLIENT, quiero seleccionar dirección y fecha/hora, para programar domicilio.

**RF:** 060–062,064 | **RN:** 049,067–072,085–086 | **Prioridad:** Alta | **Dependencias HU:** 029,019.

### Criterios de aceptación

- [ ] Elegir dirección propia
- [ ] fecha/hora mínimo 48 h
- [ ] tarifa fija COP 5000 incluida en total
- [ ] guardar datos históricos
- [ ] sin recogida en tienda.

## HU-031 — Consultar indicadores de ventas

**Historia:** Como ADMIN, quiero consultar total de ventas y pedidos, para conocer desempeño.

**RF:** 065–066,068 | **RN:** 074–076,078–079 | **Prioridad:** Media | **Dependencias HU:** 025,027.

### Criterios de aceptación

- [ ] Ventas solo entregadas, pagadas y no reembolsadas con totales históricos incluyendo domicilio
- [ ] contar todos los pedidos
- [ ] filtro fechas válido
- [ ] ventas por entrega efectiva y conteo por creación
- [ ] cero sin datos
- [ ] ADMIN.

## HU-032 — Consultar productos más vendidos

**Historia:** Como ADMIN, quiero consultar ranking de productos, para identificar demanda.

**RF:** 067–068 | **RN:** 074–075,077–079 | **Prioridad:** Media | **Dependencias HU:** 025,027.

### Criterios de aceptación

- [ ] Sumar unidades de variantes agrupadas por producto en pedidos entregados pagados no reembolsados
- [ ] ordenar descendente
- [ ] máximo cinco
- [ ] filtro de fechas de entrega
- [ ] tabla HTML sin librerías externas.
