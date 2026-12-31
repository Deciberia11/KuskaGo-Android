# KuskaGo — App Android (Kotlin + Jetpack Compose)

## Versión del producto

Si solo cambia Android, cualquier integrante puede simular la próxima alfa sin
descargar el monitor privado. Ejecuta `./version.ps1 siguiente -Cambio "Resumen" -ConservarMonitor -WhatIf`.
Quita `-WhatIf` solo cuando corresponda avanzar. Si cambia el monitor, usa
`-Requisitos` con su ruta en lugar de `-ConservarMonitor`.

### Firma en equipo (requiere configuración)

1. En Settings → Secrets and variables → Actions, configura `KEYSTORE_BASE64`
   (PKCS12 original en Base64) y `KEYSTORE_PASSWORD` como secretos del repositorio.
   La firma se ejecuta sin aprobación adicional. Quien pueda modificar flujos
   puede acceder a estos secretos. Nunca guardes sus valores en Git o en registros.
2. Tras confirmar la versión y subir su etiqueta, abre Actions → Preparar APK alfa →
   Run workflow. Elige `main` e indica la versión sin v, por ejemplo `1.0.0-alpha.2`.
3. Antes de iniciar la ejecución, revisa el flujo de main y el código de la etiqueta.
   La firma se realiza en una máquina separada de la compilación.
4. Descarga el artefacto firmado KuskaGo, extrae el APK, verifica su SHA-256 y
   pruébalo antes de publicar manualmente el Release. Los artefactos del repositorio
   público son descargables. Usa solo versiones aptas para compartir.

`version.properties` define la versión de KuskaGo, el código de actualización
de Android y el commit del monitor que acompaña a la entrega. Para compilar
basta este repositorio. El catálogo puede recibir nuevos requisitos sin cambiar
la versión de la app. Room mantiene su propia versión de esquema.

### Guías sin conexión y formularios municipales

Los archivos originales de `app/src/main/assets` definen los textos y las
jurisdicciones que reconoce la aplicación. Las listas `v2-*.json` aportan
los requisitos actualizados. Si una lista incluida resulta ilegible, se usa
la guía original. Room puede aportar una revisión superior y la descarga
solo sustituye la selección si aumenta la versión. El índice de orientación
`documentos.json` tiene un contador propio. Pensión 65 conserva su flujo independiente.

Para actualizar las copias incluidas, ejecutar `scraper/catalogo_android.py`
desde KuskaGo-Requisitos con la ruta de este proyecto como argumento.
Los enlaces externos requieren conexión. Las plantillas FUT se incluyen en el APK.

| Departamento | Provincia | Distrito | Ficha de constancia |
|---|---|---|---|
| Arequipa | Islay | Cocachacra | 25737 |
| Arequipa | Islay | Deán Valdivia | 10769 |
| Cajamarca | Celendín | Celendín | 22425 |
| Ica | Chincha | Sunampe | 82936 |
| Lima | Barranca | Supe | 67140 |
| Piura | Paita | Tamarindo | 44764 |
| San Martín | Lamas | Lamas | 13080 |
| Tacna | Tacna | Pocollay | 89821 |

En Supe se marca únicamente la casilla de constancia de posesión. El usuario
completa los datos específicos del inmueble y revisa la declaración antes de firmar.
En Pocollay se usa el modelo de mesa de partes con el lema original de 2025.
Confirma su vigencia con la entidad antes de presentarlo.
En Calca y Mochumí se enlazan los modelos de solicitud. En Mariano Dámaso Beraún
la declaración jurada se ofrece para consulta y llenado personal.

Cada plantilla tiene coordenadas propias en `FutMunicipal.kt` y una capa de
respuestas de 8192 bytes. Para sustituir una plantilla, contrastar la huella
del original con el monitor, revisar sus dimensiones y volver a ubicar los
campos. Mantener la firma y los espacios reservados a la municipalidad en blanco.
Las respuestas se imprimen a nueve puntos. Si el nombre, domicilio o fundamento
no cabe completo, el aviso identifica qué dato falta completar en papel.

Desde la raíz del proyecto, en PowerShell, consulta la versión o genera el APK.

```powershell
.\version.ps1
.\gradlew.bat :app:assembleDebug
```

El archivo se genera en `app/build/outputs/apk/debug/KuskaGo-<versión>-debug.apk`.
Las compilaciones y los commits normales conservan la versión actual.

