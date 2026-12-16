def s(en, bn, ar="", h=""):
    x = {"en": en, "bn": bn}
    if ar: x["ar"] = ar
    if h: x["h"] = h
    return x

wudu = {"title": "Wudu", "sub": "Step by step, Hanafi", "intro": "Wudu is needed for salah, for touching the Quran and for tawaf. Use clean water and do not waste it, even at a river.",
 "introBn": "নামাজ, কুরআন স্পর্শ ও তাওয়াফের জন্য অজু জরুরি। পরিষ্কার পানি ব্যবহার করুন, নদীর পাশে থাকলেও পানি অপচয় করবেন না।",
 "sections": [
  {"title": "Four fard parts", "items": [
    s("Wash the whole face once: from the hairline to below the chin, and from one ear to the other.", "পুরো মুখমণ্ডল একবার ধোয়া: কপালের চুলের গোড়া থেকে থুতনির নিচ পর্যন্ত এবং এক কানের লতি থেকে অন্য কানের লতি পর্যন্ত।", h="1"),
    s("Wash both arms once, up to and including the elbows.", "দুই হাত কনুইসহ একবার ধোয়া।", h="2"),
    s("Wipe at least a quarter of the head once with a wet hand.", "ভেজা হাতে মাথার অন্তত এক-চতুর্থাংশ একবার মাসেহ করা।", h="3"),
    s("Wash both feet once, up to and including the ankles.", "দুই পা টাখনুসহ একবার ধোয়া।", h="4"),
  ]},
  {"title": "Full wudu in order (sunnah way)", "items": [
    s("Make the intention in your heart to clean yourself for salah.", "মনে মনে নামাজের জন্য পবিত্র হওয়ার নিয়ত করুন।", h="1"),
    s("Say Bismillah.", "বিসমিল্লাহ বলুন।", "بِسْمِ اللَّهِ", h="2"),
    s("Wash both hands up to the wrists three times, and run water between the fingers.", "দুই হাত কবজি পর্যন্ত তিনবার ধুয়ে নিন এবং আঙুলের ফাঁকে পানি পৌঁছান।", h="3"),
    s("Clean the teeth with a miswak, or with a finger if you have none.", "মিসওয়াক দিয়ে দাঁত পরিষ্কার করুন, না থাকলে আঙুল দিয়ে।", h="4"),
    s("Rinse the mouth three times with the right hand.", "ডান হাতে পানি নিয়ে তিনবার কুলি করুন।", h="5"),
    s("Draw water into the nose with the right hand and blow it out with the left, three times.", "ডান হাতে নাকে পানি দিন এবং বাম হাতে ঝেড়ে ফেলুন, তিনবার।", h="6"),
    s("Wash the whole face three times. Run wet fingers through a thick beard.", "পুরো মুখমণ্ডল তিনবার ধোয়া। ঘন দাড়ি থাকলে ভেজা আঙুল দিয়ে খিলাল করুন।", h="7"),
    s("Wash the right arm, then the left, from the fingertips up to and including the elbow, three times each.", "প্রথমে ডান হাত, তারপর বাম হাত, আঙুলের মাথা থেকে কনুইসহ তিনবার করে ধোয়া।", h="8"),
    s("Wipe the whole head once with wet hands, from the front to the back and back again.", "ভেজা হাতে পুরো মাথা একবার মাসেহ করুন, সামনে থেকে পেছনে এবং আবার সামনে।", h="9"),
    s("Wipe the ears: the inside with the index fingers and the back with the thumbs. Many Hanafi scholars also wipe the back of the neck with the backs of the fingers.", "কান মাসেহ করুন: শাহাদাত আঙুল দিয়ে কানের ভেতর এবং বুড়ো আঙুল দিয়ে কানের পেছন। অনেক হানাফি আলেম আঙুলের পিঠ দিয়ে ঘাড় মাসেহ করাও মুস্তাহাব বলেন।", h="10"),
    s("Wash the right foot, then the left, up to and including the ankles, three times each. Clean between the toes with the little finger of the left hand.", "প্রথমে ডান পা, তারপর বাম পা, টাখনুসহ তিনবার করে ধোয়া। বাম হাতের কনিষ্ঠা আঙুল দিয়ে পায়ের আঙুলের ফাঁক খিলাল করুন।", h="11"),
    s("Read the dua after wudu.", "অজুর পর দোয়া পড়ুন।", "أَشْهَدُ أَنْ لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ وَأَشْهَدُ أَنَّ مُحَمَّدًا عَبْدُهُ وَرَسُولُهُ", h="12"),
  ]},
  {"title": "Things that break wudu", "items": [
    s("Anything that comes out of the front or back private parts: urine, stool or wind.", "সামনের বা পেছনের রাস্তা দিয়ে কিছু বের হওয়া: প্রস্রাব, পায়খানা বা বায়ু।"),
    s("Blood, pus or fluid that comes out of the body and flows beyond the wound.", "শরীর থেকে রক্ত, পুঁজ বা পানি বের হয়ে ক্ষতস্থান থেকে গড়িয়ে পড়া।"),
    s("Vomiting a mouthful.", "মুখ ভরে বমি করা।"),
    s("Sleeping while lying down or leaning so that you would fall if the support were taken away.", "শুয়ে বা হেলান দিয়ে এমনভাবে ঘুমানো যে হেলান সরিয়ে নিলে পড়ে যাবে।"),
    s("Fainting, losing your senses or becoming intoxicated.", "অজ্ঞান হওয়া, হুঁশ হারানো বা নেশাগ্রস্ত হওয়া।"),
    s("Laughing out loud during a salah that has ruku and sujud (this also breaks the salah).", "রুকু-সিজদাযুক্ত নামাজে উচ্চস্বরে হাসা (এতে নামাজও ভেঙে যায়)।"),
  ]},
 ]}

