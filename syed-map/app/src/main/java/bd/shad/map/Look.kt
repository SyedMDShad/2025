package bd.shad.map

import android.content.Context
import android.graphics.RectF
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bd.shad.map.find.Group
import com.shad.syed.core.Lens
import com.shad.syed.core.Soft
import com.shad.syed.core.Style
import com.shad.syed.core.Look as SoftLook

val Green = Color(0xFF00754F)
val Red = Color(0xFFE02B3C)

/** The colours of the pages of Compose, taken from the look that the tools use too (com.shad.syed.core.Style). */
private fun scheme(l: SoftLook): ColorScheme {
    val back = Color(l.bg1); val text = Color(l.text); val main = Color(l.accent); val card = Color(l.card2); val fill = Color(l.track)
    val line = Color(SoftLook.over(SoftLook.alpha(l.muted, 70), l.bg1)); val red = Color(l.hot)
    return if (l.dark) darkColorScheme(
        primary = main, onPrimary = Color(l.onFill), primaryContainer = fill, onPrimaryContainer = text, secondary = red, onSecondary = Color(0xFF3B0008), secondaryContainer = card, onSecondaryContainer = red,
        background = back, onBackground = text, surface = card, onSurface = text, surfaceVariant = fill, onSurfaceVariant = Color(l.muted), outline = line, error = red, surfaceContainerHigh = card, surfaceTint = card
    ) else lightColorScheme(
        primary = main, onPrimary = Color(l.onFill), primaryContainer = fill, onPrimaryContainer = text, secondary = red, onSecondary = Color.White, secondaryContainer = card, onSecondaryContainer = red,
        background = back, onBackground = text, surface = card, onSurface = text, surfaceVariant = fill, onSurfaceVariant = Color(l.muted), outline = line, error = red, surfaceContainerHigh = card, surfaceTint = card
    )
}
private val schemes = HashMap<String, ColorScheme>()

/** the look in use */
val LocalSoft = staticCompositionLocalOf { Style.of(Style.SOFT, true) }

@Composable fun wantLook(): SoftLook { Store.lookNo; return Style.look(isSystemInDarkTheme()) }

private val plain = Typography()
/** the same sizes in the font Inter; letters it lacks, such as Bangla, come from the phone */
private fun inter(c: Context): Typography { val a = c.applicationContext.assets
    val f = FontFamily(Font("inter/Light.ttf", a, FontWeight.Light), Font("inter/Regular.ttf", a, FontWeight.Normal), Font("inter/Medium.ttf", a, FontWeight.Medium), Font("inter/SemiBold.ttf", a, FontWeight.SemiBold))
    return plain.copy(headlineSmall = plain.headlineSmall.copy(fontFamily = f), titleLarge = plain.titleLarge.copy(fontFamily = f), titleMedium = plain.titleMedium.copy(fontFamily = f), bodyLarge = plain.bodyLarge.copy(fontFamily = f), bodyMedium = plain.bodyMedium.copy(fontFamily = f), bodySmall = plain.bodySmall.copy(fontFamily = f), labelLarge = plain.labelLarge.copy(fontFamily = f), labelMedium = plain.labelMedium.copy(fontFamily = f)) }
private var interMade: Typography? = null

@Composable
fun Look(l: SoftLook, content: @Composable () -> Unit) {
    com.shad.syed.core.AppTheme.look = l   // Soft.kt, Lens.kt and the bar with the tabs read it
    val type = interMade ?: inter(LocalContext.current).also { interMade = it }
    CompositionLocalProvider(LocalSoft provides l) {
        MaterialTheme(schemes.getOrPut(l.id) { scheme(l) }, typography = type) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
        }
    }
}