### Preparar una entrega

Quien prepara la entrega necesita una copia limpia de KuskaGo-Requisitos en la
carpeta hermana o indicar su ruta con `-Requisitos`. Confirma primero que su
HEAD es la revisión que se va a usar. Para ensayar el siguiente número de la
misma etapa sin escribir archivos, usa el siguiente comando.

```powershell
.\version.ps1 siguiente -Cambio "Mejoras en los formularios" -Requisitos "C:\workspace\KuskaGo-Requisitos" -WhatIf
```

Al quitar `-WhatIf`, se incrementa el código interno, se registra el commit del
monitor y se actualiza [el historial](CHANGELOG.md). Usa `siguiente` dentro de
una etapa, `beta`, `rc` o `estable` para avanzar de etapa. Desde una versión
estable, usa `patch`, `minor` o `major` según el alcance del cambio.

Revisa el historial, compila y prueba la entrega antes de confirmar los cambios.
La etiqueta `v<versión>` corresponde al commit de Android que contiene esos
archivos. El script deja el commit, la etiqueta y la publicación para el equipo.
Evita distribuir APK que incluyan credenciales locales.

### Generar una alfa firmada en Windows

En la PC de firma, usa la cuenta de Windows que creó la clave de pruebas.
Se necesitan Git, PowerShell, JDK 17 o 21, el SDK de Android con Build Tools
36.0.0 y la carpeta privada de firma fuera del repositorio. El comando
admite `-Firma` y `-Destino` para indicar otras rutas locales.

1. Prepara el número con `version.ps1`, revisa el historial y confirma en Git
   el código y la versión que quieres probar.
2. Desde la raíz ejecuta `.\apk-alfa.ps1`. Usa `-Offline` solo si ya tienes
   todas las dependencias de compilación y de Lint.
