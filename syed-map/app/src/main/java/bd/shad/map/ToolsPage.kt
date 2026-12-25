package bd.shad.map

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.map.tools.SpeedActivity
import bd.shad.map.tools.WeatherActivity
import bd.shad.steps.StepsActivity

/** The Tools tab: opens steps, speed meter and weather. Their pages are in the packages steps, speedmeter and weather. */
@Composable
fun ToolsPage(bar: Int) {
    LazyColumn(
        Modifier.fillMaxSize().background(C.page).statusBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = with(LocalDensity.current) { bar.toDp() } + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Title("Tools") }
        item { Tool(Icons.AutoMirrored.Rounded.DirectionsWalk, "Steps", "Steps, distance, walks and records", StepsActivity::class.java) }
        item { Tool(Icons.Rounded.Speed, "Speed meter", "Speed on the bus, train, bike or walk", SpeedActivity::class.java) }
        item { Tool(Icons.Rounded.WbSunny, "Weather", "Now, 7 days and storm alerts", WeatherActivity::class.java) }
    }
}

@Composable
private fun Tool(icon: ImageVector, name: String, below: String, page: Class<out Activity>) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(C.card).tap("Open $name") { ctx.startActivity(Intent(ctx, page)) }.padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(C.soft), contentAlignment = Alignment.Center) { Icon(icon, null, tint = C.main, modifier = Modifier.size(28.dp)) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Dim(below, 13)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = C.dim)
    }
}
