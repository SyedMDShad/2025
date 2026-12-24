"""The kinds of places in BD Map, and how OpenStreetMap and Overture tags become one of them.

The number is stored in the places file and the word in the map file; Kinds.kt in the app has the same list.
"""
KINDS = {
    1: "city", 2: "town", 3: "village", 4: "area", 5: "island", 6: "locality",
    10: "road",
    20: "mosque", 21: "temple", 22: "church", 23: "pagoda", 24: "madrasa", 25: "graveyard", 26: "eidgah", 27: "shrine",
    30: "school", 31: "college", 32: "university", 33: "training", 34: "library",
    40: "hospital", 41: "clinic", 42: "pharmacy", 43: "doctor", 44: "diagnostic",
    50: "bank", 51: "atm", 52: "money",
    60: "restaurant", 61: "fastfood", 62: "cafe", 63: "bakery", 64: "tea",
    70: "shop", 71: "market", 72: "mall", 73: "grocery", 74: "clothes", 75: "electronics", 76: "mobile", 77: "hardware",
    78: "furniture", 79: "books", 80: "jewellery", 81: "salon", 82: "service",
    90: "fuel", 91: "repair", 92: "parking", 93: "vehicles",
    100: "bus_stop", 101: "bus_station", 102: "train", 103: "metro", 104: "ghat", 105: "airport", 106: "taxi", 107: "airfield",
    110: "hotel", 111: "resort",
    120: "police", 121: "fire", 122: "post", 123: "government", 124: "office", 125: "court", 126: "embassy",
    130: "park", 131: "playground", 132: "sports", 133: "cinema", 134: "attraction", 135: "historic", 136: "beach",
    137: "community",
    140: "toilet", 141: "water_point",
    150: "river", 151: "lake", 152: "bridge", 153: "forest",
    160: "building", 161: "address", 170: "factory", 199: "place",
}
NUM = {v: k for k, v in KINDS.items()}

# How well known a kind is, 0 to 100: the order of search results and which names win on a crowded map.
WEIGHT = {
    "city": 100, "town": 88, "airport": 84, "airfield": 30, "train": 76, "island": 66, "university": 66, "area": 64, "village": 60,
    "metro": 66, "bus_station": 62, "hospital": 60, "ghat": 56, "mall": 54, "market": 50, "college": 50,
    "locality": 46, "river": 48, "bridge": 46, "beach": 56, "historic": 44, "attraction": 50, "embassy": 40, "police": 48,
    "fire": 44, "court": 42, "government": 42, "school": 36, "madrasa": 38, "mosque": 34, "road": 40, "hotel": 36,
    "resort": 38, "clinic": 34, "diagnostic": 34, "fuel": 36, "bank": 34, "pharmacy": 30, "bus_stop": 36, "park": 40,
    "address": 6, "building": 22, "water_point": 8, "toilet": 14,
}


def weight(kind):
    return WEIGHT.get(kind, 26)


_AMENITY = {
    "school": "school", "kindergarten": "school", "prep_school": "school", "college": "college", "university": "university",
    "language_school": "training", "driving_school": "training", "training": "training", "music_school": "training",
    "library": "library", "hospital": "hospital", "clinic": "clinic", "pharmacy": "pharmacy", "doctors": "doctor",
    "dentist": "doctor", "bank": "bank", "atm": "atm", "bureau_de_change": "money", "money_transfer": "money",
    "mobile_money_agent": "money", "payment_centre": "money", "restaurant": "restaurant", "food_court": "restaurant",
    "fast_food": "fastfood", "cafe": "cafe", "ice_cream": "cafe", "marketplace": "market", "fuel": "fuel",
    "parking": "parking", "charging_station": "fuel", "car_wash": "repair", "bus_station": "bus_station", "taxi": "taxi",
    "ferry_terminal": "ghat", "police": "police", "fire_station": "fire", "post_office": "post", "townhall": "government",
    "courthouse": "court", "embassy": "embassy", "community_centre": "community", "social_facility": "community",
    "conference_centre": "community", "events_venue": "community", "arts_centre": "attraction", "theatre": "cinema",
    "cinema": "cinema", "toilets": "toilet", "drinking_water": "water_point", "water_point": "water_point",
    "grave_yard": "graveyard", "madrasa": "madrasa", "prison": "government", "public_building": "government",
    "veterinary": "clinic", "monastery": "pagoda", "car_rental": "vehicles", "studio": "office",
    "public_bath": "toilet", "internet_cafe": "service", "nursing_home": "clinic", "childcare": "school",
    "research_institute": "office",
}
_SHOP = {
    "supermarket": "grocery", "convenience": "grocery", "grocery": "grocery", "general": "grocery", "greengrocer": "grocery",
    "butcher": "grocery", "seafood": "grocery", "dairy": "grocery", "farm": "grocery", "variety_store": "grocery",
    "kiosk": "grocery", "mall": "mall", "department_store": "mall", "clothes": "clothes", "shoes": "clothes",
    "fabric": "clothes", "boutique": "clothes", "fashion": "clothes", "bag": "clothes", "tailor": "service",
    "electronics": "electronics", "computer": "electronics", "appliance": "electronics", "mobile_phone": "mobile",
    "mobile_recharge": "mobile", "hardware": "hardware", "doityourself": "hardware", "electrical": "hardware",
    "paint": "hardware", "trade": "hardware", "building_materials": "hardware", "agrarian": "hardware",
    "furniture": "furniture", "bed": "furniture", "interior_decoration": "furniture", "houseware": "furniture",
    "books": "books", "stationery": "books", "copyshop": "books", "jewelry": "jewellery", "watches": "jewellery",
    "hairdresser": "salon", "beauty": "salon", "cosmetics": "salon", "laundry": "service", "dry_cleaning": "service",
    "car_repair": "repair", "motorcycle_repair": "repair", "tyres": "repair", "car_parts": "repair", "bicycle": "vehicles",
    "car": "vehicles", "motorcycle": "vehicles", "tea": "tea", "bakery": "bakery", "confectionery": "bakery",
    "pastry": "bakery", "chemist": "pharmacy", "medical_supply": "pharmacy", "photo": "service", "ticket": "service",
    "travel_agency": "service", "money_lender": "money",
}


