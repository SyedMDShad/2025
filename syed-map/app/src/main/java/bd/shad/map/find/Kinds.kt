package bd.shad.map.find

/** The chips under the search field. [words] are what people type for them, in both languages. */
enum class Group(val label: String, val kinds: List<Int>, vararg val words: String) {
    FOOD("Food", listOf(60, 61, 62, 63, 64), "food", "restaurant", "hotel khabar", "খাবার", "রেস্টুরেন্ট", "রেস্তোরাঁ", "cafe", "fast food"),
    MOSQUE("Mosque", listOf(20, 26), "mosque", "masjid", "mosjid", "মসজিদ"),
    HOSPITAL("Hospital", listOf(40, 41, 43, 44), "hospital", "clinic", "doctor", "হাসপাতাল", "ক্লিনিক", "ডাক্তার"),
    PHARMACY("Pharmacy", listOf(42), "pharmacy", "medicine", "ফার্মেসি", "ফার্মেসী", "ঔষধ", "ওষুধ"),
    FUEL("Fuel", listOf(90), "fuel", "petrol", "petrol pump", "cng", "filling station", "পেট্রোল", "পেট্রোল পাম্প", "তেল পাম্প", "পাম্প"),
    ATM("ATM", listOf(51), "atm", "booth", "এটিএম", "বুথ"),
    BANK("Bank", listOf(50, 52), "bank", "ব্যাংক"),
    SHOP("Shops", listOf(70, 71, 72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 82), "shop", "shops", "market", "bazar", "দোকান", "বাজার", "মার্কেট"),
    HOTEL("Hotel", listOf(110, 111), "hotel", "resort", "guest house", "হোটেল", "রিসোর্ট"),
    TRANSPORT("Bus and train", listOf(100, 101, 102, 103, 104, 105, 106), "bus stop", "bus stand", "station", "launch ghat", "বাস স্ট্যান্ড", "স্টেশন", "ঘাট"),
    REPAIR("Repair", listOf(91), "repair", "garage", "mechanic", "গ্যারেজ", "মেকানিক"),
    POLICE("Police", listOf(120, 121), "police", "thana", "fire service", "থানা", "পুলিশ", "ফায়ার সার্ভিস"),
    TOILET("Toilet", listOf(140), "toilet", "washroom", "টয়লেট", "টয়লেট"),
    EDUCATION("Education", listOf(24, 30, 31, 32, 33, 34), "school", "college", "madrasa", "স্কুল", "কলেজ", "মাদ্রাসা"),
    PARK("Park", listOf(130, 131, 134, 136), "park", "পার্ক")
}

object Kinds {
    private val LABELS = mapOf(
        1 to "City", 2 to "Town", 3 to "Village", 4 to "Area", 5 to "Island", 6 to "Locality", 10 to "Road",
        20 to "Mosque", 21 to "Temple", 22 to "Church", 23 to "Pagoda", 24 to "Madrasa", 25 to "Graveyard", 26 to "Eidgah", 27 to "Shrine",
        30 to "School", 31 to "College", 32 to "University", 33 to "Training centre", 34 to "Library",
        40 to "Hospital", 41 to "Clinic", 42 to "Pharmacy", 43 to "Doctor", 44 to "Diagnostic centre",
        50 to "Bank", 51 to "ATM", 52 to "Money service", 60 to "Restaurant", 61 to "Fast food", 62 to "Cafe", 63 to "Bakery and sweets", 64 to "Tea stall",
        70 to "Shop", 71 to "Market", 72 to "Shopping mall", 73 to "Grocery", 74 to "Clothes", 75 to "Electronics", 76 to "Mobile shop",
        77 to "Hardware", 78 to "Furniture", 79 to "Books and print", 80 to "Jewellery", 81 to "Salon and beauty", 82 to "Service",
        90 to "Fuel station", 91 to "Repair", 92 to "Parking", 93 to "Vehicle shop", 100 to "Bus stop", 101 to "Bus station",
        102 to "Railway station", 103 to "Metro station", 104 to "Ghat", 105 to "Airport", 106 to "Taxi and CNG", 107 to "Airfield without flights", 110 to "Hotel", 111 to "Resort",
        120 to "Police", 121 to "Fire service", 122 to "Post and courier", 123 to "Government office", 124 to "Office", 125 to "Court", 126 to "Embassy",
        130 to "Park", 131 to "Playground", 132 to "Sports", 133 to "Cinema and theatre", 134 to "Attraction", 135 to "Historic place",
        136 to "Beach", 137 to "Community place", 140 to "Toilet", 141 to "Drinking water", 150 to "River", 151 to "Lake", 152 to "Bridge",
        153 to "Forest", 160 to "Building", 161 to "Address", 170 to "Factory", 199 to "Place"
    )

    fun label(kind: Int) = LABELS[kind] ?: "Place"

    /** Kinds he can choose from when he adds a place himself. */
    val CHOICES = LABELS.keys.filter { it !in listOf(1, 2, 10, 105, 150, 151, 153, 161) }

    fun group(kind: Int): Group? = Group.entries.firstOrNull { kind in it.kinds }

    /** Settlements and areas, not something with a door. */
    fun isArea(kind: Int) = kind in 1..6
}
