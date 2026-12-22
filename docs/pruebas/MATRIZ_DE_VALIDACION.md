# Matriz de validación y evidencias

Base remota integrada: `db50fd4`. Número de producto sin cambiar: `1.0.0-alpha.2` / código 3. Los cambios de esta revisión todavía requieren instalarse y probarse como APK. No se usan los resultados esperados como resultados observados.

| Caso | Verificación | Resultado observado / estado | Evidencia |
| --- | --- | --- | --- |
| INT-01 | Integrar las modificaciones locales sobre el main remoto | Aplicación de los cambios locales sin conflictos en copia aislada | Salida de git apply --3way; main original intacto |
| SIN-01 | Sintaxis de los fuentes Kotlin | 54 archivos sin errores sintácticos antes de las últimas notas; repetir al cerrar revisión | Analizador KotlinSyntaxCheck; no es compilación ni análisis de tipos |
| ACC-01 | Contraste de la paleta | 66 combinaciones examinadas cumplen 4,5:1 o 3:1 según su uso | contraste-verificado.json y verificar_contraste.py |
| UI-01 | Ancho 320 dp y fuente de sistema 200 % | Versión previamente instalada: acciones de bienvenida fuera de la primera vista. Resolución/fuente restauradas | Observación previa; no valida esta revisión |
| MAP-01 | Consulta pública RENIEC en zona de Lima | Nominatim devolvió 17 coincidencias; no se empleó ubicación del usuario | fixtures/reniec-lima-publico.json y origen.json |
| MAP-02 | Proveedor alternativo en consulta pública | HTTP 502 en esta sesión | Registro de la consulta; no demuestra indisponibilidad permanente |
| BUILD-01 | Compilación Gradle y ensamblado | Pendiente por bloqueo previo de compilación automática | Ejecutar en Android Studio; no se afirma éxito |
| UI-02 | 320/360/411 dp; fuente 100/130/200 %; vertical/horizontal | Pendiente en APK revisado | Bienvenida, acceso, preferencias, Inicio, Familia, Avisos, Mis trámites, formularios y mapa |
| ACC-02 | TalkBack, foco, teclado y controles de selección | Pendiente | Confirmar orden, nombre, estado y activación |
| FAM-01 | Alta, edición, duplicado, cancelar/confirmar retirada | Pendiente | Lista por cuenta; documentos existentes conservados |
| FAM-02 | Selección de nombres y revisión en sucesión | Pendiente | Solo nombres elegidos; solicitante/fallecido separados; vínculo por completar |
| ALT-01 | Campana y filtro Sin leer; leer/no leer; reinicio | Pendiente | El contador debe corresponder a los mismos IDs y persistir por cuenta |
| ALT-02 | Aviso → trámite exacto | Pendiente | Crear al menos dos registros del mismo tipo; abrir cada aviso |
| ALT-03 | Cambiar estado, eliminar trámite y cambiar cuenta | Pendiente | Avisos sin datos de otra cuenta ni enlaces a registros eliminados |
| MAP-03 | GPS desactivado, permiso denegado y regreso de ajustes | Usuario confirmó la actualización de ubicación anterior; repetir en APK revisado | No equivale a validación de sedes |
| MAP-04 | Búsqueda integrada desde teléfono, cancelación y encuadre | Pendiente | Debe terminar; incluir sedes devueltas; confirmar las direcciones oficialmente |
| NAV-01 | Preparación de visita y Ruta Ciudadana independientes | Pendiente | Dos trámites, dos listas; sin presentación automática |
| OFF-01 | Sin Internet y recuperación de conexión | Pendiente | Documentos/local, caché, errores y alternativa externa |
| REG-01 | Generar y abrir PDF de los seis tipos de trámite | Pendiente | Preservar formularios, firmas manuscritas y registros existentes |
| REG-02 | Instalar actualización conservando datos | Pendiente | Misma firma y paquete, código de versión adecuado en la entrega final |

## Cierre

Antes de publicar, registrar dispositivo, versión/commit, fecha, resultado real, incidencia y evidencia de cada caso pendiente. Las capturas públicas deben omitir DNI, contraseñas, familiares reales y ubicación precisa. No desinstalar la app de un usuario para probar actualizaciones sin un respaldo autorizado.
