// ============================================================================
// gc_bridge.cpp — Esqueleto da implementação da ponte JNI
// Fase 3 do plano. Este arquivo NÃO compila ainda (é um guia de implementação).
//
// Cada função mostra ONDE no código do Dolphin ela se apoia.
// Referências reais (verificadas no repo em ~/dolphin):
//   - Source/Android/jni/MainAndroid.cpp  → como o app oficial faz tudo isso
//   - Source/Core/BootManager.h           → BootManager::BootCore()
//   - Source/Core/Boot/Boot.h             → BootParameters (Disc, ELF, etc.)
//   - Source/Core/CoreSystem.h            → Core::System::GetInstance()
//   - Source/Core/VideoCommon/            → VideoBackendBase (render EGL/GLES)
//   - Source/Core/AudioCommon/            → AudioStretcher (som)
//   - Source/Core/Core/State.cpp          → SaveState/LoadState
//
// IMPORTANTE (lei do projeto Dolphin, ver AGENTS.md do repo):
//   - Este código é do SEU app (frontend original), não do Dolphin.
//   - Você NÃO altera comportamento de console emulado — só invoca a API pública.
//   - Se um dia contribute de volta pro Dolphin: PRs de IA não são aceitos,
//     e todo PR precisa de 🤖 no título. (Você não vai contribuir — tá bem.)
// ============================================================================

#include "gc_bridge.h"

// --- Inclues do core do Dolphin (ajuste os paths pro seu build) ---
// #include "Core/BootManager.h"
// #include "Core/Boot/Boot.h"
// #include "Core/CoreSystem.h"
// #include "Core/Host.h"
// #include "Core/HW/SystemTimers.h"
// #include "VideoCommon/VideoBackendBase.h"
// #include "AudioCommon/AudioStretcher.h"
// #include "Core/CoreTiming.h"

#include <string>
#include <mutex>

// ----------------------------------------------------------------------------
// Estado global da ponte (proteja com mutex: Kotlin chama de threads diferentes)
// ----------------------------------------------------------------------------
namespace {

std::mutex g_bridge_mutex;
bool g_initialized = false;
bool g_running = false;
bool g_paused = false;
std::string g_last_error;
std::string g_game_title;

void SetError(const std::string& msg) {
    g_last_error = msg;
}

}  // namespace

// ----------------------------------------------------------------------------
// CICLO DE VIDA
// ----------------------------------------------------------------------------

int gc_init(const char* user_dir) {
    std::lock_guard<std::mutex> lock(g_bridge_mutex);
    if (g_initialized) return 0;

    // TODO (Fase 3):
    // 1. DirectoryInitialization::Initialize(user_dir)
    //    → cria pasta de user/config, Settings(), etc.
    //    Referência: MainAndroid.cpp → DirectoryInitialization JNI
    //
    // 2. Inicializar o core:
    //    Core::System::GetInstance() é um singleton — o BootCore cria internamente.
    //
    // 3. Registrar o "Host" (seu frontend finge ser o Host do Dolphin):
    //    O core chama Host_GetTitle(), Host_CreateWindow(), etc.
    //    Você implementa um Host minimamente que redireciona pro seu UI.
    //    Referência: Source/Core/Core/Host.h
    //
    // 4. Video initialization adiada: o contexto EGL só existe quando o
    //    SurfaceView do Kotlin estiver pronto (gc_run_frame recebe a surface).

    g_initialized = true;
    return 0;
}

void gc_shutdown(void) {
    std::lock_guard<std::mutex> lock(g_bridge_mutex);
    if (!g_initialized) return;

    // TODO:
    // 1. gc_stop() se estiver rodando
    // 2. Shutdown do core: Core::System::Shutdown() (via BootManager::Shutdown?)
    // 3. Limpar Settings/VolumeHandler
    // Referência: MainAndroid.cpp → StopEmulation + onPause do app oficial

    g_running = false;
    g_initialized = false;
}

// ----------------------------------------------------------------------------
// JOGOS
// ----------------------------------------------------------------------------

int gc_load_game(const char* path) {
    std::lock_guard<std::mutex> lock(g_bridge_mutex);
    if (!g_initialized) {
        SetError("gc_init() não foi chamado");
        return 1;
    }

    // TODO (Fase 3) — baseado no Run() de MainAndroid.cpp:557:
    //
    // 1. Montar os BootParameters:
    //    auto boot = std::make_unique<BootParameters>();
    //    boot->parameters = BootParameters::Disc{...}  (ISO/GCZ)
    //      ou BootParameters::Game{...} (ELF de homebrew)
    //    O DiscIO::Volume abre o arquivo — ver Source/Core/DiscIO/
    //
    // 2. Bootar:
    //    if (BootManager::BootCore(Core::System::GetInstance(),
    //                             std::move(boot),
    //                             BootSessionData())) { ... }
    //    Retorna false se o boot falhou → SetError(...) e return 2;
    //
    // 3. Salvar título pra gc_game_title():
    //    g_game_title = descrambled title do DiscIO/TitleDatabase
    //
    // 4. Configurar vídeo+áudio ANTES do BootCore (VideoConfig, AudioStretcher)
    //
    // 5. g_running = true;

    SetError("TODO: implementar BootManager::BootCore");
    return -1;
}

