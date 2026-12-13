# Visión y alcance — v1.4

BlueCake es una tienda virtual única de postres preparados bajo pedido. Proyecto académico y portafolio de tres desarrolladores, con sprints y GitHub Issues/Projects. Duración y versiones exactas pendientes.

## Objetivo
Desarrollar una aplicación web full stack para gestionar comercialización, inventario y producción de postres, aplicando los contenidos de clase y colaboración mediante GitHub.

## Alcance
Catálogo libre administrable, variantes configurables de tamaño/sabor con receta propia; inventario de ingredientes y productos terminados; entradas y salidas manuales justificadas de ingredientes; producción sin límite diario, condicionada por existencias. Carrito persistente en MySQL; registro obligatorio para comprar; pagos simulados aprobados/rechazados con reintento; entrega solo en Cúcuta, tarifa fija COP 5000, mínimo 48 horas desde confirmación; cancelación directa antes de preparación. Imágenes mediante URL. Reportes: ventas efectivas, número de pedidos, top cinco productos.

## Actores
Visitante: catálogo público y registro/login. CLIENT: perfil, direcciones, carrito, pedidos propios, pagos y cancelación. ADMIN: catálogo, ingredientes, recetas, inventario, clientes, pedidos, producción y reportes. Administrador inicial mediante datos de carga.

## Módulos
MOD-01 Usuarios y autenticación; MOD-02 Catálogo; MOD-03 Recetas e ingredientes; MOD-04 Inventario; MOD-05 Carrito; MOD-06 Pedidos y producción; MOD-07 Pagos; MOD-08 Domicilios; MOD-09 Reportes.

## Exclusiones
Pagos reales, GPS, repartidores, proveedores, lotes y caducidad automatizada, múltiples tiendas, cupones, membresías, favoritos, reseñas, facturación electrónica, notificaciones externas, planificación industrial y aplicaciones móviles nativas.

## Plan preliminar
S0 análisis y diseño; S1 fundamentos/JPA; S2 catálogo/REST/DTO/Swagger; S3 usuarios/JWT y política de mismo origen; S4 recetas/inventario; S5 compra/pagos; S6 administración/reportes; S7 integración/pruebas/Tomcat. Fechas, estimaciones y responsables pendientes del calendario y diseño técnico. Frontend incremental.

## Precisiones de diseño
Fecha/hora Colombia; cobertura declarativa sin geolocalización. Productos terminados asignados al pedido, movimientos automáticos. Precios históricos desde creación del pedido; disponibilidad revalidada al pagar. Reportes por fecha de entrega efectiva para ventas y fecha de creación para conteo; total incluye domicilio. Estas precisiones de diseño se documentan para revisión del equipo.

## Ajustes v1.3
Categorías solo clasifican productos y se eliminan únicamente cuando no tienen productos asociados. Dinero BigDecimal, ingredientes Double (GRAM/MILLILITER con fracciones de hasta tres decimales; UNIT con enteros positivos y stock entero no negativo), postres Integer. Ver modelo de dominio.

## Ajuste v1.4 — despliegue integrado
Frontend estático en backend/src/main/resources/static/, servido por Spring Boot con Tomcat integrado desde IntelliJ IDEA. API REST y frontend comparten origen HTTP; no se necesita servidor frontend independiente. MySQL sigue independiente. Alcance funcional sin cambios.
