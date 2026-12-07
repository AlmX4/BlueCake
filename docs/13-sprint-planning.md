# Planificación de sprints — v1.0

Aprobado. Java 21, IntelliJ IDEA, Maven, Spring Boot con Tomcat integrado; duración y fecha límite pendientes. S1–S7 son etapas sin calendario fijo. Equipo full stack: A @julio7879, B @AlmX4, C @Sofi11017. 32 HU + 15 TT = 47 Issues; 171 SP estimados; TT-015 compartida sin estimación. SP relativos, no horas. Revisar capacidad y estimación tras S1.

## Backlog

| ID | Sprint | Responsable | SP | Prioridad | Título | Dependencias | Precisiones técnicas |
|---|---|---|---:|---|---|---|---|
| TT-001 | S1 | julio7879 | 3 | Alta | Inicializar Spring Boot y Maven con Java 21 | — | Acordar versiones compatibles con Java 21; inicializar Maven en backend/ con com.bluecake; mantener static y paquetes; configuración local sin secretos; importar y arrancar en IntelliJ IDEA con Tomcat integrado. |
| TT-002 | S1 | AlmX4 | 5 | Alta | Implementar entidades y enumeraciones JPA | TT-001 | Mapear 14 entidades y 7 enums según dominio/SQL; revisar 15 FK, 8 UQ, tipos y nulabilidad; coordinar contribuciones; validar esquema sin recrearlo destructivamente. |
| TT-003 | S1 | Sofi11017 | 3 | Alta | Configurar MySQL y datos iniciales | TT-001 | Ejecutar schema.sql en base nueva; conexión local; preparar seed coherente con admin BCrypt y stock/movimientos; no publicar credenciales reales; verificar 14 tablas. |
| TT-004 | S1 | Sofi11017 | 3 | Alta | Configurar excepciones y Swagger | TT-001 | Manejo uniforme status/message, códigos HTTP, configuración OpenAPI y Bearer JWT; integrar errores de seguridad con HU-003; comprobar documentación. |
| TT-005 | S1 | AlmX4 | 3 | Alta | Preparar estilos y utilidades frontend comunes | TT-001 | Crear cuatro CSS y cuatro JS comunes según FE; fetch mismo origen, 204, errores y sesión; coordinar auth.js con A; comprobar layout responsive. |
| HU-001 | S1 | julio7879 | 3 | Alta | Registrar cuenta de cliente | TT-002,TT-003,TT-004,TT-005 | Ver HU original. |
| HU-002 | S1 | julio7879 | 5 | Alta | Iniciar y cerrar sesión | HU-001,TT-003 | Ver HU original. |
| HU-003 | S1 | julio7879 | 5 | Alta | Controlar acceso según rol | HU-002 | Ver HU original. |
| HU-004 | S2 | julio7879 | 3 | Media | Gestionar perfil personal | HU-003 | Ver HU original. |
| HU-005 | S2 | julio7879 | 2 | Media | Consultar clientes registrados | HU-003 | Ver HU original. |
| HU-029 | S2 | julio7879 | 5 | Alta | Gestionar direcciones | HU-003 | Ver HU original. |
| HU-006 | S2 | AlmX4 | 3 | Alta | Gestionar categorías | HU-003 | Ver HU original. |
| HU-007 | S2 | AlmX4 | 5 | Alta | Gestionar productos | HU-006 | Ver HU original. |
| HU-008 | S2 | AlmX4 | 5 | Alta | Gestionar variantes | HU-007 | Ver HU original. |
| HU-011 | S2 | Sofi11017 | 5 | Alta | Gestionar ingredientes | HU-003 | Ver HU original. |
| HU-014 | S2 | Sofi11017 | 5 | Alta | Registrar movimientos manuales | HU-011 | Ver HU original. |
| HU-012 | S3 | Sofi11017 | 5 | Alta | Configurar recetas | HU-008,HU-011 | Ver HU original. |
| HU-013 | S3 | Sofi11017 | 2 | Media | Consultar recetas | HU-012 | Ver HU original. |
| HU-016 | S3 | Sofi11017 | 5 | Alta | Calcular disponibilidad | HU-012,HU-014 | Ver HU original. |
| HU-009 | S3 | AlmX4 | 3 | Alta | Consultar y buscar catálogo | HU-007,HU-008,HU-016 | Ver HU original. |
| HU-010 | S3 | AlmX4 | 5 | Alta | Consultar detalles y disponibilidad | HU-008,HU-009,HU-016 | Ver HU original. |
| HU-018 | S3 | julio7879 | 5 | Alta | Agregar postres al carrito | HU-003,HU-010,HU-016 | Ver HU original. |
| HU-019 | S3 | julio7879 | 5 | Alta | Consultar y modificar carrito | HU-018 | Ver HU original. |
| HU-020 | S3 | julio7879 | 1 | Alta | Vaciar carrito | HU-018 | Ver HU original. |
| HU-030 | S4 | julio7879 | 3 | Alta | Configurar entrega | HU-029,HU-019 | Coordinar contrato con HU-021; implementar selección y validación de entrega, integración final conjunta. |
| HU-021 | S4 | AlmX4 | 5 | Alta | Generar pedido | HU-019,HU-016,HU-030 | Coordinar checkout con A; validar concurrencia antes de implementar. |
| HU-022 | S4 | julio7879 | 3 | Alta | Consultar mis pedidos | HU-021 | Ver HU original. |
| HU-023 | S4 | AlmX4 | 3 | Alta | Consultar pedidos administrativos | HU-021 | Ver HU original. |
| HU-026 | S4 | Sofi11017 | 3 | Alta | Simular pagos y reintentos | HU-021 | Desarrollar junto a HU-027; no aprobar sin transacción de confirmación. |
| HU-027 | S4 | Sofi11017 | 8 | Alta | Confirmar compra y descontar ingredientes | HU-026,HU-016,HU-014 | Coordinar OrderService con B; resolver bloqueo JPA previo; integrar HU-026/027 juntos para aprobación. |
| HU-024 | S4 | AlmX4 | 5 | Alta | Cancelar pedido | HU-021,HU-027 | Ver HU original. |
| HU-028 | S4 | julio7879 | 2 | Media | Consultar historial de pagos | HU-026,HU-027,HU-024 | Ver HU original. |
| HU-025 | S5 | AlmX4 | 5 | Alta | Gestionar preparación y entrega | HU-023,HU-027 | Ver HU original. |
| HU-015 | S5 | Sofi11017 | 3 | Alta | Consultar existencias | HU-014,HU-025 | Ver HU original. |
| HU-017 | S5 | Sofi11017 | 3 | Media | Consultar historial de inventario | HU-014,HU-024,HU-025,HU-027 | Ver HU original. |
| HU-031 | S5 | julio7879 | 3 | Media | Consultar indicadores de ventas | HU-025,HU-027 | Ver HU original. |
| HU-032 | S5 | julio7879 | 3 | Media | Consultar productos más vendidos | HU-025,HU-027 | Ver HU original. |
| TT-006 | S6 | julio7879 | 3 | Alta | Pruebas de seguridad y propiedad | S1–S5 | Probar JWT ausente/expirado, rol incorrecto, recursos ajenos y ausencia de secretos; registrar evidencia y corregir. |
| TT-007 | S6 | AlmX4 | 3 | Alta | Pruebas de catálogo y ciclo de pedidos | S1–S5 | Probar búsqueda, categoría con productos, variantes inactivas, carrito, estados y cancelación; documentar resultados. |
| TT-008 | S6 | Sofi11017 | 5 | Alta | Pruebas transaccionales, concurrencia e inventario | S1–S5 | Probar confirmaciones simultáneas, stock compartido, doble pago, rollback, restitución original tras editar receta y movimientos READY/SHIPPED; evidencias. |
| TT-009 | S6 | julio7879 | 3 | Alta | Revisión responsive y consistencia visual | S1–S5 | Revisar 21 páginas, teclado, etiquetas, contraste, estados carga/error/vacío, móviles y navegadores; corregir inconsistencias. |
| TT-010 | S6 | AlmX4 | 3 | Alta | Corrección de errores de integración | TT-006,TT-007,TT-008,TT-009,TT-011 | Coordinar defectos, crear bugs si procede, verificar regresión y compilación; cada integrante corrige su módulo. |
| TT-011 | S6 | Sofi11017 | 3 | Alta | Validar reportes y consistencia de datos | S1–S5 | Contrastar ventas entregadas y no reembolsadas, conteo por creación, ranking, filtros e integridad MySQL; documentar resultados. |
| TT-012 | S7 | julio7879 | 2 | Alta | Documentar instalación y ejecución | TT-010 | Documentar Java 21, versiones, Maven, MySQL, variables locales, arranque IntelliJ/Tomcat y Swagger; comprobar desde clon limpio. |
| TT-013 | S7 | AlmX4 | 3 | Alta | Validar despliegue mediante Tomcat integrado | TT-010 | Comprobar artefacto Maven, páginas y API mismo origen, configuración local y seguridad; documentar procedimiento. |
| TT-014 | S7 | Sofi11017 | 3 | Alta | Preparar datos de demostración y validar MySQL | TT-010 | Preparar datos ficticios consistentes, stock/movimientos y cuentas de prueba sin secretos reales; verificar restauración y demo. |
| TT-015 | S7 | Equipo | — | Alta | Presentación y demostración del sistema | TT-012,TT-013,TT-014 | Ensayar flujo completo, distribuir exposición, verificar entrega y aprobar PR final develop a main. |

