package bd.shad.kitchen

/**
 * Offline halal guidance for food additives (E-numbers) and common ingredient words.
 *
 * Compiled from the widely used consumer guides of halal bodies (IFANCA, JAKIM, MUI and the
 * Halal Food Authority E-number lists) and the EU additive names. Where these guides differ,
 * the more careful answer is shown with a note. It is guidance only: the product's label,
 * its halal certificate or a scholar has the final word.
 */
enum class HalalStatus(val label: String, val rank: Int) {
    HALAL("Halal", 0), UNKNOWN("Not in list", 1), DOUBTFUL("Doubtful", 2), HARAM("Haram", 3)
}

data class Finding(val key: String, val title: String, val status: HalalStatus, val note: String)

data class Verdict(
    val status: HalalStatus,
    val findings: List<Finding>,
    val labelledHalal: Boolean,
    val headline: String,
    val explain: String
)

object HalalDb {
    data class ENum(val code: String, val name: String, val status: HalalStatus, val note: String)

    private const val ANIMAL = "Can come from plants or from animal fat. Halal only if the source is plant or halal-slaughtered animal; look for a halal logo."
    private const val PLANT_OK = "Usually made from plants or minerals."
    private const val SYNTH = "Made by chemical synthesis."
    private const val COLOUR = "Synthetic food colour."
    private const val NUCLEO = "Often made by fermentation, but can come from meat or fish. Halal if the source is plant, fermentation or halal meat."

