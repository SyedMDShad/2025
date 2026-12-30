package com.shad.photosearch

import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.LinearLayout
import com.shad.syed.core.*
import com.shad.syed.core.Ui

/** One box of the Albums or Tools page. [group]: the headline of the Tools page it stands under */
class Box(val id: String, val name: String, val icon: String, val group: String = "", val count: () -> Int = { -1 }, val pics: () -> List<Media> = { emptyList() }, val act: (MainActivity) -> Unit)

object Boxes {
    private fun album(id: String, name: String, icon: String) = Box(id, name, icon, "", { Lib.album(id)?.items?.size ?: 0 }, { Lib.album(id)?.items?.take(4) ?: emptyList() }) { a -> a.open(name, AlbumPage(a, id, name)) }
    val ALBUMS = listOf(Box("recent", "Recent", "clock", "", { Lib.album("recent")?.items?.size ?: 0 }, { Lib.album("recent")?.items?.take(4) ?: emptyList() }) { a -> a.open("Recent", RecentPage(a)) }, album("favorites", "Favorites", "heart"), album("videos", "Videos", "video"), album("screenshots", "Screenshots", "phone"), album("camera", "Camera", "image"),
        Box("bin", "Bin", "trash", "", { Lib.bin.size }) { a -> a.open("Bin", BinPage(a)) })
    val GROUPS = listOf("Photo", "Video", "Audio", "Doc", "Extra")
    /** each group of tools has one colour */
    fun ink(group: String): Int { val l = AppTheme.look ?: return Ui.accent; return when (group) { "Photo" -> l.c3; "Audio" -> l.c2; "Doc" -> l.c4; "Extra" -> l.muted; else -> l.accent } }
    private fun t(id: String, name: String, icon: String, group: String, act: (MainActivity) -> Unit) = Box(id, name, icon, group, act = act)
    private fun old(a: MainActivity, t: Int) = a.startActivity(Intent(a, ToolActivity::class.java).putExtra("tool", t))
    /** a picture first, then the page that works on it */
    private fun pic(id: String, name: String, icon: String, what: String) = t(id, name, icon, "Photo") { a -> Pick.one(a) { u -> PageActivity.open(a, what, u) } }
    val TOOLS = listOf(
        t("edit", "Edit", "edit", "Photo") { a -> Pick.one(a) { u -> PhotoEditor.open(a, u) } }, t("collage", "Collage", "columns", "Photo") { a -> CollageActivity.choose(a) }, pic("erase", "Erase", "erase", "erase"), pic("straight", "Straighten", "level", "straight"),
        t("times", "Before, after", "twotimes", "Photo") { a -> Pick.some(a, 2) { l -> if (l.size == 2) PageActivity.open(a, "times", l[0].uri, l[1].uri) else a.toast("Choose two pictures") } }, t("wall", "Wallpaper", "wall", "Photo") { a -> a.open("Wallpaper", WallPage(a)) }, t("gphotos", "Google Photos", "cloud", "Photo") { a -> google(a) },
        t("player", "Player", "playring", "Video") { a -> a.open("Video player", OnlinePage(a)) }, t("video", "Studio", "cut", "Video") { a -> a.open("Studio", StudioPage(a)) }, t("compress", "Make smaller", "smaller", "Video") { a -> old(a, Tools.COMPRESS) }, t("capture", "Capture", "recring", "Video") { a -> a.open("Capture", CapturePage(a)) },
        t("music", "Music", "audio", "Audio") { a -> MusicPage.open(a) }, t("audio", "Editor", "noiseclean", "Audio") { a -> old(a, Tools.AUDIO) }, t("hush", "Clean voice", "mic", "Audio") { a -> a.open("Clean voice", HushPage(a)) }, part("voice", "Text to voice", "say", "Audio", bd.shad.voice.MainActivity::class.java),
        t("files", "Files and PDF", "doc", "Doc") { a -> a.open("Files and PDF", FilesPage(a)) }, t("scan", "Scan", "code", "Doc") { a -> a.open("Scan", ScanPage(a)) }, t("paper", "Printer", "print", "Doc") { a -> a.open("Paper printer", PaperPage(a)) }, t("notes", "Notes", "points", "Doc") { a -> a.open("Notes", NotesPage(a)) },
        t("near", "Send", "share", "Extra") { a -> Act.ready(a) { a.open("Send and receive", SharePage(a)) } }, t("drive", "Google Drive", "cloud", "Extra") { a -> Act.ready(a) { a.open("Google Drive", DrivePage(a)) } }, t("clean", "Clean up", "broom", "Extra") { a -> a.open("Clean up", CleanPage(a)) }, t("power", "Electricity", "bolt", "Extra") { a -> a.open("Electricity", PowerPage(a)) },
        t("usb", "Pen drive", "usb", "Extra") { a -> Act.ready(a) { a.open("Pen drive", UsbPage(a)) } }, t("space", "Space map", "pie", "Extra") { a -> a.open("Space map", SpacePage(a)) }, t("sensitive", Sens.NAME, "shield", "Extra") { a -> Sens.open(a) })
    private fun google(a: MainActivity) = SettingsPage.app(a, Act.PHOTOS)?.let { a.startActivity(it) } ?: Sheet(a, "Google Photos is not on this phone", "Install it once, then this opens it.").apply { row("download", "Get it from the Play Store") { try { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + Act.PHOTOS))) } catch (_: Exception) { a.toast("The Play Store did not open") } } }.show().let { }
    /** a part that was an app of its own; while its old app still holds data, that comes over first */
    private fun part(id: String, name: String, icon: String, group: String, cls: Class<*>) = Box(id, name, icon, group) { a -> if (bd.shad.movein.MoveIn.waiting(a).any { it.id == id }) bd.shad.movein.MoveIn.open(a) else a.startActivity(Intent(a, cls)) }
    fun all(p: String) = if (p == "albums") ALBUMS else TOOLS
    class Place(val box: Box, var wide: Boolean, var on: Boolean)
    /** Tools stand in groups since 2.3, so their order from before does not fit any more; what the owner had turned off stays off */
    private fun key(p: String) = if (p == "tools") "boxes_tools2" else "boxes_$p"
    private fun read(k: String) = (Api.sp.getString(k, "") ?: "").split(",").mapNotNull { val x = it.split(":"); if (x.size == 3) x else null }
    /** the order and choice of the owner; a box that is new to them stands at the end of its group */
    fun places(p: String): List<Place> { val s = read(key(p)); val by = all(p).associateBy { it.id }; val off = if (p == "tools" && s.isEmpty()) read("boxes_tools").filter { it[2] == "0" }.map { it[0] }.toSet() else emptySet()
        return (s.mapNotNull { x -> by[x[0]]?.let { Place(it, false, x[2] == "1") } } + all(p).filter { b -> s.none { it[0] == b.id } }.map { Place(it, false, it.id !in off) }).sortedBy { GROUPS.indexOf(it.box.group) } }
    fun save(p: String, l: List<Place>) = Api.sp.edit().putString(key(p), l.joinToString(",") { "${it.box.id}:1:${if (it.on) 1 else 0}" }).apply()
    fun reset(p: String) = Api.sp.edit().remove("boxes_$p").remove(key(p)).apply()
}

