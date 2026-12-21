# Historial de KuskaGo

El historial cubre la aplicación Android y el monitor de requisitos. Las revisiones
de contenido aprobadas en el catálogo conservan su propio contador.

## 1.0.0-alpha.2 · 2026-12-20

Código Android 3 · Requisitos `c151501605107b30df3e7941c9edf5e083650a55`

- El traductor burocrático usa KuskaIA Lite sin internet y se conecta a
  Ollama en Azure para las consultas en línea, sin configurar la IP en el celular.
- Puedes añadir una pregunta al documento y consultar por separado qué hacer,
  los plazos, los pagos y las consecuencias de incumplir.
- Cada instalación genera su clave en Android Keystore y firma las consultas.
  El APK ya no incluye una invitación compartida.
- El registro es automático y no tiene un límite acumulado de dispositivos.
  El servicio limita las altas y consultas por minuto y rechaza solicitudes
  repetidas. La firma identifica la instalación, no certifica que la app sea oficial.
- El entrenamiento del modelo especializado sigue en curso.

## 1.0.0-alpha.1 · 2026-12-20

Código Android 2 · Requisitos `c151501605107b30df3e7941c9edf5e083650a55`

- Primera versión interna con numeración común. Parte de Android `a57a40e`.
- Incluye el asistente para seis trámites, el Formulario 1000, el anexo de
  COFOPRI y tres anexos de licencia de funcionamiento.
- El monitor de Python propone cambios para revisión humana. Android consulta
  el catálogo publicado en Cloudflare y conserva datos locales con Room.
- Quedan pendientes la validación municipal, mejoras de PDF, la recuperación
  de cuentas y la configuración de IA para producción.
