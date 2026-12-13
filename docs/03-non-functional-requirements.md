# Requisitos no funcionales — v1.4

## Seguridad

- RNF-001: Contraseñas almacenadas mediante hash BCrypt.
- RNF-002: Endpoints protegidos requieren JWT válido y no expirado.
- RNF-003: Autorización en backend por rol y propiedad del recurso.
- RNF-004: Frontend y API comparten origen HTTP; no habilitar CORS permisivo. Si se autoriza posteriormente un origen externo, restringirlo explícitamente.
- RNF-005: API no expone contraseñas, hashes, secretos ni información interna sensible.
- RNF-006: Credenciales MySQL y claves JWT no se publican en GitHub.

## Usabilidad

- RNF-007: Identidad visual consistente.
- RNF-008: Mensajes comprensibles de éxito y error.
- RNF-009: Campos obligatorios claramente indicados.
- RNF-010: Tienda adaptable a escritorio, tabletas y móviles.
- RNF-011: Interfaz administrativa diferenciada.

## Rendimiento

- RNF-012: Consultas habituales y CRUD en máximo 2 segundos en entorno controlado.
- RNF-013: Confirmación de pedidos y reportes en máximo 5 segundos en entorno controlado.

## Integridad y confiabilidad

- RNF-014: Integridad referencial mediante MySQL y JPA.
- RNF-015: Consistencia de operaciones que modifican pedidos, pagos e inventario.
- RNF-016: Existencias nunca negativas; en UNIT, enteras no negativas.
- RNF-017: Conservar información histórica de compras pese a cambios del catálogo.

## Mantenibilidad

- RNF-018: Arquitectura por capas.
- RNF-019: Lógica de negocio separada de controladores y repositorios.
- RNF-020: DTO para intercambio de datos cuando corresponda.
- RNF-021: Estructura consistente de excepciones y respuestas de error.
- RNF-022: Endpoints documentados con OpenAPI/Swagger.
- RNF-023: Convenciones de nombres, estructura y desarrollo acordadas.

## Compatibilidad y despliegue

- RNF-024: Compatibilidad con Chrome, Firefox y Edge modernos.
- RNF-025: Comunicación HTTP y JSON entre frontend y backend.
- RNF-026: Spring Boot con Tomcat integrado sirve recursos estáticos y API en un único origen HTTP; despliegue según procedimiento de clase.
- RNF-027: Versiones compatibles y comunes de Java, Spring Boot, MySQL y Tomcat.

## Adiciones v1.1

- RNF-028: Carrito persistente entre sesiones en MySQL.
- RNF-029: Referencia temporal America/Bogota.
- RNF-030: Impedir stock negativo o descuentos duplicados ante confirmaciones simultáneas.

Los tiempos son objetivos preliminares; volumen y entorno de prueba pendientes. Consistencia concurrente se resolverá con mecanismos JPA autorizados por el profesor.

## Precisión numérica
RNF-015 y RNF-016 se aplican también a cantidades Double: normalización consistente, rechazo de valores no finitos y control de redondeo según el modelo de dominio. En UNIT las cantidades y el stock se validan como enteros (RN-093); un stock normalizado que no se conserve al convertir a Double se rechaza con 400. Importes monetarios se calculan con BigDecimal y unidades de postres con Integer.