3. Prueba el APK de `C:\workspace\KuskaGo-Distribucion\<versión>\`.
   Guarda el SHA-256 y el identificador del commit que muestra el comando.
4. Para publicar manualmente, usa la etiqueta de ese mismo commit, marca
   **Pre-release** y adjunta únicamente el APK firmado que probaste.

El comando compila HEAD en una carpeta temporal sin copiar la configuración
privada local. Comprueba la firma de la primera alfa, el paquete, la versión
y la depuración. Rechaza versiones fuera de la etapa alfa y evita reemplazar
un APK existente. No modifica versiones, ramas, etiquetas ni GitHub.

Versión nativa del prototipo web de KuskaGo. Reproduce las mismas pantallas, colores, textos, validaciones y flujo.

## Cómo abrirlo

1. Descomprime el ZIP.
2. En Android Studio: **File → Open…** y elige la carpeta `KuskaGo`.
3. Espera a que termine la sincronización de Gradle (la primera vez descarga dependencias, necesita internet).
4. Elige un emulador o tu celular y pulsa **Run ▶**.

Requisitos: Android Studio con soporte para este proyecto y JDK 17 o 21. En la configuración de Gradle se comprobó Java 21. La app funciona desde Android 8.0 (API 26).
Utiliza las versiones de Gradle y de sus plugins incluidas en el proyecto. Abre la carpeta que contiene `settings.gradle.kts`.

## Cuenta de prueba

- **DNI:** `12345678` con cualquier contraseña → entra como *Juan Quispe*.
- También puedes crear tu propia cuenta en "Crear cuenta nueva"; se guarda en el teléfono.

## Pantallas incluidas

**Ingreso:** Bienvenida · Iniciar sesión · Crear cuenta · Recuperar contraseña · Preferencias (texto grande 1–5, voz, paso a paso, alto contraste, lenguaje sencillo, traductor).

**Inicio:** modo normal (accesos a trámites, documentos, familia, Ruta Ciudadana, KuskaAlert, ayuda y traductor) y modo sencillo.

**Trámites:**
- Buscar trámite → abre el **formulario dinámico** de cada trámite (terreno, constancia, DNI, Pensión 65, herencia, licencia). Al terminar genera el documento, lo guarda en *Mis documentos* y permite **imprimir o guardar como PDF**.
- Detalle de trámite con pestañas (Resumen, Requisitos, Documentos, Plantillas, Ruta, Entidad con enlace al sitio oficial).
- Detalle de requisito.
- Plantillas: llenar → vista previa → guardar / descargar PDF / imprimir / compartir.
- Traductor de burocracia: sube un .txt o pega texto, detecta términos difíciles y los explica (con lectura en voz alta).

**Personal:**
- Mis documentos: subir PDF o foto del teléfono, crear documentos de texto, ver, compartir, reemplazar y eliminar (se guardan en el teléfono).
- Mi familia: agregar, editar y quitar familiares; elegir nombres para revisarlos en la ficha de sucesión.
- Pedir ayuda: tema → canal → respuesta que lleva a la pantalla adecuada.
- Ruta Ciudadana: pasos que se marcan como completados (se guardan), explicación de cada paso y **mapa real (OpenStreetMap)** con búsqueda de sedes según trámite y ubicación actual, distancia y "Cómo llegar" (abre Google Maps).
- KuskaAlert: avisos locales de documentos y presentaciones registradas, con leído/no leído por cuenta y acceso al trámite exacto. La campana cuenta los avisos sin leer.
- Perfil y Editar datos: nombre, celular, distrito y foto de perfil. La foto se elige desde el teléfono y se guarda para esa cuenta.
- Flujo completo en modo sencillo con botones grandes y voz.

## Estructura

```
app/src/main/java/pe/kuskago/app/
├── MainActivity.kt            ← navegación entre pantallas
├── data/
│   ├── KuskaStore.kt          ← Repositorio: único acceso a los datos desde las pantallas
│   └── db/
│       ├── Entities.kt        ← tablas SQLite (usuario, sesion, preferencias, documento, familiar, paso_ruta, dato_usuario, tramite)
│       ├── Daos.kt            ← consultas SQL (Room DAOs)
│       └── KuskaDatabase.kt   ← base de datos Room "kuskago.db" (Singleton)
│   └── translator/
│       ├── BureaucracyTranslator.kt ← algoritmo del traductor (sin internet)
│       └── AiClient.kt        ← explicación con IA (Ollama local o Gemini)
│   └── maps/PlaceFinder.kt    ← búsqueda de lugares y direcciones (Nominatim / OpenStreetMap) con caché
│   └── identity/              ← lectura del DNI (ML Kit + DniTextParser) y dirección por GPS
└── ui/
    ├── theme/Theme.kt         ← colores y escalas de texto del prototipo
    ├── components/Components.kt ← botones, tarjetas, campos, franja andina, barra inferior
    ├── components/Extra.kt    ← barra inferior, filas, voz, imprimir/PDF, enlaces
    └── screens/               ← AuthScreens, PreferenceScreens, MainScreens,
                                 TramiteScreens, TranslatorScreen, PersonalScreens, MyTramitesScreen, RouteMap
app/src/main/res/drawable/     ← logo, avatar e ilustración convertidos de los SVG originales
```

## Traductor de burocracia

Tiene dos modos (pestañas en la pantalla):

**1. Sin internet — algoritmo propio** (`data/translator/BureaucracyTranslator.kt`)
1. *Normalización*: minúsculas, sin tildes ni signos.
2. *Detección de términos*: diccionario de ~60 términos de trámites del Perú. Busca coincidencias exactas y
   aproximadas con **distancia de Levenshtein** (tolera errores como "constansia de posecion").
3. *Simplificación por reglas*: ~40 reglas que cambian frases formales por sencillas
   ("sírvase subsanar" → "por favor, corrija"; "bajo apercibimiento de" → "si no lo hace, se va a").
4. *Extracción*: plazos ("10 días hábiles", fechas), documentos mencionados y acciones a realizar.

**2. Con IA** (`data/translator/AiClient.kt`) — explica cualquier texto en formato
*Qué dice / Qué tienes que hacer / Plazo / Palabras difíciles*. Oculta DNI, celulares y correos antes de enviar.

**Ollama (por defecto): IA gratis que corre en tu computadora, sin clave ni registro**
1. Descarga e instala Ollama para Windows: https://ollama.com/download
2. Abre una terminal (cmd) y descarga un modelo (≈2 GB, solo la primera vez):
   ```
   ollama pull llama3.2:3b
   ```
   Si tu PC es lenta usa `llama3.2:1b`; si es potente, `gemma3:4b` o `qwen3:4b` responden mejor en español.
3. **Emulador:** no hace falta nada más; la app usa `http://10.0.2.2:11434` (es el "localhost" de tu PC).
4. **Celular real (misma Wi-Fi que la PC):**
   - Busca la IP de tu PC con `ipconfig` (ej. `192.168.1.50`).
   - Haz que Ollama acepte conexiones de la red: *Configuración de Windows → Variables de entorno* →
     nueva variable de usuario `OLLAMA_HOST` = `0.0.0.0`, y reinicia Ollama.
   - Permite el puerto **11434** en el Firewall de Windows cuando lo pregunte.
   - En la app: Traductor → ✨ Con IA → ⚙️ IA → dirección `http://192.168.1.50:11434` → **Probar conexión**.