def osm_kind(g, node=True):
    """The kind of an OpenStreetMap object, or None. g is tags.get."""
    am, sh = g("amenity"), g("shop")
    if g("disused") == "yes" or g("abandoned") == "yes":
        return None
    if am == "place_of_worship":
        rel = g("religion")
        return {"hindu": "temple", "buddhist": "pagoda", "christian": "church", "muslim": "mosque"}.get(rel, _worship(g))
    if am in _AMENITY:
        k = _AMENITY[am]
        nm = " ".join(filter(None, (g("name"), g("name:en"), g("name:bn")))).lower()
        if k in ("school", "college") and ("madrasa" in nm or "madrasha" in nm or "madrassa" in nm or "মাদ্রাসা" in nm or "মাদরাসা" in nm):
            return "madrasa"
        return k
    if g("aeroway") == "aerodrome" and (g("name") or g("name:en")):
        return "airport"
    if g("railway") in ("station", "halt"):
        return "metro" if g("station") in ("subway", "light_rail") or g("subway") == "yes" else "train"
    if g("highway") == "bus_stop" or g("public_transport") in ("station", "platform", "stop_position") and g("bus") == "yes":
        return "bus_stop"
    if sh and sh != "no":
        return _SHOP.get(sh, "shop")
    hc = g("healthcare")
    if hc:
        return {"hospital": "hospital", "clinic": "clinic", "centre": "clinic", "pharmacy": "pharmacy",
                "laboratory": "diagnostic", "doctor": "doctor", "dentist": "doctor"}.get(hc, "clinic")
    t = g("tourism")
    if t:
        k = {"hotel": "hotel", "hostel": "hotel", "guest_house": "hotel", "motel": "hotel", "apartment": "hotel",
             "resort": "resort", "attraction": "attraction", "museum": "historic", "viewpoint": "attraction",
             "zoo": "attraction", "theme_park": "attraction", "picnic_site": "attraction", "camp_site": "attraction",
             "gallery": "attraction"}.get(t)
        if k:
            return k
    o = g("office")
    if o:
        return {"government": "government", "diplomatic": "embassy", "educational_institution": "training"}.get(o, "office")
    lz = g("leisure")
    if lz:
        k = {"park": "park", "garden": "park", "nature_reserve": "forest", "playground": "playground", "pitch": "playground",
             "stadium": "sports", "sports_centre": "sports", "fitness_centre": "sports", "resort": "resort",
             "swimming_pool": None}.get(lz)
        if k:
            return k
    if g("historic") in ("monument", "memorial", "castle", "ruins", "archaeological_site", "fort", "building", "palace", "tomb", "mosque"):
        return "historic"
    if g("landuse") in ("cemetery",):
        return "graveyard"
    if g("man_made") == "works" or g("landuse") == "industrial" and g("name"):
        return "factory"
    if g("natural") == "beach":
        return "beach"
    if g("craft"):
        return "service"
    if g("amenity") == "embassy" or g("diplomatic"):
        return "embassy"
    return None


