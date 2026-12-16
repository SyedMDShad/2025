W = """Allah and faith
اللَّه|Allah|আল্লাহ
رَبّ|Lord|রব, প্রতিপালক
إِلَٰه|god, deity|ইলাহ, উপাস্য
دِين|religion, way of life; judgement|দ্বীন, জীবনব্যবস্থা; প্রতিদান
إِيمَان|faith|ঈমান, বিশ্বাস
إِسْلَام|submission to Allah|ইসলাম, আত্মসমর্পণ
تَقْوَىٰ|God-consciousness|তাকওয়া, আল্লাহভীতি
رَحْمَة|mercy|রহমত, দয়া
ذِكْر|remembrance|জিকির, স্মরণ
صَلَاة|prayer|সালাত, নামাজ
زَكَاة|zakat, purifying charity|জাকাত
صَبْر|patience|সবর, ধৈর্য
شُكْر|thankfulness|শুকর, কৃতজ্ঞতা
تَوْبَة|repentance|তওবা
هُدًى|guidance|হেদায়েত, পথনির্দেশ
حَقّ|truth, right|হক, সত্য
نُور|light|নূর, আলো
جَنَّة|garden, Paradise|জান্নাত, বাগান
نَار|fire, Hell|আগুন, জাহান্নাম
آخِرَة|the Hereafter|আখিরাত, পরকাল
People
نَاس|people, mankind|মানুষ
إِنْسَان|human being|ইনসান, মানুষ
رَسُول|messenger|রাসূল, বার্তাবাহক
نَبِيّ|prophet|নবী
مَلَك|angel|ফেরেশতা
عَبْد|servant, slave|বান্দা, দাস
مُؤْمِن|believer|মুমিন, বিশ্বাসী
كَافِر|disbeliever|কাফির, অবিশ্বাসী
قَوْم|people, nation|কওম, জাতি
أَب|father|পিতা
أُمّ|mother|মা
اِبْن|son|পুত্র
أَخ|brother|ভাই
زَوْج|spouse, pair|স্বামী বা স্ত্রী, জোড়া
Actions
قَالَ|he said|সে বলল
كَانَ|he was|সে ছিল
جَعَلَ|he made, placed|সে বানাল, রাখল
عَلِمَ|he knew|সে জানল
آمَنَ|he believed|সে ঈমান আনল
عَمِلَ|he did, worked|সে কাজ করল
خَلَقَ|he created|সে সৃষ্টি করল
رَأَىٰ|he saw|সে দেখল
سَمِعَ|he heard|সে শুনল
جَاءَ|he came|সে এল
أَتَىٰ|he came, brought|সে এল, নিয়ে এল
أَنْزَلَ|he sent down|সে নাজিল করল
هَدَىٰ|he guided|সে পথ দেখাল
غَفَرَ|he forgave|সে ক্ষমা করল
كَتَبَ|he wrote, prescribed|সে লিখল, বিধান দিল
قَرَأَ|he read, recited|সে পড়ল
دَعَا|he called, prayed|সে ডাকল, দোয়া করল
أَكَلَ|he ate|সে খেল
شَرِبَ|he drank|সে পান করল
Nature and creation
سَمَاء|sky, heaven|আসমান, আকাশ
أَرْض|earth, land|জমিন, পৃথিবী
شَمْس|sun|সূর্য
قَمَر|moon|চাঁদ
نَجْم|star|তারা
مَاء|water|পানি
بَحْر|sea|সমুদ্র
جَبَل|mountain|পাহাড়
شَجَر|trees|গাছ
رِيح|wind|বাতাস
بَيْت|house|ঘর
كِتَاب|book|কিতাব, বই
قَلْب|heart|অন্তর
نَفْس|self, soul|নফস, আত্মা
يَد|hand|হাত
عَيْن|eye, spring|চোখ, ঝরনা
Time
يَوْم|day|দিন
لَيْل|night|রাত
نَهَار|daytime|দিনের বেলা
سَاعَة|hour; the Hour|সময়; কিয়ামত
شَهْر|month|মাস
سَنَة|year|বছর
صُبْح|morning|সকাল
Small words
فِي|in|মধ্যে, ভেতরে
مِنْ|from|থেকে
إِلَىٰ|to, towards|দিকে, পর্যন্ত
عَلَىٰ|on, upon|উপর
عَنْ|about, from|সম্পর্কে, থেকে
مَعَ|with|সাথে
لَا|no, not|না
مَا|what; not|কী; না
مَنْ|who|কে, যে
إِنَّ|indeed|নিশ্চয়ই
إِنْ|if|যদি
إِلَّا|except|ছাড়া
هُوَ|he|সে (পুরুষ)
هِيَ|she|সে (নারী)
أَنْتَ|you|তুমি
نَحْنُ|we|আমরা
هُمْ|they|তারা
أَنَا|I|আমি
هَٰذَا|this|এটি
ذَٰلِكَ|that|ওটি
الَّذِي|who, which|যে, যিনি
كُلّ|all, every|সব, প্রত্যেক
قَدْ|indeed, certainly|নিশ্চয়, অবশ্যই
ثُمَّ|then|তারপর
يَا|O (calling)|হে"""
words = []
cat = ""
for l in W.strip().split("\n"):
    if "|" not in l:
        cat = l.strip(); continue
    ar, en, bn = l.split("|")
    words.append({"ar": ar, "en": en, "bn": bn, "cat": cat})
