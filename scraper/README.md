# Pensión 65 en KuskaGo

La app incluye una síntesis de la [ficha del MIDIS](https://www.gob.pe/114811-programa-nacional-de-asistencia-solidaria-pension-65) en `app/src/main/assets/pension65.json`. El asistente rellena localmente el [Formulario 1000 del anexo de la resolución 000087-2024](https://cdn.www.gob.pe/uploads/document/file/7142749/6130657-resolucion-de-direccion-ejecutiva-000087-2024-de.pdf?v=1730162576#page=3). El usuario elige dónde guardar el PDF. Firmar, colocar la huella y presentar la solicitud son pasos externos.

La plantilla `app/src/main/assets/formulario1000.pdf` conserva la página 3 con sus recursos gráficos y añade un flujo de 8192 bytes para las respuestas. Si cambia el anexo, revisa las posiciones y el espacio reservado en `Formulario1000.kt` antes de reemplazar la plantilla. El monitor solo revisa la ficha informativa.

## Piloto de actualización diaria

La primera captura del 15/12/2026 es la referencia para detectar cambios. El catálogo en `scraper/catalogo/pension65.json` conserva por separado `original` (texto observado en la ficha), `captured` (hora UTC de la captura) y `requirements` (resumen para la aplicación). La versión inicial 2 conserva el resumen incluido en Android. Una diferencia entre la ficha y ese resumen no implica por sí sola un cambio de requisitos. Revisa también las instrucciones del Formulario 1000 y la [ficha de inscripción](https://www.gob.pe/623-acceder-a-) antes de quitar información complementaria como la copia del DNI.

Desde la raíz del proyecto, con Python 3.11 o posterior y sin instalar dependencias:

```powershell
python -B -m unittest discover -s scraper
python -B scraper/nube.py verify
python -B scraper/nube.py propose
python -B scraper/nube.py build
```

- `verify` compara en vivo la última captura del catálogo con el MIDIS. Termina con error si la página cambió o no pudo leerse.
- `propose` consulta la fuente y prepara `scraper/state/proposal.json` si detecta diferencias. Este archivo se regenera y no debe editarse ni publicarse.
- `build` solo lee el catálogo y exporta `scraper/sitio/pension65.json`. No requiere internet. Excluye la captura, la fecha interna y las propuestas. La URL pública futura termina en `/pension65.json`.

## Activación futura en GitHub

La configuración local no activa servicios. Para usar el piloto en GitHub se necesitan `.github/workflows/actualizar-requisitos.yml`, el código, las pruebas y el catálogo de `scraper/`, y la ficha de `app/src/main/assets/pension65.json` en la rama main. Excluye `local.properties`, las credenciales, el estado local y la salida generada.

1. Habilita Actions y comprueba que las políticas del repositorio permitan al token crear solicitudes de revisión en Settings → Actions → General → Workflow permissions. El flujo solicita escritura en contenidos y solicitudes de revisión. No usa claves de Cloudflare.
2. En Actions → Revisar requisitos de Pensión 65, ejecuta Run workflow sobre main. El horario programado es 06:17 de Perú cada día y puede retrasarse. Comprueba que la programación siga activa si el repositorio público pasa 60 días sin actividad.
3. Si hay cambios se abrirá una rama y una propuesta. Revisa el texto completo de la fuente y edita solo `requirements` en la rama propuesta. No mezcles el resumen con `original`. La versión propuesta sube en una unidad. No apruebes la eliminación accidental de requisitos por cambios de HTML.
4. Ejecuta `verify`, las pruebas y `build` en la rama propuesta antes de integrarla. No hay fusión automática. Protege main y exige revisión si el repositorio admite reglas de protección. Configura las notificaciones de fallos en GitHub.
5. Si el MIDIS vuelve a cambiar mientras hay una revisión, el monitor informa del conflicto y conserva la rama. Cierra la propuesta obsoleta y vuelve a ejecutar el flujo para generar otra. Ante errores de red o extracción se conserva el catálogo de main.

## Activación futura en Cloudflare Pages

Conecta el repositorio por Git y selecciona producción en `main`, raíz del repositorio, sin framework, comando `python3 scraper/nube.py build` y carpeta de salida `scraper/sitio`. Desactiva los despliegues de vista previa. La compilación rechaza las ramas distintas de main en Pages. Nunca publiques la raíz del proyecto, la carpeta de Android ni todo el directorio scraper.

Comprueba la URL HTTPS real del JSON. Configura `PENSION65_URL` en `local.properties` y recompila Android para activar la primera conexión. Prueba el modo sin conexión tras recibir una versión superior. La aplicación consulta al abrir Pensión 65, no en segundo plano. El formulario, las validaciones y los demás trámites no se actualizan con este piloto.

## Servidor de prueba local independiente

Los comandos de esta sección usan `state/pending.json` y `state/pension65.json`. No modifican el catálogo de la nube ni crean propuestas en GitHub.

Con Python 3.11 o posterior, sin instalar paquetes adicionales, ejecuta en PowerShell

```powershell
python -m unittest discover -s scraper
python scraper/pension65.py serve
```

El servidor escucha solo en la PC, en [pension65.json](http://127.0.0.1:8765/pension65.json). Solo entrega la versión publicada. Detenlo con Ctrl+C.

Para conectar el emulador de Android Studio añade esta línea en `local.properties`, conserva las propiedades existentes y recompila la variante debug.

```properties
PENSION65_URL=http://10.0.2.2:8765/pension65.json
```

En el buscador de trámites, abre Pensión 65 y pulsa **Ver requisitos y formulario oficial**. Al entrar, la app consulta la versión guardada y, si se configuró la URL, intenta actualizarla. Sin URL funciona localmente. El servidor no recibe las respuestas del usuario.

## Revisar cambios

En otra terminal, con el servidor abierto o cerrado, ejecuta

```powershell
python scraper/pension65.py check
python scraper/pension65.py review
```

La primera comparación puede mostrar diferencias de redacción con el resumen inicial. Si hay cambios, compara `scraper/state/pending.json` con la página oficial. Comprueba que la lista esté completa, sin texto ajeno al trámite. Si necesitas resumir, edita solo `requirements` y repite `review`. Conserva `original` para comparar la próxima descarga. Para aprobar reemplaza IDENTIFICADOR por el valor mostrado por la última revisión.

```powershell
python scraper/pension65.py approve IDENTIFICADOR
```

Vuelve a entrar al trámite para consultar la nueva versión. Cierra el servidor y vuelve a entrar para verificar que Room conserva la última versión. Los cambios afectan la lista informativa. Las preguntas y la plantilla requieren revisión independiente.

## Operación

- Programa únicamente `check` si automatizas la revisión. Un fallo de red o de interpretación devuelve un código de error y conserva la publicación y cualquier propuesta anterior. Revisa la fecha de captura antes de aprobar.
- Ejecuta una operación de revisión o publicación a la vez. Conserva una copia de `scraper/state` para mantener la numeración de versiones. Esta carpeta local se excluye de Git.
- El servidor de prueba se limita al desarrollo. Para distribución configura una URL HTTPS que entregue el mismo JSON aprobado con versiones crecientes. Nunca incluyas credenciales en la URL ni en la app.
- Este piloto no instala tareas programadas ni requiere n8n, Supabase o cuentas externas.
