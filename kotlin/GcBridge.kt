// ============================================================================
// GcBridge.kt — Lado Kotlin da ponte JNI (Fase 3 do plano)
//
// Este arquivo espelha 1:1 o gc_bridge.h. É um guia — não compila sozinho
// porque falta o .so (gc_bridge.cpp compilado vira libgcbridge.so no build).
//
// Como funciona o JNI:
//   1. Kotlin declara `external fun` (função sem corpo, existe no C++)
//   2. `System.loadLibrary("gcbridge")` carrega sua libgcbridge.so
//   3. O Runtime liga cada `external` ao símbolo C++ correspondente
//      (nmangle: Java_seu包_GcBridge_função → JNI naming)
// ============================================================================

package seunome.gcemu  // ← troque pelo seu package real

/**
 * Fachada única pro core do emulador.
 *
 * THREADING (regra de ouro):
 *  - init/loadGame/runFrame/readAudio: chame do seu GLThread/AudioThread,
 *    NUNCA da main thread (se travar 5s, o Android mata o app = ANR).
 *  - Botões/sticks: podem vir da main thread (events) — o C++ tem mutex.
 */
object GcBridge {

    // ------------------------------------------------------------------
    // Carregamento da native library
    // ------------------------------------------------------------------
    // Ordem: 1) sua lib (gc_bridge + core Dolphin linkado) e 2) deps do sistema.
    // O Dolphin oficial carrega "dolphin" — você pode carregar tudo num .so só.

    init {
        System.loadLibrary("c++_shared")   // STL do NDK (vc estático já embute, mas por garantia)
        System.loadLibrary("EGL")          // surface do SurfaceView
        System.loadLibrary("GLESv3")       // OpenGL ES 3
        System.loadLibrary("android")      // AAudio/Oboe native
        System.loadLibrary("gcbridge")     // SUA lib: gc_bridge.cpp + core do Dolphin
    }

    // ------------------------------------------------------------------
    // External functions — espelho exato do gc_bridge.h
    // ------------------------------------------------------------------

    @JvmStatic external fun init(userDir: String): Int
    @JvmStatic external fun shutdown()

    @JvmStatic external fun loadGame(path: String): Int
    @JvmStatic external fun stop()
    @JvmStatic external fun pause()
    @JvmStatic external fun resume()

    /**
     * A "surface" é um Long: punteiro EGLSurface (jlong no C).
     * Na prática, você passa o Surface do SurfaceView como jobject e o C++
     * converte em EGLSurface via ANativeWindow — simplifique assim:
     */
    @JvmStatic external fun runFrame(surface: Any?): Boolean

    @JvmStatic external fun readAudio(outBuffer: ShortArray, maxSamples: Int): Int

    @JvmStatic external fun setButton(button: Int, press: Boolean)
    @JvmStatic external fun setStick(stick: Int, x: Short, y: Short)
    @JvmStatic external fun setTrigger(trigger: Int, value: Short)

    @JvmStatic external fun saveState(slot: Int): Int
    @JvmStatic external fun loadState(slot: Int): Int
    @JvmStatic external fun hasState(slot: Int): Boolean

    @JvmStatic external fun gameTitle(): String
    @JvmStatic external fun lastErrorMessage(): String
    @JvmStatic external fun isRunning(): Boolean

    // ------------------------------------------------------------------
    // Constantes (espelham o enum GcButton do C)
    // ------------------------------------------------------------------
    object Button {
        const val A = 0; const val B = 1; const val X = 2; const val Y = 3
        const val START = 4
        const val DPAD_UP = 5; const val DPAD_DOWN = 6
        const val DPAD_LEFT = 7; const val DPAD_RIGHT = 8
        const val L = 9; const val R = 10; const val Z = 11
    }

    object Stick {
        const val MAIN = 0
        const val C = 1
    }
}

// ============================================================================
// ESQUELETO DE USO — como seu Activity/Compose vai orquestrar tudo
// ============================================================================

/*
import android.app.Activity
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView

class EmulationActivity : Activity(), SurfaceHolder.Callback {

    private lateinit var surfaceView: SurfaceView
    private var renderThread: RenderThread? = null
    private var audioThread: AudioThread? = null   // Oboe/AAudio

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Init do core (pasta de user data do app)
        val code = GcBridge.init(filesDir.absolutePath)
        check(code == 0) { "Falha init: ${GcBridge.lastErrorMessage()}" }

        // 2. SurfaceView = tela do jogo (fullscreen, landscape)
        surfaceView = SurfaceView(this).apply {
            holder.addCallback(this@EmulationActivity)
            holder.setKeepScreenOn(true)
        }
        setContentView(surfaceView)

        // 3. Carregar o jogo (vindo da sua biblioteca de jogos — Fase 4)
        val gamePath = intent.getStringExtra("game_path") ?: run { finish(); return }
        if (GcBridge.loadGame(gamePath) != 0) {
            // mostra erro no seu UI e volta pro menu
            toast("Erro: ${GcBridge.lastErrorMessage()}")
            finish()
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        // 4. Liga os threads de render e áudio
        renderThread = RenderThread(holder.surface).also { it.start() }
        audioThread = AudioThread().also { it.start() }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        renderThread?.let { it.requestStop(); it.join() }
        audioThread?.let { it.requestStop(); it.join() }
    }

    override fun onPause() {
        super.onPause()
        GcBridge.pause()   // app em background → pausa emulação (battery!)
    }

    override fun onResume() {
        super.onResume()
        GcBridge.resume()
    }

    override fun onDestroy() {
        super.onDestroy()
        GcBridge.shutdown()
    }
}

// Thread de render: 60fps, chama runFrame com a surface do SurfaceView
class RenderThread(private val surface: Surface) : Thread("GcRender") {
    @Volatile private var running = true
    fun requestStop() { running = false }

    override fun run() {
        while (running && GcBridge.isRunning()) {
            val t0 = System.nanoTime()
            GcBridge.runFrame(surface)
            // Throttle pra ~60fps (o core tenta seguir, mas garanta aqui)
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000
            if (elapsedMs < 16) Thread.sleep(16 - elapsedMs)
        }
    }
}

// Thread de áudio: Oboe/AAaudio drena gc_read_audio() num callback de baixa latência
// (Fase 3 detalha: AAudioStreamBuilder → callback → ring buffer → core)

// Input: no onTouchEvent / dispatchKeyEvent do Activity:
//   GcBridge.setButton(GcBridge.Button.A, true)   // touch down
//   GcBridge.setButton(GcBridge.Button.A, false)  // touch up
// Gamepad Bluetooth: InputManager/Joystick API → mesmos setButton/setStick
*/