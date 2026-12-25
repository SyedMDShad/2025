package bd.shad.moving

/**
 * The ready-made moving checklist, written for moving house in Bangladesh: landlord and advance,
 * truck and labour, prepaid meter, gas, internet, bank and bKash/Nagad address, school, thana form.
 * Every item can be edited, ticked or deleted, and the person can add their own.
 */
object Checklist {
    val template: List<Pair<Phase, List<String>>> = listOf(
        Phase.MONTH to listOf(
            "Fix the moving date and confirm the new house",
            "Give notice to the current landlord",
            "Pay the advance to the new landlord and get a signed receipt",
            "Sign or read the rental agreement for the new house",
            "Ask the current landlord when the advance will be returned",
            "Get 2 or 3 quotes for a truck or covered van",
            "Sort things to keep, give away, sell or throw out",
            "Make a rough budget for the move"
        ),
        Phase.WEEKS2 to listOf(
            "Book the truck or pickup (date, time, size, price)",
            "Book labour for packing, loading and unloading",
            "Buy boxes, tape, bubble wrap, rope, sacks and a marker",
            "Tell the children's school and ask for a transfer certificate (TC) if needed",
            "Ask the internet provider to shift the line or set up a new one",
            "Gas: close or transfer the line, or arrange an LPG cylinder",
            "Electricity: note the prepaid meter number and balance, clear any bill",
            "Clear the water bill and the service charge",
            "Change the address with your bank",
            "Change the address in bKash and Nagad",
            "Tell office, clients and family the new address",
            "Book an AC technician to take down and fit the AC"
        ),
        Phase.WEEK1 to listOf(
            "Pack things you rarely use first",
            "Number every box and write the room on it",
            "Keep documents, jewellery and cash in one bag you carry yourself",
            "Confirm the truck and labour time again",
            "Take out cash for truck, labour and tips",
            "Back up phone and laptop data",
            "Disconnect and pack the IPS, battery, router and CCTV",
            "Fill in the tenant information form for the local thana (Dhaka)",
            "Use up or give away food in the fridge and freezer"
        ),
        Phase.DAY_BEFORE to listOf(
            "Pack an essentials bag: clothes, medicine, chargers, toiletries, prayer mat",
            "Switch off and defrost the fridge",
            "Charge phones and the power bank",
            "Send the new address and a map pin to the driver",
            "Take photos of the old house, room by room",
            "Keep food, water and medicine ready for children and elders"
        ),
        Phase.MOVING_DAY to listOf(
            "Take a photo of the final electricity meter reading",
            "Turn off gas, water taps and the main switch at the old house",
            "Count the boxes as they go on the truck",
            "Check every room, cupboard, roof and balcony before leaving",
            "Hand over the keys and collect the advance",
            "Count the boxes again when they come off the truck",
            "Pay the truck and labour and keep a note of it"
        ),
        Phase.AFTER to listOf(
            "Check wiring, switches, gas, water and locks in the new house",
            "Unpack the kitchen and bedrooms first",
            "Set up the internet and WiFi",
            "Recharge the new prepaid meter and save its number",
            "Fit the AC, IPS, fridge and TV",
            "Check boxes for broken or missing things",
            "Collect any advance still due from the old landlord",
            "Meet the caretaker and the neighbours",
            "Update the address anywhere still left"
        )
    )

    fun count(): Int = template.sumOf { it.second.size }

    /** Fresh tasks for a new move, in order. */
    fun tasksFor(moveId: String): List<Task> {
        var n = 0
        return template.flatMap { (phase, items) -> items.map { Task(moveId = moveId, title = it, phase = phase, order = n++) } }
    }
}
