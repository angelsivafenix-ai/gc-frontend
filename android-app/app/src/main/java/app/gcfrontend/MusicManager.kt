package app.gcfrontend

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import org.dolphinemu.dolphinemu.R

/**
 * Toca a trilha original "Cube Dreams" (sintetizada por nós — ver
 * ~/gc-frontend/tools/synth_menu_music.py) em loop nos menus do app.
 *
 * Preferência "music_on" persistida via SharedPreferences (default: LIGADO).
 * Alpha: MediaPlayer simples — suficiente pra um loop de 32s.
 */
object MusicManager {

    private var player: MediaPlayer? = null

    /** Trilhas originais (res/raw) — segurar 🎵 no app troca entre elas. */
    private val tracks = listOf(R.raw.menu_theme, R.raw.menu_theme2)

    fun trackName(index: Int): String =
        if (index == 0) "Cube Dreams" else "Meia-noite"

    fun trackIndex(context: Context): Int =
        prefs(context).getInt("track_index", 0).coerceIn(0, tracks.lastIndex)

    /** Troca pra próxima trilha (mantém tocando se tava ligada). */
    fun cycleTrack(context: Context): Int {
        val next = (trackIndex(context) + 1) % tracks.size
        prefs(context).edit().putInt("track_index", next).apply()
        stop()
        if (isEnabled(context)) start(context)
        return next
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences("gcfrontend", Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean("music_on", true)

    fun volume(context: Context): Float =
        prefs(context).getFloat("music_volume", 0.5f)

    fun setVolume(context: Context, v: Float) {
        val clamped = v.coerceIn(0f, 1f)
        prefs(context).edit().putFloat("music_volume", clamped).apply()
        player?.setVolume(clamped, clamped)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("music_on", enabled).apply()
        if (enabled) start(context) else stop()
    }

    fun start(context: Context) {
        if (player != null || !isEnabled(context)) return
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                val resId = tracks[trackIndex(context)]
                val uri = Uri.parse("android.resource://${context.packageName}/$resId")
                setDataSource(context, uri)
                isLooping = true
                val vol = volume(context)
                setVolume(vol, vol)
                prepare()
                start()
            }
        } catch (e: Exception) {
            // Trilha é luxo, não é crítico: falha silenciosa
            player?.release()
            player = null
        }
    }

    fun stop() {
        player?.let {
            try {
                if (it.isPlaying) it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }
        player = null
    }
}