void gc_stop(void) {
    std::lock_guard<std::mutex> lock(g_bridge_mutex);
    if (!g_running) return;

    // TODO: BootManager::Shutdown() — desconstrói o System, para threads.
    // Referência: MainAndroid.cpp → StopEmulation (JNI)
    g_running = false;
    g_game_title.clear();
}

void gc_pause(void) {
    std::lock_guard<std::mutex> lock(g_bridge_mutex);
    // TODO: System::Pause() / emulação freeze sem desbootar.
    // Referência: MainAndroid.cpp → PauseEmulation/UnPauseEmulation
    g_paused = true;
}

void gc_resume(void) {
    std::lock_guard<std::mutex> lock(g_bridge_mutex);
    g_paused = false;
}

// ----------------------------------------------------------------------------
// LOOP DE EMULAÇÃO
// ----------------------------------------------------------------------------

bool gc_run_frame(void* egl_surface) {
    if (!g_running || g_paused) return false;

    // TODO (Fase 3) — o coração do emulador:
    //
    // 1. Bind do contexto EGL na surface recebida:
    //    eglMakeCurrent(display, surface, surface, context)
    //    (O app oficial faz eglBindAPI + gestão de contexto em MainAndroid.cpp)
    //
    // 2. O core renderiza direto no contexto EGL via VideoBackend OpenGL/GLES:
    //    VideoBackendBase::GetVideoBackend()->Render(...)
    //    Em Android o backend é "OpenGL" com GLES — ver Source/Video/OpenGL/
    //
    // 3. Trocar buffers: eglSwapBuffers(...)
    //
    // 4. Avançar a emulação empasso com o frame:
    //    CoreTiming::Advance() ou System::Run() — o core decide quantas
    //    instruções PPC executar pro frame bater com o som (AudioStretcher).
    //
    // 5. Drenar som: AudioStretcher já faz isso internamente se você der
    //    um callback de sink — no Android oficial usa OpenSL/AAudio sink.
    //
    // ATENÇÃO THREADS: isso roda no SEU thread de render (GLThread do Kotlin),
    // nunca na main thread (ANR do Android se travar >5s).

    return false;  // TODO
}

// ----------------------------------------------------------------------------
// ÁUDIO
// ----------------------------------------------------------------------------

int gc_read_audio(int16_t* out_buffer, int max_samples) {
    // TODO (Fase 3):
    // Opção A (pull): o AudioStretcher do Dolphin tem buffer interno —
    //   copie de lá pro out_buffer. Ver AudioCommon::AudioStretcher.
    // Opção B (push/callback): registre um sink no AudioStretcher que
    //   escreve num ring buffer seu; o Oboe do Kotlin drena.
    // A opção B é a usada pelo app oficial (baixa latência).
    return 0;
}

// ----------------------------------------------------------------------------
// INPUT
// ----------------------------------------------------------------------------

void gc_set_button(int button, bool press) {
    // TODO (Fase 3):
    // Mapear pro mapeamento de botões do core. O GameCube usa GameCubeController:
    //   Source/Core/InputCommon/ControllerInterface/  (C++ device layer)
    // O app oficial mapeia touch/gamepad Android → Wiimote/GCPad via
    // Source/Android/jni/Input/. Estude lá e replique num mapa simples:
    //   int gc_button → Button::Button do core (ButtonPatch.h?)
    // Se press: seta bit; senão limpa. O core lê o estado a cada frame.
}

void gc_set_stick(int stick, int16_t x, int16_t y) {
    // TODO: eixos analógicos (-32768..32767) → ControllerInterface axis.
}

void gc_set_trigger(int trigger, int16_t value) {
    // TODO: gatilhos L/R analógicos (0..32767) → eixo do core.
}

// ----------------------------------------------------------------------------
// SAVE STATES
// ----------------------------------------------------------------------------

int gc_save_state(int slot) {
    // TODO: State.cpp → SaveState(slot, StateUtility::SavestateMode::SingleState)
    // ou SaveStateAs com path customizado. Referência: MainAndroid.cpp:315
    return -1;
}

int gc_load_state(int slot) {
    // TODO: State.cpp → LoadState(slot). Referência: MainAndroid.cpp:327
    return -1;
}

bool gc_has_state(int slot) {
    // TODO: checar existência do arquivo state <slot> no user_dir
    return false;
}

// ----------------------------------------------------------------------------
// INFO / ERROS
// ----------------------------------------------------------------------------

const char* gc_game_title(void)      { return g_game_title.c_str(); }
const char* gc_last_error_message(void) { return g_last_error.c_str(); }
bool gc_is_running(void)             { return g_running && !g_paused; }