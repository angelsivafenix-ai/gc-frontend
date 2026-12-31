package app.gcfrontend

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Paleta original inspirada no GameCube — roxo índigo clássico.
 * Este é o ponto de partida do SEU design system (Fase 4):
 * cores, tipografia e formas moram aqui.
 */
object GcColors {
    val Purple = Color(0xFF7E57C2)       // roxo GameCube
    val PurpleDeep = Color(0xFF4A2E8B)   // roxo profundo (gradientes/destaques)
    val Indigo = Color(0xFF5C6BC0)       // índigo secundário
    val Accent = Color(0xFFB39DDB)       // lilás para textos de destaque
    val Background = Color(0xFF12101A)   // quase-preto azulado
    val Surface = Color(0xFF1C1826)      // cards/painéis
    val OnSurface = Color(0xFFECE7F5)    // texto principal
    val OnSurfaceDim = Color(0xFF9E96B3) // texto secundário
}

private val GcColorScheme = darkColorScheme(
    primary = GcColors.Purple,
    onPrimary = Color.White,
    secondary = GcColors.Indigo,
    onSecondary = Color.White,
    tertiary = GcColors.Accent,
    background = GcColors.Background,
    onBackground = GcColors.OnSurface,
    surface = GcColors.Surface,
    onSurface = GcColors.OnSurface,
    surfaceVariant = GcColors.Surface,
    onSurfaceVariant = GcColors.OnSurfaceDim,
)

@Composable
fun GcTheme(content: @Composable () -> Unit) {
    // Tema escuro sempre — vibe de console portátil 🎮
    MaterialTheme(colorScheme = GcColorScheme, content = content)
}