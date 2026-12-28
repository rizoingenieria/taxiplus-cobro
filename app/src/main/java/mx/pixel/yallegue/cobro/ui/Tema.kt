package mx.pixel.yallegue.cobro.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import mx.pixel.yallegue.cobro.BuildConfig
import mx.pixel.yallegue.cobro.R
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

// Colores con contraste alto: la app se usa en la calle, con sol.
object C {
    val marca = Color(android.graphics.Color.parseColor(BuildConfig.BRAND_COLOR))
    val fondo = Color(0xFFF4F6F3)
    val hoja = Color(0xFFFFFFFF)
    val tinta = Color(0xFF16242F)
    val suave = Color(0xFF4B5B66)
    val renglon = Color(0xFFC3D4C6)
    val bien = Color(0xFF1E6B4A)
    val bienFondo = Color(0xFFDCEBE0)
    val mal = Color(0xFFB8323F)
    val malFondo = Color(0xFFF6DFE1)
    val ambar = Color(0xFF8B5A10)
    val ambarFondo = Color(0xFFF6EAD6)
}

val Letra = FontFamily(
    Font(R.font.plus_jakarta_sans_400, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_600, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_700, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_800, FontWeight.ExtraBold),
)
val Mono = FontFamily(Font(R.font.jetbrains_mono_700, FontWeight.Bold))

@Composable
fun Tema(contenido: @Composable () -> Unit) {
    // Sin color en los estilos: el texto toma el del contenedor (blanco en los
    // botones de tinta, tinta en lo demás).
    val base = TextStyle(fontFamily = Letra)
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.tinta, onPrimary = Color.White, background = C.fondo, surface = C.hoja,
            onSurface = C.tinta, onBackground = C.tinta, error = C.mal,
        ),
        typography = Typography(
            bodyLarge = base.copy(fontSize = 18.sp),
            bodyMedium = base.copy(fontSize = 16.sp),
            titleLarge = base.copy(fontSize = 24.sp, fontWeight = FontWeight.ExtraBold),
            labelLarge = base.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides C.tinta, content = contenido)
    }
}

private val mx = Locale("es", "MX")
private val moneda = NumberFormat.getCurrencyInstance(mx).apply { currency = java.util.Currency.getInstance("MXN") }

fun pesos(x: Double): String = moneda.format(x).replace("MX", "")

private val meses = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

private val dias = listOf("lun", "mar", "mié", "jue", "vie", "sáb", "dom")

/** «sáb 19 – vie 25 dic», «sáb 27 dic – vie 2 ene». */
fun periodoTexto(desde: String, hasta: String, conDia: Boolean = true): String = try {
    val a = LocalDate.parse(desde)
    val b = LocalDate.parse(hasta)
    fun dia(d: LocalDate) = if (conDia) "${dias[d.dayOfWeek.value - 1]} ${d.dayOfMonth}" else "${d.dayOfMonth}"
    when {
        a == b -> "${dia(a)} ${meses[a.monthValue - 1]} ${a.year}"
        a.year != b.year -> "${dia(a)} ${meses[a.monthValue - 1]} ${a.year} – ${dia(b)} ${meses[b.monthValue - 1]} ${b.year}"
        a.month == b.month -> "${dia(a)} – ${dia(b)} ${meses[b.monthValue - 1]}"
        else -> "${dia(a)} ${meses[a.monthValue - 1]} – ${dia(b)} ${meses[b.monthValue - 1]}"
    }
} catch (_: Exception) {
    "$desde – $hasta"
}

fun cuenta(n: Int, uno: String, varios: String) = if (n == 1) "1 $uno" else "$n $varios"
