# Borrador para solicitar acceso regional a Azure SQL

Estado: no enviado. No incluye contraseñas ni compromete una actualización a un plan pago.

Bloqueo verificado: al seleccionar Azure for Students, cuotas y SQL Database, el portal
indicó que esta suscripción no es elegible para aumentos de cuota y pidió actualizar a
pago por uso. No se aceptó ese cambio. Este texto es un borrador para revisión, no una
solicitud lista para enviar con el plan actual ni una garantía de habilitación.

## Clasificación

- Suscripción: seleccionar la propia Azure for Students en el portal.
- Servicio: Límites de servicios y suscripción (cuotas).
- Tipo de problema: SQL Database, no SQL Managed Instance.
- Tipo de cuota: Region access / Acceso a región.
- Región solicitada: Brazil South; si Microsoft no puede habilitarla, pedir una región
  compatible con la suscripción y con la oferta gratuita de SQL Database.
- Consumo previsto para el piloto: 2 vCores como máximo, pendiente de verificar con la
  configuración final gratuita. No se solicitan reservas ni recursos de pago.

## Título

Habilitar acceso regional a Azure SQL Database para un piloto académico con Azure for Students

## Descripción propuesta

Tenemos una suscripción Azure for Students y estamos preparando KuskaGo, un proyecto
académico Android con recuperación de cuenta por correo y copias de datos del usuario.
El portal ofrece el nivel gratuito de Azure SQL Database, con pausa automática al
agotar la cuota, pero al crear un servidor lógico aparece este mensaje:

“Su suscripción no tiene acceso para crear un servidor en la región seleccionada.”

La validación rechazó Brazil South, East US 2 y East US. Solicitamos habilitar acceso regional
a SQL Database en Brazil South o indicar una región permitida para esta suscripción
que admita el nivel gratuito. Prevemos un piloto pequeño, con un máximo inicial de
2 vCores y pausa al agotar los límites gratuitos. No autorizamos cambiar la suscripción
a pago por uso, contratar soporte de pago ni crear recursos con cargos adicionales.

Por favor, confirmen si se requiere habilitar acceso regional o alguna cuota específica
y cuáles son los siguientes pasos para esta suscripción educativa.

## Revisión antes de enviar

El titular debe revisar los datos de contacto y la región elegida. Adjuntar únicamente
el error y la configuración sin contraseñas, claves, conexión SQL ni datos de ciudadanos.
Si el portal exige contratar soporte de pago, detenerse y revisar la alternativa.

Guía oficial consultada:
https://learn.microsoft.com/azure/azure-sql/database/quota-increase-request#enable-subscription-access-to-a-region
