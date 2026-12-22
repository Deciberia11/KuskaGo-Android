# Accesibilidad y experiencia de uso

## Alcance de esta revisión

Se revisaron pantallas compartidas, bienvenida, acceso, preferencias, inicio, Mi familia, KuskaAlert, Mis trámites, preparación de visita y búsqueda de sedes. La revisión combina lectura del código, análisis sintáctico, cálculo de contraste, una prueba de interfaz sobre el APK previamente instalado y consultas de datos públicos. No equivale a una certificación completa de accesibilidad ni a una prueba del nuevo APK.

El trabajo integra el main remoto `db50fd476685310fca04a85d536d8c13029c2f9c` y conserva las modificaciones locales de interfaz. La versión de producto permanece en `1.0.0-alpha.2`, código 3. Esta revisión no publica una entrega ni cambia etiquetas.

## Pantallas y adaptación

Los contenedores permiten desplazamiento cuando el contenido supera la altura disponible. Los botones compartidos tienen altura mínima, no máxima; los campos y títulos pueden crecer con la fuente. Las etiquetas adicionales pasan a otra línea. Las acciones rápidas cambian entre una, dos o cuatro columnas según ancho y escala. En pantallas bajas o con texto grande, la preparación de visita se desplaza con el contenido para no ocupar toda el área restante.

En Mi familia y KuskaAlert las acciones se distribuyen verticalmente, con textos completos. En Mis trámites la etiqueta de estado ocupa una línea independiente del título y la entidad. Los controles compartidos de opciones y avisos tienen al menos 48 dp de tamaño previsto. Debe medirse el área efectiva tras compilar.

La bienvenida conserva la franja inferior y mantiene las acciones separadas del contenido central desplazable. Aumentar la fuente puede requerir desplazar el contenido: no se reduce ni desactiva la escala elegida por la persona.

## Contraste y lectores de pantalla

Hay tres niveles persistentes: estándar, reforzado y alto. Los colores derivados responden al cambio de nivel. El estándar conserva la identidad visual con bordes más distinguibles; el reforzado oscurece acciones y etiquetas; el alto utiliza superficies claras uniformes y texto oscuro.

El verificador `docs/pruebas/verificar_contraste.py` interpreta las expresiones de la paleta y calcula luminancia y razón de contraste. Las 66 combinaciones comprobadas superan el umbral examinado de 4,5:1 para texto normal o 3:1 para bordes. El texto blanco del botón principal da aproximadamente 5,34:1, 8,03:1 y 10,03:1. El resultado no cubre todo píxel, mapa, imagen o combinación posible de colores.

Las tarjetas de selección exponen estado seleccionado/marcado. Los campos tienen descripción y los mensajes de búsqueda se anuncian mediante una región moderada. Falta confirmar el orden de lectura, el foco, el teclado y la interacción real con TalkBack.

## Mi familia

La pantalla explica que guarda una lista local por cuenta. Permite agregar, editar y quitar personas, con confirmación al quitar y validación de nombre, parentesco, ocho dígitos y duplicados. Quitar una persona no borra documentos o trámites ya generados.

La ficha de sucesión es el único flujo en que se propone reutilizar nombres desde esta lista. El usuario elige explícitamente a las personas y revisa los nombres en el formulario. No se considera automáticamente a todos los familiares como herederos, no se deduce quién falleció y no se copia el parentesco respecto del usuario como vínculo respecto de la persona fallecida. La identidad del solicitante conserva su flujo propio. No se acredita representación ni derecho hereditario desde la app.

## Avisos coherentes con el registro local

Los avisos se generan a partir de documentos listos y presentaciones registradas por la persona. Se retiran los avisos de ejemplo que afirmaban observaciones, cambios de estado o plazos no recibidos de una entidad.

Un documento listo de tres o más días origina un recordatorio de revisión, sin atribuirle una fecha límite oficial. Una presentación registrada invita a consultar la respuesta. La pantalla no afirma que la entidad esté revisando realmente el expediente.

La campana cuenta todos los avisos sin leer, incluidos los informativos. Abrir un aviso lo marca como leído; se puede volver a marcar como no leído o marcar todos. El estado se conserva por cuenta y versión del aviso. Un cambio registrado en el trámite produce una identidad nueva de aviso. El acceso abre el trámite exacto por ID y comprueba que sigue perteneciendo a la cuenta actual.

No se programan SMS, correos, alarmas ni notificaciones push. Se retiraron las opciones que solo mostraban un mensaje de recordatorio sin programarlo.

## Preparación y seguimiento

Ruta Ciudadana mantiene pasos de seguimiento manual por trámite. «No viajes todavía» mantiene otra lista para preparar documentos, sede, canal, horario y pagos antes de salir. Ambas se guardan por cuenta y trámite, sin confundir sus marcas ni declarar una presentación oficial.

## Mapa y datos externos

Actualizar ubicación conserva el flujo de GPS/red que el usuario confirmó que funciona. Se necesita una posición reciente y permiso. El mapa retiene los gestos iniciados en él y libera el desplazamiento al terminar.

La búsqueda da prioridad a Nominatim y usa Overpass como alternativa. Cada conexión tiene un plazo total y la pantalla permite cancelar; los resultados tardíos no deben cambiar una operación posterior. Se conservan el país, institución y radio, el descarte de calles y la distinción entre distancia recta y recorrido. La cámara se ajusta a las sedes devueltas y a la referencia GPS.

En una consulta de prueba con una referencia pública de Lima, Nominatim devolvió 17 coincidencias y Overpass respondió HTTP 502. Es evidencia del transporte/datos de esa consulta, no de sedes verificadas oficialmente ni de la búsqueda desde el nuevo APK. La respuesta pública y su origen están en `docs/pruebas/fixtures/` (© colaboradores de OpenStreetMap, ODbL).

Al buscar se envían referencia geográfica redondeada, radio e institución; el proveedor recibe la IP. No se incluyen DNI, nombres de familiares, contraseñas o documentos en estas consultas. La búsqueda externa abre otra aplicación/sitio por elección del usuario. Antes de distribución a varios usuarios debe dimensionarse el proveedor y el control agregado de consultas. Debe confirmarse sede, dirección y competencia en el directorio oficial.

## Verificaciones pendientes

La compilación automática quedó bloqueada previamente al detectarse telemetría a un destino no autorizado. Se utilizó un analizador de sintaxis ya existente, sin compilar ni descargar dependencias. La matriz separa controles realizados, observaciones de la versión anterior y pruebas pendientes del nuevo APK. Faltan aceptación en dispositivo, continuidad de los datos al actualizar, pruebas con lectores de pantalla y recorridos completos de los formularios/PDF.

Referencias de diseño: Android Developers, accesibilidad de Compose y tamaño táctil; WCAG, contraste mínimo; políticas de Nominatim y documentación de Overpass. Estos criterios orientan la revisión y no constituyen una declaración de conformidad global.