    // code | name | H (halal) D (doubtful) X (haram) | note
    private const val TABLE = """
E100|Curcumin (turmeric)|H|$PLANT_OK
E101|Riboflavin (vitamin B2)|H|Usually made by fermentation. Rarely from liver; then doubtful.
E102|Tartrazine|H|$COLOUR
E104|Quinoline yellow|H|$COLOUR
E110|Sunset yellow|H|$COLOUR
E120|Carmine (cochineal)|X|Red colour made from crushed cochineal insects. Most halal bodies treat it as haram; some Maliki scholars allow it.
E122|Carmoisine|H|$COLOUR
E123|Amaranth|H|$COLOUR
E124|Ponceau 4R|H|$COLOUR
E127|Erythrosine|H|$COLOUR
E129|Allura red|H|$COLOUR
E131|Patent blue V|H|$COLOUR
E132|Indigo carmine|H|Synthetic colour (not from insects, despite the name).
E133|Brilliant blue|H|$COLOUR
E140|Chlorophylls|H|From green plants.
E141|Copper chlorophylls|H|From green plants.
E142|Green S|H|$COLOUR
E150a|Plain caramel|H|Burnt sugar.
E150b|Caustic sulphite caramel|H|Burnt sugar.
E150c|Ammonia caramel|H|Burnt sugar.
E150d|Sulphite ammonia caramel|H|Burnt sugar.
E151|Brilliant black|H|$COLOUR
E153|Vegetable carbon|H|Charcoal from plants.
E155|Brown HT|H|$COLOUR
E160a|Carotenes|H|From plants or algae. Some colour mixes use gelatin as a carrier; check the label.
E160b|Annatto|H|From annatto seeds.
E160c|Paprika extract|H|From paprika.
E160d|Lycopene|H|From tomatoes or fungi.
E160e|Beta-apo-8'-carotenal|H|$SYNTH
E161b|Lutein|H|From marigold flowers.
E161g|Canthaxanthin|H|$SYNTH
E162|Beetroot red|H|From beetroot.
E163|Anthocyanins|H|From grapes skins, berries and other fruit.
E170|Calcium carbonate|H|Mineral.
E171|Titanium dioxide|H|Mineral (banned in the EU for health reasons, but not haram).
E172|Iron oxides|H|Mineral.
E173|Aluminium|H|Metal.
E174|Silver|H|Metal.
E175|Gold|H|Metal.
E200|Sorbic acid|H|$SYNTH
E202|Potassium sorbate|H|$SYNTH
E203|Calcium sorbate|H|$SYNTH
E210|Benzoic acid|H|$SYNTH
E211|Sodium benzoate|H|$SYNTH
E212|Potassium benzoate|H|$SYNTH
E213|Calcium benzoate|H|$SYNTH
E214|Ethyl p-hydroxybenzoate|H|$SYNTH
E218|Methyl p-hydroxybenzoate|H|$SYNTH
E220|Sulphur dioxide|H|$SYNTH
E221|Sodium sulphite|H|$SYNTH
E222|Sodium bisulphite|H|$SYNTH
E223|Sodium metabisulphite|H|$SYNTH
E224|Potassium metabisulphite|H|$SYNTH
E226|Calcium sulphite|H|$SYNTH
E228|Potassium bisulphite|H|$SYNTH
E234|Nisin|H|Made by bacteria.
E235|Natamycin|H|Made by bacteria.
E239|Hexamine|H|$SYNTH
E249|Potassium nitrite|H|$SYNTH
E250|Sodium nitrite|H|$SYNTH
E251|Sodium nitrate|H|$SYNTH
E252|Potassium nitrate|H|$SYNTH
E260|Acetic acid|H|Vinegar acid.
E261|Potassium acetate|H|$SYNTH
E262|Sodium acetates|H|$SYNTH
E263|Calcium acetate|H|$SYNTH
E270|Lactic acid|H|Made by fermentation.
E280|Propionic acid|H|$SYNTH
E281|Sodium propionate|H|$SYNTH
E282|Calcium propionate|H|$SYNTH
E283|Potassium propionate|H|$SYNTH
E290|Carbon dioxide|H|Gas.
E296|Malic acid|H|$SYNTH
E297|Fumaric acid|H|$SYNTH
E300|Ascorbic acid (vitamin C)|H|$SYNTH
E301|Sodium ascorbate|H|$SYNTH
E302|Calcium ascorbate|H|$SYNTH
E304|Ascorbyl palmitate|H|Vitamin C joined to palm fat.
E306|Tocopherols (vitamin E)|H|From vegetable oils.
E307|Alpha-tocopherol|H|$SYNTH
E308|Gamma-tocopherol|H|$SYNTH
E309|Delta-tocopherol|H|$SYNTH
E310|Propyl gallate|H|$SYNTH
E315|Erythorbic acid|H|$SYNTH
E316|Sodium erythorbate|H|$SYNTH
E319|TBHQ|H|$SYNTH
E320|BHA|H|$SYNTH
E321|BHT|H|$SYNTH
E322|Lecithin|H|Usually from soya or sunflower. Rarely from eggs, which is also halal.
E325|Sodium lactate|H|$SYNTH
E326|Potassium lactate|H|$SYNTH
E327|Calcium lactate|H|$SYNTH
E330|Citric acid|H|Made by fermentation.
E331|Sodium citrates|H|$SYNTH
E332|Potassium citrates|H|$SYNTH
E333|Calcium citrates|H|$SYNTH
E334|Tartaric acid|H|Often a by-product of wine making, but it is no longer wine; most halal bodies accept it.
E335|Sodium tartrates|H|See E334.
E336|Potassium tartrates (cream of tartar)|H|See E334.
E337|Sodium potassium tartrate|H|See E334.
E338|Phosphoric acid|H|Mineral acid.
E339|Sodium phosphates|H|Mineral.
E340|Potassium phosphates|H|Mineral.
E341|Calcium phosphates|H|Mineral.
E343|Magnesium phosphates|H|Mineral.
E350|Sodium malates|H|$SYNTH
E351|Potassium malate|H|$SYNTH
E352|Calcium malates|H|$SYNTH
E353|Metatartaric acid|H|See E334.
E354|Calcium tartrate|H|See E334.
E355|Adipic acid|H|$SYNTH
E363|Succinic acid|H|$SYNTH
E380|Triammonium citrate|H|$SYNTH
E385|Calcium disodium EDTA|H|$SYNTH
E392|Rosemary extract|H|From rosemary.
E400|Alginic acid|H|From seaweed.
E401|Sodium alginate|H|From seaweed.
E402|Potassium alginate|H|From seaweed.
E403|Ammonium alginate|H|From seaweed.
E404|Calcium alginate|H|From seaweed.
E405|Propane-1,2-diol alginate|H|From seaweed.
E406|Agar|H|From seaweed. A good plant swap for gelatin.
E407|Carrageenan|H|From seaweed.
E407a|Processed eucheuma seaweed|H|From seaweed.
E410|Locust bean gum|H|From carob seeds.
E412|Guar gum|H|From guar beans.
E413|Tragacanth|H|Plant gum.
E414|Gum arabic|H|Acacia tree gum.
E415|Xanthan gum|H|Made by fermentation.
E416|Karaya gum|H|Plant gum.
E417|Tara gum|H|Plant gum.
E418|Gellan gum|H|Made by fermentation.
E420|Sorbitol|H|From corn or fruit sugar.
E421|Mannitol|H|$PLANT_OK
E422|Glycerol (glycerine)|D|$ANIMAL
E425|Konjac|H|From konjac root.
E426|Soybean hemicellulose|H|From soya.
E427|Cassia gum|H|Plant gum.
E430|Polyoxyethylene (8) stearate|D|$ANIMAL
E431|Polyoxyethylene (40) stearate|D|$ANIMAL
E432|Polysorbate 20|D|$ANIMAL
E433|Polysorbate 80|D|$ANIMAL
E434|Polysorbate 40|D|$ANIMAL
E435|Polysorbate 60|D|$ANIMAL
E436|Polysorbate 65|D|$ANIMAL
E440|Pectin|H|From fruit.
E441|Gelatine|D|Mostly made from pig skin or from cattle not slaughtered the halal way. Avoid unless it says halal, fish or bovine halal gelatine.
E442|Ammonium phosphatides|H|Usually from rapeseed oil.
E444|Sucrose acetate isobutyrate|H|$SYNTH
E445|Glycerol esters of wood rosins|D|Glycerol part may come from animal fat.
E450|Diphosphates|H|Mineral.
E451|Triphosphates|H|Mineral.
E452|Polyphosphates|H|Mineral.
E459|Beta-cyclodextrin|H|From starch.
E460|Cellulose|H|From plants.
E461|Methyl cellulose|H|From plants.
E463|Hydroxypropyl cellulose|H|From plants.
E464|Hydroxypropyl methyl cellulose|H|From plants.
E465|Ethyl methyl cellulose|H|From plants.
E466|Carboxymethyl cellulose|H|From plants.
E468|Crosslinked carboxymethyl cellulose|H|From plants.
E469|Enzymatically hydrolysed CMC|H|From plants.
E470a|Sodium, potassium and calcium salts of fatty acids|D|$ANIMAL
E470b|Magnesium salts of fatty acids|D|$ANIMAL
E471|Mono- and diglycerides of fatty acids|D|$ANIMAL
E472a|Acetic acid esters of mono- and diglycerides|D|$ANIMAL
E472b|Lactic acid esters of mono- and diglycerides|D|$ANIMAL
E472c|Citric acid esters of mono- and diglycerides|D|$ANIMAL
E472d|Tartaric acid esters of mono- and diglycerides|D|$ANIMAL
E472e|DATEM|D|$ANIMAL
E472f|Mixed esters of mono- and diglycerides|D|$ANIMAL
E473|Sucrose esters of fatty acids|D|$ANIMAL
E474|Sucroglycerides|D|$ANIMAL
E475|Polyglycerol esters of fatty acids|D|$ANIMAL
E476|Polyglycerol polyricinoleate (PGPR)|H|Made from castor oil.
E477|Propane-1,2-diol esters of fatty acids|D|$ANIMAL
E479b|Thermally oxidised soya oil|H|From soya oil.
E481|Sodium stearoyl lactylate|D|$ANIMAL
E482|Calcium stearoyl lactylate|D|$ANIMAL
E483|Stearyl tartrate|D|$ANIMAL
E491|Sorbitan monostearate|D|$ANIMAL
E492|Sorbitan tristearate|D|$ANIMAL
E493|Sorbitan monolaurate|D|$ANIMAL
E494|Sorbitan monooleate|D|$ANIMAL
E495|Sorbitan monopalmitate|D|$ANIMAL
E500|Sodium carbonates (baking soda)|H|Mineral.
E501|Potassium carbonates|H|Mineral.
E503|Ammonium carbonates|H|Mineral.
E504|Magnesium carbonates|H|Mineral.
E507|Hydrochloric acid|H|Mineral acid.
E508|Potassium chloride|H|Mineral.
E509|Calcium chloride|H|Mineral.
E511|Magnesium chloride|H|Mineral.
E512|Stannous chloride|H|Mineral.
E513|Sulphuric acid|H|Mineral acid.
E514|Sodium sulphates|H|Mineral.
E515|Potassium sulphates|H|Mineral.
E516|Calcium sulphate|H|Mineral.
E517|Ammonium sulphate|H|Mineral.
E520|Aluminium sulphate|H|Mineral.
E524|Sodium hydroxide|H|Mineral.
E525|Potassium hydroxide|H|Mineral.
E526|Calcium hydroxide|H|Mineral.
E527|Ammonium hydroxide|H|Mineral.
E528|Magnesium hydroxide|H|Mineral.
E529|Calcium oxide|H|Mineral.
E530|Magnesium oxide|H|Mineral.
E535|Sodium ferrocyanide|H|Mineral.
E536|Potassium ferrocyanide|H|Mineral.
E538|Calcium ferrocyanide|H|Mineral.
E541|Sodium aluminium phosphate|H|Mineral.
E542|Bone phosphate|D|Made from animal bones. Halal only from halal-slaughtered animals.
E551|Silicon dioxide|H|Mineral.
E552|Calcium silicate|H|Mineral.
E553a|Magnesium silicate|H|Mineral.
E553b|Talc|H|Mineral.
E554|Sodium aluminium silicate|H|Mineral.
E555|Potassium aluminium silicate|H|Mineral.
E556|Calcium aluminium silicate|H|Mineral.
E558|Bentonite|H|Clay.
E559|Aluminium silicate (kaolin)|H|Clay.
E570|Stearic acid (fatty acids)|D|$ANIMAL
E572|Magnesium stearate|D|$ANIMAL
E574|Gluconic acid|H|Made by fermentation.
E575|Glucono delta-lactone|H|Made by fermentation.
E576|Sodium gluconate|H|$SYNTH
E577|Potassium gluconate|H|$SYNTH
E578|Calcium gluconate|H|$SYNTH
E579|Ferrous gluconate|H|$SYNTH
E585|Ferrous lactate|H|$SYNTH
E620|Glutamic acid|H|Made by fermentation.
E621|Monosodium glutamate (MSG)|H|Made by fermentation of sugar cane or starch.
E622|Monopotassium glutamate|H|Made by fermentation.
E623|Calcium diglutamate|H|Made by fermentation.
E624|Monoammonium glutamate|H|Made by fermentation.
E625|Magnesium diglutamate|H|Made by fermentation.
E626|Guanylic acid|D|$NUCLEO
E627|Disodium guanylate|D|$NUCLEO
E628|Dipotassium guanylate|D|$NUCLEO
E629|Calcium guanylate|D|$NUCLEO
E630|Inosinic acid|D|$NUCLEO
E631|Disodium inosinate|D|$NUCLEO
E632|Dipotassium inosinate|D|$NUCLEO
E633|Calcium inosinate|D|$NUCLEO
E634|Calcium ribonucleotides|D|$NUCLEO
E635|Disodium ribonucleotides|D|$NUCLEO
E640|Glycine|D|Usually synthetic, but can be made from animal gelatine.
E650|Zinc acetate|H|$SYNTH
E900|Dimethyl polysiloxane|H|$SYNTH
E901|Beeswax|H|Made by bees.
E902|Candelilla wax|H|Plant wax.
E903|Carnauba wax|H|Plant wax.
E904|Shellac|H|Resin made by lac insects; most halal bodies accept it. A few treat it as doubtful.
E905|Paraffin (microcrystalline wax)|H|From petroleum.
E907|Hydrogenated poly-1-decene|H|$SYNTH
E912|Montanic acid esters|H|Mineral wax.
E913|Lanolin|D|Fat from sheep's wool. Many scholars accept it, some treat it as doubtful.
E914|Oxidised polyethylene wax|H|$SYNTH
E920|L-cysteine|D|Often made from human hair, duck feathers or pig bristles. Halal only if made by fermentation or from halal sources.
E927b|Carbamide|H|$SYNTH
E938|Argon|H|Gas.
E939|Helium|H|Gas.
E941|Nitrogen|H|Gas.
E942|Nitrous oxide|H|Gas.
E948|Oxygen|H|Gas.
E949|Hydrogen|H|Gas.
E950|Acesulfame K|H|Sweetener. $SYNTH
E951|Aspartame|H|Sweetener. $SYNTH
E952|Cyclamate|H|Sweetener. $SYNTH
E953|Isomalt|H|Sweetener from sugar.
E954|Saccharin|H|Sweetener. $SYNTH
E955|Sucralose|H|Sweetener made from sugar.
E957|Thaumatin|H|Sweetener from a fruit.
E959|Neohesperidin DC|H|Sweetener from citrus.
E960|Steviol glycosides (stevia)|H|Sweetener from the stevia plant.
E961|Neotame|H|Sweetener. $SYNTH
E962|Aspartame-acesulfame salt|H|Sweetener. $SYNTH
E965|Maltitol|H|Sweetener from starch.
E966|Lactitol|H|Sweetener from milk sugar.
E967|Xylitol|H|Sweetener from birch or corn.
E968|Erythritol|H|Sweetener made by fermentation.
E999|Quillaia extract|H|From the quillaia tree.
E1100|Amylase|D|Enzyme. Usually from microbes; can be from pig pancreas.
E1101|Protease (papain, bromelain)|D|Enzyme. Papain and bromelain come from fruit; other proteases can be from animals.
E1102|Glucose oxidase|H|Enzyme made by fungi.
E1103|Invertase|H|Enzyme made by yeast.
E1104|Lipase|D|Enzyme. Often from animals (pig or calf).
E1105|Lysozyme|H|Enzyme from egg white.
E1200|Polydextrose|H|From glucose.
E1404|Oxidised starch|H|Modified starch.
E1410|Monostarch phosphate|H|Modified starch.
E1412|Distarch phosphate|H|Modified starch.
E1413|Phosphated distarch phosphate|H|Modified starch.
E1414|Acetylated distarch phosphate|H|Modified starch.
E1420|Acetylated starch|H|Modified starch.
E1422|Acetylated distarch adipate|H|Modified starch.
E1440|Hydroxypropyl starch|H|Modified starch.
E1442|Hydroxypropyl distarch phosphate|H|Modified starch.
E1450|Starch sodium octenyl succinate|H|Modified starch.
E1451|Acetylated oxidised starch|H|Modified starch.
E1505|Triethyl citrate|H|$SYNTH
E1510|Ethanol (alcohol)|X|Alcohol. Most halal bodies do not accept added alcohol; some accept tiny traces used only as a solvent.
E1517|Glyceryl diacetate (diacetin)|D|Glycerol part may come from animal fat.
E1518|Glyceryl triacetate (triacetin)|D|Glycerol part may come from animal fat.
E1519|Benzyl alcohol|H|Not a drinking alcohol. $SYNTH
E1520|Propylene glycol|H|$SYNTH
E1521|Polyethylene glycol|H|$SYNTH
"""

