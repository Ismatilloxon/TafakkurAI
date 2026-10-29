package com.example.tafakkurai.learning.domain

/**
 * An offline starter library, with real item counts and stable, source-specific IDs.
 * Meanings are localized study summaries, not a replacement for a full translation/tafsir.
 * See docs/islamic-study-content.md for scope, sources and editorial rules.
 */
object IslamicStudyCatalog {
    val categories: List<StudyCategory> = listOf(
        quran("daily-conduct", "sun", "33:41", "يَا أَيُّهَا الَّذِينَ آمَنُوا اذْكُرُوا اللَّهَ ذِكْرًا كَثِيرًا"),
        quran("obligations", "heart", "2:43", "وَأَقِيمُوا الصَّلَاةَ وَآتُوا الزَّكَاةَ وَارْكَعُوا مَعَ الرَّاكِعِينَ"),
        quran("heart", "heart", "13:28", "أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ"),
        quran("manners", "smile", "17:53", "وَقُل لِّعِبَادِي يَقُولُوا الَّتِي هِيَ أَحْسَنُ"),
        quran("knowledge", "brain", "20:114", "وَقُل رَّبِّ زِدْنِي عِلْمًا"),
        quran("patience", "bookmark", "2:153", "يَا أَيُّهَا الَّذِينَ آمَنُوا اسْتَعِينُوا بِالصَّبْرِ وَالصَّلَاةِ إِنَّ اللَّهَ مَعَ الصَّابِرِينَ"),
        quran("tawheed", "star", "112:1", "قُلْ هُوَ اللَّهُ أَحَدٌ"),
        quran("mercy", "heart", "39:53", "لَا تَقْنَطُوا مِن رَّحْمَةِ اللَّهِ"),
        quran("dua", "heart", "2:201", "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ"),
        quran("prophets", "book", "21:107", "وَمَا أَرْسَلْنَاكَ إِلَّا رَحْمَةً لِّلْعَالَمِينَ"),
        quran("accountability", "briefcase", "99:7", "فَمَن يَعْمَلْ مِثْقَالَ ذَرَّةٍ خَيْرًا يَرَهُ"),
        quran("akhirah", "clock", "87:17", "وَالْآخِرَةُ خَيْرٌ وَأَبْقَىٰ"),
        quran("jannah", "leaf", "56:25", "لَا يَسْمَعُونَ فِيهَا لَغْوًا وَلَا تَأْثِيمًا"),
        quran("jahannam", "flame", "25:65", "رَبَّنَا اصْرِفْ عَنَّا عَذَابَ جَهَنَّمَ إِنَّ عَذَابَهَا كَانَ غَرَامًا"),

        hadith("intentions", "heart", "bukhari", "1", "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ"),
        hadith("daily-worship", "sun", "muslim", "223", "الطُّهُورُ شَطْرُ الإِيمَانِ"),
        hadith("manners", "smile", "bukhari", "13", "لَا يُؤْمِنُ أَحَدُكُمْ حَتَّى يُحِبَّ لِأَخِيهِ مَا يُحِبُّ لِنَفْسِهِ"),
        hadith("knowledge", "brain", "muslim", "2699a", "وَمَنْ سَلَكَ طَرِيقًا يَلْتَمِسُ فِيهِ عِلْمًا سَهَّلَ اللَّهُ لَهُ بِهِ طَرِيقًا إِلَى الْجَنَّةِ"),
        hadith("patience", "bookmark", "muslim", "2999", "إِنْ أَصَابَتْهُ سَرَّاءُ شَكَرَ فَكَانَ خَيْرًا لَهُ وَإِنْ أَصَابَتْهُ ضَرَّاءُ صَبَرَ فَكَانَ خَيْرًا لَهُ"),
        hadith("mercy", "heart", "bukhari", "6013", "مَنْ لَا يَرْحَمُ لَا يُرْحَمُ"),
        hadith("dua", "heart", "bukhari", "6340", "يُسْتَجَابُ لِأَحَدِكُمْ مَا لَمْ يَعْجَلْ يَقُولُ دَعَوْتُ فَلَمْ يُسْتَجَبْ لِي"),
        hadith("hereafter", "clock", "bukhari", "6416", "كُنْ فِي الدُّنْيَا كَأَنَّكَ غَرِيبٌ أَوْ عَابِرُ سَبِيلٍ"),
        hadith("adhkar", "star", "bukhari", "6406", "سُبْحَانَ اللَّهِ الْعَظِيمِ، سُبْحَانَ اللَّهِ وَبِحَمْدِهِ"),
        hadith("sleep", "moon", "bukhari", "6324", "بِاسْمِكَ اللَّهُمَّ أَمُوتُ وَأَحْيَا"),
        hadith("eating", "leaf", "bukhari", "5376", "يَا غُلَامُ سَمِّ اللَّهَ، وَكُلْ بِيَمِينِكَ وَكُلْ مِمَّا يَلِيكَ"),
        hadith("anger", "heart", "bukhari", "6116", "لَا تَغْضَبْ"),

        arabic("names", "star",
            word("allah", "اللَّه", "1:1"), word("rahman", "الرَّحْمَٰن", "1:1"), word("rahim", "الرَّحِيم", "1:1")),
        arabic("prophets", "book",
            word("adam", "آدَم", "2:31"), word("nuh", "نُوح", "3:33"), word("ibrahim", "إِبْرَاهِيم", "3:33")),
        arabic("people", "users",
            word("nas", "نَاس", "114:1"), word("malik", "مَلِك", "114:2"), word("insan", "إِنْسَان", "103:2")),
        arabic("family", "heart",
            word("ab", "أَب", "12:4"), word("umm", "أُمّ", "28:7"), word("akh", "أَخ", "12:8")),
        arabic("body", "heart",
            word("qalb", "قَلْب", "26:89"), word("ayn", "عَيْن", "90:8"), word("yad", "يَد", "111:1")),
        arabic("nature", "leaf",
            word("shams", "شَمْس", "91:1"), word("qamar", "قَمَر", "91:2"), word("ard", "أَرْض", "91:6")),
        arabic("time", "clock",
            word("yawm", "يَوْم", "1:4"), word("layl", "لَيْل", "92:1"), word("nahar", "نَهَار", "92:2")),
        arabic("worship", "sun",
            word("salah", "صَلَاة", "2:43"), word("zakah", "زَكَاة", "2:43"), word("iman", "إِيمَان", "49:7")),
        arabic("hereafter", "briefcase",
            word("akhirah", "آخِرَة", "87:17"), word("jannah", "جَنَّة", "2:35"), word("nar", "نَار", "2:24")),
        arabic("ethics", "smile",
            word("khayr", "خَيْر", "99:7"), word("sharr", "شَرّ", "99:8"), word("sabr", "صَبْر", "2:153")),
        arabic("speech", "brain",
            word("ilm", "عِلْم", "20:114"), word("qawl", "قَوْل", "50:18"), word("kitab", "كِتَاب", "2:2")),
        arabic("verbs", "activity",
            word("qala", "قَالَ", "2:30"), word("khalaqa", "خَلَقَ", "96:1"), word("alima", "عَلِمَ", "8:66")),
        arabic("pronouns", "languages",
            word("huwa", "هُوَ", "112:1"), word("anta", "أَنْتَ", "2:32"), word("nahnu", "نَحْنُ", "15:9")),
        arabic("particles", "repeat",
            word("fi", "فِي", "2:2"), word("min", "مِنْ", "113:2"), word("ila", "إِلَىٰ", "2:28")),
        arabic("more", "more",
            word("ma", "مَاء", "21:30"), word("bayt", "بَيْت", "106:3"), word("rizq", "رِزْق", "2:60")),
    )

