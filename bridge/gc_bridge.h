// ============================================================================
// gc_bridge.h — API C da ponte JNI entre seu app Kotlin e o core do Dolphin
// Fase 3 do plano: Emulador portátil de GameCube pra Android (UI original)
//
// IDEA: o core do Dolphin é C++ puro. JNI consegue falar C++ direto, mas é
// frágil (names mangling, ABI do NDK...). A prática recomendada é expose uma
// API C simples (extern "C") por cima do core, e o JNI só conversa com ela.
//
// Este arquivo é o "contrato": tudo que o Kotlin pode pedir pro emulador.
// ============================================================================

#ifndef GC_BRIDGE_H
#define GC_BRIDGE_H

#include <stdint.h>
#include <stdbool.h>

#ifdef __cplusplus
extern "C" {
#endif

// ----------------------------------------------------------------------------
// CICLO DE VIDA
// ----------------------------------------------------------------------------

// Inicializa o emulador.
//   user_dir: pasta do app onde ficam saves, configs, cheats (ex: /data/data/...)
//   Retorna 0 = ok, != 0 = código de erro.
// Equivalente no Dolphin: DirectoryInitialization + Core::System init.
int  gc_init(const char* user_dir);

// Libera tudo e para a emulação. Chamar antes do app morrer.
void gc_shutdown(void);

// ----------------------------------------------------------------------------
// JOGOS
// ----------------------------------------------------------------------------

// Carrega e inicia um jogo (ISO/GCZ/WBFS/Fileman ou Dolphin ELF de homebrew).
//   path: caminho absoluto do arquivo
//   Retorna 0 = boot ok, != 0 = falha (ver.gc_last_error_message()).
// Equivalente no Dolphin: BootParameters + BootManager::BootCore().
int  gc_load_game(const char* path);

// Para a emulação (volta pro menu do SEU app, sem matar o processo).
void gc_stop(void);

// Pausa/retoma (útil quando o app perde foco — Android manda onPause()).
void gc_pause(void);
void gc_resume(void);

// ----------------------------------------------------------------------------
// LOOP DE EMULAÇÃO (chamado pelo seu thread de render, ~60x por segundo)
// ----------------------------------------------------------------------------

// Executa UM frame de emulação + render.
//   surface: punteiro EGLSurface (vinda do SurfaceView/TextureView do Kotlin)
//   Retorna true se rodou um frame, false se não está emulando.
// No Dolphin oficial, o render vai pro contexto EGL que você binda aqui.
bool gc_run_frame(void* egl_surface);

// ----------------------------------------------------------------------------
// ÁUDIO (callback pro Oboe/AAudio do Kotlin puxar amostras)
// ----------------------------------------------------------------------------

// Escreve até max_samples amostras estéreo int16 no buffer fornecido.
// Retorna quantas amostras (por canal) foram escritas; 0 se parado.
// No Dolphin: AudioStretcher — o core gera som contínuo, você drena aqui.
int  gc_read_audio(int16_t* out_buffer, int max_samples);

// ----------------------------------------------------------------------------
// INPUT (o Kotlin converte eventos touch/gamepad e repassa pro core)
// ----------------------------------------------------------------------------

// Botões do GameCube mapeados pra bitmask (ver gc_buttons enum abaixo).
// press=true (botão encostado), press=false (soltou).
void gc_set_button(int button, bool press);

// Analógico esquerdo/direito e C-stick (eixo x/y em -32768..32767).
void gc_set_stick(int stick, int16_t x, int16_t y);
void gc_set_trigger(int trigger, int16_t value);  // L/R: 0..32767

// ----------------------------------------------------------------------------
// SAVE STATES
// ----------------------------------------------------------------------------

// Salva/carrega estado em slot 0-3. Retorna 0 = ok.
// Equivalente no Dolphin: SaveState/LoadState (StateContainer).
int  gc_save_state(int slot);
int  gc_load_state(int slot);
bool gc_has_state(int slot);

// ----------------------------------------------------------------------------
// INFO / ERROS
// ----------------------------------------------------------------------------

// Título do jogo carregado (UTF-8), ou string vazia se nada rodando.
const char* gc_game_title(void);

// Última mensagem de erro (UTF-8) — pra debug e pra mostrar no seu UI.
const char* gc_last_error_message(void);

// True se o core está rodando (pausado ou não).
bool gc_is_running(void);

// ----------------------------------------------------------------------------
// BOTÕES (mapeie igual ao Bot::Button do Dolphin internamente)
// ----------------------------------------------------------------------------
enum GcButton {
    GC_BTN_A = 0,
    GC_BTN_B,
    GC_BTN_X,
    GC_BTN_Y,
    GC_BTN_START,
    GC_BTN_DPAD_UP,
    GC_BTN_DPAD_DOWN,
    GC_BTN_DPAD_LEFT,
    GC_BTN_DPAD_RIGHT,
    GC_BTN_L,
    GC_BTN_R,
    GC_BTN_Z,          // gatilho direito (digital)
    GC_BTN_COUNT
};

// Sticks: 0 = esquerda (Circle Pad?), 1 = C-stick — ajuste conforme o mapeamento
// do core (Wiimote/ButtonPatch) na implementação.
enum GcStick {
    GC_STICK_MAIN = 0,   // Analógico principal
    GC_STICK_C    = 1    // C-stick
};

#ifdef __cplusplus
}  // extern "C"
#endif

#endif  // GC_BRIDGE_H