    val eNumbers: Map<String, ENum> by lazy {
        TABLE.trim().lines().mapNotNull { l ->
            val p = l.split('|')
            if (p.size < 4) return@mapNotNull null
            val st = when (p[2].trim()) { "H" -> HalalStatus.HALAL; "X" -> HalalStatus.HARAM; else -> HalalStatus.DOUBTFUL }
            ENum(p[0].trim(), p[1].trim(), st, p.drop(3).joinToString("|").trim())
        }.associateBy { it.code.uppercase() }
    }

    /** "e 471", "E-471", "INS 471", "E150d", "E322(i)" all become a known key, or null. */
    fun findCode(raw: String): ENum? {
        val m = Regex("""^(?:E|INS)?\s*-?\s*(\d{3,4})\s*([a-i])?\s*(?:\(?[ivx]+\)?)?$""", RegexOption.IGNORE_CASE).find(raw.trim()) ?: return null
        val digits = m.groupValues[1]
        val letter = m.groupValues[2].lowercase()
        return eNumbers["E$digits$letter".uppercase()] ?: eNumbers["E$digits".uppercase()]
            ?: eNumbers.values.firstOrNull { it.code.uppercase().startsWith("E$digits") && letter.isEmpty() }
    }

    fun codeKey(raw: String): String? {
        val m = Regex("""(?:E|INS)?\s*-?\s*(\d{3,4})([a-i](?![a-z]))?""", RegexOption.IGNORE_CASE).find(raw.trim()) ?: return null
        return "E" + m.groupValues[1] + m.groupValues[2].lowercase()
    }

