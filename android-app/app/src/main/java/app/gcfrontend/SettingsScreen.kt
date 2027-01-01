package app.gcfrontend

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.dolphinemu.dolphinemu.BuildConfig
import java.io.File

/**
 * ⚙️ Tela de configurações — 100% camada original (Compose).
 * Música (volume/faixa), update manual, storage e about/créditos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    musicOn: Boolean,
    onToggleMusic: (Boolean) -> Unit,
    onCheckUpdates: suspend () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var volume by remember { mutableStateOf(MusicManager.volume(context)) }
    var trackIdx by remember { mutableStateOf(MusicManager.trackIndex(context)) }
    var checking by remember { mutableStateOf(false) }
    var storageInfo by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        storageInfo = withContext(Dispatchers.IO) {
            val gc = File(context.filesDir, "GC")
            val files = gc.listFiles { f -> f.isFile } ?: emptyArray()
            val gb = files.sumOf { it.length() } / (1024.0 * 1024.0 * 1024.0)
            "%d jogo(s) — %.2f GB".format(files.size, gb)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configurações", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Text("←", fontSize = 22.sp) }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            // 🎵 Música
            SectionTitle("🎵 Música")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Trilha de fundo", modifier = Modifier.weight(1f))
                Switch(checked = musicOn, onCheckedChange = onToggleMusic)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Volume: ${(volume * 100).toInt()}%",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = volume,
                onValueChange = {
                    volume = it
                    MusicManager.setVolume(context, it)
                },
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Faixa atual", fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(MusicManager.trackName(trackIdx), fontWeight = FontWeight.Medium)
                }
                TextButton(onClick = {
                    trackIdx = MusicManager.cycleTrack(context)
                }) {
                    Text("Trocar")
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            // 🔄 Atualizações
            SectionTitle("🔄 Atualizações")
            Button(
                onClick = {
                    scope.launch {
                        checking = true
                        onCheckUpdates()
                        checking = false
                    }
                },
                enabled = !checking,
            ) {
                Text(if (checking) "Verificando…" else "Verificar atualizações (GitHub)")
            }

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            // 📦 Armazenamento
            SectionTitle("📦 Armazenamento")
            Text(
                storageInfo ?: "Calculando…",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "As cópias dos jogos ficam no armazenamento privado do app. " +
                    "Toque longo num jogo da biblioteca o exclui.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp))

            // ℹ️ Sobre
            SectionTitle("ℹ️ Sobre")
            AboutLine("GC Frontend v${BuildConfig.VERSION_NAME}")
            AboutLine("Frontend original para emulação de GameCube no Android.")
            AboutLine("Baseado no core do Dolphin Emulator — GPL-2.0-or-later.")
            AboutLine("Equipe Dolphin: dolphin-emu.org")
            AboutLine("Trilhas \"Cube Dreams\" e \"Meia-noite\": sintetizadas " +
                "para este projeto (domínio público).")
            AboutLine("Código: github.com/angelsivafenix-ai/gc-frontend")
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(
        t,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = GcColors.Accent,
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun AboutLine(t: String) {
    Text(t, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(4.dp))
}