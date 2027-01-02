# Cuentas y respaldos con PostgreSQL en Azure

Estado al 01/01/2027: PostgreSQL creado, migración aplicada y 12 tablas verificadas
por ejecución privada del usuario (salida 0). API publicada en una aplicación separada
`kuskago-cuentas-api`, .NET 10/Linux, Brazil South, dentro del plan B1 existente
`ASP-Kuidaragroup-b8cf`. Kuidara está detenida por autorización expresa del usuario;
su código, configuración y dominio se conservan. El plan continúa facturándose.

El paquete publicado fue confirmado por Kudu como Deployment Successful. Esto no
significa que la API ya esté operativa: faltan usuario limitado real, conexión,
clave privada de Brevo, reglas de salida y pruebas completas. HTTPS/TLS 1.2,
almacenamiento persistente de claves y comando de inicio están configurados.
Application Insights nuevo no fue habilitado. SMS sigue desactivado.
El proyecto Android original no fue modificado y no cambia la versión.

## Paso privado para el usuario limitado

Ejecutar personalmente `Preparar-Base.cmd --usuario-api` en PowerShell.
Introducir la contraseña existente del administrador `kuskago`; después elegir
y guardar de forma privada una contraseña diferente para `kuskago_api` de al menos
20 letras y números. Repetirla y escribir CREAR. No compartir ninguna contraseña.
El comando concede CRUD solo sobre las 11 tablas de la API, sin migraciones, DDL,
administración ni pertenencia a otros roles. Si ya existe, se detiene sin modificarlo.
Se probó esta lógica en PostgreSQL 17.5 aislado: conexión y CRUD permitidos; creación
de tablas/roles y lectura del historial rechazadas. Falta ejecutar contra Azure real.

## Configuración prevista

La suscripción del usuario muestra el beneficio PostgreSQL Flexible Server B1MS:
750 horas de cómputo, 32 GB-mes de datos y 32 GB-mes de respaldo. El portal indica
vencimiento del beneficio el 17/11/2027. Revisar uso y vigencia antes de crear recursos;
estos límites no garantizan gratuidad fuera de la cuota o después del vencimiento.

Canada Central está permitida por la política de la suscripción. En el formulario
aparece Standard_B1ms (1 vCore, 2 GiB). Seleccionar explícitamente ese SKU: el valor
predeterminado B2s del borrador no corresponde al beneficio B1MS.

Crear un único servidor piloto: 32 GB, crecimiento automático desactivado, sin alta
disponibilidad, sin respaldo georredundante y retención de 7 días. Revisar el resumen
de costos y el beneficio antes de confirmar. La decisión posterior autorizada por el usuario es reutilizar el plan existente de Kuidara con una aplicación separada, sin escalarlo ni sobrescribir Kuidara.
Las contraseñas de administración se introducen y guardan de forma privada por el usuario.

## Esquema y API

1. Crear una base nueva y vacía para cuentas.
2. Revisar y aplicar cloud/accounts/infra/InitialPostgresAccounts.sql con una identidad
   de migración. No aplicar InitialAccounts.sql: ese script es para SQL Server.
3. Crear un usuario de ejecución con permisos mínimos para Identity y las tablas de
   respaldos y cuotas. No mantener la credencial de administrador en la API.
4. Configurar en App Service, de forma privada:
   - Accounts__DatabaseProvider=PostgreSql
   - ConnectionStrings__Accounts con Host, Database, Username, Password y SSL Mode=VerifyFull.
   - Mail__ApiKey y los demás valores de correo según CUENTAS_AZURE.md.
   Comprobar los nombres exactos en appsettings.json antes de guardar.
5. Mantener las claves de Data Protection en almacenamiento persistente privado.
   No registrar cadenas de conexión, claves, contraseñas ni tokens.

El certificado TLS y el nombre del servidor se verifican. No activar Log Parameters
ni Include Error Detail en producción. La API no migra producción automáticamente.
Los contextos y migraciones de PostgreSQL y SQL Server están separados. Para futuros
cambios EF seleccionar explícitamente PostgresAccountDb para PostgreSQL.

## Evidencias locales

- 20/20 pruebas de servidor con SQLite.
- 20/20 pruebas contra PostgreSQL 17.5 real: identidad, recuperación de contraseña,
  cuotas de correo, aislamiento entre cuentas, copias con archivos, conflictos,
  retención, eliminación y migraciones. Datos ficticios y clúster local aislado.
- El clúster de prueba se detuvo al terminar; no se tocaron otras bases locales.
- Compilación Kotlin/Compose y 6 pruebas de identidad verificadas previamente.
  Esto no sustituye una compilación APK completa ni pruebas físicas.

## Pendientes antes de dar por terminada la función

- Completar usuario limitado y permisos de conexión desde la API. La base y el esquema ya están creados; TLS y acceso administrativo fueron verificados por el usuario.
- Completar secretos privados del servidor ya publicado: ConnectionStrings__Accounts y Mail__ApiKey. El origen HTTPS real ya está configurado.
- Recepción real de correo, enlace y recuperación completa en teléfono.
- Aplicar el paquete mediante el instalador con respaldo y huellas; compilar APK.
- Copiar y restaurar familia, trámites y PDF ficticios en otro teléfono; probar red
  interrumpida, conflicto entre dispositivos y reinicio durante restauración.
- Verificar una restauración operativa del respaldo del servidor. Las copias manuales
  por usuario no sustituyen la retención y recuperación de la base de Azure.

La plantilla Bicep no fue validada ni desplegada: la revisión automática rechazó
la descarga de Bicep por una conexión incidental de telemetría. No se reintentó por otra vía.
No publicar claves en GitHub ni introducirlas en accounts.properties del cliente Android.

Fuente del beneficio: https://azure.microsoft.com/free/students/