**Gemini (alternativa en la nube):** agrega `GEMINI_API_KEY=tu_clave` en `local.properties`
(clave gratis en https://aistudio.google.com), vuelve a compilar y elige "Gemini" en ⚙️ IA.

Nota: la app usa `http://` sin cifrar para hablar con Ollama en tu red local (`usesCleartextTraffic`).
Está bien para el prototipo; en producción la IA iría en un servidor con `https://`.

## Base de datos (SQLite local con Room)

Todos los datos se guardan en el archivo `kuskago.db` dentro del teléfono (no hay servidor).

| Tabla | Clave | Relación |
|---|---|---|
| `usuario` | `dni` (PK) | — |
| `sesion` | `id` = 1 | usuario con la sesión abierta |
| `preferencias` | `dni` (PK, FK → usuario) | 1 a 1 |
| `documento` | `id` (PK), `dni` (FK) | 1 a N |
| `familiar` | `id` (PK), `dni_titular` (FK) | 1 a N |
| `paso_ruta` | (`dni`, `paso`) PK compuesta | 1 a N |
| `dato_usuario` | (`dni`, `clave`) PK compuesta | 1 a N — datos que el usuario ya dio en trámites |
| `tramite` | `id` (PK), `dni` (FK) | 1 a N — "Mis trámites": tipo, entidad, estado y avance |

### Memoria de datos (no volver a pedir lo mismo)
Al iniciar un trámite, el formulario se rellena con lo que la app ya sabe del usuario
(nombre, DNI, celular y distrito de su cuenta + respuestas de trámites anteriores guardadas en `dato_usuario`):
1. Muestra **"Ya tenemos estos datos tuyos"** para confirmarlos.
2. **Solo pregunta lo que falta.**
3. Al terminar, guarda las nuevas respuestas para el próximo trámite
   (por ejemplo, la ubicación del terreno sirve para *Registro de terreno* y *Constancia de posesión*).
El usuario puede ver y borrar estos datos en **Perfil → Editar datos**.
La base de datos está en la **versión 4** con migraciones definidas en `KuskaDatabase.kt`, así que al actualizar la app no se pierden los datos existentes.

### Mis trámites
Cada formulario completado se registra en la tabla `tramite` con su estado:
**Documento listo (50%) → Presentado (80%) → Finalizado (100%)**. La pantalla muestra el avance,
"lo que sigue" en palabras simples, las etapas y acciones (ya lo presenté, ver documento, ver ruta).

### Autocompletar datos con el DNI o la ubicación (gratis)
- **📷 Completar con mi DNI** (Crear cuenta, Editar datos y preguntas de domicilio): se toma una foto del DNI
  (o se elige de la galería) y **ML Kit Text Recognition** lee el texto **en el celular, sin internet**.
  `data/identity/DniTextParser.kt` interpreta el texto: zona MRZ del DNIe (`I<PER12345678`, `APELLIDO<APELLIDO<<NOMBRES`)
  y etiquetas impresas (Primer Apellido, Pre Nombres, Dirección, Departamento/Provincia/Distrito).
  Se pueden escanear las dos caras: la segunda completa lo que faltó. **La foto se borra apenas se lee.**
- **📍 Usar mi ubicación** (dirección de casa, ubicación/dirección/distrito del terreno o del local):
  GPS → dirección con el Geocoder de Android o, si no está disponible, Nominatim (OpenStreetMap).
- Siempre se muestra el resultado en los campos para que la persona **lo revise y corrija** antes de guardar.
- ¿Por qué no se trae la dirección directamente desde RENIEC? Ese dato solo lo entrega el servicio oficial
  (Nivel II, ~S/ 1.20 por consulta, solo para empresas o entidades con convenio). Las APIs gratuitas de DNI solo dan el nombre.

### Mapa (OpenStreetMap, gratis y sin clave)
- Librería **osmdroid** (`org.osmdroid:osmdroid-android`), código en `ui/screens/RouteMap.kt`.
- Las sedes se buscan desde una posición GPS/red reciente, según trámite e institución,
  en un radio de 15 o 30 km. Nominatim tiene prioridad y Overpass actúa como alternativa.
  Las conexiones tienen plazo total, cancelación y caché; se conserva la búsqueda externa.
  La distancia es en línea recta y se debe confirmar dirección y competencia con la entidad.
- "Mi ubicación" pide permiso de ubicación (opcional) y muestra la distancia a cada punto.
- En el emulador, la ubicación se simula en *Extended controls (⋯) → Location*.

### Identidad visual (colores, tipografía e íconos)
Definida en `ui/theme/Theme.kt` (objeto `K` para colores y `KFont` para fuentes).

Paleta "viva": los colores originales del prototipo (verde andino, menta, mostaza, terracota, celeste, crema),
más saturados y luminosos, con todo texto a 4.5:1 o más (WCAG AA) para el público adulto.

| Color | HEX | Uso | Contraste |
|---|---|---|---|
| Verde KuskaGo | `#0B7A55` | principal: botones, enlaces, selección | con blanco 5.3:1 (AA) |
| Menta | `#DFF5EA` | fondos suaves; encima verde `#075C40` | 7.0:1 (AAA) |
| Oro Inti | `#F5B700` | insignias y avisos, siempre con texto oscuro | con tinta 7.8:1 (AAA) |
| Terracota | `#C2410C` | acento andino, "Pedir ayuda" | con blanco 5.2:1 (AA) |
| Celeste | `#1565C0` | información, "Mis trámites" | con blanco 5.8:1 (AA) |
| Rojo alerta | `#C62828` | urgente y errores | con blanco 5.6:1 (AA) |
| Morado | `#6F35B5` | familia | con blanco 7.4:1 (AAA) |
| Crema | `#FFFAF0` | fondo de pantallas | — |
| Tinta | `#14302A` | texto | sobre crema 13.6:1 (AAA) |

- **Tipografías** (Google Fonts, licencia OFL, guardadas en `res/font` para funcionar sin internet):
  **Open Sans** (texto, formularios y títulos en negrita) y **Montserrat** (botones).
- **Íconos:** Material Icons de Google (estilo *Rounded*, el estándar de Android) en lugar de emojis,
  definidos en `ui/components/KIcons.kt`. Barra inferior al estilo Material 3: ícono relleno en la sección activa
  y de contorno en las demás. Siempre van acompañados de texto, y el color nunca es la única señal.

### Accesibilidad en toda la app
- **Texto grande** (niveles 1–5 en Preferencias/Accesibilidad) se aplica a **todas** las pantallas.
- **Recordarme** en el inicio de sesión: la app abre directo en Inicio (o en Modo sencillo si se eligió "paso a paso").

Las claves foráneas usan `ON DELETE CASCADE`. Para **ver las tablas con la app abierta**:
Android Studio → **View → Tool Windows → App Inspection → Database Inspector** → `kuskago.db`.
Ahí puedes ejecutar SQL, por ejemplo `SELECT * FROM documento;`.

Nota: por ser un prototipo, las consultas corren en el hilo principal (`allowMainThreadQueries`).
En producción se usarían funciones `suspend` con corrutinas.

## Diferencias con la versión web

- Las contraseñas se guardan como hash SHA-256 (la versión web las guardaba en texto plano).
- La recuperación real por correo/SMS requiere un servicio externo y continúa pendiente.
- "Escuchar explicación" usa el motor de Texto a Voz del teléfono en español.


## Documentos adicionales desde la revisión

En **Herencia / Sucesión**, elige **Ficha para sucesión intestada**. Registra a cada presunto heredero y su vínculo. Si conoces bienes, registra cada uno con su ubicación y, si la tienes, su referencia registral. En la revisión puedes previsualizar cada relación y guardarla por separado después de confirmar los datos. La relación de bienes solo aparece cuando declaras bienes conocidos.

En **Registro de terreno**, selecciona **Formalizar la posesión**. Si ingresas un documento de posesión, puedes indicar su fecha y añadir más documentos. Guarda la relación por separado para organizar los originales. La opción de inscribir un título existente mantiene su propia ficha de consulta.

Para comprobar las salidas, usa datos ficticios. Registra dos bienes y dos personas, revisa que cada PDF incluya solo su lista y vuelve a la ficha para indicar que no conoces bienes. La relación de bienes debe desaparecer. Prueba también dos documentos de posesión, uno sin fecha, y comprueba que al descartar el segundo desaparezca tanto de la ficha como de la relación. Los requisitos se consultan en un PDF independiente.

## Guía de primer uso

La guía se presenta automáticamente una sola vez por cuenta, al llegar a Inicio
tras el primer acceso, y corresponde únicamente al modo elegido (Normal o Sencillo).
Incluye controles resaltados, Anterior, Siguiente y Entendido. No se cierra ni avanza
por tiempo. Si se interrumpe antes de terminar, conserva el avance local.

Al completarla, no aparece automáticamente en posteriores inicios de sesión ni al
cambiar de modo. Las finalizaciones de versiones anteriores también se respetan.
Perfil > Volver a ver el tutorial inicia de nuevo la guía del modo seleccionado cada
vez que se pulsa, sin reiniciar la condición de primer uso. Borrar los datos de la
aplicación elimina este historial local.

El modo se elige en Preferencias o Accesibilidad. Volver al modo normal guarda esa
elección; Configurar después usa el modo normal. La bienvenida muestra el monograma
K ampliado en lugar de la ilustración del personaje.

Los iconos utilizan claves descriptivas y Material Icons, con compatibilidad para
los documentos guardados en versiones anteriores.

Otras mejoras: etiquetas en Avisos y Perfil, estado seleccionado accesible en la
navegación, limpieza de búsquedas y restricciones para datos incompletos.
La recuperación real por SMS/correo está pendiente de integrar un servicio de autenticación; la pantalla actual no envía códigos reales.


## Foto de perfil

En Perfil > Editar datos > Cambiar foto de perfil se puede elegir una imagen del
teléfono. La foto se guarda al seleccionarla y se muestra en Inicio y Perfil. Se
conserva una copia reducida en el almacenamiento privado de la aplicación, asociada
a la cuenta. Si la selección se cancela o la imagen no se puede leer, se conserva
la foto anterior.

## Control de lectura por voz

Al reproducir una explicación, el botón cambia a Detener explicación. Una nueva
pulsación detiene la lectura; Escuchar explicación la inicia desde el principio.
El control se aplica al Traductor, la vista previa de Preferencias y el flujo
sencillo. También se detiene al salir de la pantalla, cambiar de paso o poner la
aplicación en segundo plano.

## Mejoras de la interfaz

- Tutorial del modo elegido, con controles Anterior, Siguiente y Entendido.
- Mensajes breves sin desplazamiento dentro del recuadro del tutorial.
- Explicaciones de Buscar trámite, Mis trámites, Mis documentos, Mi familia,
  Ruta Ciudadana, KuskaAlert, Pedir ayuda, Traductor, Avisos y Perfil.
- Los cuatro botones principales de Inicio comparten ancho y altura.
- Etiquetas visibles en Avisos y Perfil y monograma K ampliado en la bienvenida.


## Revisión de usabilidad, familia y avisos

La revisión integra los cambios remotos de automatización y KuskaIA sin cambiar aún
el número de producto. El siguiente número se prepara únicamente al acordar una
entrega con el equipo.

- [Accesibilidad y experiencia de uso](docs/ACCESIBILIDAD_Y_USABILIDAD.md): alcance,
  mediciones y límites de la revisión.
- [Ejemplos de uso](docs/EJEMPLOS_DE_USO.md): recorridos de familia, avisos, mapa,
  preparación de visita y funcionamiento local.
- [Matriz y evidencias](docs/pruebas/MATRIZ_DE_VALIDACION.md): separa resultados
  observados de pruebas pendientes del nuevo APK.

Mi familia permite editar y quitar registros y elegir nombres para revisar en la
ficha de sucesión. KuskaAlert utiliza los trámites guardados, conserva leído/no leído
por cuenta y abre el registro exacto. No programa recordatorios externos ni declara
estados recibidos de una entidad. Las sedes se consultan desde la ubicación actual
con servicios colaborativos y alternativa externa; confirmar su competencia y dirección.

Para repetir el cálculo de contraste: `python docs/pruebas/verificar_contraste.py`.
El cálculo no certifica todas las pantallas. Compilar, instalar y completar la matriz
antes de publicar la entrega firmada.
