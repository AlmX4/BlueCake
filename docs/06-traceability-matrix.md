# Matriz de trazabilidad — v1.3

| Módulo | RF | RN principales | HU |
|---|---|---|---|
| MOD-01 Usuarios | 001–008 | 001–007,080 | 001–005 |
| MOD-02 Catálogo | 009–017 | 008–017,092 | 006–010 |
| MOD-03 Recetas | 018–023 | 018–025 | 011–013 |
| MOD-04 Inventario | 024–032,069 | 026–038,081–084 | 014–017,024,025,027 |
| MOD-05 Carrito | 033–039 | 039–046,087–090 | 016,018–020,021,024,027 |
| MOD-06 Pedidos | 040–050 | 047–059,088–091 | 021–025,027 |
| MOD-07 Pagos | 051–057 | 060–066,086 | 024,026–028 |
| MOD-08 Domicilios | 058–064,070 | 067–073,085–086 | 023,029–030 |
| MOD-09 Reportes | 065–068 | 074–079 | 031–032 |

## Backlog y trazabilidad por historia

| HU | Historia | RF | RN | Prioridad | Dependencias HU |
|---|---|---|---|---|---|
| HU-001 | Registrar cuenta de cliente | 001 | 001–003,007 | Alta | Ninguna |
| HU-002 | Iniciar y cerrar sesión | 002–004 | 004,087 | Alta | 001; carga ADMIN |
| HU-003 | Controlar acceso según rol | 008 | 003–006,080 | Alta | 002 |
| HU-004 | Gestionar perfil personal | 005–006 | 001,003,006,059 | Media | 003 |
| HU-005 | Consultar clientes registrados | 007 | 004,006 | Media | 003 |
| HU-006 | Gestionar categorías | 009 | 008,014,016,092 | Alta | 003 |
| HU-007 | Gestionar productos | 010–012 | 008,014–017 | Alta | 006 |
| HU-008 | Gestionar variantes | 013–014 | 009–015,021–024 | Alta | 007 |
| HU-009 | Consultar y buscar catálogo | 015–016 | 009,014 | Alta | 007,008 |
| HU-010 | Consultar detalles y disponibilidad | 017,026 | 009,014,022,024,030 | Alta | 008,009,016 |
| HU-011 | Gestionar ingredientes | 018–020 | 018–019,024,026,083 | Alta | 003 |
| HU-012 | Configurar recetas | 021–022 | 020–025 | Alta | 008,011 |
| HU-013 | Consultar recetas | 023 | 021–025 | Media | 012 |
| HU-014 | Registrar movimientos manuales | 024,069 | 027,038,081–084 | Alta | 011 |
| HU-015 | Consultar existencias | 025,031 | 026,035–038 | Alta | 014; 025 para postres |
| HU-016 | Calcular disponibilidad | 026,038 | 029–032 | Alta | 012,014 |
| HU-017 | Consultar historial de inventario | 032 | 038,084 | Media | 014; 024,025,027 para historial completo |
| HU-018 | Agregar postres al carrito | 033,038 | 039–042,089 | Alta | 003,010,016 |
| HU-019 | Consultar y modificar carrito | 034–038 | 039–044,087,089 | Alta | 018 |
| HU-020 | Vaciar carrito | 039 | 039,046,089 | Alta | 018 |
| HU-021 | Generar pedido | 040–043 | 044,046–053,069–071,088–089 | Alta | 019,016,030 |
| HU-022 | Consultar mis pedidos | 044–045 | 006,047,059 | Alta | 021 |
| HU-023 | Consultar pedidos administrativos | 047–048,050,063 | 055,073 | Alta | 021 |
| HU-024 | Cancelar pedido | 028,046,056 | 034,056,058,065,090–091 | Alta | 021,027 |
| HU-025 | Gestionar preparación y entrega | 029–030,049 | 035–038,055,057–058,073 | Alta | 023,027 |
| HU-026 | Simular pagos y reintentos | 051–053,055 | 060–064,066,086,091 | Alta | 021 |
| HU-027 | Confirmar compra y descontar ingredientes | 027,053–054 | 028,031–033,045,054,063,086,089 | Alta | 026,016,014 |
| HU-028 | Consultar historial de pagos | 057 | 006,063,065 | Media | 026,027,024 |
| HU-029 | Gestionar direcciones | 058–059,070 | 006,068,085 | Alta | 003 |
| HU-030 | Configurar entrega | 060–062,064 | 049,067–072,085–086 | Alta | 029,019 |
| HU-031 | Consultar indicadores de ventas | 065–066,068 | 074–076,078–079 | Media | 025,027 |
| HU-032 | Consultar productos más vendidos | 067–068 | 074–075,077–079 | Media | 025,027 |

Los números abreviados corresponden a los prefijos RF, RN o HU de su columna. Cobertura documental de RF-001 a RF-070; no implica pruebas ejecutadas. RNF y RT son transversales. Priorizar flujo principal; reportes y consultas secundarias después. Dependencias administrativas de seguridad pueden completarse según temario en local, nunca publicar endpoints desprotegidos.
