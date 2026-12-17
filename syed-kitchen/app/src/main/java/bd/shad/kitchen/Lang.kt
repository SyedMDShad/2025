package bd.shad.kitchen

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Bangla is the default; Settings can switch the app to English. The choice is kept across updates. */
object L {
    var bn by mutableStateOf(true)

    fun load() { bn = Repo.prefs.getBoolean("lang_bn", true); loadPeople() }
    fun set(v: Boolean) { bn = v; Repo.prefs.edit().putBoolean("lang_bn", v).apply() }

    fun t(en: String, bn: String): String = if (this.bn) bn else en

    private val cats = mapOf(
        "Rice & Biryani" to "ভাত ও বিরিয়ানি", "Curry" to "তরকারি", "Fish" to "মাছ", "Meat" to "মাংস",
        "Vegetables & Dal" to "সবজি ও ডাল", "Bhorta" to "ভর্তা", "Snacks" to "নাস্তা", "Sweets" to "মিষ্টি",
        "Drinks" to "পানীয়", "Breakfast" to "সকালের নাস্তা", "World" to "বিদেশি",
        "Bangladeshi" to "বাংলাদেশি", "Indian" to "ভারতীয়",
        "All" to "সব", "Favourites" to "প্রিয়", "My recipes" to "আমার রেসিপি"
    )

    /** Display name for a stored category, cuisine or filter key. The stored value itself stays English. */
    fun cat(key: String): String = if (bn) cats[key] ?: key else key

    fun status(s: HalalStatus): String = if (!bn) s.label else when (s) {
        HalalStatus.HALAL -> "হালাল"; HalalStatus.HARAM -> "হারাম"
        HalalStatus.DOUBTFUL -> "সন্দেহজনক"; HalalStatus.UNKNOWN -> "তালিকায় নেই"
    }

    private val titles = mapOf(
        "murgir-jhol" to "মুরগির ঝোল", "beef-kala-bhuna" to "গরুর কালা ভুনা", "mutton-rezala" to "খাসির রেজালা",
        "chicken-roast" to "বিয়েবাড়ির মুরগির রোস্ট", "kacchi-biryani" to "কাচ্চি বিরিয়ানি", "morog-polao" to "মোরগ পোলাও",
        "bhuna-khichuri" to "ভুনা খিচুড়ি", "plain-polao" to "সাদা পোলাও", "shorshe-ilish" to "সর্ষে ইলিশ",
        "rui-kalia" to "রুই মাছের কালিয়া", "chingri-malai" to "চিংড়ি মালাইকারি", "dim-bhuna" to "ডিম ভুনা",
        "masoor-dal" to "মসুর ডাল", "labra" to "লাবড়া", "lal-shak" to "লাল শাক ভাজি", "aloo-bhorta" to "আলু ভর্তা",
        "begun-bhorta" to "বেগুন ভর্তা", "shutki-bhorta" to "শুঁটকি ভর্তা", "chotpoti" to "চটপটি", "piyaju" to "পিঁয়াজু",
        "beguni" to "বেগুনি", "haleem" to "গরুর হালিম", "payesh" to "পায়েস", "shemai" to "সেমাই", "firni" to "ফিরনি",
        "bhapa-pitha" to "ভাপা পিঠা", "borhani" to "বোরহানি", "doodh-cha" to "দুধ চা", "mango-lassi" to "আমের লাচ্ছি",
        "bangla-omelette" to "ডিম ভাজি", "suji-halwa" to "সুজির হালুয়া", "butter-chicken" to "বাটার চিকেন",
        "chicken-fried-rice" to "চিকেন ফ্রাইড রাইস", "chowmein" to "চিকেন চাউমিন", "shawarma" to "চিকেন শর্মা",
        "bolognese" to "স্প্যাগেটি বোলোনিজ", "pancakes" to "প্যানকেক", "chocolate-cake" to "চকলেট কেক",
        "thai-soup" to "থাই চিকেন স্যুপ"
    )

    fun bnTitle(id: String): String? = titles[id.removePrefix("s-")]

    /** Built-in recipes show their Bangla name; her own recipes show what she wrote. */
    fun title(r: Recipe): String = if (bn && r.builtIn) bnTitle(r.id) ?: r.title else r.title

    /** Western digits shown as Bangla digits when the app is in Bangla. */
    fun digits(s: String): String = if (!bn) s else buildString { s.forEach { c -> append(if (c in '0'..'9') '০' + (c - '0') else c) } }
    private fun bnOf(r: Recipe): Bn.R? = if (bn && r.builtIn) Bn.recipes[r.id.removePrefix("s-")] else null
    fun about(r: Recipe): String = bnOf(r)?.about ?: r.about
    fun ingredients(r: Recipe): List<String> = bnOf(r)?.ing ?: r.ingredients
    fun steps(r: Recipe): List<String> = bnOf(r)?.steps ?: r.steps
    fun notes(r: Recipe): String = bnOf(r)?.notes ?: r.notes
    /** Halal guide text (notes and word titles) in Bangla; E-number names stay as printed on labels. */
    fun hn(s: String): String = if (bn) Bn.halal[s] ?: s else s
    /** How many people the amounts are shown for. Starts at 2 and remembers the last choice. */
    var people by mutableStateOf(2)
    fun loadPeople() { people = Repo.prefs.getInt("people", 2).coerceIn(1, 99) }
    fun choosePeople(v: Int) { people = v.coerceIn(1, 99); Repo.prefs.edit().putInt("people", people).apply() }
}