def _worship(g):
    nm = " ".join(filter(None, (g("name"), g("name:en"), g("name:bn")))).lower()
    if any(w in nm for w in ("mandir", "temple", "মন্দির", "kali", "ashram", "আশ্রম")):
        return "temple"
    if any(w in nm for w in ("church", "গির্জা", "গীর্জা")):
        return "church"
    if any(w in nm for w in ("eidgah", "eid gah", "ঈদগাহ", "ঈদগাঁ")):
        return "eidgah"
    if any(w in nm for w in ("mazar", "মাজার", "dargah", "দরগা", "darbar", "দরবার")):
        return "shrine"
    if any(w in nm for w in ("mosque", "masjid", "mosjid", "মসজিদ", "jame", "জামে")):
        return "mosque"
    return "place"


PLACE = {"city": "city", "town": "town", "municipality": "town", "village": "village", "hamlet": "village",
         "suburb": "area", "quarter": "area", "neighbourhood": "area", "borough": "area", "island": "island",
         "islet": "island", "locality": "locality", "isolated_dwelling": "locality", "square": "locality"}

# Overture's basic categories. None = not a place people visit on the ground (online or home businesses): left out.
OVERTURE = {
    "fashion_and_apparel_store": "clothes", "shopping": "shop", "restaurant": "restaurant", "place_of_learning": "school",
    "electronics_store": "electronics", "historic_site": "locality", "education": "school", "college_university": "college",
    "travel_service": "service", "hardware_home_and_garden_store": "hardware", "bank_or_credit_union": "bank",
    "personal_or_beauty_service": "salon", "government_office": "government", "hotel": "hotel", "hospital": "hospital",
    "food_and_beverage_store": "grocery", "technical_service": "service", "corporate_or_business_office": "office",
    "specialty_school": "training", "high_school": "school", "hindu_place_of_worship": "temple", "pharmacy_and_drug_store": "pharmacy",
    "manufacturer": "factory", "lodging": "hotel", "casual_eatery": "restaurant", "diagnostics_imaging_or_lab_service": "diagnostic",
    "educational_service": "training", "health_care": "clinic", "religious_organization": "place", "fast_food_restaurant": "fastfood",
    "cafe": "cafe", "automotive_service": "repair", "auto_dealer": "vehicles", "gym": "sports", "dental_clinic": "doctor",
    "muslim_place_of_worship": "mosque", "vehicle_dealer": "vehicles", "atm": "atm", "park": "park", "tutoring_service": "training",
    "shipping_or_delivery_service": "post", "vehicle_parts_store": "repair", "community_and_government": "government",
    "elementary_school": "school", "printing_service": "books", "sport_or_fitness_facility": "sports", "shopping_mall": "mall",
    "gas_station": "fuel", "books_music_and_video_store": "books", "warehouse_club_store": "shop", "resort": "resort",
    "flowers_and_gifts_store": "shop", "public_transit_facility_or_service": "bus_stop", "specialty_store": "shop",
    "christian_place_of_worship": "church", "personal_care_and_beauty_store": "salon", "preschool": "school",
    "specialized_health_care": "clinic", "coffee_shop": "cafe", "train_station": "train", "farm": "factory",
    "police_station": "police", "attorney_or_law_firm": "office", "arts_crafts_and_hobby_store": "shop",
    "sporting_goods_store": "shop", "research_institute": "office", "campus_building": "building", "library": "library",
    "community_center": "community", "medical_service": "clinic", "outpatient_care_facility": "clinic", "river": "river",
    "physical_medicine_and_rehabilitation": "clinic", "non_alcoholic_beverage_venue": "cafe", "vehicle_service": "repair",
    "animal_and_pet_store": "shop", "stadium_arena": "sports", "bridge": "bridge", "movie_theater": "cinema",
    "middle_school": "school", "vision_or_eye_care_clinic": "doctor", "playground": "playground", "lake": "lake",
    "specialized_medical_facility": "clinic", "cultural_center": "community", "laundry_service": "service",
    "department_store": "mall", "museum": "historic", "convenience_store": "grocery", "event_venue": "community",
    "wholesaler": "shop", "monument": "historic", "airport": "airport", "beach": "beach", "food_and_drink": "restaurant",
    "fire_station": "fire", "post_office": "post", "buddhist_place_of_worship": "pagoda", "smoothie_juice_bar": "cafe",
    "embassy": "embassy", "grocery_store": "grocery", "bakery": "bakery", "dessert_shop": "bakery", "bus_station": "bus_station",
    "toys_and_games_store": "shop", "surgery": "clinic", "surgery_center": "clinic", "behavioral_or_mental_health_clinic": "clinic",
    "animal_or_pet_service": "clinic", "food_service": "restaurant", "zoo": "attraction", "amusement_park": "attraction",
    "social_or_community_service": "community", "supplier_or_distributor": "shop", "financial_service": "office",
}
