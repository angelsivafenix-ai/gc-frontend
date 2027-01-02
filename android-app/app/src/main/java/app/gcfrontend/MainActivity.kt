package app.gcfrontend

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.interaction.collectIsPressedAsState
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.dolphinemu.dolphinemu.BuildConfig
import org.dolphinemu.dolphinemu.activities.EmulationActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import java.io.File

/**
 * GC Frontend — alpha 0.2 (Fase 3, Slice 1)
 *
 * UI original em Compose + camada de emulação do Dolphin portada.
 * Clicar num jogo DA pra emulação real: EmulationActivity + extra
 * "SelectedGames" (caminho absoluto do arquivo).
 *
 * Fluxo do jogo: seletor SAF → copia pro filesDir/GC/ (caminho real
 * legível pelo core) → clique → boot.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GcTheme {
                MainScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Voltou pro app (ex: voltou do jogo): retoma a trilha se ligada
        MusicManager.start(this)
    }

    override fun onDestroy() {
        MusicManager.stop()
        super.onDestroy()
    }
}

data class GameEntry(
    val name: String,
    val path: String?,   // null enquanto copia
    val copying: Boolean = false,
    val coverPath: String? = null,  // <base>.cover.png/.jpg ao lado do jogo
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val games = remember { mutableStateListOf<GameEntry>() }
    val snackbar = remember { SnackbarHostState() }
    var isLoading by remember { mutableStateOf(true) }
    var visibleCount by remember { mutableStateOf(0) }

    // Biblioteca persistente: escaneia filesDir/GC/ ao abrir —
    // jogos já copiados reaparecem sozinhos (disco = fonte da verdade)
    // Ordenação: mais recentes primeiro, depois alfabético
    LaunchedEffect(Unit) {
        delay(300) // Pequeno delay para mostrar loading
        withContext(Dispatchers.IO) {
            val gcDir = File(context.filesDir, "GC")
            val files = gcDir.listFiles { f -> f.isFile }
                ?.sortedWith(
                    compareByDescending<File> { lastPlayed(context, it.name) }
                        .thenBy { it.name.lowercase(Locale.getDefault()) }
                ) ?: emptyList()
            
            games.addAll(files.map { f -> GameEntry(f.name, f.absolutePath, coverPath = findCover(f)) })
        }
        isLoading = false
        // Animação de entrada: mostrar cards um por um
        for (i in games.indices) {
            delay(50)
            visibleCount = i + 1
        }
    }

    var pendingDelete by remember { mutableStateOf<GameEntry?>(null) }
    val dateFormat = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    // Seleção MÚLTIPLA: 1º arquivo = jogo; demais .png/.jpg = capas
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val gameUri = uris[0]
                val coverUris = uris.drop(1).filter {
                    it.toString().endsWith(".png", true) ||
                        it.toString().endsWith(".jpg", true) ||
                        it.toString().endsWith(".jpeg", true)
                }
                // Nome amigável via SAF
                val displayName = context.contentResolver.query(gameUri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                } ?: gameUri.lastPathSegment?.substringAfterLast('/') ?: "jogo.gc"

                val safeName = displayName.replace(Regex("[/\\\\:*?\"<>|]"), "_")
                val gcDir = File(context.filesDir, "GC")
                gcDir.mkdirs()  // garante que a pasta existe antes do outputStream()
                val target = File(gcDir, safeName)
                val entryIndex = games.size
                games.add(GameEntry(safeName, null, copying = true))

                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(gameUri)?.use { input ->
                            target.outputStream().use { output ->
                                input.copyTo(output, 1 shl 20) // buffer 1MB
                            }
                        } ?: error("Não foi possível abrir o arquivo")

                        // Capas: convenção do Dolphin — <base>.cover.png/.jpg
                        val base = safeName.substringBeforeLast('.')
                        for (uri in coverUris) {
                            val isJpg = uri.toString().endsWith(".jpg", true) ||
                                uri.toString().endsWith(".jpeg", true)
                            val cover = File(gcDir, "$base.cover.${if (isJpg) "jpg" else "png"}")
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                cover.outputStream().use { output ->
                                    input.copyTo(output, 1 shl 20)
                                }
                            }
                        }
                    }
                    games[entryIndex] = GameEntry(
                        safeName, target.absolutePath,
                        coverPath = findCover(target),
                    )
                    snackbar.showSnackbar("✓ \"$safeName\" pronto pra jogar!")
                } catch (e: Exception) {
                    target.delete()
                    games.removeAt(entryIndex)
                    snackbar.showSnackbar("Erro ao copiar: ${e.message}")
                }
            }
        }
    }

    var musicOn by remember { mutableStateOf(MusicManager.isEnabled(context)) }

    // Liga a trilha original ao entrar (se habilitada)
    LaunchedEffect(Unit) {
        MusicManager.start(context)
    }

    // ── Auto-update via GitHub Releases ─────────────────────────────
    var pendingRelease by remember { mutableStateOf<GitHubUpdate.Release?>(null) }
    var updateDismissed by remember { mutableStateOf(false) }
    var downloadPct by remember { mutableStateOf<Int?>(null) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(Unit) {
        val r = GitHubUpdate.latestRelease()
        if (r != null && GitHubUpdate.isNewer(r.tag)) {
            pendingRelease = r
        }
    }

    var showSettings by remember { mutableStateOf(false) }

    // ⚙️ Tela de configurações — composição própria (early return mantém
    // os estados da biblioteca acima intactos entre navegações)
    if (showSettings) {
        SettingsScreen(
            onBack = { showSettings = false },
            musicOn = musicOn,
            onToggleMusic = { on ->
                musicOn = on
                MusicManager.setEnabled(context, on)
            },
            onCheckUpdates = {
                val r = GitHubUpdate.latestRelease()
                when {
                    r == null -> snackbar.showSnackbar("Sem internet ou GitHub indisponível")
                    GitHubUpdate.isNewer(r.tag) -> {
                        pendingRelease = r
                        snackbar.showSnackbar("🆕 ${r.tag} disponível! Veja o banner na biblioteca.")
                    }
                    else -> snackbar.showSnackbar("Você está em dia ✓ v${BuildConfig.VERSION_NAME}")
                }
            },
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("GC Frontend", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Configurações")
                    }
                    // 🎵 Trilhas originais — toque: liga/desliga; segure: troca de faixa
                    Box(
                        modifier = Modifier
                            .combinedClickable(
                                onClick = {
                                    musicOn = !musicOn
                                    MusicManager.setEnabled(context, musicOn)
                                },
                                onLongClick = {
                                    val idx = MusicManager.cycleTrack(context)
                                    scope.launch {
                                        snackbar.showSnackbar("🎵 ${MusicManager.trackName(idx)}")
                                    }
                                },
                            )
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (musicOn) Icons.Filled.MusicNote else Icons.Filled.MusicOff,
                            contentDescription = if (musicOn) "Música ligada" else "Música desligada"
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { picker.launch(arrayOf("*/*")) },
                icon = { Icon(Icons.Filled.Add, contentDescription = "Adicionar") },
            ) {
                Text("Adicionar jogo")
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp),
        ) {
            Text(
                "Biblioteca",
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = GcColors.Accent,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "v${BuildConfig.VERSION_NAME} — core do Dolphin plugado via JNI 🚀",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))

            // 🆕 Banner de update — só aparece se o GitHub tiver versão mais nova
            val release = pendingRelease
            if (release != null && !updateDismissed) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("🆕 Atualização disponível: ${release.tag}", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        val pct = downloadPct
                        val file = downloadedFile
                        when {
                            file != null -> {
                                Text(
                                    "Download completo — toque para instalar",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = { GitHubUpdate.installApk(context, file) }) {
                                    Text("📦 Instalar")
                                }
                            }
                            pct != null -> {
                                Text(
                                    "Baixando… $pct%",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { pct / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            else -> {
                                Text(
                                    "A versão ${release.tag} está no GitHub.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        scope.launch {
                                            val f = GitHubUpdate.downloadApk(release, context) { p ->
                                                scope.launch { downloadPct = p }  // callback vem da IO thread
                                            }
                                            if (f != null) downloadedFile = f else downloadPct = null
                                        }
                                    }) {
                                        Text("⬇️ Baixar")
                                    }
                                    TextButton(onClick = { updateDismissed = true }) {
                                        Text("Depois")
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // Loading state elegante
            if (isLoading) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Filled.SportsEsports,
                            contentDescription = "Carregando",
                            modifier = Modifier.size(48.dp),
                            tint = GcColors.Accent
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Carregando biblioteca…",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (games.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Nenhum jogo ainda", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Toque em \"+ Adicionar jogo\" e escolha um .iso/.gcz da " +
                                "GameCube (o Twilight Princess da pasta vvv, por exemplo).\n" +
                                "🎨 Dica: selecione o jogo + a capa (.png/.jpg) juntos!\n\n" +
                                "O jogo será copiado pro armazenamento do app e — ao clicar — " +
                                "abre NA EMULAÇÃO REAL (core Dolphin + JNI).\n\n" +
                                "💡 Toque segurado exclui o jogo; segurar o 🎵 troca a trilha.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                games.forEachIndexed { index, game ->
                    AnimatedVisibility(
                        visible = index < visibleCount,
                        enter = fadeIn(animationSpec = tween(300)) + 
                                slideInVertically(
                                    animationSpec = tween(300),
                                    initialOffsetY = { it / 4 }
                                )
                    ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .combinedClickable(
                                onClick = {
                                    if (game.path != null && (context as? ComponentActivity != null)) {
                                        MusicManager.stop()  // silencia a trilha pro jogo
                                        markPlayed(context, game.name)
                                        games.remove(game)
                                        games.add(0, game)  // mais recente pro topo
                                        val intent = Intent(context, EmulationActivity::class.java)
                                        intent.putExtra(
                                            EmulationActivity.EXTRA_SELECTED_GAMES,
                                            arrayOf(game.path),
                                        )
                                        context.startActivity(intent)
                                    } else if (game.copying) {
                                        scope.launch { snackbar.showSnackbar("Ainda copiando… ⏳") }
                                    }
                                },
                                onLongClick = { pendingDelete = game },
                            ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column {
                            // Capa procedural: gradiente determinístico pelo nome
                            // + iniciais grandes — visual de "loja de jogos"
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(88.dp)
                                    .background(Brush.linearGradient(coverColors(game.name))),
                                contentAlignment = Alignment.Center,
                            ) {
                                val cover = game.coverPath
                                if (cover != null) {
                                    // Capa real (arquivo <base>.cover.png/.jpg)
                                    AsyncImage(
                                        model = File(cover),
                                        contentDescription = game.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    // Fallback procedural: gradiente + iniciais
                                    Text(
                                        game.name.filter { it.isLetterOrDigit() }.take(2).uppercase(),
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White.copy(alpha = 0.92f),
                                    )
                                }
                            }
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text(game.name, fontWeight = FontWeight.Medium)
                                val lp = lastPlayed(context, game.name)
                                Text(
                                    if (game.copying) "copiando pro app…"
                                    else if (lp == 0L) "GameCube • nunca jogado"
                                    else "GameCube • jogado ${dateFormat.format(Date(lp))} • ${plays(context, game.name)}x",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (game.copying) {
                                LinearProgressIndicator(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                    } // fecha AnimatedVisibility
                }
            }

            Spacer(Modifier.weight(1f))
            Text(
                "UI original • música própria • auto-update GitHub",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }

    // 🗑️ Confirmação de exclusão (toque longo no jogo)
    pendingDelete?.let { game ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Excluir jogo?") },
            text = {
                Text(
                    "\"${game.name}\" será removido do app.\n" +
                        "O arquivo original no seu celular não será afetado."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    game.path?.let { File(it).delete() }
                    games.removeAll { it.name == game.name && it.path == game.path }
                    pendingDelete = null
                    scope.launch { snackbar.showSnackbar("Jogo excluído 🗑️") }
                }) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") }
            },
        )
    }
}

// Paletas de capa no estilo GameCube (roxo/índigo + contrastes)
private val coverPalettes = listOf(
    listOf(Color(0xFF7E57C2), Color(0xFF311B92)),
    listOf(Color(0xFF5C6BC0), Color(0xFF1A237E)),
    listOf(Color(0xFF26A69A), Color(0xFF00695C)),
    listOf(Color(0xFFAB47BC), Color(0xFF4A148C)),
    listOf(Color(0xFF42A5F5), Color(0xFF0D47A1)),
    listOf(Color(0xFFEC407A), Color(0xFF880E4F)),
)

/** Cor de capa determinística: mesmo jogo → mesmas cores, sempre. */
private fun coverColors(name: String): List<Color> =
    coverPalettes[abs(name.hashCode()) % coverPalettes.size]

// ── Stats da biblioteca ("última vez jogado") ───────────────────────
private fun libPrefs(context: Context) =
    context.getSharedPreferences("gcfrontend", Context.MODE_PRIVATE)

private fun lastPlayed(context: Context, name: String): Long =
    libPrefs(context).getLong("last_played_$name", 0L)

private fun markPlayed(context: Context, name: String) {
    libPrefs(context).edit()
        .putLong("last_played_$name", System.currentTimeMillis())
        .putInt("plays_$name", plays(context, name) + 1)
        .apply()
}

private fun plays(context: Context, name: String): Int =
    libPrefs(context).getInt("plays_$name", 0)

/** Convenção do Dolphin: <base>.cover.png/.jpg ao lado do arquivo do jogo. */
private fun findCover(gameFile: File): String? {
    val base = gameFile.name.substringBeforeLast('.')
    val dir = gameFile.parentFile ?: return null
    for (ext in listOf("cover.png", "cover.jpg")) {
        val candidate = File(dir, "$base.$ext")
        if (candidate.exists()) return candidate.absolutePath
    }
    return null
}