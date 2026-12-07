# Reglamento de colaboración

- main: entrega final; develop: integración y documentación.
- La carga documental inicial es la única excepción al trabajo mediante PR.
- Crear un Issue por tarea o conjunto coherente de tareas; partir de develop actualizado.
- Nombrar ramas develop-{numeroIssue}-{tarea}, por ejemplo develop-14-products.
- No realizar commits directos en main ni develop durante el desarrollo.
- Usar Conventional Commits en inglés: feat(product): add product service; fix(order): validate stock; docs(api): update endpoints.
- Abrir PR hacia develop, asociar el Issue, describir cambios y pruebas. Otro integrante debe revisar y aprobar antes del merge.
- Corregir observaciones en la misma rama. Eliminar rama temporal tras integrar. No reutilizar ramas ya fusionadas.
- Solo al finalizar el proyecto se abrirá PR de develop hacia main.
- Código en inglés y documentación en español. Comunicar cambios en entidades y contratos compartidos.
- No publicar secretos ni credenciales; acordar versiones y configuración local.
- GitHub Projects: Backlog, Ready, In progress, In review, Done. Asignar responsable, sprint, prioridad y dependencias.

## Definition of Ready
Descripción clara, criterios de aceptación, reglas asociadas, dependencias resueltas y responsable/estimación acordados.

## Definition of Done
Cumplir criterios y reglas; separar lógica en Service; usar JPA y DTO cuando corresponda; manejar excepciones; documentar endpoints en Swagger; respetar permisos; integrar frontend; verificar casos exitosos y fallidos; compilar sin regresiones; obtener revisión y merge a develop. Pruebas manuales con Swagger, HTTP, MySQL y navegador son válidas; JUnit/Mockito no son obligatorios.
