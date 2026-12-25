package bd.shad.kitchen

/**
 * Starter recipes that come with the app. They are written for home kitchens in Bangladesh
 * (bazaar measures, gas stove, pressure cooker optional). All are halal: no wine, no pork,
 * and vanilla powder instead of vanilla extract.
 * She can edit any of them; the edited copy is saved as her own and the original is hidden.
 */
object Starters {
    private fun r(
        id: String, title: String, cat: String, cuisine: String, serves: Int, prep: Int, cook: Int,
        about: String, ing: String, steps: String, notes: String = ""
    ) = Recipe(
        id = "s-$id", title = title, category = cat, cuisine = cuisine, servings = serves, prepMin = prep, cookMin = cook,
        about = about,
        ingredients = ing.lines().map { it.trim() }.filter { it.isNotEmpty() },
        steps = steps.lines().map { it.trim() }.filter { it.isNotEmpty() },
        notes = notes.trim(), builtIn = true
    )

    val all: List<Recipe> by lazy {
        listOf(
            r("murgir-jhol", "Murgir Jhol (Chicken Curry)", "Curry", "Bangladeshi", 4, 15, 40,
                "Everyday home-style chicken curry with potatoes in a light, spicy gravy.",
                """
                1 kg chicken, cut into curry pieces
                3 medium potatoes, halved
                2 large onions, sliced
                1 tbsp ginger paste
                1 tbsp garlic paste
                1 tsp turmeric powder
                1 1/2 tsp chilli powder
                2 tsp cumin powder
                1 tsp coriander powder
                4 green chillies
                2 bay leaves
                4 cardamom pods
                1 cinnamon stick
                1/2 cup mustard oil or soybean oil
                1 1/2 tsp salt
                1/2 tsp garam masala powder
                2 cups hot water
                """,
                """
                Wash the chicken and drain well. Peel the potatoes and fry them lightly in a little oil with a pinch of turmeric and salt. Keep aside.
                Heat the oil, add the bay leaves, cardamom and cinnamon, then the onions. Fry for 8-10 minutes until golden.
                Add ginger, garlic, turmeric, chilli, cumin, coriander and salt with a splash of water. Cook the spices for 5 minutes until the oil separates.
                Add the chicken and cook on medium heat for 10 minutes, stirring, until it changes colour (koshano).
                Add the potatoes and hot water. Cover and simmer for 20 minutes until the chicken and potatoes are soft.
                Add green chillies and garam masala, simmer 2 minutes more and serve with rice.
                """),
            r("beef-kala-bhuna", "Beef Kala Bhuna", "Meat", "Bangladeshi", 6, 20, 120,
                "Chattogram-style dark, dry beef slowly fried with whole spices until almost black.",
                """
                1 kg beef with some fat, cut into small pieces
                3 large onions, sliced
                1 tbsp ginger paste
                1 1/2 tbsp garlic paste
                1 tsp turmeric powder
                2 tsp chilli powder
                2 tsp cumin powder
                2 tsp coriander powder
                1 tsp black pepper, crushed
                5 cardamom pods
                2 cinnamon sticks
                5 cloves
                2 bay leaves
                1/2 tsp nutmeg and mace powder
                3/4 cup mustard oil
                2 tsp salt
                6 green chillies
                """,
                """
                Mix the beef with ginger, garlic, all powdered spices, salt and 2 tbsp oil. Leave for at least 30 minutes.
                Heat the rest of the oil, add whole spices and half the onions. Fry until golden.
                Add the beef and cook on high heat for 10 minutes, stirring.
                Lower the heat, cover and cook in its own juice for 60 minutes, adding a little hot water only if it sticks. (In a pressure cooker: 4-5 whistles.)
                Uncover, add the rest of the onions and green chillies, and keep frying on low heat for 30-40 minutes, stirring often, until the beef is dark brown and dry.
                Finish with nutmeg and mace powder. Serve with rice, polao or paratha.
                """,
                "The slow frying at the end is what makes it 'kala'. Don't hurry it."),
            r("mutton-rezala", "Mutton Rezala", "Meat", "Bangladeshi", 6, 20, 90,
                "Rich, mild white curry with yoghurt, cashews and poppy seeds, made for weddings and Eid.",
                """
                1 kg mutton, curry pieces
                1 cup yoghurt (doi)
                2 large onions, made into a paste
                1 tbsp ginger paste
                1 tbsp garlic paste
                2 tbsp cashew nuts, ground
                1 tbsp poppy seeds (posto), ground
                1 tsp white pepper powder
                8 green chillies
                6 cardamom pods
                2 cinnamon sticks
                4 cloves
                2 bay leaves
                1/2 cup ghee
                1/4 cup oil
                1 tbsp sugar
                2 tsp salt
                1 tsp kewra water
                """,
                """
                Mix the mutton with yoghurt, ginger, garlic, white pepper and salt. Leave for 1 hour.
                Heat ghee and oil, add whole spices and the onion paste. Fry on low heat for 10 minutes without letting it brown.
                Add the mutton and cook on medium heat for 15 minutes.
                Cover and cook on low heat for 60 minutes until tender, adding a little hot water if needed.
                Add the cashew and poppy seed paste, sugar and whole green chillies. Cook for 10 minutes.
                Sprinkle kewra water, rest for 5 minutes and serve with polao or naan.
                """),
            r("chicken-roast", "Biye Barir Chicken Roast", "Meat", "Bangladeshi", 4, 20, 45,
                "Wedding-style sweet and rich chicken roast with fried onions.",
                """
                4 chicken legs or 1 whole chicken in 4 pieces
                1 cup yoghurt
                3 large onions, thinly sliced
                1 tbsp ginger paste
                1 tbsp garlic paste
                1 tbsp onion paste
                2 tbsp cashew and almond paste
                1 tsp white pepper powder
                1/2 tsp nutmeg powder
                4 cardamom pods
                2 cinnamon sticks
                2 bay leaves
                1/2 cup ghee
                1/4 cup oil
                2 tbsp sugar
                1 1/2 tsp salt
                6 green chillies
                1 tbsp milk powder
                1 tsp kewra water
                """,
                """
                Fry the onion slices in the oil until crisp and brown (beresta). Keep the onions and the oil.
                Lightly fry the chicken pieces in the same oil for 5 minutes. Keep aside.
                Heat the ghee, add whole spices, then ginger, garlic and onion paste. Cook for 3 minutes.
                Add yoghurt, nut paste, white pepper, sugar and salt. Cook for 5 minutes.
                Add the chicken, cover and cook on low heat for 25 minutes, turning once.
                Add half the fried onions, milk powder, green chillies and nutmeg. Cook 5 minutes until the gravy is thick.
                Sprinkle kewra water and the rest of the fried onions on top.
                """),
            r("kacchi-biryani", "Kacchi Biryani", "Rice & Biryani", "Bangladeshi", 8, 60, 90,
                "Dhaka-style biryani: raw marinated mutton and potatoes cooked under half-boiled rice.",
                """
                Marinade:
                1 kg mutton, large pieces
                1 cup yoghurt
                1 1/2 tbsp ginger paste
                1 tbsp garlic paste
                1 tsp chilli powder
                1 tbsp biryani masala
                1 tsp white pepper powder
                1/2 tsp nutmeg and mace powder
                2 tsp salt
                1 cup fried onions (beresta)
                1/2 cup ghee
                Rice:
                750 g kalijeera or chinigura rice
                6 medium potatoes, halved and fried
                6 cardamom pods
                2 cinnamon sticks
                1 1/2 tsp salt
                To finish:
                1/2 cup milk with a pinch of saffron or orange colour
                1/4 cup ghee
                8 dried plums (alu bokhara)
                10 green chillies
                1 tbsp kewra water
                """,
                """
                Mix all marinade items with the mutton. Cover and leave in the fridge for 4-6 hours (overnight is best).
                Soak the rice for 30 minutes. Boil it in plenty of water with cardamom, cinnamon and salt for 6 minutes until only half cooked. Drain.
                In a heavy pot, spread the marinated mutton. Place the fried potatoes and dried plums on top.
                Cover with the rice. Pour over the saffron milk and ghee and add the green chillies and kewra water.
                Seal the lid with dough or foil. Cook on high heat for 10 minutes, then on the lowest heat on a flat pan (tawa) for 80 minutes.
                Rest for 10 minutes before opening. Mix gently from the side and serve with borhani.
                """,
                "Use young mutton (khashi). The meat cooks only in the pot, so small, tender pieces work best."),
            r("morog-polao", "Morog Polao", "Rice & Biryani", "Bangladeshi", 6, 20, 60,
                "Fragrant chicken polao, a wedding favourite.",
                """
                1 whole chicken, cut into 8 pieces
                500 g polao rice (chinigura)
                1 cup yoghurt
                2 large onions, sliced
                1 tbsp ginger paste
                1 tbsp garlic paste
                1/2 tsp white pepper powder
                4 cardamom pods
                2 cinnamon sticks
                2 bay leaves
                1/2 cup ghee
                2 tbsp sugar
                2 tsp salt
                8 green chillies
                1 tsp kewra water
                4 cups hot chicken stock or water
                """,
                """
                Wash the rice and leave it to drain for 30 minutes.
                Cook the chicken like the roast: fry onions in ghee, add ginger, garlic, yoghurt, white pepper, sugar and half the salt, then the chicken. Cook for 25 minutes. Take out the chicken pieces.
                In the same pot add the whole spices and the rice. Fry gently for 5 minutes.
                Add hot stock and the rest of the salt. Boil, then cover and cook on low heat for 10 minutes.
                Put the chicken and its gravy, green chillies and kewra water on top. Cover tightly and cook on the lowest heat for 15 minutes.
                Mix gently and serve.
                """),
            r("bhuna-khichuri", "Bhuna Khichuri", "Rice & Biryani", "Bangladeshi", 4, 15, 45,
                "Rainy-day khichuri of rice and roasted moong dal. Serve with beef, egg curry or bhorta.",
                """
                2 cups polao rice
                1 cup moong dal
                2 medium onions, sliced
                1 tsp ginger paste
                1 tsp garlic paste
                1 tsp turmeric powder
                1 tsp chilli powder
                1 tsp cumin powder
                4 cardamom pods
                2 cinnamon sticks
                2 bay leaves
                1/4 cup ghee
                2 tbsp oil
                2 tsp salt
                6 green chillies
                6 cups hot water
                """,
                """
                Dry-roast the moong dal in a pan for 5 minutes until golden. Wash it with the rice and drain.
                Heat ghee and oil, add whole spices and onions. Fry until golden.
                Add ginger, garlic and the powdered spices with a little water. Cook for 2 minutes.
                Add the rice and dal and fry for 5 minutes.
                Add hot water and salt. Boil, then cover and cook on low heat for 25 minutes, stirring once or twice.
                Add the green chillies and a spoon of ghee on top before serving.
                """),
            r("plain-polao", "Plain Polao", "Rice & Biryani", "Bangladeshi", 4, 10, 30,
                "Simple ghee rice to go with roast, rezala or korma.",
                """
                2 cups polao rice (chinigura)
                1 medium onion, sliced
                1 tsp ginger paste
                3 cardamom pods
                1 cinnamon stick
                1 bay leaf
                3 tbsp ghee
                1 tbsp sugar
                1 tsp salt
                1/4 cup milk
                3 1/2 cups hot water
                4 green chillies
                """,
                """
                Wash the rice and drain for 20 minutes.
                Fry the onion in ghee until soft. Add whole spices and ginger, then the rice. Fry for 3 minutes.
                Add hot water, milk, sugar and salt. Boil, then cover and cook on low heat for 15 minutes.
                Add green chillies, cover and rest for 5 minutes. Fluff with a fork.
                """),
            r("shorshe-ilish", "Shorshe Ilish", "Fish", "Bangladeshi", 4, 15, 20,
                "Hilsa in mustard sauce, the taste of Bangladesh.",
                """
                6 pieces hilsa (ilish) fish
                3 tbsp mustard seeds (half yellow, half black)
                1 tbsp poppy seeds (optional)
                6 green chillies
                1 tsp turmeric powder
                1/2 tsp chilli powder
                4 tbsp mustard oil
                1 tsp salt
                1/2 cup water
                """,
                """
                Soak the mustard seeds (and poppy seeds) in warm water for 15 minutes, then grind with 2 green chillies and a pinch of salt.
                Rub the fish with a little turmeric and salt.
                Heat the mustard oil until it smokes lightly, then lower the heat. Add the mustard paste, turmeric and chilli powder with half a cup of water.
                When it bubbles, add the fish in one layer and the slit green chillies. Cover and cook on low heat for 10 minutes. Do not stir; shake the pan.
                Pour a spoon of raw mustard oil over the top and serve with hot rice.
                """,
                "Can also be steamed: put everything in a steel box with a lid and steam over boiling rice for 15 minutes (bhapa ilish)."),
            r("rui-kalia", "Rui Macher Kalia", "Fish", "Bangladeshi", 4, 15, 30,
                "Rich rohu fish curry with fried fish in onion and tomato gravy.",
                """
                6 pieces rui (rohu) fish
                2 medium onions, made into a paste
                1 medium tomato, chopped
                1 tsp ginger paste
                1 tsp garlic paste
                1 tsp turmeric powder
                1 tsp chilli powder
                1 tsp cumin powder
                2 cardamom pods
                1 cinnamon stick
                1 bay leaf
                1/2 cup oil
                1 tsp sugar
                1 1/2 tsp salt
                4 green chillies
                1 cup hot water
                """,
                """
                Rub the fish with turmeric and salt. Fry in hot oil for 3 minutes on each side. Keep aside.
                In the same oil add whole spices, then the onion paste. Fry for 5 minutes.
                Add ginger, garlic, the powdered spices and tomato. Cook until soft and the oil separates.
                Add hot water, sugar and salt. Boil, then add the fish and green chillies.
                Simmer for 8-10 minutes until the gravy is thick.
                """),
            r("chingri-malai", "Chingri Malai Curry", "Fish", "Bangladeshi", 4, 20, 25,
                "Prawns in a creamy coconut milk gravy.",
                """
                500 g large prawns (golda chingri), cleaned
                1 cup coconut milk
                1 medium onion, made into a paste
                1 tsp ginger paste
                1/2 tsp garlic paste
                1 tsp turmeric powder
                1/2 tsp chilli powder
                1 tsp cumin powder
                3 cardamom pods
                1 cinnamon stick
                1 bay leaf
                2 tbsp ghee
                2 tbsp oil
                1 tsp sugar
                1 tsp salt
                4 green chillies
                """,
                """
                Rub the prawns with a little turmeric and salt. Fry lightly in oil for 2 minutes and take out.
                Add ghee to the oil with the whole spices, then the onion paste. Fry for 4 minutes.
                Add ginger, garlic, turmeric, chilli and cumin with a splash of water. Cook for 3 minutes.
                Add the coconut milk, sugar and salt. Bring to a gentle boil.
                Add the prawns and green chillies. Simmer for 5-7 minutes until the gravy is creamy. Do not overcook the prawns.
                """),
            r("dim-bhuna", "Dim Bhuna (Egg Curry)", "Curry", "Bangladeshi", 4, 10, 25,
                "Boiled eggs fried and cooked in a thick spicy onion masala.",
                """
                6 eggs
                3 medium onions, sliced
                1 medium tomato, chopped
                1 tsp ginger paste
                1 tsp garlic paste
                1 tsp turmeric powder
                1 tsp chilli powder
                1 tsp cumin powder
                1/2 tsp garam masala powder
                4 tbsp oil
                1 tsp salt
                3 green chillies
                2 tbsp chopped coriander leaves
                """,
                """
                Boil the eggs for 10 minutes. Peel them and make small cuts on each.
                Fry the eggs with a pinch of turmeric and salt until the outside is golden. Keep aside.
                In the same oil fry the onions until golden.
                Add ginger, garlic, the powdered spices, tomato and a splash of water. Cook for 5 minutes until thick.
                Add the eggs, green chillies and garam masala. Cook for 5 minutes, turning the eggs in the masala.
                Sprinkle coriander leaves and serve with rice, khichuri or paratha.
                """),
            r("masoor-dal", "Masoor Dal", "Vegetables & Dal", "Bangladeshi", 4, 5, 25,
                "Everyday thin red lentil dal with garlic tempering (baghar).",
                """
                1 cup red lentils (masoor dal)
                4 cups water
                1/2 tsp turmeric powder
                1 tsp salt
                3 green chillies
                1 small onion, sliced
                4 cloves garlic, sliced
                2 dried red chillies
                1/2 tsp cumin seeds
                2 tbsp oil
                2 tbsp chopped coriander leaves
                """,
                """
                Wash the lentils. Boil them with water, turmeric and salt for 15 minutes until soft.
                Whisk well so the dal is smooth. Add green chillies and simmer for 5 minutes.
                For the baghar, heat oil and fry the onion, garlic, dried red chillies and cumin seeds until golden.
                Pour the hot baghar into the dal, cover at once for 1 minute, then add coriander leaves.
                """),
            r("labra", "Labra (Mixed Vegetables)", "Vegetables & Dal", "Bangladeshi", 4, 20, 25,
                "Soft mixed vegetables with panch phoron, great with khichuri.",
                """
                1 cup pumpkin, cubed
                1 cup potato, cubed
                1 cup eggplant (begun), cubed
                1 cup radish (mula), cubed
                1/2 cup long beans, cut
                1 tsp panch phoron
                2 dried red chillies
                1 tsp turmeric powder
                1/2 tsp chilli powder
                1 tsp ginger paste
                3 tbsp oil
                1 tsp sugar
                1 tsp salt
                1/2 cup water
                1 tsp ghee
                """,
                """
                Heat oil, add panch phoron and dried red chillies. Let them crackle for 30 seconds.
                Add the potato and radish and fry for 5 minutes.
                Add the rest of the vegetables, turmeric, chilli, ginger, salt and sugar. Stir well.
                Add water, cover and cook on low heat for 15 minutes until everything is soft.
                Mash a little with the spoon, add ghee and serve.
                """),
            r("lal-shak", "Lal Shak Bhaji", "Vegetables & Dal", "Bangladeshi", 4, 10, 10,
                "Quick red amaranth leaves fried with garlic.",
                """
                2 bunches lal shak (red amaranth)
                6 cloves garlic, sliced
                2 dried red chillies
                1 small onion, sliced
                2 tbsp oil
                1/2 tsp salt
                """,
                """
                Cut off the roots, wash the shak well and chop it.
                Heat oil, fry the garlic, onion and dried chillies until light golden.
                Add the shak and salt. Stir-fry on high heat for 5-6 minutes until soft and the water dries up.
                """),
            r("aloo-bhorta", "Aloo Bhorta", "Bhorta", "Bangladeshi", 4, 5, 20,
                "Mashed potato with mustard oil, onion and fried chillies.",
                """
                4 medium potatoes
                1 small onion, finely chopped
                3 dried red chillies
                2 green chillies, chopped
                2 tbsp mustard oil
                1 tbsp chopped coriander leaves
                1/2 tsp salt
                """,
                """
                Boil the potatoes for 15-20 minutes until soft. Peel them.
                Fry the dried red chillies in a few drops of oil until dark.
                Mash the potatoes with the fried chillies, onion, green chillies, mustard oil, coriander and salt using your hand.
                Shape into balls and serve with rice and dal.
                """),
            r("begun-bhorta", "Begun Bhorta", "Bhorta", "Bangladeshi", 4, 5, 20,
                "Smoky roasted eggplant mash.",
                """
                1 large round eggplant (begun)
                1 small onion, finely chopped
                2 green chillies, chopped
                2 cloves garlic, crushed
                2 tbsp mustard oil
                1 tbsp chopped coriander leaves
                1/2 tsp salt
                """,
                """
                Rub the eggplant with a little oil and roast it directly on the gas flame for 15 minutes, turning, until the skin is black and the inside is soft.
                Leave to cool, then peel off the burnt skin.
                Mash the flesh with onion, green chillies, garlic, mustard oil, coriander and salt.
                """),
            r("shutki-bhorta", "Shutki Bhorta", "Bhorta", "Bangladeshi", 4, 15, 15,
                "Fiery dried fish mash, loved with hot rice.",
                """
                100 g dried fish (shutki), loitta or chingri
                10 dried red chillies
                10 cloves garlic
                2 medium onions, sliced
                3 tbsp mustard oil
                1/2 tsp salt
                1 tbsp chopped coriander leaves
                """,
                """
                Soak the shutki in hot water for 10 minutes, clean and wash it well. Dry on a cloth.
                Dry-roast the shutki in a pan for 5 minutes.
                Fry the onions, garlic and dried chillies in the mustard oil until golden.
                Grind or pound everything together with salt. Add coriander leaves.
                """),
            r("chotpoti", "Chotpoti", "Snacks", "Bangladeshi", 4, 20, 40,
                "Dhaka street snack of yellow peas with potato, egg and tamarind.",
                """
                1 cup dried yellow peas (motor), soaked overnight
                2 medium potatoes, boiled and cubed
                2 eggs, boiled
                1 medium onion, finely chopped
                3 green chillies, chopped
                2 tbsp chopped coriander leaves
                1 tsp roasted cumin powder (bhaja moshla)
                1/2 tsp black salt (beet lobon)
                1/2 tsp chilli powder
                1/4 tsp turmeric powder
                1/2 tsp salt
                1/4 cup tamarind water
                1 small cucumber, chopped
                """,
                """
                Boil the soaked peas with turmeric and salt for 30-40 minutes until soft but not mushy. (Pressure cooker: 3 whistles.)
                Add the boiled potatoes to the peas and simmer for 5 minutes.
                Serve in bowls. Top with onion, green chillies, cucumber, grated boiled egg and coriander.
                Sprinkle bhaja moshla, black salt and chilli powder. Pour tamarind water on top.
                """),
            r("piyaju", "Piyaju", "Snacks", "Bangladeshi", 4, 20, 15,
                "Crispy lentil and onion fritters for iftar.",
                """
                1 cup masoor dal, soaked for 2 hours
                2 medium onions, finely sliced
                3 green chillies, chopped
                2 tbsp chopped coriander leaves
                1/2 tsp turmeric powder
                1/2 tsp chilli powder
                1/2 tsp salt
                1 tbsp rice flour
                oil for deep frying
                """,
                """
                Drain the dal and grind it roughly, without water.
                Mix with onions, green chillies, coriander, spices, salt and rice flour.
                Shape into small flat rounds.
                Deep-fry in hot oil on medium heat for 5-6 minutes until crisp and golden.
                """),
            r("beguni", "Beguni", "Snacks", "Bangladeshi", 4, 10, 15,
                "Eggplant slices in a spicy gram flour batter.",
                """
                1 long eggplant, cut into thin long slices
                1 cup besan (gram flour)
                2 tbsp rice flour
                1/2 tsp turmeric powder
                1/2 tsp chilli powder
                1/4 tsp baking soda
                1/2 tsp salt
                3/4 cup water
                oil for deep frying
                """,
                """
                Mix besan, rice flour, spices, baking soda and salt. Add water slowly to make a thick, smooth batter.
                Dip each eggplant slice in the batter.
                Deep-fry in hot oil for 3-4 minutes, turning once, until golden.
                """),
            r("haleem", "Beef Haleem", "Meat", "Bangladeshi", 8, 30, 150,
                "Thick lentil, grain and beef stew, an iftar favourite.",
                """
                500 g boneless beef, small pieces
                1/2 cup moong dal
                1/4 cup masoor dal
                1/4 cup chana dal
                1/4 cup mashkalai dal
                1/2 cup broken wheat (gom) or polao rice
                3 large onions, sliced
                1 tbsp ginger paste
                1 tbsp garlic paste
                1 tsp turmeric powder
                2 tsp chilli powder
                2 tsp cumin powder
                2 tsp coriander powder
                1 tbsp haleem masala
                1/2 cup oil
                1/4 cup ghee
                2 1/2 tsp salt
                10 cups hot water
                To serve: fried onions, lemon wedges, ginger strips, mint and coriander leaves
                """,
                """
                Soak all the dal and the wheat together for 2 hours.
                Fry half the onions in oil until golden. Add ginger, garlic, the powdered spices, haleem masala and salt. Cook for 5 minutes.
                Add the beef and cook for 15 minutes. Add 2 cups of water, cover and cook for 60 minutes until very soft. (Pressure cooker: 6 whistles.)
                Separately boil the dal and wheat in 8 cups of water for 45 minutes until mushy. Mash well.
                Mix the dal into the beef, shred the beef with a spoon and simmer for 20 minutes, stirring often, until thick.
                Fry the rest of the onions in ghee and pour on top. Serve with lemon, ginger, mint and coriander.
                """),
            r("payesh", "Payesh (Rice Pudding)", "Sweets", "Bangladeshi", 6, 5, 60,
                "Creamy rice pudding with milk and sugar, made with fragrant rice.",
                """
                1/4 cup chinigura or kalijeera rice
                1.5 l full cream milk
                3/4 cup sugar (or date molasses in winter)
                3 cardamom pods
                1 bay leaf
                1 tbsp ghee
                2 tbsp cashew nuts and raisins
                """,
                """
                Wash the rice and coat it with the ghee.
                Boil the milk with the cardamom and bay leaf, then reduce on medium heat for 20 minutes, stirring.
                Add the rice and cook on low heat for 30 minutes, stirring often so it does not stick, until the rice is soft and the milk is thick.
                Add the sugar, cashews and raisins. Cook for 5 minutes more.
                Serve warm or cold.
                """),
            r("shemai", "Shemai (Vermicelli)", "Sweets", "Bangladeshi", 6, 5, 20,
                "Eid morning sweet vermicelli in milk.",
                """
                200 g lachcha or thin shemai
                1 l full cream milk
                1/2 cup sugar
                3 tbsp ghee
                3 cardamom pods
                1 cinnamon stick
                2 tbsp cashew nuts, almonds and raisins
                2 tbsp milk powder
                """,
                """
                Fry the shemai in ghee with cardamom and cinnamon for 3-4 minutes until golden. (Skip this if the shemai is already roasted.)
                Add the milk and bring to a boil.
                Add sugar and milk powder and cook on low heat for 8-10 minutes until thick.
                Add the nuts and raisins and serve warm or chilled.
                """),
            r("firni", "Firni", "Sweets", "Bangladeshi", 6, 10, 30,
                "Smooth ground-rice milk pudding set in small bowls.",
                """
                1/4 cup rice, soaked for 1 hour and ground to a paste
                1 l full cream milk
                1/2 cup sugar
                1/2 tsp cardamom powder
                2 tbsp pistachios and almonds, sliced
                1 pinch saffron (optional)
                """,
                """
                Boil the milk and reduce for 10 minutes.
                Mix the rice paste with a little cold milk and pour it into the boiling milk, stirring all the time.
                Cook on low heat for 15 minutes until thick and smooth.
                Add sugar, cardamom and saffron and cook for 3 minutes.
                Pour into small bowls, top with nuts and chill for 2 hours.
                """),
            r("bhapa-pitha", "Bhapa Pitha", "Sweets", "Bangladeshi", 6, 30, 30,
                "Winter steamed rice cakes with date molasses and coconut.",
                """
                2 cups fine rice flour
                1 cup grated coconut
                1 cup date molasses (khejur gur), grated
                1/2 tsp salt
                1/2 cup water, as needed
                """,
                """
                Mix the rice flour with salt and sprinkle water slowly, rubbing with your fingers, until it is damp like wet sand. Pass it through a sieve.
                Boil water in a pot and cover the mouth with a thin cloth on a lid with a hole (pitha pot).
                Fill a small bowl halfway with flour, add molasses and coconut, then cover with more flour. Press lightly.
                Turn the bowl onto a thin cloth, wrap it and place it on the steam. Cover and steam for 5 minutes.
                Repeat for each pitha and serve hot.
                """),
            r("borhani", "Borhani", "Drinks", "Bangladeshi", 6, 15, 0,
                "Spiced yoghurt drink served with biryani at weddings.",
                """
                2 cups yoghurt
                2 cups cold water
                1/2 cup mint leaves
                1/4 cup coriander leaves
                3 green chillies
                1 tsp roasted cumin powder
                1 tsp black salt (beet lobon)
                1 tsp mustard seeds, ground
                1 tsp black pepper powder
                2 tbsp sugar
                1/2 tsp salt
                """,
                """
                Grind the mint, coriander and green chillies with a little water to a smooth paste.
                Whisk the yoghurt with the cold water.
                Add the paste, all spices, sugar and salt. Mix very well and strain if you like it smooth.
                Chill for at least 1 hour before serving.
                """),
            r("doodh-cha", "Doodh Cha (Milk Tea)", "Drinks", "Bangladeshi", 2, 2, 8,
                "Strong tong-style milk tea.",
                """
                2 cups water
                2 tsp loose black tea leaves
                1 cup milk (or 3 tbsp condensed milk)
                2 tsp sugar
                1 small piece ginger, crushed (optional)
                2 cardamom pods, crushed (optional)
                """,
                """
                Boil the water with ginger and cardamom.
                Add the tea leaves and boil for 2 minutes.
                Add milk and sugar and boil for 3 minutes more until it is a deep brown colour.
                Strain into cups.
                """),
            r("mango-lassi", "Mango Lassi", "Drinks", "Indian", 2, 5, 0,
                "Thick, cold mango and yoghurt drink.",
                """
                1 cup ripe mango pieces
                1 cup yoghurt
                1/2 cup cold milk
                2 tbsp sugar
                1 pinch cardamom powder
                4 ice cubes
                """,
                """
                Put everything in a blender and blend for 1 minute until smooth.
                Pour into glasses and serve at once.
                """),
            r("bangla-omelette", "Bangla Omelette (Dim Bhaji)", "Breakfast", "Bangladeshi", 2, 5, 5,
                "Fluffy omelette with onion, green chilli and coriander.",
                """
                3 eggs
                1 small onion, finely chopped
                2 green chillies, chopped
                1 tbsp chopped coriander leaves
                1 pinch turmeric powder
                1/4 tsp salt
                1 tbsp oil
                """,
                """
                Beat the eggs with onion, green chillies, coriander, turmeric and salt.
                Heat the oil in a pan, pour in the eggs and spread them out.
                Cook on medium heat for 2 minutes, flip and cook 1 minute more. Serve with paratha or rice.
                """),
            r("suji-halwa", "Suji Halwa", "Breakfast", "Bangladeshi", 4, 5, 20,
                "Semolina halwa for breakfast with paratha or puri.",
                """
                1 cup suji (semolina)
                3/4 cup sugar
                2 cups milk
                1/2 cup water
                1/3 cup ghee
                3 cardamom pods
                2 tbsp cashews and raisins
                """,
                """
                Roast the suji in ghee with cardamom on low heat for 8-10 minutes until golden and fragrant.
                Heat the milk, water and sugar together until the sugar melts.
                Pour the hot milk into the suji slowly, stirring all the time so no lumps form.
                Cook for 5 minutes until it leaves the sides of the pan. Add the nuts and raisins.
                Spread on a greased plate and cut into pieces, or serve soft.
                """),
            r("butter-chicken", "Butter Chicken", "Curry", "Indian", 4, 30, 35,
                "Tandoori-style chicken in a smooth, buttery tomato sauce.",
                """
                Marinade:
                700 g boneless chicken, cubed
                1/2 cup yoghurt
                1 tsp ginger paste
                1 tsp garlic paste
                1 tsp chilli powder
                1 tsp garam masala powder
                1/2 tsp salt
                Sauce:
                3 tbsp butter
                1 medium onion, chopped
                1 tsp ginger paste
                1 tsp garlic paste
                400 g tomatoes, blended
                10 cashew nuts, soaked
                1 tsp chilli powder
                1 tsp garam masala powder
                1 tsp dried fenugreek leaves (kasuri methi)
                1 tsp sugar
                1/2 tsp salt
                1/2 cup fresh cream
                """,
                """
                Mix the chicken with the marinade and leave for 30 minutes.
                Grill or pan-fry the chicken pieces in a little butter for 8-10 minutes until charred at the edges. Keep aside.
                Melt the butter, fry the onion until soft, add ginger and garlic for 1 minute.
                Add the tomatoes, cashews, chilli powder, salt and sugar. Cook for 15 minutes, then blend until smooth.
                Return the sauce to the pan, add the chicken, garam masala and kasuri methi. Simmer for 5 minutes.
                Stir in the cream and serve with naan or rice.
                """),
            r("chicken-fried-rice", "Chicken Fried Rice", "Rice & Biryani", "World", 4, 15, 15,
                "Chinese-restaurant style fried rice, Dhaka style.",
                """
                3 cups cooked rice, cold (best from the day before)
                250 g boneless chicken, small pieces
                2 eggs
                1 small carrot, finely diced
                1/2 cup green peas
                1/2 cup beans, finely chopped
                3 spring onions, chopped
                3 cloves garlic, chopped
                2 tbsp soy sauce
                1 tsp black pepper powder
                1/2 tsp salt
                3 tbsp oil
                """,
                """
                Cook the chicken with a pinch of salt and pepper in 1 tbsp oil for 5 minutes. Keep aside.
                Scramble the eggs in the same pan and keep aside.
                Heat the rest of the oil on high heat. Fry the garlic for 30 seconds, then the carrot, peas and beans for 3 minutes.
                Add the rice, soy sauce, pepper and salt. Toss on high heat for 3-4 minutes.
                Add the chicken, eggs and spring onions. Toss for 1 minute and serve.
                """,
                "Some soy sauces are brewed with alcohol. Use one with a halal logo."),
            r("chowmein", "Chicken Chowmein", "World", "World", 4, 15, 15,
                "Stir-fried egg noodles with chicken and vegetables.",
                """
                200 g egg noodles
                200 g boneless chicken, thin strips
                1 small carrot, thin strips
                1 small capsicum, thin strips
                1 cup cabbage, shredded
                1 medium onion, sliced
                3 cloves garlic, chopped
                2 tbsp soy sauce
                1 tbsp chilli sauce
                1 tbsp tomato sauce
                1/2 tsp black pepper powder
                1/2 tsp salt
                3 tbsp oil
                """,
                """
                Boil the noodles for 3-4 minutes, drain and toss with a few drops of oil.
                Stir-fry the chicken in hot oil with garlic for 4 minutes.
                Add the onion and vegetables and stir-fry on high heat for 3 minutes. They should stay crunchy.
                Add the noodles, sauces, pepper and salt. Toss for 2 minutes and serve hot.
                """,
                "Use a soy sauce with a halal logo."),
            r("shawarma", "Chicken Shawarma Wrap", "World", "World", 4, 40, 20,
                "Spiced chicken in pita bread with garlic sauce.",
                """
                Chicken:
                500 g boneless chicken thighs
                3 tbsp yoghurt
                2 tbsp lemon juice
                1 tsp garlic paste
                1 tsp cumin powder
                1 tsp paprika
                1/2 tsp turmeric powder
                1/2 tsp cinnamon powder
                1/2 tsp black pepper powder
                1 tsp salt
                2 tbsp oil
                Garlic sauce:
                1/2 cup mayonnaise
                2 tbsp yoghurt
                2 cloves garlic, crushed
                1 tsp lemon juice
                To serve:
                4 pita or paratha breads
                1 cucumber, sliced
                1 tomato, sliced
                1 small onion, sliced
                1 cup lettuce or cabbage, shredded
                """,
                """
                Mix the chicken with all chicken items and leave for at least 30 minutes.
                Cook the chicken in a hot pan for 6-7 minutes on each side until cooked and charred. Rest for 5 minutes, then slice thin.
                Mix all garlic sauce items.
                Warm the bread, spread garlic sauce, add chicken and vegetables, roll up and serve.
                """,
                "Check the mayonnaise label for a halal logo or E-numbers in the Halal tab."),
            r("bolognese", "Spaghetti Bolognese", "World", "World", 4, 10, 40,
                "Pasta with a slow-cooked beef mince and tomato sauce.",
                """
                300 g spaghetti
                400 g beef mince (keema)
                1 medium onion, finely chopped
                1 small carrot, grated
                3 cloves garlic, chopped
                400 g tomatoes, blended (or 1 can)
                2 tbsp tomato paste
                1 tsp dried oregano
                1 tsp black pepper powder
                1 tsp sugar
                1 tsp salt
                2 tbsp oil
                2 tbsp grated cheese, to serve
                """,
                """
                Fry the onion, carrot and garlic in oil for 5 minutes.
                Add the mince and cook on high heat for 8 minutes until browned, breaking it up.
                Add the tomatoes, tomato paste, oregano, pepper, sugar and salt. Cover and simmer for 25 minutes.
                Boil the spaghetti in salted water for 10 minutes or as the packet says. Drain.
                Serve the sauce over the spaghetti with grated cheese.
                """,
                "Many cheeses are made with animal rennet. Check the label in the Halal tab."),
            r("pancakes", "Fluffy Pancakes", "Breakfast", "World", 4, 10, 15,
                "Soft, thick pancakes with honey or date molasses.",
                """
                1 1/2 cups flour (maida)
                2 tbsp sugar
                2 tsp baking powder
                1/4 tsp salt
                1 1/4 cups milk
                1 egg
                3 tbsp melted butter
                1/2 tsp vanilla powder
                """,
                """
                Mix flour, sugar, baking powder and salt in a bowl.
                In another bowl whisk milk, egg, melted butter and vanilla.
                Pour the wet mix into the dry and stir gently. Small lumps are fine.
                Heat a non-stick pan on medium-low heat. Pour 1/4 cup batter for each pancake.
                Cook for 2 minutes until bubbles appear, flip and cook 1 minute more.
                """),
            r("chocolate-cake", "Simple Chocolate Cake", "Sweets", "World", 8, 15, 40,
                "Moist one-bowl chocolate cake. Works in an oven or a pressure cooker.",
                """
                1 1/2 cups flour (maida)
                1 cup sugar
                1/2 cup cocoa powder
                1 tsp baking soda
                1 tsp baking powder
                1/2 tsp salt
                2 eggs
                1 cup milk
                1/2 cup oil
                1 tsp vanilla powder
                1/2 cup hot water
                """,
                """
                Heat the oven to 180°C, or heat a pressure cooker (without water, gasket and whistle removed) on a salt bed for 10 minutes.
                Grease a cake tin and dust it with flour.
                Mix all dry items. Add eggs, milk, oil and vanilla and beat until smooth. Stir in the hot water; the batter will be thin.
                Pour into the tin and bake for 35-40 minutes (oven) or 45 minutes on low heat (pressure cooker), until a toothpick comes out clean.
                Cool for 15 minutes before taking it out of the tin.
                """,
                "Vanilla powder is used here because vanilla extract is made with alcohol."),
            r("thai-soup", "Thai Clear Chicken Soup", "World", "World", 4, 15, 20,
                "Light, sour and spicy chicken soup with lemongrass.",
                """
                250 g boneless chicken, thin slices
                5 cups chicken stock or water
                2 stalks lemongrass, crushed
                4 lemon leaves (kaffir lime leaves)
                1 inch ginger, sliced
                1 cup mushrooms, sliced
                1 small tomato, quartered
                2 tbsp fish sauce or 1 tsp salt
                3 tbsp lemon juice
                3 green chillies, crushed
                2 tbsp coriander leaves
                """,
                """
                Boil the stock with lemongrass, lemon leaves and ginger for 10 minutes.
                Add the chicken and cook for 5 minutes.
                Add mushrooms, tomato and fish sauce (or salt). Cook for 3 minutes.
                Turn off the heat, add lemon juice, green chillies and coriander. Serve hot.
                """)
        )
    }

    fun get(id: String): Recipe? = all.firstOrNull { it.id == id }
}