object Pick { fun one(a: Host, mime: String = "image/*", album: String? = null, then: (Uri) -> Unit) = a.ask(Intent(a, PickActivity::class.java).setType(mime).putExtra("album", album)) { r -> r.data?.data?.let(then) }
    /** several of the phone's own pictures; [max] 0 = as many as wanted */
    fun some(a: Host, max: Int, mime: String = "image/*", album: String? = null, then: (List<Media>) -> Unit) { PickActivity.many = null; a.ask(Intent(a, PickActivity::class.java).setType(mime).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true).putExtra("max", max).putExtra("inside", true).putExtra("album", album)) { val p = PickActivity.many; PickActivity.many = null; if (!p.isNullOrEmpty()) then(p) } } }

/** the boxes of Albums, three in a row */
fun boxGrid(a: MainActivity, p: String): LinearLayout = Boxy.grid(a, Boxes.places(p).filter { it.on }.map { x -> boxOf(a, p, x.box, Boxy.ink(x.box.icon)) })

private fun boxOf(a: MainActivity, p: String, b: Box, col: Int): View { val c = b.count(); return Boxy.box(a, b.icon, b.name, if (c >= 0) "%,d".format(java.util.Locale.ENGLISH, c) else "", col) { b.act(a) }.apply { setOnLongClickListener { a.open("Arrange boxes", ArrangePage(a, p)); true } } }

/** the tools in their groups, four in a row */
fun toolGroups(a: MainActivity): LinearLayout = vbox(a).apply { clipChildren = false; for ((g, l) in Boxes.places("tools").filter { it.on }.groupBy { it.box.group }) { addView(partHead(a, g)); addView(Boxy.grid(a, l.map { boxOf(a, "tools", it.box, Boxes.ink(g)) }, 4)) } }
