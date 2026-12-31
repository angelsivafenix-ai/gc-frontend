# 🎮 GC Frontend

**Frontend Android 100% original para emulação de GameCube** — UI própria em Kotlin/Compose (tema roxo GameCube), trilha sonora original sintetizada, biblioteca persistente de jogos — sobre o core de emulação do [Dolphin](https://dolphin-emu.org) (camada Java portada + core nativo via JNI).

> **Status**: v0.6-alpha — o jogo BOOTA dentro do app. 🚀

## ✨ Funcionalidades (v0.6)

- 🟣 **UI original** em Jetpack Compose + Material 3 (paleta GameCube: roxo/índigo)
- 📚 **Biblioteca persistente**: escaneia `filesDir/GC/` no startup — jogos nunca se perdem
- 🎴 **Capas procedurais**: gradiente determinístico por jogo + iniciais (visual de loja)
- 🎵 **"Cube Dreams"**: trilha ambiente ORIGINAL sintetizada proceduralmente (pads Am→F→C→G + arpejo + reverb circular, loop 32s, 116KB) — domínio público, zero copyright. Botão 🎵/🔇 na top bar, preferência persistida, silencia ao iniciar jogo
- 📂 **Seletor SAF**: adiciona jogos (.iso/.gcz) sem permissão de armazenamento — copia pro storage privado do app
- 🕹️ **Emulação real**: clique no jogo → `EmulationActivity` (camada portada) → JNI → `libmain.so`
- 🟪 **Ícone adaptativo original**: cubo isométrico GameCube

## 🏗️ Arquitetura

```
┌────────────────────────────────────────────────┐
│  UI COMPOSE ORIGINAL (app.gcfrontend)          │
│  MainActivity · Theme · MusicManager · capas   │
├────────────────────────────────────────────────┤
│  CAMADA JAVA DOLPHIN (portada, 246 arquivos)   │
│  namespace org.dolphinemu.dolphinemu           │
│  EmulationActivity · NativeLibrary · Settings  │
├────────────────────────────────────────────────┤
│  JNI (libmain.so + 4 hooks, arm64-v8a)         │
│  core nativo: CPU PowerPC · GPU GX · DSP       │
│  (binário pré-buildado em jniLibs/ — ver abaixo)│
└────────────────────────────────────────────────┘
```

**Decisões-chave**:
- `namespace = org.dolphinemu.dolphinemu` → camada JNI do Dolphin compila **sem mudanças** (o `.so` espera essas classes exatas)
- `applicationId = app.gcfrontend` → identidade própria, convivência com outros apps
- Core nativo **pré-compilado** (extraído stripped de um build do Dolphin Android — 16MB vs 231MB) → iterações de UI em minutos, não horas
- Jetifier + `nonTransitiveRClass=false` (mesma config do Dolphin — libs antigas + R transitivo)

## 📁 Estrutura

```
gc-frontend/
├── android-app/          # Projeto Android (Gradle 9.6.1, AGP 9.2.1, Kotlin 2.4.0)
│   └── app/src/main/
│       ├── java/app/gcfrontend/       # UI original (Compose)
│       ├── java/org/dolphinemu/       # Camada portada do Dolphin
│       ├── res/                       # Recursos + res/raw/menu_theme.ogg
│       ├── jniLibs/arm64-v8a/         # Core nativo (5 .so)
│       └── assets/                    # Shaders/sys do Dolphin
├── bridge/               # Rascunho da API C JNI (design doc — Fase 3)
├── tools/
│   ├── synth_menu_music.py   # Sintetizador da trilha "Cube Dreams"
│   └── menu_theme.wav        # Fonte WAV (5.4MB) da trilha
├── LICENSE               # GPL-2.0-or-later
└── README.md
```

## 🔨 Como buildar

**Requisitos**: JDK 17 · Android SDK (platform 37, build-tools 36) · Gradle 9.6.1 (wrapper incluso) · ~4GB disco livre

```bash
cd android-app
echo "sdk.dir=/SEU/ANDROID/SDK" > local.properties
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

### 🩹 Receitas para máquina modesta (2.7GB RAM / 2 cores / sem swap)

Aprendizados na prática — o core do Dolphin são ~600 arquivos C++:

1. **UM build por vez** — dois Gradle simultâneos = OOM killer garante
2. **Builds detached**: `setsid nohup ./gradlew ... > build.log 2>&1 &` + vigilília no log (sobrevive a restarts de servidor/terminal)
3. **Metaspace em dois regimes**: compilar Kotlin com `MaxMetaspaceSize=512m`; depois D8/dex com `192m` + `ReservedCodeCacheSize=64m` + `+UseSerialGC` + `Xss512k` (pics de RSS matam em RAM curta)
4. `org.gradle.workers.max=1`
5. **Correu o daemon no meio?** `rm -rf ~/.gradle/caches/9.6.1/transforms` (transforms parciais = `NoSuchFileException`) e mate orfãos Kotlin (`ps aux | grep kotlin`)
6. Se o core nativo precisar recompilar: só `arm64-v8a`, `CMAKE_BUILD_TYPE=Release` (3-4GB de object files em RelWithDebInfo!) e submódulos: `git submodule update --init --recursive --depth 1` (pule Qt/FFmpeg-bin — Windows-only)

### 🔧 Regenerar o core nativo (se necessário)

Os `.so` em `jniLibs/` vêm de um build do [repositório Dolphin](https://github.com/dolphin-emu/dolphin):

```bash
# No repo do Dolphin (Source/Android), com SDK+NDK configurados:
./gradlew assembleDebug          # build completo (1h+ em máquina fraca)
unzip -j app/build/outputs/apk/debug/app-debug.apk \
  "lib/arm64-v8a/libmain.so" "lib/arm64-v8a/lib*hook*.so" -d jniLibs/arm64-v8a/
```

## 🎵 A trilha "Cube Dreams"

100% original e procedural — sintetizada por `tools/synth_menu_music.py` (Python puro: recorrência de fase, pads desafinados, arpejo, reverb circular que atravessa o loop sem emenda). Domínio público — use, modifique, remixe. Para trocar a trilha: substitua `res/raw/menu_theme.ogg` (qualquer faixa que você tenha direitos).

## ⚖️ Licença e avisos legais

- **GPL-2.0-or-later** (obrigatório: derivado do Dolphin, que é GPL-2.0+). O código portado do Dolphin mantém os cabeçalhos SPDX originais.
- **Este projeto NÃO inclui jogos.** Você precisa dos seus próprios dumps (ISO/GCZ) de jogos que possui.
- **Nenhuma música/arte original de jogos é incluída.** A trilha é sintetizada por nós (domínio público).
- Dolphin é marca/projeto da equipe Dolphin; este projeto não é afiliado nem endossado por eles.

## 🗺️ Roadmap

- [ ] Controles touch originais (substituir overlay do Dolphin)
- [ ] Menu de pausa próprio + save states na UI
- [ ] Capas reais (GameTDB/local) + detalhes do jogo
- [ ] Tela de ajustes gráfica/áudio no padrão do app
- [ ] Músicas adicionais / player na biblioteca
- [ ] Suporte a mais formatos (RVZ via descompactador?)

## 🙏 Créditos

- [Dolphin Emulator](https://dolphin-emu.org) — core de emulação e camada Android portada (copyright da equipe Dolphin, GPL-2.0+)
- Trilha "Cube Dreams" — sintetizada para este projeto

---

*Projeto pessoal de aprendizado: emulação, JNI, Gradle em máquinas modestas e UI Compose — feito com muito logcat e café.* ☕