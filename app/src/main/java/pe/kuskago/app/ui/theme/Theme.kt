package pe.kuskago.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import pe.kuskago.app.R
import pe.kuskago.app.data.AccessPrefs

/*
 * Paleta de KuskaGo (versión "viva"): se recuperan los colores originales del prototipo
 * (verde andino, menta, mostaza, terracota, celeste, crema) pero más saturados y luminosos,
 * cuidando que todo texto tenga contraste ≥ 4.5:1 (WCAG AA) para el público adulto.
 *
 *   Verde KuskaGo   #0B7A55  principal: botones, enlaces, selección      (blanco 5.3:1)
 *   Menta           #DFF5EA  fondos suaves verdes                        (verde #0A6E4F encima 5.5:1)
 *   Oro Inti        #F5B700  insignias y avisos, SIEMPRE con texto oscuro (tinta 7.8:1)
 *   Terracota       #C2410C  acento andino                               (blanco 5.2:1)
 *   Celeste         #1565C0  información                                 (blanco 5.8:1)
 *   Rojo alerta     #C62828  urgente / error                             (blanco 5.6:1)
 *   Morado          #6F35B5  familia                                     (blanco 7.4:1)
 *   Crema           #FFFAF0  fondo de pantallas
 *   Tinta           #14302A  texto                                       (sobre crema 13.6:1, AAA)
 */
object K {
    // 0: identidad original; 1: reforzado; 2: alto contraste sobre fondo claro.
    var contrastLevel by mutableIntStateOf(0)

    // ---- Paleta base ----
    val Verde = Color(0xFF0B7A55)
    val VerdeOscuro = Color(0xFF075C40)
    val VerdeBrillante = Color(0xFF22B573)     // solo decorativo (barras, franja), nunca texto
    val Menta get() = if (contrastLevel == 2) Color.White else Color(0xFFDFF5EA)
    val Oro = Color(0xFFF5B700)
    val Terracota = Color(0xFFC2410C)
    val TerracotaText = Color(0xFF9A3412)    // texto terracota sobre su fondo suave (6:1)
    val Celeste = Color(0xFF1565C0)
    val Rojo = Color(0xFFC62828)
    val Morado = Color(0xFF6F35B5)
    val Crema = Color(0xFFFFFAF0)

    // ---- Principal ----
    val Green get() = when (contrastLevel) { 2 -> Color(0xFF064C35); 1 -> VerdeOscuro; else -> Verde }
    val GreenDark = VerdeOscuro
    val GreenLight = VerdeBrillante
    val GreenSoft get() = Menta
    val GreenSoftBorder get() = if (contrastLevel > 0) Green else Color(0xFF5B8871)
    val Mint get() = Menta

    // ---- Éxito ----
    val SelvaText = Color(0xFF0A6E4F)          // 5.5:1 sobre menta
    val OkBg get() = Menta
    val OkBorder get() = GreenSoftBorder

    // ---- Avisos (oro) ----
    val WarnBg get() = if (contrastLevel == 2) Color.White else Color(0xFFFFF3C4)
    val WarnBorder get() = if (contrastLevel > 0) Border else Color(0xFF8A722B)
    val WarnText get() = if (contrastLevel > 0) Color(0xFF563800) else Color(0xFF7A5200)           // 6.2:1 sobre su fondo

    // ---- Neutros ----
    val Bg get() = if (contrastLevel == 2) Color.White else Crema
    val Ink get() = if (contrastLevel == 2) Color.Black else Color(0xFF14302A)
    val Border get() = when (contrastLevel) { 2 -> Color(0xFF202C27); 1 -> Color(0xFF56625D); else -> Color(0xFF78877E) }
    val RowBorder get() = if (contrastLevel > 0) Border else Color(0xFFF0EADD)
    val Muted get() = when (contrastLevel) { 2 -> Color(0xFF202C27); 1 -> Color(0xFF34443F); else -> Color(0xFF56625D) }              // 6.1:1 sobre crema
    val Muted2 get() = if (contrastLevel > 0) Muted else Color(0xFF5C6863)             // 5.6:1
    val Label get() = if (contrastLevel == 2) Color.Black else Color(0xFF34443F)
    val Faint get() = Muted
    val Track = Color(0xFFEDE7DA)
    val White = Color(0xFFFFFFFF)

    // ---- Alertas ----
    val ErrorBg = Color(0xFFFDE7E7)
    val ErrorBorder get() = if (contrastLevel > 0) Border else Color(0xFFB75A5A)
    val ErrorTitle = Color(0xFFB3261E)         // 5.5:1 sobre su fondo
    val ErrorBody = Color(0xFF7F1D1D)
    val Badge = Rojo

