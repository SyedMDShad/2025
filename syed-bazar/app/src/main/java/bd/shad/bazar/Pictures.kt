package bd.shad.bazar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/** Each item's own small picture: the product photo from the price feed when there is one, otherwise its own emoji. */
private val EMOJI = listOf(
    "sweet potato" to "🍠", "potato" to "🥔", "onion" to "🧅", "garlic" to "🧄", "ginger" to "🫚", "green chili" to "🌶️", "dry red chili" to "🌶️",
    "tomato" to "🍅", "brinjal" to "🍆", "cauliflower" to "🥦", "broccoli" to "🥦", "cabbage" to "🥬", "baby corn" to "🌽", "corn" to "🌽",
    "mushroom" to "🍄", "peas" to "🫛", "bean" to "🫛", "okra" to "🫑", "capsicum" to "🫑", "pumpkin" to "🎃", "cucumber" to "🥒", "gourd" to "🥒",
    "carrot" to "🥕", "radish leaves" to "🥬", "radish" to "🥕", "turnip" to "🥕", "beetroot" to "🍠", "papaya" to "🥭", "banana" to "🍌", "plantain" to "🍌",
    "taro" to "🥔", "yam" to "🥔", "drumstick" to "🍗", "coriander leaves" to "🌿", "mint" to "🌿", "spring onion" to "🌿", "garlic leaves" to "🌿",
    "lemon" to "🍋", "lettuce" to "🥬", "green mango" to "🥭", "mango" to "🥭", "water lily" to "🪷", "leaves" to "🥬", "spinach" to "🥬", "amaranth" to "🥬",
    "greens" to "🥬", "green apple" to "🍏", "apple" to "🍎", "orange" to "🍊", "malta" to "🍊", "grapes" to "🍇", "pear" to "🍐", "pomegranate" to "🍎",
    "pineapple" to "🍍", "guava" to "🍈", "watermelon" to "🍉", "melon" to "🍈", "jackfruit" to "🍈", "litchi" to "🍒", "plum" to "🫐", "jujube" to "🫒",
    "coconut oil" to "🥥", "coconut" to "🥥", "dates" to "🌴", "kiwi" to "🥝", "dragon" to "🐉", "strawberry" to "🍓", "pomelo" to "🍊", "amla" to "🫒",
    "tamarind" to "🫘", "prawn" to "🦐", "shrimp" to "🦐", "shutki" to "🐠", "dried fish" to "🐠", "tuna" to "🥫", "fish" to "🐟", "pomfret" to "🐟",
    "coral" to "🐟", "carp" to "🐟", "nuggets" to "🍗", "sausage" to "🌭", "chicken egg" to "🥚", "egg" to "🥚", "liver" to "🥩", "chicken" to "🍗",
    "beef" to "🥩", "mutton" to "🥩", "goat" to "🥩", "lamb" to "🥩", "duck" to "🦆", "pigeon" to "🕊️", "turkey" to "🦃",
    "milk powder" to "🥛", "condensed" to "🥫", "milk" to "🥛", "yogurt" to "🥣", "butter" to "🧈", "cheese" to "🧀", "ghee" to "🧈", "laban" to "🥛",
    "puffed rice" to "🍿", "popped rice" to "🍿", "flattened rice" to "🍚", "rice flour" to "🌾", "rice" to "🍚", "lentil" to "🫘", "dal" to "🫘",
    "chickpea" to "🫘", "gram" to "🫘", "atta" to "🌾", "maida" to "🌾", "flour" to "🌾", "semolina" to "🌾", "oats" to "🥣", "sago" to "⚪",
    "semai" to "🍜", "vermicelli" to "🍜", "noodles" to "🍜", "pasta" to "🍝", "olive" to "🫒", "dalda" to "🧈", "oil" to "🫗",
    "turmeric" to "🟡", "chili powder" to "🌶️", "cardamom" to "🌿", "cinnamon" to "🪵", "clove" to "🌰", "bay leaf" to "🍃", "pepper" to "⚫",
    "masala" to "🍛", "paste" to "🫙", "raisin" to "🍇", "cashew" to "🥜", "almond" to "🌰", "peanut butter" to "🥜", "peanut" to "🥜", "pistachio" to "🥜",
    "walnut" to "🌰", "saffron" to "🌸", "salt" to "🧂", "sauce" to "🥫", "ketchup" to "🥫", "mayonnaise" to "🫙", "vinegar" to "🍶", "custard" to "🍮",
    "pudding" to "🍮", "jelly" to "🍮", "rose water" to "🌹", "essence" to "🍶", "sugar" to "🍬", "molasses" to "🟫", "jaggery" to "🟫", "honey" to "🍯",
    "glucose" to "🥄", "tea strainer" to "🍵", "green tea" to "🍵", "tea" to "🍵", "coffee" to "☕", "horlicks" to "🥤", "boost" to "🥤", "tang" to "🍊",
    "drinking water" to "💧", "soft drink" to "🥤", "juice" to "🧃", "energy drink" to "⚡", "milk drink" to "🥛", "sharbat" to "🍹",
    "biscuit" to "🍪", "cookies" to "🍪", "chanachur" to "🥨", "chips" to "🥔", "bread" to "🍞", "bun" to "🥯", "cake" to "🍰", "chocolate spread" to "🍫",
    "chocolate" to "🍫", "candy" to "🍬", "jam" to "🍯", "cornflakes" to "🥣", "cereal" to "🥣", "sweets" to "🍮", "sandesh" to "🍮", "nimki" to "🥨",
    "popcorn" to "🍿", "ice cream" to "🍦", "pickle" to "🫙", "cup noodles" to "🍜", "soup" to "🥣", "paratha" to "🫓", "samosa" to "🥟", "fries" to "🍟",
    "snack mix" to "🥟", "diaper" to "🧷", "wipes" to "🧻", "formula" to "🍼", "cerelac" to "🥣", "feeder" to "🍼", "baby" to "👶",
    "toilet cleaner" to "🚽", "cleaner" to "🧴", "dishwash" to "🍽️", "detergent" to "🧺", "laundry" to "🧺", "bleaching" to "🧴", "antiseptic" to "🧴",
    "hand wash" to "🧼", "sanitizer" to "🧴", "mosquito coil" to "🌀", "insect spray" to "🦟", "cockroach" to "🪳", "rat" to "🐀", "air freshener" to "🌸",
    "naphthalene" to "⚪", "tissue" to "🧻", "kitchen towel" to "🧻", "garbage" to "🗑️", "scrubber" to "🧽", "soap" to "🧼", "shampoo" to "🧴",
    "conditioner" to "🧴", "toothpaste" to "🪥", "toothbrush" to "🪥", "miswak" to "🪵", "hair oil" to "💆", "shaving" to "🪒", "razor" to "🪒",
    "lotion" to "🧴", "face wash" to "🧴", "petroleum" to "🫙", "lip balm" to "💄", "deodorant" to "🧴", "attar" to "🌹", "napkin" to "🩲",
    "cotton" to "☁️", "nail cutter" to "✂️", "comb" to "🪮", "napa" to "💊", "saline" to "💧", "antacid" to "💊", "omeprazole" to "💊",
    "antihistamine" to "💊", "vitamin" to "💊", "bandage" to "🩹", "thermometer" to "🌡️", "mask" to "😷", "bp machine" to "🩺", "strip" to "🩸",
    "jug" to "🫖", "water bottle" to "🍶", "water filter" to "💧", "sieve" to "🥣", "boti" to "🔪", "knife" to "🔪", "scissors" to "✂️",
    "grinding" to "🪨", "mortar" to "🪨", "bowl" to "🥣", "plate" to "🍽️", "drinking glass" to "🥛", "mug" to "☕", "cup" to "☕", "spoon" to "🥄",
    "ladle" to "🥄", "wok" to "🍳", "fry pan" to "🍳", "pot" to "🍲", "pressure cooker" to "♨️", "rice cooker" to "🍚", "blender" to "🌀",
    "flask" to "🧉", "tiffin" to "🍱", "container" to "🫙", "chopping" to "🪵", "lighter" to "🔥", "matchbox" to "🔥", "lpg" to "🔥", "foil" to "🧻",
    "cling" to "🧻", "zip lock" to "👜", "broom" to "🧹", "mop" to "🧹", "bucket" to "🪣", "bodna" to "🫖", "basin" to "🥣", "basket" to "🧺",
    "rope" to "🪢", "mosquito net" to "🦟", "mattress" to "🛏️", "pillow" to "🛏️", "bed sheet" to "🛏️", "blanket" to "🛌", "quilt" to "🛌",
    "kantha" to "🛌", "gamcha" to "🧣", "towel" to "🧖", "doormat" to "🟫", "prayer mat" to "🕌", "chair" to "🪑", "stool" to "🪑", "table" to "🪑",
    "hanger" to "👔", "clip" to "📎", "rack" to "🗄️", "padlock" to "🔒", "fan" to "🌀", "bulb" to "💡", "tube light" to "💡", "light" to "🔦",
    "battery" to "🔋", "plug" to "🔌", "switch" to "🔘", "kettle" to "🫖", "iron" to "👔", "exercise book" to "📓", "pen" to "🖊️", "pencil" to "✏️",
    "eraser" to "🧽", "paper" to "📄", "marker" to "🖍️", "envelope" to "✉️", "glue" to "🧴", "tape" to "📼",
)

fun itemEmoji(item: Item?): String {
    if (item == null) return "📝"
    val en = item.en.lowercase()
    return EMOJI.firstOrNull { en.contains(it.first) }?.second ?: (Catalog.category(item.cat)?.icon ?: "🛒")
}

@Composable
fun ItemPicture(item: Item?, size: Int = 48) {
    val url = item?.let { Prices.picture(it.id) }
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp)).background(C.Leaf.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        Text(itemEmoji(item), fontSize = (size * 0.5).sp)
        if (url != null) AsyncImage(model = url, contentDescription = item?.name, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().background(Color.Transparent))
    }
}

@Composable
fun LinePicture(l: ListItem, size: Int = 40) = ItemPicture(l.item, size)