/** Colours by name, short to write. */
object C {
    val main @Composable get() = MaterialTheme.colorScheme.primary
    val onMain @Composable get() = MaterialTheme.colorScheme.onPrimary
    val soft @Composable get() = MaterialTheme.colorScheme.primaryContainer
    val onSoft @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
    val red @Composable get() = MaterialTheme.colorScheme.secondary
    val page @Composable get() = MaterialTheme.colorScheme.background
    val card @Composable get() = MaterialTheme.colorScheme.surface
    val fill @Composable get() = MaterialTheme.colorScheme.surfaceVariant
    val text @Composable get() = MaterialTheme.colorScheme.onSurface
    val dim @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val line @Composable get() = MaterialTheme.colorScheme.outline
    /** colours of kinds of things */
    val gold @Composable get() = Color(LocalSoft.current.gold)
    val green @Composable get() = Color(LocalSoft.current.green)
    val blue @Composable get() = Color(LocalSoft.current.blue)
    val ok @Composable get() = Color(LocalSoft.current.ok)
    /** the filling of a main button or a chosen choice, stronger than the colour of words */
    val fillMain @Composable get() = Color(LocalSoft.current.fill1)
    /** the button that ends something, under white words */
    val stop @Composable get() = Color(LocalSoft.current.stop)
    /** the board with the next turn, under white words */
    val way = Color(0xFF24272F)
    val wayNext = Color(0xFF3A3F4A)
}

// ---------------------------------------------------------------- pieces
/** Something that lies over the map: raised, but with the plain shadow of the phone. A light shadow on a map would look like fog. */
@Composable
fun Modifier.floating(shape: Shape, lift: Dp = 10.dp): Modifier { val l = LocalSoft.current
    return shadow(lift, shape, ambientColor = Color(0x66000000), spotColor = Color(0x66000000)).clip(shape).drawBehind {
        drawRect(Brush.linearGradient(listOf(Color(l.card1), Color(l.card2)), Offset.Zero, Offset(size.width, size.height)))
        val r = (shape as? CornerBasedShape)?.topStart?.toPx(size, this) ?: 0f
        drawIntoCanvas { Soft.shine(it.nativeCanvas, RectF(0f, 0f, size.width, size.height), r, l) }
    } }

/** A surface that can be pressed. [fill] null = the colour of the cards. */
@Composable
fun Modifier.raised(r: Dp, deep: Dp = 4.dp, fill: Color? = null): Modifier { val l = LocalSoft.current
    return drawBehind { drawIntoCanvas { Soft.up(it.nativeCanvas, RectF(0f, 0f, size.width, size.height), r.toPx(), deep.toPx(), l, fill?.toArgb() ?: 0) } }.clip(RoundedCornerShape(r)) }

/** A card or a line on a page. */
@Composable
fun Modifier.sheet(r: Dp): Modifier = raised(r)

/** A field that holds something: recessed. */
@Composable
fun Modifier.hollow(r: Dp, deep: Dp = 3.dp): Modifier { val l = LocalSoft.current
    return clip(RoundedCornerShape(r)).drawBehind { drawIntoCanvas { Soft.well(it.nativeCanvas, RectF(0f, 0f, size.width, size.height), r.toPx(), deep.toPx(), l) } } }

/** The chosen one of a few, or the place behind an icon. */
@Composable
fun Modifier.tinted(r: Dp, on: Boolean = true): Modifier = if (!on) clip(RoundedCornerShape(r)) else hollow(r)

/** One of a few, filled when it is chosen. */
@Composable
fun Modifier.picked(r: Dp, on: Boolean): Modifier = glassy().raised(r, 2.5.dp, if (on) C.fillMain else null)

/** Glass: the control turns to glass while a finger is on it (Lens.kt). At rest it costs nothing. */
@Composable
fun Modifier.glassy(): Modifier { if (!LocalSoft.current.lens || android.os.Build.VERSION.SDK_INT < 33) return this
    val v = LocalView.current; val box = remember { RectF() }
    return onGloballyPositioned { val p = it.positionInRoot(); box.set(p.x, p.y, p.x + it.size.width, p.y + it.size.height) }
        .pointerInput(v) { awaitEachGesture { awaitFirstDown(false, PointerEventPass.Initial); Lens.down(v) { RectF(box) }; Lens.up(v, waitForUpOrCancellation(PointerEventPass.Initial) != null) } } }

