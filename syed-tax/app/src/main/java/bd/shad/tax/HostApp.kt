package bd.shad.tax

import android.app.Application
import android.content.Context
import bd.shad.movein.MoveIn
import bd.shad.movein.Old
import java.io.File

/** Starts with the list of old apps whose data belongs here now (see movein/MoveIn.kt). */
class HostApp : Application() {
    override fun onCreate() {
        super.onCreate()
        MoveIn.list = listOf(
            old("loanbook", "Loan Book") { bd.shad.loanbook.Repo.reload(it); bd.shad.loanbook.Reminders.channel(it); bd.shad.loanbook.Reminders.schedule(it) },
            old("gold", "Gold Update") { bd.shad.gold.Repo.reload(it); bd.shad.gold.Alerts.channel(it); bd.shad.gold.Alerts.schedule(it) },
            old("bazar", "Bazar") { bd.shad.bazar.Repo.reload(it) }
        )
    }

    /** The old app's files go to files/<id>/, its settings to <id>_<name>: the places this part reads. */
    private fun old(id: String, name: String, after: (Context) -> Unit) = Old(id, "bd.shad.$id", "$id-build-", name,
        file = { keep(id, it); "$id/$it" }, out = { null }, after = after)

    /** A record already here is never just overwritten: a copy stays in files/<id>/before-move/. */
    private fun keep(id: String, path: String) {
        val now = File(filesDir, "$id/$path")
        if (now.exists() && path.endsWith(".json")) now.copyTo(File(filesDir, "$id/before-move/${System.currentTimeMillis()}-${now.name}"), overwrite = true)
    }
}