    data class WordRule(val key: String, val regex: Regex, val title: String, val status: HalalStatus, val note: String)

    private fun r(p: String) = Regex(p, RegexOption.IGNORE_CASE)
    private const val NEG_AFTER = """(?![\s-]*free)"""
    private const val MEAT = "Halal only if the animal was slaughtered the halal way. Look for a halal logo."

    /** Checked in this order; a piece of text that matched an earlier rule is not matched again. */
    val words: List<WordRule> = listOf(
        // Things that look haram but are not, or are softer: matched first so the stricter rules skip them.
        WordRule("halal-gelatin", r("""\b(?:fish|halal|bovine halal|halal bovine|halal beef)\s+gelatine?\b"""), "Fish or halal gelatine", HalalStatus.HALAL, "Gelatine from fish or from halal-slaughtered animals is halal."),
        WordRule("plant-rennet", r("""\b(?:microbial|vegetable|vegetarian|non-animal)\s+rennet\b"""), "Microbial rennet", HalalStatus.HALAL, "Rennet made by microbes or from plants is halal."),
        WordRule("veg-glycerin", r("""\b(?:vegetable|plant|palm|soy|soya)\s+(?:glycerine?|glycerol)\b"""), "Vegetable glycerine", HalalStatus.HALAL, "Glycerine from plants is halal."),
        WordRule("veg-fat", r("""\b(?:vegetable|plant|palm)\s+(?:fat|shortening|stearic acid|stearate|mono-?\s*and\s*di-?glycerides|emulsifiers?)\b"""), "Vegetable fat or emulsifier", HalalStatus.HALAL, "From plants."),
        WordRule("vinegar", r("""\b(?:wine|cider|malt|rice wine|sherry|balsamic)\s+vinegar\b"""), "Wine or cider vinegar", HalalStatus.HALAL, "Vinegar is no longer alcohol. Most scholars consider all vinegar halal; a few prefer to avoid wine vinegar."),
        WordRule("soft-drinks", r("""\b(?:root|ginger)\s+beer\b|\bginger\s+ale\b|\bnon-?alcoholic\b|\balcohol[\s-]*free\b|\b0[.,]0\s*%"""), "Non-alcoholic drink", HalalStatus.HALAL, "Says it has no alcohol."),
        WordRule("sugar-alcohol", r("""\b(?:sugar|cetyl|stearyl|cetearyl|benzyl|lanolin)\s+alcohols?\b"""), "Sugar or fatty alcohol", HalalStatus.HALAL, "These are not drinking alcohol."),
        WordRule("no-pork", r("""\b(?:no|without|free from)\s+(?:pork|lard|alcohol|gelatine?)\b|\b(?:pork|lard|gelatine?)[\s-]*free\b"""), "Says no pork, alcohol or gelatine", HalalStatus.HALAL, "The label says it is free from this."),
        WordRule("flavour-alcohol", r("""\b(?:rum|brandy|whisky|whiskey|wine|liqueur|sherry)\s+(?:flavou?r|flavou?ring|essence|aroma)s?\b"""), "Alcohol-style flavouring", HalalStatus.DOUBTFUL, "Usually an artificial flavour without alcohol, but some contain real spirit. Check for a halal logo."),

        // Haram
        WordRule("pork", r("""\b(?:pork|pig|pigs|swine|porcine|hog|boar)\b$NEG_AFTER"""), "Pork", HalalStatus.HARAM, "From pigs. Haram."),
        WordRule("ham", r("""\b(?:ham|hams|gammon|bacon|pancetta|prosciutto|chorizo|lardons?)\b"""), "Ham or bacon", HalalStatus.HARAM, "Pork products. Haram."),
        WordRule("lard", r("""\blard\b$NEG_AFTER"""), "Lard", HalalStatus.HARAM, "Pig fat. Haram."),
        WordRule("blood", r("""\b(?:blood|blood plasma|plasma protein)\b"""), "Blood", HalalStatus.HARAM, "Blood is haram to eat."),
        WordRule("carmine", r("""\b(?:carmine|cochineal|carminic acid|natural red 4)\b"""), "Carmine (cochineal, E120)", HalalStatus.HARAM, "Red colour from crushed insects. Most halal bodies treat it as haram; some Maliki scholars allow it."),
        WordRule("drinks", r("""\b(?:wine|wines|beer|beers|lager|rum|whisky|whiskey|brandy|vodka|gin|liqueur|liquor|cognac|sherry|sake|mirin|champagne|bourbon|tequila|cointreau|kirsch|marsala|port wine|stout)\b"""), "Alcoholic drink", HalalStatus.HARAM, "Wine, beer and spirits are haram, also in cooking."),
        WordRule("alcohol", r("""\b(?:alcohol|ethanol|ethyl alcohol)\b$NEG_AFTER"""), "Alcohol", HalalStatus.HARAM, "Most halal bodies do not accept added alcohol. Some accept tiny traces used only as a solvent in flavourings."),

        // Doubtful
        WordRule("gelatin", r("""\b(?:gelatine?|gelatin capsules?)\b"""), "Gelatine", HalalStatus.DOUBTFUL, "Mostly made from pig skin or from cattle not slaughtered the halal way. Avoid unless it says halal or fish gelatine."),
        WordRule("collagen", r("""\bcollagen\b"""), "Collagen", HalalStatus.DOUBTFUL, "Made from animal skin or bones, or from fish. Halal only from fish or halal animals."),
        WordRule("rennet", r("""\b(?:rennet|animal rennet|chymosin|pepsin)\b"""), "Rennet or pepsin", HalalStatus.DOUBTFUL, "Cheese-making enzyme. Can come from calves or pigs. Halal if microbial or from halal animals."),
        WordRule("enzymes", r("""\b(?:enzymes?|lipase)\b"""), "Enzymes", HalalStatus.DOUBTFUL, "Can be from microbes, plants or animals. Halal unless from pig or non-halal animal."),
        WordRule("whey", r("""\bwhey(?:\s+powder|\s+protein)?\b"""), "Whey", HalalStatus.DOUBTFUL, "Comes from cheese making. Many scholars accept it; others want to know the rennet was halal."),
        WordRule("animal-fat", r("""\b(?:animal fat|animal fats|tallow|suet|dripping|beef fat|animal shortening)\b"""), "Animal fat", HalalStatus.DOUBTFUL, MEAT),
        WordRule("shortening", r("""\bshortening\b"""), "Shortening", HalalStatus.DOUBTFUL, "Can be plant or animal fat."),
        WordRule("glycerides", r("""\b(?:mono-?\s*(?:and|&)\s*di-?\s*glycerides?(?:\s+of\s+fatty\s+acids)?|monoglycerides?|diglycerides?|glycerides?)\b"""), "Mono- and diglycerides (E471)", HalalStatus.DOUBTFUL, "Emulsifier that can come from plants or animal fat."),
        WordRule("glycerin", r("""\b(?:glycerine?|glycerol)\b"""), "Glycerine (E422)", HalalStatus.DOUBTFUL, "Can come from plants or animal fat."),
        WordRule("stearate", r("""\b(?:stearic acid|stearates?|magnesium stearate|calcium stearate)\b"""), "Stearic acid or stearate", HalalStatus.DOUBTFUL, "Fatty acid that can come from plants or animal fat."),
        WordRule("cysteine", r("""\b(?:l-?\s*cysteine|cysteine|cystine)\b"""), "L-cysteine (E920)", HalalStatus.DOUBTFUL, "Often from hair, feathers or pig bristles, unless made by fermentation."),
        WordRule("keratin", r("""\bkeratin\b"""), "Keratin", HalalStatus.DOUBTFUL, "From animal hair, horns or feathers."),
        WordRule("vanilla", r("""\b(?:vanilla extract|pure vanilla extract)\b"""), "Vanilla extract", HalalStatus.DOUBTFUL, "Usually made with alcohol. Vanillin or vanilla powder is fine."),
        WordRule("bone", r("""\b(?:bone char|bone phosphate|bone meal|bone broth|bone gelatine?)\b"""), "Bone product", HalalStatus.DOUBTFUL, MEAT),
        WordRule("emulsifier", r("""\bemulsifiers?\b(?![^.;]{0,40}(?:lecithin|322|soy|soya|sunflower|plant|vegetable|476|442|e4[0-1]\d))"""), "Emulsifier (source not given)", HalalStatus.DOUBTFUL, "The label does not say what the emulsifier is made from."),
        WordRule("meat", r("""\b(?:beef|chicken|mutton|lamb|goat|veal|duck|turkey|meat|meats|poultry|broth|stock)\b"""), "Meat or meat stock", HalalStatus.DOUBTFUL, MEAT),

        // Plain flags that something is labelled halal.
        WordRule("halal-label", r("""\bhalal(?:\s+certified)?\b"""), "Says halal", HalalStatus.HALAL, "The label mentions halal.")
    )
}

