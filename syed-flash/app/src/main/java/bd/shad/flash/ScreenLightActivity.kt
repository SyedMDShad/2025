package bd.shad.flash

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The whole screen as a soft lamp: pick a colour and how bright. Tap the light to hide or show the controls. */
class ScreenLightActivity : ComponentActivity() {
    private val colours = listOf(
        "White" to 0xFFFFFFFF, "Warm" to 0xFFFFE3B8, "Candle" to 0xFFFFB866,
        "Red" to 0xFFFF3B30, "Green" to 0xFF4ADE80, "Blue" to 0xFF60A5FA,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Torch.init(this)
        val bar = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bar, bar)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val prefs = Torch.prefs
        setContent {
            var col by remember { mutableIntStateOf(prefs.getInt("screen_col", 0).coerceIn(0, colours.size - 1)) }
            var bright by remember { mutableFloatStateOf(prefs.getFloat("screen_bright", 1f)) }
            var show by remember { mutableStateOf(true) }
            LaunchedEffect(bright) {
                window.attributes = window.attributes.apply { screenBrightness = bright.coerceIn(0.02f, 1f) }
            }
            val c by animateColorAsState(Color(colours[col].second), tween(300), label = "light")
            val p = Look.pal(this).copy(dark = false)
            Box(Modifier.fillMaxSize().background(c).clickable(remember { MutableInteractionSource() }, null) { show = !show }) {
                AnimatedVisibility(show, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
                    Column(
                        Modifier.navigationBarsPadding().padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
                            .background(Color(0xE6FFFFFF)).padding(18.dp)
                    ) {
                        Text("Screen light", color = Color(0xFF14241B), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("Brightness ${(bright * 100).toInt()}%", color = Color(0xFF5A6A5F), fontSize = 13.sp)
                        FlashSlider(p, bright, 0.02f..1f, 0) { bright = it; prefs.edit().putFloat("screen_bright", it).apply() }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            colours.forEachIndexed { i, (n, v) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        Modifier.size(40.dp).clip(CircleShape).background(Color(v))
                                            .border(if (i == col) 3.dp else 1.dp, if (i == col) Color(0xFF1C3A28) else Color(0x33000000), CircleShape)
                                            .clickable { col = i; prefs.edit().putInt("screen_col", i).apply() }
                                    )
                                    Text(n, color = Color(0xFF5A6A5F), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        BigButton(p, "Close") { finish() }
                    }
                }
            }
        }
    }
}
