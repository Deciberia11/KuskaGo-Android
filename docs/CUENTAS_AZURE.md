> Actualización 31/12/2026: el proveedor predeterminado es PostgreSQL en Azure.
> Las referencias siguientes a Azure SQL describen la alternativa anterior bloqueada por disponibilidad regional.
> Para configurar la entrega actual, seguir docs/POSTGRESQL_AZURE.md.
> Validación actual: 20/20 pruebas con SQLite y 20/20 contra PostgreSQL 17.5 real,
> en un clúster aislado detenido al finalizar. No equivale a una prueba en Azure.

# Cuentas y respaldo de KuskaGo en Azure

## Arquitectura del piloto

- Android mantiene Room/SQLite: conserva su sesión y trabajo local sin conexión.
- ASP.NET Core Identity gestiona correo verificado, contraseña, bloqueo y recuperación.
- Azure Database for PostgreSQL guarda identidad y dos generaciones completas de copia por usuario.
- Brevo envía mensajes; API key y conexión SQL permanecen únicamente en el servidor.
- No hay Firebase ni dependencia de administrar el directorio Entra de la universidad.
- SMS se reserva como canal no disponible y devuelve 501; no hay proveedor activado.

En el piloto se guardan los archivos junto con sus metadatos en SQL en una transacción.
Esto permite rechazar una copia incompleta sin publicar parcialmente familia o documentos.
Máximo: 40 archivos distintos, 20 MiB por archivo y 25 MiB en total; manifiesto de 2 MiB.
Los límites no constituyen una capacidad ilimitada de la suscripción. Revisar Blob Storage
y el uso de almacenamiento antes de ampliar el piloto a muchos usuarios.

## Identidad y recuperación

Se conserva DNI como identificador visible. La propiedad real se valida con UID y origen
HTTPS devueltos por /account/me, nunca con un DNI o correo escritos por sí solos.
Para vincular una cuenta existente se comprueban contraseña local, correo verificado
y contraseña remota. Se vuelve a comprobar la propiedad después de la operación de red.
La cuenta demo no puede vincularse. La migración Room 4→5 es aditiva y conserva datos.

Después de vincular se retira el hash local. Un nuevo inicio de sesión necesita internet;
la sesión previamente abierta sigue permitiendo trabajo local. Restablecer contraseña
no revoca inmediatamente un dispositivo offline. Acceso bearer: 10 minutos; enlaces:
30 minutos; bloqueo tras 5 fallos durante 15 minutos. El token solo se usa en memoria.
La contraseña solicitada es la de KuskaGo, NUNCA la contraseña del buzón Gmail.

La página de recuperación usa antiforgery, no expone errores privados y no incluye
recursos externos. Los enlaces usan el origen HTTPS configurado y no el Host recibido.
Se corrige la decodificación HTML del enlace generado por Identity antes de reconstruirlo.
No hay endpoint para consultar códigos de recuperación ni un remitente de pruebas en producción.
Se bloquea /identity/manage hasta disponer de flujos de cambio de correo y 2FA compatibles.

## Copia y restauración

Acceso: Mi perfil → Copia de seguridad. Desde Recuperar contraseña también se puede
restaurar en un teléfono nuevo. Guardar requiere sesión local vinculada al mismo correo.
Restaurar exige correo verificado, contraseña y consentimiento explícito para reemplazar
los datos locales de esa misma cuenta. Otra cuenta con el mismo DNI se protege y se rechaza.

La copia incluye perfil, familiares, preferencias, respuestas guardadas de formularios,
documentos y archivos, foto, trámites, sus estados, pasos de ruta, comprobaciones de visita
y avisos leídos. No incluye contraseñas, tokens, otras cuentas ni resultados de búsquedas.
Los requisitos públicos siguen usando el mecanismo existente de Cloudflare/Room.

Es MANUAL: no hay sincronización automática ni cola de subida en segundo plano.
Después de trabajar offline hay que guardar una nueva copia al recuperar conexión.
La interfaz explica el comportamiento y no afirma que activar el correo crea una copia.

PUT /backup exige If-Match: una revisión anterior no puede reemplazar una copia más nueva.
Una instalación nueva parte de revisión cero y debe revisar/restaurar una copia existente.
La revisión y los adjuntos se confirman en una transacción; se conservan última y anterior.
GET /backup y /backup/files/{revision}/{fileId} solo devuelven datos del usuario autenticado.
Las huellas SHA-256 comprueban integridad; no sustituyen autenticación ni cifrado.

Restaurar descarga y comprueba todos los archivos antes de modificar Room, revisa otra vez
la revisión remota y remapea IDs de trámites al insertar. Las rutas no se toman del servidor:
se generan nombres privados aleatorios y URI de FileProvider con carpeta acotada.
Un diario en Room permite completar la restauración de preferencias tras un cierre del proceso.
Los archivos nuevos se limpian si la transacción no llega a confirmarse. Eliminar la cuenta
vinculada requiere contraseña y elimina también sus copias SQL por claves foráneas.