object HalalCheck {
    private val codeInText = Regex("""(?<![A-Za-z0-9])(?:E|INS)\s?-?\s?(\d{3,4})(?:([a-i])(?![a-z]))?(?![0-9])""", RegexOption.IGNORE_CASE)

    /** Looks through an ingredient list (or a product's additive tags) and gives an overall answer. */
    fun analyze(text: String, additiveTags: List<String> = emptyList(), labelTags: List<String> = emptyList()): Verdict {
        val found = LinkedHashMap<String, Finding>()
        val taken = ArrayList<IntRange>()
        var labelledHalal = labelTags.any { it.substringAfter(':').startsWith("halal") }

        for (rule in HalalDb.words) {
            for (m in rule.regex.findAll(text)) {
                if (taken.any { it.first <= m.range.last && m.range.first <= it.last }) continue
                taken.add(m.range)
                if (rule.key == "halal-label") { labelledHalal = true; continue }
                if (rule.key in setOf("soft-drinks", "no-pork", "sugar-alcohol")) continue
                found.putIfAbsent(rule.key, Finding(rule.key, rule.title, rule.status, rule.note))
            }
        }
        for (m in codeInText.findAll(text)) {
            if (taken.any { it.first <= m.range.last && m.range.first <= it.last }) continue
            addCode("E" + m.groupValues[1] + m.groupValues[2], found)
        }
        for (t in additiveTags) {
            val code = t.substringAfter(':').trim()
            if (code.isNotBlank()) addCode(code, found)
        }
        // A plain word and its E-number say the same thing: keep only the E-number line.
        if (found.keys.any { it.startsWith("E471") || it.startsWith("E47") }) found.remove("glycerides")
        if (found.containsKey("E422")) found.remove("glycerin")
        if (found.containsKey("E120")) found.remove("carmine")
        if (found.containsKey("E441")) found.remove("gelatin")
        if (found.containsKey("E920")) found.remove("cysteine")
        if (found.containsKey("E1510")) found.remove("alcohol")
        if (found.keys.any { Regex("E(322|4\\d\\d)[A-Z]?").matches(it) }) found.remove("emulsifier")

        val list = found.values.sortedByDescending { it.status.rank }
        return verdict(list, labelledHalal, text.isNotBlank() || additiveTags.isNotEmpty())
    }