THANA = "سُبْحَانَكَ اللَّهُمَّ وَبِحَمْدِكَ وَتَبَارَكَ اسْمُكَ وَتَعَالَى جَدُّكَ وَلَا إِلَهَ غَيْرُكَ"
TASH = "التَّحِيَّاتُ لِلَّهِ وَالصَّلَوَاتُ وَالطَّيِّبَاتُ، السَّلَامُ عَلَيْكَ أَيُّهَا النَّبِيُّ وَرَحْمَةُ اللَّهِ وَبَرَكَاتُهُ، السَّلَامُ عَلَيْنَا وَعَلَى عِبَادِ اللَّهِ الصَّالِحِينَ، أَشْهَدُ أَنْ لَا إِلَهَ إِلَّا اللَّهُ وَأَشْهَدُ أَنَّ مُحَمَّدًا عَبْدُهُ وَرَسُولُهُ"
DUROOD = "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ وَعَلَى آلِ مُحَمَّدٍ كَمَا صَلَّيْتَ عَلَى إِبْرَاهِيمَ وَعَلَى آلِ إِبْرَاهِيمَ إِنَّكَ حَمِيدٌ مَجِيدٌ، اللَّهُمَّ بَارِكْ عَلَى مُحَمَّدٍ وَعَلَى آلِ مُحَمَّدٍ كَمَا بَارَكْتَ عَلَى إِبْرَاهِيمَ وَعَلَى آلِ إِبْرَاهِيمَ إِنَّكَ حَمِيدٌ مَجِيدٌ"
MASURA = "اللَّهُمَّ إِنِّي ظَلَمْتُ نَفْسِي ظُلْمًا كَثِيرًا وَلَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنْتَ فَاغْفِرْ لِي مَغْفِرَةً مِنْ عِنْدِكَ وَارْحَمْنِي إِنَّكَ أَنْتَ الْغَفُورُ الرَّحِيمُ"
QUNUT = "اللَّهُمَّ إِنَّا نَسْتَعِينُكَ وَنَسْتَغْفِرُكَ وَنُؤْمِنُ بِكَ وَنَتَوَكَّلُ عَلَيْكَ وَنُثْنِي عَلَيْكَ الْخَيْرَ وَنَشْكُرُكَ وَلَا نَكْفُرُكَ وَنَخْلَعُ وَنَتْرُكُ مَنْ يَفْجُرُكَ، اللَّهُمَّ إِيَّاكَ نَعْبُدُ وَلَكَ نُصَلِّي وَنَسْجُدُ وَإِلَيْكَ نَسْعَى وَنَحْفِدُ وَنَرْجُو رَحْمَتَكَ وَنَخْشَى عَذَابَكَ إِنَّ عَذَابَكَ بِالْكُفَّارِ مُلْحِقٌ"