    val ContrastBg = Color(0xFF0F1A17)

    // ---- Categorías (fondo suave + texto/ícono fuerte) ----
    val SkyBg get() = if (contrastLevel == 2) Color.White else Color(0xFFE3F0FB); val SkyBorder get() = if (contrastLevel > 0) Border else Color(0xFF567DA1); val SkyText get() = if (contrastLevel > 0) Color(0xFF0C3870) else Celeste       // 5.0:1
    val MustardBg get() = WarnBg; val MustardBorder get() = WarnBorder; val MustardText = WarnText
    val PurpleBg get() = if (contrastLevel == 2) Color.White else Color(0xFFF1E8FB); val PurpleBorder get() = if (contrastLevel > 0) Border else Color(0xFF82679B); val PurpleText get() = if (contrastLevel > 0) Color(0xFF44206F) else Morado // 6.2:1
    val OrangeBg get() = if (contrastLevel == 2) Color.White else Color(0xFFFDE8DC); val OrangeBorder get() = if (contrastLevel > 0) Border else Color(0xFFA56C4E)

    // ---- Nombres usados en la versión anterior (se mantienen para no romper pantallas) ----
    val Mar = Verde
    val Selva = Verde
    val Sierra = Oro
    val Costa = Crema
    val Bandera = Rojo
    val Pizarra get() = Ink

    // ---- Franja andina ----
    val Mustard = Oro
    val Sky = Celeste
}

/*
 * Tipografías (Google Fonts, licencia OFL, incluidas en res/font para que funcionen sin internet):
 *   Open Sans  → texto, formularios y títulos (en Bold/ExtraBold); formas abiertas, muy legible
 *   Montserrat → botones de acción ("Iniciar trámite", "Traducir texto")
 */
object KFont {
    val Body = FontFamily(
        Font(R.font.open_sans_regular, FontWeight.Normal),
        Font(R.font.open_sans_semibold, FontWeight.SemiBold),
        Font(R.font.open_sans_bold, FontWeight.Bold),
        Font(R.font.open_sans_extrabold, FontWeight.ExtraBold),
    )
    /** Títulos: Open Sans en negrita (se quitó Fira Sans). */
    val Title = Body
    val Button = FontFamily(
        Font(R.font.montserrat_bold, FontWeight.Bold),
        Font(R.font.montserrat_extrabold, FontWeight.ExtraBold),
    )
}

private val SCALE = mapOf(1 to 1f, 2 to 1.08f, 3 to 1.16f, 4 to 1.3f, 5 to 1.45f)
private val BTN_SCALE = mapOf(1 to 1f, 2 to 1.04f, 3 to 1.08f, 4 to 1.14f, 5 to 1.2f)
val SIZE_LABEL = mapOf(1 to "Normal", 2 to "Un poco grande", 3 to "Grande", 4 to "Muy grande", 5 to "Máximo")

/** Factor de escala del texto según la preferencia "Texto grande". */
fun AccessPrefs?.textScale(): Float =
    if (this?.big == true) SCALE[textSize] ?: 1.16f else 1f

fun AccessPrefs?.buttonScale(): Float =
    if (this?.big == true) BTN_SCALE[textSize] ?: 1.08f else 1f

private fun kuskaTypography(): Typography {
    val base = Typography()
    fun TextStyle.body() = copy(fontFamily = KFont.Body)
    fun TextStyle.title() = copy(fontFamily = KFont.Title)
    return Typography(
        displayLarge = base.displayLarge.title(),
        displayMedium = base.displayMedium.title(),
        displaySmall = base.displaySmall.title(),
        headlineLarge = base.headlineLarge.title(),
        headlineMedium = base.headlineMedium.title(),
        headlineSmall = base.headlineSmall.title(),
        titleLarge = base.titleLarge.title(),
        titleMedium = base.titleMedium.body(),
        titleSmall = base.titleSmall.body(),
        bodyLarge = base.bodyLarge.body(),
        bodyMedium = base.bodyMedium.body(),
        bodySmall = base.bodySmall.body(),
        labelLarge = base.labelLarge.copy(fontFamily = KFont.Button),
        labelMedium = base.labelMedium.body(),
        labelSmall = base.labelSmall.body(),
    )
}

@Composable
fun KuskaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = K.Green,
            onPrimary = K.White,
            secondary = K.Celeste,
            onSecondary = K.White,
            tertiary = K.Oro,
            onTertiary = K.Ink,
            error = K.Rojo,
            onError = K.White,
            background = K.Bg,
            onBackground = K.Ink,
            surface = K.White,
            onSurface = K.Ink,
        ),
        typography = kuskaTypography(),
        content = content,
    )
}