    private fun addCode(raw: String, found: MutableMap<String, Finding>) {
        val e = HalalDb.findCode(raw)
        if (e != null) {
            found.putIfAbsent(e.code.uppercase(), Finding(e.code.uppercase(), "${e.code} ${e.name}", e.status, e.note))
        } else {
            val k = HalalDb.codeKey(raw)?.uppercase() ?: return
            found.putIfAbsent(k, Finding(k, k, HalalStatus.UNKNOWN, "This number is not in the offline list. Search the number on the internet or check the label."))
        }
    }

    fun verdict(list: List<Finding>, labelledHalal: Boolean, hadInput: Boolean): Verdict {
        val worst = list.maxByOrNull { it.status.rank }?.status
        return when {
            !hadInput -> Verdict(HalalStatus.UNKNOWN, list, labelledHalal, L.t("Nothing to check", "যাচাই করার কিছু নেই"), L.t("Type or scan an ingredient list first.", "আগে উপকরণের তালিকা লিখুন বা স্ক্যান করুন।"))
            worst == HalalStatus.HARAM -> Verdict(HalalStatus.HARAM, list, labelledHalal, L.t("Not halal", "হালাল নয়"),
                L.t("It has at least one ingredient that is haram.", "এতে অন্তত একটি হারাম উপকরণ আছে।") + if (labelledHalal) L.t(" The label also mentions halal, so check the certificate.", " লেবেলে হালাল লেখা থাকলেও সার্টিফিকেট যাচাই করুন।") else "")
            worst == HalalStatus.DOUBTFUL && labelledHalal -> Verdict(HalalStatus.HALAL, list, true, L.t("Labelled halal", "হালাল লেখা আছে"),
                L.t("The maker says it is halal. The doubtful items below are normally from halal sources in a certified product.", "প্রস্তুতকারক বলছে এটি হালাল। সার্টিফাইড পণ্যে নিচের সন্দেহজনক উপাদানগুলো সাধারণত হালাল উৎস থেকেই আসে।"))
            worst == HalalStatus.DOUBTFUL -> Verdict(HalalStatus.DOUBTFUL, list, false, L.t("Doubtful (mushbooh)", "সন্দেহজনক (মুশতাবাহ)"),
                L.t("Some ingredients can come from animals or alcohol. Avoid it, or buy it only with a halal logo.", "কিছু উপাদান প্রাণী বা অ্যালকোহল থেকে আসতে পারে। এড়িয়ে চলুন, অথবা হালাল লোগো দেখে কিনুন।"))
            worst == HalalStatus.UNKNOWN -> Verdict(HalalStatus.UNKNOWN, list, labelledHalal, L.t("Could not decide", "নিশ্চিত বলা গেল না"),
                L.t("Some numbers are not in the offline list. Nothing haram was found among the rest.", "কিছু নম্বর অফলাইন তালিকায় নেই। বাকিগুলোর মধ্যে হারাম কিছু পাওয়া যায়নি।"))
            labelledHalal -> Verdict(HalalStatus.HALAL, list, true, L.t("Labelled halal", "হালাল লেখা আছে"), L.t("The maker says it is halal and nothing haram or doubtful was found.", "প্রস্তুতকারক বলছে এটি হালাল, আর হারাম বা সন্দেহজনক কিছু পাওয়া যায়নি।"))
            else -> Verdict(HalalStatus.HALAL, list, false, L.t("Looks halal", "হালাল মনে হচ্ছে"),
                L.t("Nothing haram or doubtful was found in the ingredients that were read.", "পড়া উপকরণগুলোর মধ্যে হারাম বা সন্দেহজনক কিছু পাওয়া যায়নি।"))
        }
    }