/** A part of a whole, as one line. */
@Composable
fun Progress(part: () -> Float) { val l = LocalSoft.current
    Box(Modifier.fillMaxWidth().height(14.dp).hollow(7.dp, 2.5.dp).drawBehind { val q = 3.5.dp.toPx(); val h = size.height - 2 * q; val w = (size.width - 2 * q) * part().coerceIn(0f, 1f); if (w > 0) drawRoundRect(Color(l.fill1), Offset(q, q), Size(maxOf(w, h), h), CornerRadius(h / 2)) }) }

/** The switch of the soft themes: a groove and a raised knob that takes the accent. */
@Composable
private fun SoftSwitch(l: SoftLook, on: Boolean) { val at by animateFloatAsState(if (on) 1f else 0f, tween(180), label = "switch")
    Box(Modifier.size(56.dp, 32.dp).drawBehind { drawIntoCanvas { val c = it.nativeCanvas; val h = size.height; val q = 4.5.dp.toPx(); val k = h - 2 * q; val x = q + (size.width - h) * at
        Soft.well(c, RectF(0f, 0f, size.width, h), h / 2, 3.dp.toPx(), l); val b = RectF(x, q, x + k, q + k); Soft.up(c, b, k / 2, 2.2.dp.toPx(), l)
        if (at > 0f) drawCircle(Color(l.fill1).copy(alpha = at), k / 2, Offset(x + k / 2, h / 2)) } }) }

@Composable
fun Modifier.tap(what: String = "", onClick: () -> Unit): Modifier =
    clickable(role = Role.Button, onClick = onClick).let { if (what.isEmpty()) it else it.semantics { contentDescription = what } }

@Composable
fun RoundButton(icon: ImageVector, what: String, size: Dp = 50.dp, tint: Color = C.text, back: Color? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(size).glassy().floating(CircleShape).let { if (back != null) it.background(back) else it }.tap(what, onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.48f)) }
}

/** A small icon to press that sits inside a card. */
@Composable
fun InIcon(icon: ImageVector, what: String, tint: Color = C.dim, size: Dp = 44.dp, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).tap(what, onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

@Composable
fun MainButton(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, color: Color = C.fillMain, on: Color = C.onMain, flat: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier.height(50.dp).glassy().raised(25.dp, 4.dp, if (flat) null else color).tap(onClick = onClick).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = on, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = on, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
    }
}

@Composable
fun SoftButton(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) =
    MainButton(text, icon, modifier, if (danger) MaterialTheme.colorScheme.secondaryContainer else C.soft,
        if (danger) MaterialTheme.colorScheme.onSecondaryContainer else C.onSoft, true, onClick)

@Composable
fun Choice(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).picked(20.dp, on).tap(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (on) C.onMain else C.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
}

@Composable
fun Card(modifier: Modifier = Modifier, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().raised(24.dp, 5.dp).padding(pad), content = content)
}

@Composable
fun Title(text: String) = Text(text, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = C.text, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp, start = 4.dp))

@Composable
fun Head(text: String) = Text(text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.main, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp, start = 6.dp))

@Composable
fun Dim(text: String, size: Int = 14, lines: Int = Int.MAX_VALUE, modifier: Modifier = Modifier) =
    Text(text, fontSize = size.sp, lineHeight = (size + 6).sp, color = C.dim, maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = modifier)

@Composable
fun KindBadge(kind: Int, size: Dp = 42.dp) {
    val c = kindColor(kind)
    Box(Modifier.size(size).clip(CircleShape).background(c.copy(alpha = if (LocalSoft.current.dark) 0.28f else 0.13f)), contentAlignment = Alignment.Center) {
        Icon(kindIcon(kind), null, tint = if (LocalSoft.current.dark) lighter(c) else c, modifier = Modifier.size(size * 0.52f))
    }
}

