package bd.shad.cloud

import android.content.Context
import java.io.File

/** This part keeps its files and settings apart from the other parts of the app. MoveIn puts the old app's data in the same places. */
internal val Context.partFiles: File get() = File(filesDir, "m/cloud").apply { mkdirs() }
internal fun Context.partPrefs(name: String, mode: Int = 0) = getSharedPreferences("cloud_$name", mode)
