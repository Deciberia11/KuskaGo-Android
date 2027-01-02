# Historial de KuskaGo

El historial cubre la aplicación Android y el monitor de requisitos. Las revisiones
de contenido aprobadas en el catálogo conservan su propio contador.

## 1.0.0-beta.1 · 2027-01-02

Código Android 10 · Requisitos `15cc160d7d6fa0c536645426d7944470a197b246`

- Vinculación de correo guiada y recuperación de contraseña para cuentas verificadas. Una vinculación pendiente con titular local comprobado puede completarse al iniciar sesión con la identidad remota verificada; al terminar se retira el acceso con la clave local anterior.
- Copia manual de perfil, familia, trámites y documentos, con restauración y uso local sin conexión.
- El respaldo indica si falta iniciar sesión, vincular el correo o autorizar la operación.
- Página de recuperación adaptable al celular, con requisitos de contraseña y mensajes de enlace inválido o usado.
- Se mantiene la firma de las versiones anteriores. SMS continúa deshabilitado.
- Los errores de acceso distinguen bloqueo temporal, rechazo de credenciales y acceso no permitido; la cuota de correo devuelve una espera concreta en lugar de un error genérico.
- Estado de publicación y validación: consultar `docs/pruebas/VALIDACION_BETA1.md` antes de distribuir.

## 1.0.0-alpha.8 · 2027-01-01

Código Android 9 · Requisitos `15cc160d7d6fa0c536645426d7944470a197b246`

- Ayuda contextual en los seis trámites con explicaciones sin conexión, lectura en voz alta y consultas opcionales a KuskaIA sin enviar las respuestas del formulario.

## 1.0.0-alpha.7 · 2026-12-31

Código Android 8 · Requisitos `15cc160d7d6fa0c536645426d7944470a197b246`

- Ayacucho incorpora los 124 portales municipales del directorio y 115 direcciones de referencia sin conexión. Huamanga distingue los trámites de constancia y licencia ordinaria según el riesgo y enlaza el TUPA 2025.
- La guía separa condiciones municipales y requisitos generales sin ocultar el plano simple.

- La ficha de sucesión permite preparar por separado las relaciones de presuntos herederos y bienes conocidos sin repetir los datos. Cada bien admite su propia referencia registral.
- La ficha de formalización urbana o rural permite enumerar documentos de posesión y fechas y guardar la relación en otro PDF. La lista sirve para organizar los documentos y no acredita titularidad.
- Se corrige la escritura de Celendín, Mochumí y Mariano Dámaso Beraún sin cambiar las claves del catálogo. El exportador local verifica ocho plantillas contra los originales registrados.

- Se incluyen las listas de requisitos para la primera apertura sin conexión. La guía de constancia pasa a la revisión 6, licencia a la 5, DNI, sucesión y terreno a la 2 y el índice documental a la 23.
- Se añaden los formatos de Supe y Pocollay y enlaces de consulta para Calca, Mochumí y Mariano Dámaso Beraún.
- Se incorporan los FUT de Celendín, Cocachacra, Deán Valdivia, Lamas, Sunampe y Tamarindo para solicitudes de constancia. Los campos que no admiten el nombre, domicilio o fundamento completo quedan identificados para el llenado manual.
- Se distingue el croquis referencial de los planos con especificaciones técnicas. Las cartas poder y las relaciones de presuntos herederos y bienes incluyen datos organizados por sección.
- La hoja de requisitos aclara el alcance del documento y separa los enlaces municipales por finalidad y nivel de riesgo. La discrepancia sobre el certificado ITSE de Písac queda señalada para consulta.
- El monitor compara publicaciones y adjuntos municipales, detecta duplicados y exporta los casos pendientes de revisión a CSV.

## 1.0.0-alpha.6 · 2026-12-27

Código Android 7 · Requisitos `740b05259e0bcf01f34ce138621fb86128c102d3`

- Los documentos PDF presentan los datos del asistente con redacción formal, encabezados y tipografía independientes de la interfaz.
- Los pasos, requisitos y enlaces se pueden consultar y guardar en un PDF aparte con numeración propia. Pensión 65 también ofrece esta opción junto al Formulario 1000.
- Se añadieron enlaces a formularios municipales para orientar la solicitud de constancias de posesión.

## 1.0.0-alpha.5 · 2026-12-27

Código Android 6 · Requisitos `740b05259e0bcf01f34ce138621fb86128c102d3`

- El traductor permite escanear con la cámara, importar fotos, PDF, DOCX, ODT y TXT, revisar el texto y elegir secciones de hasta 6.000 caracteres antes de pedir una explicación.

## 1.0.0-alpha.4 · 2026-12-25

Código Android 5 · Requisitos `740b05259e0bcf01f34ce138621fb86128c102d3`

- Mejoras en la generacion profesional de PDF, cartas poder, documentos de sucesion intestada, croquis georreferenciado, vista previa, impresion, revision interactiva de requisitos y monitoreo de formularios oficiales.

## 1.0.0-alpha.3 · 2026-12-22

Código Android 4 · Requisitos `c151501605107b30df3e7941c9edf5e083650a55`

— revisión de usabilidad y navegación
- Mi familia: utilidad explícita, edición y retirada con confirmación, validación de
  duplicados y selección de nombres para revisar en la ficha de sucesión.
- KuskaAlert: avisos basados en los registros del usuario, estados leído/no leído
  persistentes por cuenta y acceso al trámite concreto. Se retiran ejemplos y
  opciones de recordatorio que no programaban una acción real.
- Pantallas: distribución adaptable, etiquetas y acciones que pueden crecer con
  texto grande; niveles de contraste reactivos y estados accesibles de selección.
- Ruta Ciudadana y preparación de visita mantienen listas independientes por trámite.
- Mapa: búsqueda acotada, conexiones cancelables con plazo total, encuadre de sedes
  y búsqueda externa. Se prioriza el proveedor que respondió a la consulta pública de prueba.
- Documentación: recorridos de uso, matriz y resultados de contraste. La compilación
  y las pruebas del nuevo APK, TalkBack, PDFs y actualización con datos siguen pendientes.
- La disponibilidad del mapa depende de los proveedores y sus datos colaborativos.
- Mejoras de accesibilidad, familia, avisos, navegación y búsqueda de sedes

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