## Entregables por sprint
S1 fundamentos y seguridad (30 SP); S2 administración básica (33); S3 recetas/disponibilidad/carrito (31); S4 compra/pagos/cancelaciones (32); S5 producción/reportes (17); S6 pruebas y estabilización (20); S7 entrega (8). Carga A 59, B 56, C 56. B coordina entidades, no necesariamente implementa todas solo. HU-030/021 y HU-026/027 son incrementos coordinados; completar aceptación integrada sin dependencias circulares de cierre. TT-001 requiere versiones acordadas; resolver concurrencia JPA antes de S4. No publicar endpoints sin seguridad.

## Flujo y tablero
Backlog, Ready, In progress, In review, Done. Un Project BlueCake — Development; Sprint selección S1–S7 (sin fechas), Priority, Story Points, Module y Assignees. Vistas backlog, kanban, sprint activo y carga. Solo TT-001 candidato Ready tras definir versiones. Etiquetas deseadas feature, technical, testing, documentation, bug, módulos y prioridad; si no están disponibles, conservar metadatos en cuerpo. Rama develop-{numeroIssue}-{tarea} por Issue desde develop actualizado, PR hacia develop, revisión ajena, cerrar tras merge y borrar rama. Revisión: Sofi revisa julio, julio revisa AlmX4, AlmX4 revisa Sofi; dos revisores en seguridad/transacciones críticas si posible. Main solo entrega final.

