package app.gcfrontend

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.dolphinemu.dolphinemu.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Auto-update via GitHub Releases:
 * 1. consulta a API pública (releases/latest) do repositório
 * 2. compara a tag com a versão atual (BuildConfig.VERSION_NAME)
 * 3. baixa o APK asset pra filesDir/updates/ (com progresso)
 * 4. abre o instalador do sistema via FileProvider próprio
 *    (authority .gcupdates — não interfere no FileProvider do Dolphin)
 *
 * Falhas são SILENCIOSAS: offline/API fora do ar = app segue normal.
 */
object GitHubUpdate {

    private const val TAG = "GCUpdate"

    // Usa a LISTA de releases (não /latest!): o endpoint /latest ignora
    // pre-releases e tem cache travado de 404 no GitHub — a lista é
    // ordenada da mais nova pra mais antiga e inclui tudo.
    private const val REPO_API =
        "https://api.github.com/repos/angelsivafenix-ai/gc-frontend/releases?per_page=5"

    data class Release(val tag: String, val apkUrl: String, val sizeBytes: Long)

    /** Latest release com asset .apk, ou null (offline/erro/sem asset). */
    suspend fun latestRelease(): Release? = withContext(Dispatchers.IO) {
        try {
            Log.i(TAG, "Verificando atualizações...")
            val conn = (URL(REPO_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "GC-Frontend/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode != 200) {
                Log.w(TAG, "API respondeu ${conn.responseCode}")
                return@withContext null
            }
            val json = conn.inputStream.bufferedReader().use { it.readText() }
            Log.d(TAG, "Resposta da API: ${json.take(200)}...")
            val releases = Json.parseToJsonElement(json).jsonArray
            Log.i(TAG, "Releases encontradas: ${releases.size}")
            // Array vem ordenado (mais nova primeiro); pega a 1ª sem draft
            // que tenha um asset .apk
            for (element in releases) {
                val obj = element.jsonObject
                if (obj["draft"]?.jsonPrimitive?.content?.toBoolean() == true) {
                    Log.d(TAG, "Pulando draft release")
                    continue
                }
                val tag = obj["tag_name"]?.jsonPrimitive?.content ?: continue
                Log.d(TAG, "Verificando release: $tag")
                val assets = obj["assets"]?.jsonArray ?: continue
                Log.d(TAG, "Assets na release $tag: ${assets.size}")
                for (asset in assets) {
                    val a = asset.jsonObject
                    val name = a["name"]?.jsonPrimitive?.content ?: continue
                    Log.d(TAG, "Asset encontrado: $name")
                    if (name.endsWith(".apk")) {
                        val url = a["browser_download_url"]?.jsonPrimitive?.content ?: continue
                        val size = a["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                        Log.i(TAG, "✅ Última release: $tag (${size} bytes)")
                        Log.i(TAG, "URL: $url")
                        return@withContext Release(tag, url, size)
                    }
                }
            }
            Log.w(TAG, "Nenhuma release com APK encontrada")
            null
        } catch (e: Exception) {
            Log.e(TAG, "❌ Checagem falhou: ${e.message}", e)
            null
        }
    }

    /** Compara tag remota ("v0.7-alpha") com a versão local ("0.7-alpha"). */
    fun isNewer(remoteTag: String, localVersion: String = BuildConfig.VERSION_NAME): Boolean {
        // Extrai números principais: "v1.0a.2-alpha" -> "1.0a.2" -> [1, 0, 2]
        val r = remoteTag.removePrefix("v")
            .substringBefore('-')
            .split(".")
            .map { part ->
                // Pega só os números no início de cada parte: "0a" -> 0, "2" -> 2
                part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
            }
        
        val l = localVersion.substringBefore('-')
            .split(".")
            .map { part ->
                part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
            }
        
        Log.d(TAG, "Comparando versões:")
        Log.d(TAG, "  Remote ($remoteTag): $r")
        Log.d(TAG, "  Local ($localVersion): $l")
        
        for (i in 0 until maxOf(r.size, l.size)) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            Log.d(TAG, "  Posição $i: remote=$rv, local=$lv")
            if (rv != lv) {
                val result = rv > lv
                Log.i(TAG, "  Resultado: $result ($rv ${if (result) ">" else "<="} $lv)")
                return result
            }
        }
        
        Log.i(TAG, "  Resultado: false (versões iguais)")
        return false
    }

    /** Baixa o APK pro filesDir/updates/. onProgress(0..100). Null = falhou. */
    suspend fun downloadApk(
        release: Release,
        context: Context,
        onProgress: (Int) -> Unit,
    ): File? = withContext(Dispatchers.IO) {
        try {
            val dest = File(File(context.filesDir, "updates"), "gc-update-${release.tag}.apk")
            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 60_000
            }
            conn.connect()
            val total = conn.contentLengthLong.coerceAtLeast(1)
            dest.parentFile?.mkdirs()
            conn.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var totalRead = 0L
                    var lastPct = -1
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        totalRead += read
                        val pct = (totalRead * 100 / total).toInt()
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
            }
            Log.i(TAG, "Download completo: ${dest.length()} bytes")
            dest
        } catch (e: Exception) {
            Log.w(TAG, "Download falhou: ${e.message}")
            null
        }
    }

    /** Abre o instalador do sistema (o toque final em "Instalar" é do usuário). */
    fun installApk(context: Context, apk: File) {
        try {
            val uri = FileProvider.getUriForFile(
                context, "${context.packageName}.gcupdates", apk
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao abrir instalador", e)
        }
    }
}