    fun category(kind: StudyKind, id: String): StudyCategory? =
        categories.firstOrNull { it.kind == kind && it.id == id }

    private fun quran(id: String, icon: String, reference: String, text: String) = StudyCategory(
        id, StudyKind.QURAN_MEANING, "study.category.quran.$id", icon,
        listOf(StudyItem(
            "quran:$reference", text, "study.meaning.quran.$id", null,
            "study.source.quran.${reference.replace(':', '_')}", "https://quran.com/${reference.replace(':', '/')}",
        )),
    )

    private fun hadith(id: String, icon: String, collection: String, number: String, text: String) = StudyCategory(
        id, StudyKind.HADITH, "study.category.hadith.$id", icon,
        listOf(StudyItem(
            "hadith:$collection:$number", text, "study.meaning.hadith.$id", null,
            "study.source.$collection.$number", "https://sunnah.com/$collection:$number",
        )),
    )

    private fun arabic(id: String, icon: String, vararg items: StudyItem) = StudyCategory(
        id, StudyKind.ARABIC, "study.category.arabic.$id", icon, items.toList(),
    )

    private fun word(id: String, text: String, reference: String) = StudyItem(
        "arabic:$id", text, "study.meaning.arabic.$id", "study.transliteration.$id",
        "study.source.quran.${reference.replace(':', '_')}", "https://quran.com/${reference.replace(':', '/')}",
    )
}