salah = {"title": "Salah", "sub": "How to pray, Hanafi", "intro": "The five daily prayers are fard for every sane adult Muslim. This guide follows the Hanafi way, the way most people in Bangladesh pray.",
 "introBn": "প্রত্যেক প্রাপ্তবয়স্ক সুস্থ মস্তিষ্কের মুসলমানের উপর পাঁচ ওয়াক্ত নামাজ ফরজ। এই নির্দেশনা হানাফি মাজহাব অনুযায়ী, বাংলাদেশের বেশিরভাগ মানুষ যেভাবে নামাজ পড়েন।",
 "sections": [
  {"title": "Rakats of each prayer", "items": [
    s("2 sunnah, then 2 fard.", "২ রাকাত সুন্নত, তারপর ২ রাকাত ফরজ।", h="Fajr"),
    s("4 sunnah, 4 fard, then 2 sunnah. 2 nafl after is good.", "৪ রাকাত সুন্নত, ৪ রাকাত ফরজ, তারপর ২ রাকাত সুন্নত। পরে ২ রাকাত নফল উত্তম।", h="Dhuhr"),
    s("4 sunnah (not stressed), then 4 fard.", "৪ রাকাত সুন্নত (গায়রে মুয়াক্কাদা), তারপর ৪ রাকাত ফরজ।", h="Asr"),
    s("3 fard, then 2 sunnah. 2 nafl after is good.", "৩ রাকাত ফরজ, তারপর ২ রাকাত সুন্নত। পরে ২ রাকাত নফল উত্তম।", h="Maghrib"),
    s("4 sunnah (not stressed), 4 fard, 2 sunnah, then 3 witr (wajib).", "৪ রাকাত সুন্নত (গায়রে মুয়াক্কাদা), ৪ রাকাত ফরজ, ২ রাকাত সুন্নত, তারপর ৩ রাকাত বিতর (ওয়াজিব)।", h="Isha"),
    s("4 sunnah, 2 fard with the imam, then 4 sunnah and 2 sunnah.", "৪ রাকাত সুন্নত, ইমামের সাথে ২ রাকাত ফরজ, তারপর ৪ রাকাত ও ২ রাকাত সুন্নত।", h="Jumuah"),
  ]},
  {"title": "Before you start", "items": [
    s("Have wudu. Your body, clothes and the place of prayer must be clean.", "অজু থাকতে হবে। শরীর, কাপড় ও নামাজের জায়গা পবিত্র হতে হবে।"),
    s("Cover the awrah: for men from the navel to below the knees, for women the whole body except the face, hands and feet.", "সতর ঢাকা: পুরুষের নাভি থেকে হাঁটুর নিচ পর্যন্ত, নারীর মুখ, হাত ও পা ছাড়া পুরো শরীর।"),
    s("The time of the prayer must have started. Face the qibla.", "নামাজের ওয়াক্ত শুরু হতে হবে। কিবলামুখী হয়ে দাঁড়াতে হবে।"),
  ]},
  {"title": "Two rakats, step by step", "items": [
    s("Stand facing the qibla and make the intention in your heart for the prayer you are about to pray.", "কিবলামুখী হয়ে দাঁড়িয়ে যে নামাজ পড়বেন মনে মনে তার নিয়ত করুন।", h="1"),
    s("Raise your hands (men to the ears, women to the shoulders) and say the opening takbir.", "হাত তুলুন (পুরুষ কান পর্যন্ত, নারী কাঁধ পর্যন্ত) এবং তাকবিরে তাহরিমা বলুন।", "اللَّهُ أَكْبَرُ", h="2"),
    s("Fold the right hand over the left: men below the navel, women on the chest. Read the Thana quietly.", "ডান হাত বাম হাতের উপর রাখুন: পুরুষ নাভির নিচে, নারী বুকের উপর। নিচু স্বরে সানা পড়ুন।", THANA, h="3"),
    s("Quietly say Audhu billah and Bismillah.", "নিচু স্বরে আউযুবিল্লাহ ও বিসমিল্লাহ পড়ুন।", "أَعُوذُ بِاللَّهِ مِنَ الشَّيْطَانِ الرَّجِيمِ، بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ", h="4"),
    s("Read Surah al-Fatiha, say Amin quietly, then read another surah or at least three short ayahs.", "সূরা ফাতিহা পড়ুন, নিচু স্বরে আমীন বলুন, তারপর আরেকটি সূরা বা অন্তত ছোট তিন আয়াত পড়ুন।", h="5"),
    s("Say Allahu Akbar and bow (ruku) with hands on the knees and the back straight. Say three times:", "আল্লাহু আকবার বলে রুকুতে যান, হাত হাঁটুর উপর এবং পিঠ সোজা রাখুন। তিনবার বলুন:", "سُبْحَانَ رَبِّيَ الْعَظِيمِ", h="6"),
    s("Rise saying Sami Allahu liman hamidah, and when standing straight say Rabbana lakal hamd.", "সামিআল্লাহু লিমান হামিদাহ বলে উঠুন, সোজা দাঁড়িয়ে রাব্বানা লাকাল হামদ বলুন।", "سَمِعَ اللَّهُ لِمَنْ حَمِدَهُ · رَبَّنَا لَكَ الْحَمْدُ", h="7"),
    s("Say Allahu Akbar and go into sujud: knees first, then hands, then nose and forehead. Say three times:", "আল্লাহু আকবার বলে সিজদায় যান: প্রথমে হাঁটু, তারপর হাত, তারপর নাক ও কপাল। তিনবার বলুন:", "سُبْحَانَ رَبِّيَ الْأَعْلَى", h="8"),
    s("Say Allahu Akbar and sit up for a moment, then make the second sujud the same way.", "আল্লাহু আকবার বলে একটু সোজা হয়ে বসুন, তারপর একইভাবে দ্বিতীয় সিজদা করুন।", h="9"),
    s("Stand for the second rakat and pray it the same way from Surah al-Fatiha (no Thana).", "দ্বিতীয় রাকাতের জন্য দাঁড়ান এবং সূরা ফাতিহা থেকে একইভাবে পড়ুন (সানা নেই)।", h="10"),
    s("After the two sujud of the second rakat, sit and read the Tashahhud. Raise the index finger at 'la ilaha' and lower it at 'illallah'.", "দ্বিতীয় রাকাতের দুই সিজদার পর বসে তাশাহহুদ পড়ুন। 'লা ইলাহা' বলার সময় শাহাদাত আঙুল তুলুন এবং 'ইল্লাল্লাহ' বলার সময় নামান।", TASH, h="11"),
    s("In the last sitting, read Durood Ibrahim.", "শেষ বৈঠকে দরূদে ইবরাহিম পড়ুন।", DUROOD, h="12"),
    s("Then a dua, for example this one taught to Abu Bakr (RA).", "তারপর একটি দোয়া, যেমন আবু বকর (রা.)-কে শেখানো এই দোয়া।", MASURA, h="13"),
    s("Turn your face to the right, then to the left, saying the salam each time.", "প্রথমে ডানে, তারপর বামে মুখ ফিরিয়ে সালাম বলুন।", "السَّلَامُ عَلَيْكُمْ وَرَحْمَةُ اللَّهِ", h="14"),
  ]},
  {"title": "Three and four rakats", "items": [
    s("After the second rakat, sit and read only the Tashahhud, then say Allahu Akbar and stand for the third rakat.", "দ্বিতীয় রাকাতের পর বসে শুধু তাশাহহুদ পড়ুন, তারপর আল্লাহু আকবার বলে তৃতীয় রাকাতের জন্য দাঁড়ান।"),
    s("In the third and fourth rakats of a fard prayer, read only Surah al-Fatiha. In sunnah, nafl and witr, read al-Fatiha and another surah in every rakat.", "ফরজ নামাজের তৃতীয় ও চতুর্থ রাকাতে শুধু সূরা ফাতিহা পড়ুন। সুন্নত, নফল ও বিতরে প্রতি রাকাতে ফাতিহার সাথে আরেকটি সূরা পড়ুন।"),
    s("In the last sitting read Tashahhud, Durood and a dua, then end with the salam.", "শেষ বৈঠকে তাশাহহুদ, দরূদ ও দোয়া পড়ে সালাম ফিরিয়ে শেষ করুন।"),
  ]},
  {"title": "Witr (3 rakats, Hanafi)", "items": [
    s("Pray two rakats and sit for the Tashahhud, then stand for the third rakat.", "দুই রাকাত পড়ে তাশাহহুদের জন্য বসুন, তারপর তৃতীয় রাকাতের জন্য দাঁড়ান।"),
    s("In the third rakat read al-Fatiha and a surah, then raise your hands saying Allahu Akbar, fold them again and read Dua Qunut before going to ruku.", "তৃতীয় রাকাতে ফাতিহা ও সূরা পড়ে আল্লাহু আকবার বলে হাত তুলুন, আবার হাত বেঁধে রুকুর আগে দোয়া কুনুত পড়ুন।", QUNUT),
    s("Finish with ruku, sujud, the last sitting and the salam as usual.", "তারপর স্বাভাবিকভাবে রুকু, সিজদা, শেষ বৈঠক ও সালাম দিয়ে শেষ করুন।"),
  ]},
  {"title": "If you make a mistake (sajdah sahw)", "items": [
    s("If you forget a wajib part, such as the first sitting, the salah is still valid but you make two extra sujud at the end.", "যদি কোনো ওয়াজিব ভুলে যান, যেমন প্রথম বৈঠক, তবে নামাজ সহিহ থাকবে, তবে শেষে দুটি সাহু সিজদা দিতে হবে।"),
    s("In the last sitting read only the Tashahhud, give one salam to the right, make two sujud, then sit and read Tashahhud, Durood and dua and finish with the salam.", "শেষ বৈঠকে শুধু তাশাহহুদ পড়ে ডান দিকে এক সালাম ফেরান, দুটি সিজদা করুন, তারপর বসে তাশাহহুদ, দরূদ ও দোয়া পড়ে সালাম ফেরান।"),
    s("If a fard part is missed, such as a ruku or a sujud, the salah must be prayed again.", "কোনো ফরজ বাদ পড়লে, যেমন রুকু বা সিজদা, নামাজ আবার পড়তে হবে।"),
  ]},
  {"title": "Things that break salah", "items": [
    s("Talking, eating or drinking, even a little.", "কথা বলা, অল্প হলেও খাওয়া বা পান করা।"),
    s("Laughing out loud, or losing wudu.", "উচ্চস্বরে হাসা অথবা অজু ভেঙে যাওয়া।"),
    s("Turning the chest away from the qibla, or a lot of extra movement that looks like you are not praying.", "বুক কিবলা থেকে ঘুরে যাওয়া, অথবা এমন বেশি নড়াচড়া যাতে মনে হয় নামাজ পড়ছেন না।"),
    s("Leaving out a fard part, or reading so wrongly that the meaning changes badly.", "কোনো ফরজ বাদ দেওয়া, অথবা এমন ভুল পড়া যাতে অর্থ মারাত্মকভাবে বদলে যায়।"),
  ]},
 ]}