private fun lighter(c: Color) = Color(c.red * 0.55f + 0.45f, c.green * 0.55f + 0.45f, c.blue * 0.55f + 0.45f)

/** One line in a list: badge, name, a line below, something at the end. */
@Composable
fun Line(kind: Int, title: String, below: String, modifier: Modifier = Modifier, end: @Composable () -> Unit = {}, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        KindBadge(kind)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = C.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (below.isNotEmpty()) Dim(below, 13, 1)
        }
        end()
    }
}

@Composable
fun SwitchLine(title: String, below: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, role = Role.Switch) { change(!on) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = C.text)
            if (below.isNotEmpty()) Dim(below, 13)
        }
        Spacer(Modifier.width(12.dp))
        SoftSwitch(LocalSoft.current, on)
    }
}

/** Dims the map a little under the status bar, so the clock can be read on it. */
@Composable
fun TopShade(modifier: Modifier = Modifier) {
    val c = C.page.copy(alpha = 0.8f)
    Box(modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Brush.verticalGradient(listOf(c, c.copy(alpha = 0f)))))
}

// ---------------------------------------------------------------- icons of kinds, the same as on the map
fun kindIcon(k: Int): ImageVector = when (k) {
    in 1..2 -> Icons.Rounded.LocationCity
    3 -> Icons.Rounded.Cottage
    in 4..6 -> Icons.Rounded.Place
    10 -> Icons.Rounded.AddRoad
    20, 26, 27 -> Icons.Rounded.Mosque
    21 -> Icons.Rounded.TempleHindu
    22 -> Icons.Rounded.Church
    23 -> Icons.Rounded.TempleBuddhist
    24, 79 -> Icons.AutoMirrored.Rounded.MenuBook
    25 -> Icons.Rounded.Yard
    30, 31, 33 -> Icons.Rounded.School
    32, 50, 123 -> Icons.Rounded.AccountBalance
    34 -> Icons.Rounded.LocalLibrary
    40 -> Icons.Rounded.LocalHospital
    41, 43 -> Icons.Rounded.MedicalServices
    42 -> Icons.Rounded.Medication
    44 -> Icons.Rounded.Biotech
    51 -> Icons.Rounded.Atm
    52 -> Icons.Rounded.Payments
    60 -> Icons.Rounded.Restaurant
    61 -> Icons.Rounded.Fastfood
    62, 64 -> Icons.Rounded.LocalCafe
    63 -> Icons.Rounded.BakeryDining
    70, 71 -> Icons.Rounded.Storefront
    72 -> Icons.Rounded.LocalMall
    73 -> Icons.Rounded.LocalGroceryStore
    74 -> Icons.Rounded.Checkroom
    75 -> Icons.Rounded.Devices
    76 -> Icons.Rounded.Smartphone
    77 -> Icons.Rounded.Hardware
    78 -> Icons.Rounded.Chair
    80 -> Icons.Rounded.Diamond
    81 -> Icons.Rounded.ContentCut
    82 -> Icons.Rounded.Handyman
    90 -> Icons.Rounded.LocalGasStation
    91 -> Icons.Rounded.Build
    92 -> Icons.Rounded.LocalParking
    93 -> Icons.Rounded.DirectionsCar
    100, 101 -> Icons.Rounded.DirectionsBus
    102 -> Icons.Rounded.Train
    103 -> Icons.Rounded.Subway
    104 -> Icons.Rounded.DirectionsBoat
    105 -> Icons.Rounded.Flight
    106 -> Icons.Rounded.LocalTaxi
    107 -> Icons.Rounded.FlightLand
    110 -> Icons.Rounded.Hotel
    111 -> Icons.Rounded.HolidayVillage
    120 -> Icons.Rounded.LocalPolice
    121 -> Icons.Rounded.LocalFireDepartment
    122 -> Icons.Rounded.LocalPostOffice
    124 -> Icons.Rounded.BusinessCenter
    125 -> Icons.Rounded.Gavel
    126 -> Icons.Rounded.Flag
    130, 153 -> Icons.Rounded.Park
    131 -> Icons.Rounded.ChildFriendly
    132 -> Icons.Rounded.SportsSoccer
    133 -> Icons.Rounded.Theaters
    134 -> Icons.Rounded.PhotoCamera
    135 -> Icons.Rounded.Castle
    136 -> Icons.Rounded.BeachAccess
    137 -> Icons.Rounded.Groups
    140 -> Icons.Rounded.Wc
    141, 150, 151 -> Icons.Rounded.WaterDrop
    152 -> Icons.Rounded.Place
    160 -> Icons.Rounded.Apartment
    170 -> Icons.Rounded.Factory
    else -> Icons.Rounded.Place
}