## Decisiones PLAN-001–014
Equipo full stack; Java 21/IntelliJ; siete sprints posteriores a S0; calendario pendiente; SP; 32 HU/15 TT; responsables según tabla; único Project; rama por Issue; PR a develop; revisión cruzada; main final; dependencias; estimaciones revisables. Criterios HU originales en 05-user-stories.md, API y DTO en 11-api-contracts.md, interfaces en 12-frontend-design.md. DoR/DoD en CONTRIBUTING.md. Sin implementación en Sprint 0.

## Issues creados

| ID | Issue GitHub | Sprint | Responsable |
|---|---|---|---|
| TT-001 | [#1](https://github.com/AlmX4/BlueCake/issues/1) | S1 | julio7879 |
| TT-002 | [#2](https://github.com/AlmX4/BlueCake/issues/2) | S1 | AlmX4 |
| TT-003 | [#3](https://github.com/AlmX4/BlueCake/issues/3) | S1 | Sofi11017 |
| TT-004 | [#4](https://github.com/AlmX4/BlueCake/issues/4) | S1 | Sofi11017 |
| TT-005 | [#5](https://github.com/AlmX4/BlueCake/issues/5) | S1 | AlmX4 |
| HU-001 | [#6](https://github.com/AlmX4/BlueCake/issues/6) | S1 | julio7879 |
| HU-002 | [#7](https://github.com/AlmX4/BlueCake/issues/7) | S1 | julio7879 |
| HU-003 | [#8](https://github.com/AlmX4/BlueCake/issues/8) | S1 | julio7879 |
| HU-004 | [#9](https://github.com/AlmX4/BlueCake/issues/9) | S2 | julio7879 |
| HU-005 | [#10](https://github.com/AlmX4/BlueCake/issues/10) | S2 | julio7879 |
| HU-029 | [#11](https://github.com/AlmX4/BlueCake/issues/11) | S2 | julio7879 |
| HU-006 | [#12](https://github.com/AlmX4/BlueCake/issues/12) | S2 | AlmX4 |
| HU-007 | [#13](https://github.com/AlmX4/BlueCake/issues/13) | S2 | AlmX4 |
| HU-008 | [#14](https://github.com/AlmX4/BlueCake/issues/14) | S2 | AlmX4 |
| HU-011 | [#15](https://github.com/AlmX4/BlueCake/issues/15) | S2 | Sofi11017 |
| HU-014 | [#16](https://github.com/AlmX4/BlueCake/issues/16) | S2 | Sofi11017 |
| HU-012 | [#17](https://github.com/AlmX4/BlueCake/issues/17) | S3 | Sofi11017 |
| HU-013 | [#18](https://github.com/AlmX4/BlueCake/issues/18) | S3 | Sofi11017 |
| HU-016 | [#19](https://github.com/AlmX4/BlueCake/issues/19) | S3 | Sofi11017 |
| HU-009 | [#20](https://github.com/AlmX4/BlueCake/issues/20) | S3 | AlmX4 |
| HU-010 | [#21](https://github.com/AlmX4/BlueCake/issues/21) | S3 | AlmX4 |
| HU-018 | [#22](https://github.com/AlmX4/BlueCake/issues/22) | S3 | julio7879 |
| HU-019 | [#23](https://github.com/AlmX4/BlueCake/issues/23) | S3 | julio7879 |
| HU-020 | [#24](https://github.com/AlmX4/BlueCake/issues/24) | S3 | julio7879 |
| HU-030 | [#25](https://github.com/AlmX4/BlueCake/issues/25) | S4 | julio7879 |
| HU-021 | [#26](https://github.com/AlmX4/BlueCake/issues/26) | S4 | AlmX4 |
| HU-022 | [#27](https://github.com/AlmX4/BlueCake/issues/27) | S4 | julio7879 |
| HU-023 | [#28](https://github.com/AlmX4/BlueCake/issues/28) | S4 | AlmX4 |
| HU-026 | [#29](https://github.com/AlmX4/BlueCake/issues/29) | S4 | Sofi11017 |
| HU-027 | [#30](https://github.com/AlmX4/BlueCake/issues/30) | S4 | Sofi11017 |
| HU-024 | [#31](https://github.com/AlmX4/BlueCake/issues/31) | S4 | AlmX4 |
| HU-028 | [#32](https://github.com/AlmX4/BlueCake/issues/32) | S4 | julio7879 |
| HU-025 | [#33](https://github.com/AlmX4/BlueCake/issues/33) | S5 | AlmX4 |
| HU-015 | [#34](https://github.com/AlmX4/BlueCake/issues/34) | S5 | Sofi11017 |
| HU-017 | [#35](https://github.com/AlmX4/BlueCake/issues/35) | S5 | Sofi11017 |
| HU-031 | [#36](https://github.com/AlmX4/BlueCake/issues/36) | S5 | julio7879 |
| HU-032 | [#37](https://github.com/AlmX4/BlueCake/issues/37) | S5 | julio7879 |
| TT-006 | [#38](https://github.com/AlmX4/BlueCake/issues/38) | S6 | julio7879 |
| TT-007 | [#39](https://github.com/AlmX4/BlueCake/issues/39) | S6 | AlmX4 |
| TT-008 | [#40](https://github.com/AlmX4/BlueCake/issues/40) | S6 | Sofi11017 |
| TT-009 | [#41](https://github.com/AlmX4/BlueCake/issues/41) | S6 | julio7879 |
| TT-010 | [#42](https://github.com/AlmX4/BlueCake/issues/42) | S6 | AlmX4 |
| TT-011 | [#43](https://github.com/AlmX4/BlueCake/issues/43) | S6 | Sofi11017 |
| TT-012 | [#44](https://github.com/AlmX4/BlueCake/issues/44) | S7 | julio7879 |
| TT-013 | [#45](https://github.com/AlmX4/BlueCake/issues/45) | S7 | AlmX4 |
| TT-014 | [#46](https://github.com/AlmX4/BlueCake/issues/46) | S7 | Sofi11017 |
| TT-015 | [#47](https://github.com/AlmX4/BlueCake/issues/47) | S7 | Equipo |

Los 47 Issues están abiertos y asignados. Etiquetas disponibles: enhancement para HU y documentation para TT-012. Los metadatos sprint, prioridad, SP, módulo y dependencias están en el cuerpo. Configuración del Project y etiquetas personalizadas pendiente por falta de herramientas de escritura correspondientes. No se han creado ramas de tareas ni código.
