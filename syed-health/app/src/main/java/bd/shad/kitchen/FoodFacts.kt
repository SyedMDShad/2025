package bd.shad.kitchen

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A product as Open Food Facts (a free, open food database) describes it. */
data class Product(
    val code: String,
    val name: String,
    val brand: String,
    val ingredients: String,
    val additives: List<String>,
    val labels: List<String>,
    val image: String?
)

/**
 * Looks up a barcode in Open Food Facts. It is free and needs no account.
 * Many products sold in Bangladesh are not in it, so "not found" is common.
 */
object FoodFacts {
    private const val FIELDS = "product_name,product_name_en,brands,ingredients_text,ingredients_text_en,additives_tags,labels_tags,image_front_small_url"

    sealed class Result {
        data class Found(val product: Product) : Result()
        data object NotFound : Result()
        data class Failed(val why: String) : Result()
    }

    fun isBarcode(s: String): Boolean = s.trim().matches(Regex("""\d{8,14}"""))

    fun lookup(code: String): Result {
        val c = code.trim()
        if (!isBarcode(c)) return Result.Failed("A barcode has 8 to 14 digits.")
        return runCatching {
            val conn = URL("https://world.openfoodfacts.org/api/v2/product/$c.json?fields=$FIELDS").openConnection() as HttpURLConnection
            conn.connectTimeout = 15000; conn.readTimeout = 20000
            conn.setRequestProperty("User-Agent", "SYEDKitchen/1.0 (Android app)")
            conn.setRequestProperty("Accept", "application/json")
            try {
                val code2 = conn.responseCode
                val body = (if (code2 in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                when {
                    code2 == 404 -> Result.NotFound
                    code2 !in 200..299 -> Result.Failed("The food database answered $code2.")
                    else -> parse(c, body)
                }
            } finally { conn.disconnect() }
        }.getOrElse { Result.Failed("No internet, or the food database could not be reached.") }
    }

    /** Pure parsing, kept apart so it can be tested without the internet. */
    fun parse(code: String, body: String): Result {
        val o = runCatching { JSONObject(body) }.getOrNull() ?: return Result.Failed("The food database sent an answer the app could not read.")
        if (o.optInt("status", 0) != 1) return Result.NotFound
        val p = o.optJSONObject("product") ?: return Result.NotFound
        val name = p.optString("product_name_en").ifBlank { p.optString("product_name") }.trim()
        val ing = p.optString("ingredients_text_en").ifBlank { p.optString("ingredients_text") }.trim()
        return Result.Found(
            Product(
                code = code,
                name = name.ifBlank { "Product $code" },
                brand = p.optString("brands").split(',').firstOrNull()?.trim().orEmpty(),
                ingredients = ing,
                additives = p.optJSONArray("additives_tags").strings(),
                labels = p.optJSONArray("labels_tags").strings(),
                image = p.optString("image_front_small_url").takeIf { it.startsWith("https://") }
            )
        )
    }
}