## Configuración privada de App Service

| Variable | Contenido |
| --- | --- |
| ASPNETCORE_ENVIRONMENT | Production; nunca Testing |
| Accounts__PublicBaseUrl | Origen HTTPS REAL, sin rutas ni parámetros |
| Accounts__KeyDirectory | /home/kuskago-accounts-keys, privado y persistente |
| AllowedHosts | Host REAL de Azure, sin comodines |
| ConnectionStrings__Accounts | Conexión privada; Encrypt=True;TrustServerCertificate=False |
| Mail__ApiKey | API key de Brevo, solo en configuración privada |
| Mail__SenderEmail | Remitente que ya verificó el equipo |
| Mail__SenderName | KuskaGo |
| Mail__DailyLimit | 50 |
| Mail__DailyRecipientLimit | 6 |

Las reservas fallidas de envío consumen cuota; se evita que un reintento salte los límites.
La aceptación del proveedor no prueba recepción. Sin dominio propio, comprobar remitente
reescrito, Gmail/Outlook y Spam. El crédito Azure no es crédito de Brevo.
Persistir y respaldar las claves de Data Protection: perderlas invalida enlaces y tokens.
Antes de distribución pública revisar protección de claves con Key Vault/certificado,
retención, monitoreo sin datos personales, capacidad y operación del servicio.

## Preparación de Azure

La consulta del portal mostró Azure SQL gratuito y permitió seleccionar pausa automática
al agotar cuota, sin cargos extra de esa base. Al validar el servidor, la suscripción
rechazó Brazil South, East US 2 y East US con un error de acceso regional. Esto bloquea la creación:
el banner gratuito no equivale a permiso para aprovisionar. Microsoft documenta una
solicitud de tipo Region access. Al abrir esa solicitud con Azure for Students, el portal
indicó que la suscripción no es elegible para aumentos de cuota y exigió actualizar a
pago por uso. No se actualizó ni envió una solicitud. Ver docs/SOLICITUD_ACCESO_SQL.md.
El recurso aún NO está creado. La pausa
puede impedir temporalmente nuevos accesos y copias; no elimina los datos locales.
No reutilizar ni escalar el plan B1 de Kuidara sin evaluar el impacto con el equipo.
El template propone F1 independiente; su disponibilidad en región y sus cuotas no están
comprobadas. No crear un plan de pago como sustituto automático de F1.

La plantilla infra/main.bicep no se ejecutó ni validó con Bicep CLI. La revisión automática
bloqueó su descarga por conexión incidental a dc.services.visualstudio.com no delimitada.
El hostname del servicio se toma de Azure; no asumir que siempre es nombre.azurewebsites.net.

El esquema inicial EF está generado en Migrations/ y en infra/InitialAccounts.sql.
Sus claves compuestas se acotan para respetar los límites de índices de SQL Server.
El script es idempotente; revisarlo y aplicarlo SOLO a la nueva base de cuentas, con una
identidad de migración. La app en ejecución debe usar permisos mínimos sobre esas tablas.
No se inicializa ni migra producción automáticamente al arrancar.

Para repetir validación con SDK .NET 10:

```powershell
dotnet restore .\tests\KuskaGo.Accounts.Tests.csproj --configfile .\NuGet.Config
dotnet test .\tests\KuskaGo.Accounts.Tests.csproj --no-restore
dotnet publish .\KuskaGo.Accounts.csproj -c Release -o publish
```

No generar otra migración InitialIdentity: InitialAccounts ya existe. Para futuros cambios
crear una migración nueva después de revisar el modelo. No editar etiquetas existentes.

## Validación real pendiente

1. Base Azure SQL nueva, esquema aplicado y permisos de ejecución revisados.
2. App Service independiente con runtime .NET 10 y claves persistentes.
3. API key de Brevo introducida de forma privada; recepción real y enlace verificado.
4. APK con origen real: vincular sin perder datos previos y recuperar contraseña.
5. Copiar familia, trámites y PDF ficticios; restaurar en otro teléfono y abrir archivos.
6. Corte de red, dos dispositivos con revisiones en conflicto y reinicio durante restauración.
7. Sesión offline, navegación, TalkBack y tamaños de pantalla. No marcar cumplido sin evidencia.

Fuentes de diseño consultadas:
- https://learn.microsoft.com/aspnet/core/security/authentication/identity-api-authorization?view=aspnetcore-10.0
- https://learn.microsoft.com/ef/core/saving/concurrency
- https://developers.brevo.com/reference/send-transac-email
- https://square.github.io/okhttp/
