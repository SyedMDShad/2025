package bd.shad.live

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest

/** A channel or station logo on a soft glass tile, or its first letters when there is no logo. */
@Composable
fun Logo(url: String, name: String, size: Dp = 48.dp, radius: Dp = 14.dp) {
    val shape = RoundedCornerShape(radius)
    Box(
        Modifier.size(size).clip(shape)
            .background(if (isDark()) Color.White.copy(alpha = 0.92f) else Color.White)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f), shape),
        contentAlignment = Alignment.Center
    ) {
        val fallback: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().background(AccentBrush), contentAlignment = Alignment.Center) {
                Text(initials(name), color = InkOnAccent, fontWeight = FontWeight.ExtraBold,
                    fontSize = (size.value * 0.34f).sp, maxLines = 1)
            }
        }
        if (url.startsWith("http")) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(true).build(),
                contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(size * 0.1f),
                loading = { fallback() }, error = { fallback() }
            )
        } else fallback()
    }
}

fun initials(name: String): String {
    val words = name.split(' ', '-', '.').filter { it.isNotBlank() && it[0].isLetterOrDigit() }
    return when {
        words.isEmpty() -> "TV"
        words.size == 1 -> words[0].take(2).uppercase()
        else -> (words[0].take(1) + words[1].take(1)).uppercase()
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, onSearch: () -> Unit = {}) {
    val shape = RoundedCornerShape(18.dp)
    val focus = LocalFocusManager.current
    Row(
        modifier.fillMaxWidth().height(50.dp).clip(shape).background(Glass.strongFill()).border(1.dp, Glass.edge(), shape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); onSearch() }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = hint }
            )
        }
        if (value.isNotEmpty()) {
            Icon(Icons.Filled.Close, "Clear search", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp).clip(CircleShape).clickable { onChange(""); onSearch() })
        }
    }
}

@Composable
fun StarButton(on: Boolean, onClick: () -> Unit, desc: String) {
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center) {
        Icon(if (on) Icons.Filled.Star else Icons.Outlined.StarOutline, null,
            tint = if (on) Turquoise else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
    }
}

/** Three little bars that move while something plays. */
@Composable
fun PlayingBars(modifier: Modifier = Modifier, playing: Boolean = true, color: Color = MaterialTheme.colorScheme.primary) {
    val t = rememberInfiniteTransition(label = "bars")
    val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(560), RepeatMode.Reverse), label = "b")
    val c by t.animateFloat(0.5f, 0.9f, infiniteRepeatable(tween(350), RepeatMode.Reverse), label = "c")
    Row(modifier.size(18.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        listOf(a, b, c).forEach { h ->
            Box(Modifier.weight(1f).fillMaxHeight(if (playing) h else 0.3f).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(LiveRed))
        Spacer(Modifier.width(5.dp))
        Text("LIVE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

@Composable
fun ChannelRow(c: Channel, first: Boolean, last: Boolean, onClick: () -> Unit) {
    val playingThis = (PlayerHub.now as? Playing.Tv)?.channel?.id == c.id
    GroupRow(first, last, onClick = onClick) {
        Logo(c.logo, c.name)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface)
            val sub = buildList {
                val co = Catalog.country(c.country)
                if (co != null) add(co.flag + " " + co.name) else if (c.country.isNotBlank()) add(c.country)
                c.categories.firstOrNull()?.let { add(Catalog.categoryName(it)) }
                if (!c.working) add("Offline at last check")
            }.joinToString(" · ")
            Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (playingThis) { PlayingBars(playing = PlayerHub.isPlaying); Spacer(Modifier.width(8.dp)) }
        StarButton(Store.isFav(c), { Store.toggleFav(c) }, if (Store.isFav(c)) "Remove ${c.name} from favourites" else "Add ${c.name} to favourites")
    }
}

@Composable
fun StationRow(s: Station, first: Boolean, last: Boolean, onClick: () -> Unit) {
    val playingThis = (PlayerHub.now as? Playing.Radio)?.station?.id == s.id
    GroupRow(first, last, onClick = onClick) {
        Logo(s.favicon, s.name, radius = 24.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface)
            Text(s.subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (playingThis) { PlayingBars(playing = PlayerHub.isPlaying); Spacer(Modifier.width(8.dp)) }
        StarButton(Store.isFav(s), { Store.toggleFav(s) }, if (Store.isFav(s)) "Remove ${s.name} from favourites" else "Add ${s.name} to favourites")
    }
}

@Composable
fun ChipRow(items: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    LazyRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
        items(items, key = { it.first }) { (key, label) -> GlassChip(label, key == selected, { onPick(key) }) }
    }
}

@Composable
fun EmptyNote(title: String, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    GlassCard(modifier.padding(top = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) { Spacer(Modifier.height(14.dp)); action() }
    }
}
