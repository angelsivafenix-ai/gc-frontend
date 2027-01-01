package app.gcfrontend

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.dolphinemu.dolphinemu.features.input.model.InputOverrider
import org.dolphinemu.dolphinemu.features.input.model.InputOverrider.ControlId

/**
 * 🕹️ Controles touch ORIGINAIS — v1.0a
 *
 * Camada Compose por cima do SurfaceView da emulação. O InputOverlay do
 * Dolphin fica GONE (a lógica/registro dele continua intacta).
 *
 * Caminho de input (mapeado no código portado):
 *   InputOverrider.setControlState(controllerIndex=0, ControlId.x, 0.0/1.0)
 *   → native (InputOverrider.cpp) → EmulatedController → core
 *
 * Cada botão tem seu próprio pointerInput → multitoque real
 * (segura A e aperta B sem conflito). Soltou/cancelou = 0.0 sempre.
 */

private const val CTRL = 0 // índice do controle GameCube (mesmo do InputOverlay)

@Composable
private fun GameButton(
    label: String,
    control: Int,
    sizeDp: Int = 52,
    fontSize: Int = 16,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(sizeDp.dp)
            .scale(if (pressed) 0.90f else 1f)
            .pointerInput(control) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    InputOverrider.setControlState(CTRL, control, 1.0)
                    waitForUpOrCancellation() // também dispara se o dedo sair/cancelar
                    pressed = false
                    InputOverrider.setControlState(CTRL, control, 0.0)
                }
            }
            .background(
                if (pressed) Color(0xCC7E57C2) else Color(0x55302050),
                CircleShape,
            )
            .border(
                width = 2.dp,
                color = if (pressed) GcColors.Accent else Color(0x66B39DDB),
                shape = CircleShape,
            ),
    ) {
        Text(
            label,
            color = Color.White,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun GameTouchOverlay() {
    Box(Modifier.fillMaxSize()) {
        // ── Topo: L · Z · R (shoulders) ──
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GameButton("L", ControlId.GCPAD_L_DIGITAL, sizeDp = 50, fontSize = 17)
            GameButton("Z", ControlId.GCPAD_Z_BUTTON, sizeDp = 42, fontSize = 13)
            GameButton("R", ControlId.GCPAD_R_DIGITAL, sizeDp = 50, fontSize = 17)
        }

        // ── Inferior esquerdo: D-pad em cruz ──
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 26.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GameButton("▲", ControlId.GCPAD_DPAD_UP, sizeDp = 48, fontSize = 13)
            Spacer(Modifier.height(4.dp))
            Row {
                GameButton("◀", ControlId.GCPAD_DPAD_LEFT, sizeDp = 48, fontSize = 13)
                Spacer(Modifier.width(4.dp))
                GameButton("▶", ControlId.GCPAD_DPAD_RIGHT, sizeDp = 48, fontSize = 13)
            }
            Spacer(Modifier.height(4.dp))
            GameButton("▼", ControlId.GCPAD_DPAD_DOWN, sizeDp = 48, fontSize = 13)
        }

        // ── Inferior direito: losango A/B/X/Y (layout GameCube) ──
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 26.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GameButton("X", ControlId.GCPAD_X_BUTTON)
            Spacer(Modifier.height(4.dp))
            Row {
                GameButton("Y", ControlId.GCPAD_Y_BUTTON)
                Spacer(Modifier.width(4.dp))
                GameButton("B", ControlId.GCPAD_B_BUTTON)
            }
            Spacer(Modifier.height(4.dp))
            GameButton("A", ControlId.GCPAD_A_BUTTON)
        }

        // ── Centro inferior: START ──
        GameButton(
            "START", ControlId.GCPAD_START_BUTTON,
            sizeDp = 44, fontSize = 9,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp),
        )
    }
}