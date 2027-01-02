# Evidencias de cuentas y respaldo: validación local

Base Android: commit `7fa787b`, versión `1.0.0-alpha.6`. No se modificaron esa versión,
el repositorio de Android Studio ni las etiquetas de GitHub. El código está en el paquete
de integración y requiere aplicar el instalador después de configurar y revisar el servicio.

| Comprobación | Resultado | Límite de la evidencia |
| --- | --- | --- |
| Compilación .NET 10, servicio Identity y copias | Aprobada | Sin conexión a producción |
| Publicación Release del servidor | Aprobada | No equivale a despliegue |
| 13 pruebas xUnit de integración y modelo | 13 aprobadas, 0 fallidas | TestServer y SQLite temporal; prueba del modelo SQL Server sin conexión |
| Políticas de identidad Android, JUnit 4.13.2 | 6 aprobadas, 0 fallidas | JVM; sin dispositivo |
| Kotlin y Compose con fuentes actuales y cambios preparados | Sin errores | Compilador Kotlin 2.2.10, dependencias locales y BuildConfig ficticio; no es un APK Gradle/KSP |
| Análisis de sintaxis Kotlin/KTS | Aprobado | No sustituye compilación Android completa |
| SQL real de migración Room 4→5 | Aprobado | SQLite en memoria con cuenta y relaciones ficticias |
| Migración EF y SQL idempotente | Generados | No aplicados todavía a Azure SQL |
| Instalador: conflictos, copia e idempotencia | 7 comprobaciones aprobadas | Solo fixtures desechables, nunca datos de un teléfono |
| Correo recibido realmente desde Brevo | Pendiente | El remitente fue confirmado por el usuario; falta API key en servidor y recepción |
| Respaldo/restauración de PDF en otro teléfono | Pendiente | Necesita servicio desplegado y APK real |
| Plantilla Bicep CLI | Bloqueada | La revisión automática rechazó descarga por telemetría incidental no delimitada; no se buscó otra vía |

## Pruebas del servidor ejecutadas

1. Correo no confirmado no puede iniciar sesión.
2. Perfil exige token y devuelve el UID del titular verificado.
3. Reset de un solo uso; contraseña antigua falla y nueva funciona.
4. Correo inexistente recibe respuesta genérica sin enviar mensaje.
5. Formulario de recuperación exige antiforgery y cabeceras de privacidad.
6. Formulario legítimo puede cambiar contraseña con su propio token antiforgery.
7. SMS devuelve 501 y no envía.
8. Respaldo exige autenticación.
9. Archivo ausente o con huella incorrecta no crea una copia parcial; el correcto se descarga.
10. Una revisión antigua no pisa la copia actual y otra cuenta no puede leerla.
11. Solo se conservan archivos de las dos últimas generaciones y la eliminación revoca acceso.
12. El adaptador Brevo reconstruye el enlace codificado HTML con el origen confiable,
    y la cuota impide un segundo envío. HttpMessageHandler simulado: no se envió correo real.
13. Las claves primarias compuestas del modelo SQL Server respetan su límite de 900 bytes.

Salida de la última ejecución:

```text
Correctas! - Con error: 0, Superado: 13, Omitido: 0, Total: 13
JUnit version 4.13.2
OK (6 tests)
MIGRATION_4_5: cuenta y cuatro relaciones conservadas; claves foraneas validas.
```

## Correcciones detectadas al probar

- Aislamiento del contexto de pruebas para no usar perfiles, claves ni bases personales.
- Decodificación del enlace HTML de Identity antes de reconstruir el URL del correo.
- Límite de campos del formulario ajustado para aceptar el antiforgery y los cuatro campos.
- Longitudes de UID y claves compuestas acotadas para SQL Server.
- Ajustes de los dobles de prueba y del classpath JUnit de Windows; no se ocultaron fallos.
- Cálculo de huellas del instalador compatible con Windows PowerShell aunque Get-FileHash no esté disponible.

## Instalador verificado

Se comprobó revisión sin cambios, aplicación a un fixture desechable, copia de todos los
archivos anteriores, reaplicación sin cambios, rechazo de una edición ajena, rechazo de
HTTP/protección de configuración existente y revisión del proyecto real sin modificarlo.
Resultado del CheckOnly real: comprobación correcta; proyecto sin modificaciones.

## Validación de la migración local

Se ejecutaron las tres sentencias extraídas de `MIGRATION_4_5` sobre SQLite temporal.
Se conservaron usuario, hash local previo, familiares, trámites, documentos y preferencias.
Las tres columnas nuevas tienen valores vacíos y `PRAGMA foreign_key_check` no reportó errores.
Esto no sustituye la validación Room/KSP del esquema ni una instalación sobre el APK anterior.

## Criterio para cerrar las pruebas reales

El portal mostró la oferta gratuita, pero la validación de creación del servidor rechazó
Brazil South, East US 2 y East US por acceso regional de esta suscripción. La solicitud
de cuota también se bloqueó: el portal indicó que exige actualizar a pago por uso.
No se cambió la suscripción, no se envió la solicitud, no se creó la base ni se introdujeron
contraseñas. Antes de estas pruebas hay que resolver ese acceso con Azure.

Registrar evidencia de recepción y enlace de correo, APK instalado, copia completa de
datos ficticios y restauración en otro teléfono. Probar red interrumpida, conflictos,
sesión offline y apertura de documentos restaurados. No usar datos de ciudadanos en esta fase.
No marcar esos puntos como cumplidos ni publicar como estable antes de verificarlos.