fun kindColor(k: Int): Color = Color(when (k) {
    in 1..6 -> 0xFF00754F
    10 -> 0xFFB87514
    20, 24, 26, 27 -> 0xFF0E8A5F
    21, 23 -> 0xFFC96A1B
    22 -> 0xFF5C6BC0
    25 -> 0xFF6B8F71
    in 30..34 -> 0xFF4467C4
    in 40..44 -> 0xFFD63A4A
    in 50..52 -> 0xFF3F7D4E
    62, 64 -> 0xFFA8683A
    in 60..63 -> 0xFFE0762B
    82, in 91..93, 106 -> 0xFF6B7785
    in 70..81 -> 0xFFA44FA0
    90 -> 0xFFB4511E
    100, 101 -> 0xFF1F6FB2
    102 -> 0xFF7A4BB5
    103 -> 0xFF6A5FA5
    104, 136, 141, 150, 151 -> 0xFF13808C
    105 -> 0xFF3D5A80
    110, 111, 133 -> 0xFF8A5BC2
    120 -> 0xFF34558B
    121, 122 -> 0xFFC8402F
    130, 131, 132, 153 -> 0xFF3E9B4F
    134 -> 0xFFC25A12
    135 -> 0xFF96703A
    else -> 0xFF5B6B7A
})

fun groupIcon(g: Group): ImageVector = when (g) {
    Group.FOOD -> Icons.Rounded.Restaurant
    Group.TRANSPORT -> Icons.Rounded.DirectionsBus
    Group.REPAIR -> Icons.Rounded.Build
    Group.EDUCATION -> Icons.Rounded.School
    else -> kindIcon(g.kinds.first())
}

fun savedIcon(k: Kind): ImageVector = when (k) {
    Kind.HOME -> Icons.Rounded.Home
    Kind.WORK -> Icons.Rounded.Work
    Kind.PEOPLE -> Icons.Rounded.People
    Kind.SHOP -> Icons.Rounded.Storefront
    Kind.FOOD -> Icons.Rounded.Restaurant
    Kind.MOSQUE -> Icons.Rounded.Mosque
    Kind.OTHER -> Icons.Rounded.Star
}

fun savedColor(k: Kind): Color = when (k) {
    Kind.HOME -> Color(0xFF00754F)
    Kind.WORK -> Color(0xFF6C5DD3)
    Kind.PEOPLE -> Color(0xFFC2527B)
    Kind.SHOP -> Color(0xFF2F78B7)
    Kind.FOOD -> Color(0xFFD96A2B)
    Kind.MOSQUE -> Color(0xFF2E8B57)
    Kind.OTHER -> Color(0xFFE0912B)
}

/** Letters for narrow places, such as five words side by side: they grow with the phone's setting only a little, so none is cut. */
@Composable
fun tight(size: Int): androidx.compose.ui.unit.TextUnit {
    val f = androidx.compose.ui.platform.LocalDensity.current.fontScale
    return (size * minOf(f, 1.08f) / f).sp
}