    /** For the search box: one E-number, or a word, or names from the E-number list. */
    fun lookup(query: String): List<Finding> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        if (Regex("""^(?:[eE]|INS|ins)?\s*-?\s*\d{3,4}\s*[a-iA-I]?\s*(?:\(?[ivxIVX]+\)?)?$""").matches(q)) {
            val e = HalalDb.findCode(q)
            val list = if (e != null) listOf(Finding(e.code, "${e.code} ${e.name}", e.status, e.note))
            else listOf(Finding(q.uppercase(), (HalalDb.codeKey(q) ?: q).uppercase(), HalalStatus.UNKNOWN, "This number is not in the offline list."))
            // Show the family too ("E472" shows E472a-f).
            val digits = Regex("""\d{3,4}""").find(q)?.value ?: ""
            val family = HalalDb.eNumbers.values.filter { it.code.uppercase().startsWith("E$digits") && it.code != e?.code }
                .map { Finding(it.code, "${it.code} ${it.name}", it.status, it.note) }
            return if (e == null && family.isNotEmpty()) family else list + family
        }
        val fromWords = analyze(q).findings
        val fromNames = if (q.length >= 3) HalalDb.eNumbers.values.filter { it.name.contains(q, ignoreCase = true) }
            .take(12).map { Finding(it.code, "${it.code} ${it.name}", it.status, it.note) } else emptyList()
        return (fromWords + fromNames).distinctBy { it.key }
    }
}
