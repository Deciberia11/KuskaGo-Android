# Validacion de KuskaGo beta.1

Version candidata: 1.0.0-beta.1, codigo 10. No publicada. El nombre beta no certifica que las pruebas esten completas.

## Evidencia disponible

- La revision anterior de Android compilo y paso testDebugUnitTest segun el resultado proporcionado por el usuario.
- Con otra cuenta ficticia se comprobaron en Azure recuperacion de contrasena, revisiones de respaldo, descarga y retencion. Esto no sustituye la prueba dentro de Android.
- El usuario confirmo recepcion real de correos y funcionamiento sin internet; esta ultima es evidencia manual, no una prueba automatizada de todos los modulos.
- CheckOnly de la nueva entrega verifica hashes, sin modificar el proyecto. Las nuevas pruebas web estan preparadas, pendientes de ejecutar.

## Bloqueos actuales

- La revision automatica bloqueo la recogida de resultados por conexion a dc.services.visualstudio.com cuyo contenido de telemetria no esta identificado. No repetir esas validaciones mediante otra ruta. Identificar y autorizar los datos concretos o acreditar una ejecucion sin esa salida antes de continuar.
- No se desplego la revision web actual. Cambiar el APK o subir GitHub no despliega Azure.
- La cuenta del usuario en el telefono aun no ha demostrado una copia guardada y restaurada.

## Criterios antes de entrevistas

| Comprobacion | Resultado requerido | Estado |
| --- | --- | --- |
| Registro y acceso local | Crear cuenta ficticia e iniciar sesion sin datos de ejemplo ajenos | Pendiente |
| Vincular correo | Verificacion y mensaje final Correo vinculado | Pendiente en APK beta |
| Recuperar contrasena | Enlace nuevo, contrasena valida y acceso con la nueva | Pendiente en web desplegada |
| Rechazar error de contrasena | Requisitos visibles, confirmacion distinta o insuficiente explicadas | Pendiente |
| Enlace usado o vencido | Mensaje claro, sin cambiar la contrasena | Pendiente |
| Guardar copia | Familia y tramite ficticios, confirmacion de copia completa | Pendiente |
| Restaurar | Recuperar los mismos datos en emulador separado, sin borrar el telefono | Pendiente |
| Sin conexion | Abrir datos locales y generar documento; IA/mapas explican necesidad de red | Funcionamiento sin internet confirmado por el usuario; tareas completas pendientes |
| Entrevista | Completar preferencias, tramite, traductor y sede en el APK firmado final | Pendiente |
| Firma y actualizacion | Mismo certificado, versionCode superior y sin perdida de datos | Pendiente |
| Publicacion | Revisar secretos, main remoto, etiqueta beta y artefacto final | Pendiente |

Conservar Room/SQLite. La copia en Azure es manual: guardar despues de cambios y antes de cambiar de dispositivo. No usar datos personales de entrevistados como prueba de restauracion. No desinstalar el telefono para resolver errores de firma.

Se congela el APK exacto validado para todas las entrevistas. Registrar version y hash del APK; si se cambia la version durante el estudio, registrar ese cambio. No anotar contrasenas ni codigos de correo.

## Operacion del correo

El 2027-01-02 se guardo en Azure, con autorizacion del usuario, un limite temporal de 20 envios por destinatario y dia; el limite global sigue en 50. El usuario confirmo que volvio a recibir correos. Volver al limite habitual despues de las pruebas. Esta configuracion del servidor no es una credencial ni se incluye en el APK.

El manejo de cuota ahora distingue MAIL_DAILY_LIMIT (429, con Retry-After) de MAIL_DELIVERY_UNAVAILABLE (503). La revision de codigo esta preparada; su validacion y despliegue siguen pendientes.

## Comprobacion manual posterior del usuario

El usuario confirmo que funcionan la recuperacion y el respaldo, y que la contrasena antigua ya no permite acceder. Tambien confirmo uso sin internet. Posteriormente describio el respaldo como ausencia de error; por ello, la confirmacion explicita de copia completa y su restauracion en otro entorno siguen pendientes de documentar.

El parche de vinculacion fue aplicado localmente antes de estas comprobaciones. La siguiente revision incorpora esos cinco archivos a GitHub. Mantiene la prueba del titular local, comprueba correo verificado y origen y elimina el hash local al completar el enlace. Se agregan pruebas para identidad equivocada, origen incorrecto, caducidad y titular local cambiado. Esas pruebas nuevas aun no tienen ejecucion automatica confirmada.

Publicar fuentes o crear una etiqueta no despliega Azure ni demuestra que el APK release este validado. El sitio web publicado conserva la version anterior. No marcar todas las comprobaciones como aprobadas por la sola ausencia de un error.
