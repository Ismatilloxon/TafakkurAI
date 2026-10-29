# Islamic study starter content

Reviewed against the linked source texts on 2026-09-05. The production source of truth is
`shared/src/commonMain/kotlin/com/example/tafakkurai/learning/domain/IslamicStudyCatalog.kt`.
The four `i18n/Catalog*.kt` tables contain the app's own short study summaries and word glosses.

## Scope and presentation

The offline library contains **71 cards**: 14 Qurʼan selections, 12 hadith selections and
45 Arabic words. It covers all 14 Qurʼan topics, 12 hadith topics and 15 vocabulary categories
shown by the reference service. These are small starter scopes, not the much larger collections
or item counts shown in the reference screenshots. UI counts are derived from actual items.

Qurʼan and hadith cards preserve Arabic source wording, sometimes as a short excerpt from a
longer verse or report. The localized meaning is an editorial study summary, not a complete
translation, tafsir or religious ruling. The visible scope notice and each card's source link
make the distinction explicit and let the reader open the full context. No third-party modern
translation has been copied as the app's translation.

Vocabulary cards use a dictionary-style word form with a brief contextual gloss. The cited
verse may contain an inflected, definite, dual or suffixed form of that word. For example, the
card for “eye” cites the dual form in 90:8; the card for “father” cites a possessive form in 12:4.
The display does not claim that the dictionary form is a complete quotation of that verse.
Pronunciation aids use Latin script for English/Uzbek Latin and Cyrillic for Russian/Uzbek
Cyrillic. They are reading aids rather than a replacement for Arabic pronunciation instruction.

The source publisher [Quran.com](https://quran.com) supplies the verse context, and
[Sunnah.com](https://sunnah.com) supplies the exact hadith collection and report numbers.
The [Quranic Arabic Corpus](https://corpus.quran.com/qurandictionary.jsp) explains why brief
word glosses depend on context. Hadith reference and Arabic excerpt were checked directly:
reference-site titles and report IDs were not assumed to agree.

## Qurʼan selections

| Topic ID | Verse context |
| --- | --- |
| `daily-conduct` | [33:41](https://quran.com/33/41) |
| `obligations` | [2:43](https://quran.com/2/43) |
| `heart` | [13:28](https://quran.com/13/28) |
| `manners` | [17:53](https://quran.com/17/53) |
| `knowledge` | [20:114](https://quran.com/20/114) |
| `patience` | [2:153](https://quran.com/2/153) |
| `tawheed` | [112:1](https://quran.com/112/1) |
| `mercy` | [39:53](https://quran.com/39/53) |
| `dua` | [2:201](https://quran.com/2/201) |
| `prophets` | [21:107](https://quran.com/21/107) |
| `accountability` | [99:7](https://quran.com/99/7) |
| `akhirah` | [87:17](https://quran.com/87/17) |
| `jannah` | [56:25](https://quran.com/56/25) |
| `jahannam` | [25:65](https://quran.com/25/65) |

## Hadith selections

All reports are from Sahih al-Bukhari or Sahih Muslim; full chains, wording and collection
context are available at the linked publisher. The card may show only the indicated teaching.

| Topic ID | Report |
| --- | --- |
| `intentions` | [Sahih al-Bukhari 1](https://sunnah.com/bukhari:1) |
| `daily-worship` | [Sahih Muslim 223](https://sunnah.com/muslim:223) |
| `manners` | [Sahih al-Bukhari 13](https://sunnah.com/bukhari:13) |
| `knowledge` | [Sahih Muslim 2699a](https://sunnah.com/muslim:2699a) |
| `patience` | [Sahih Muslim 2999](https://sunnah.com/muslim:2999) |
| `mercy` | [Sahih al-Bukhari 6013](https://sunnah.com/bukhari:6013) |
| `dua` | [Sahih al-Bukhari 6340](https://sunnah.com/bukhari:6340) |
| `hereafter` | [Sahih al-Bukhari 6416](https://sunnah.com/bukhari:6416) |
| `adhkar` | [Sahih al-Bukhari 6406](https://sunnah.com/bukhari:6406) |
| `sleep` | [Sahih al-Bukhari 6324](https://sunnah.com/bukhari:6324) |
| `eating` | [Sahih al-Bukhari 5376](https://sunnah.com/bukhari:5376) |
| `anger` | [Sahih al-Bukhari 6116](https://sunnah.com/bukhari:6116) |

## Vocabulary references

| Word ID | Dictionary form | Verse showing usage |
| --- | --- | --- |
| `allah` | اللَّه | [1:1](https://quran.com/1/1) |
| `rahman` | الرَّحْمَٰن | [1:1](https://quran.com/1/1) |
| `rahim` | الرَّحِيم | [1:1](https://quran.com/1/1) |
| `adam` | آدَم | [2:31](https://quran.com/2/31) |
| `nuh` | نُوح | [3:33](https://quran.com/3/33) |
| `ibrahim` | إِبْرَاهِيم | [3:33](https://quran.com/3/33) |
| `nas` | نَاس | [114:1](https://quran.com/114/1) |
| `malik` | مَلِك | [114:2](https://quran.com/114/2) |
| `insan` | إِنْسَان | [103:2](https://quran.com/103/2) |
| `ab` | أَب | [12:4](https://quran.com/12/4) |
| `umm` | أُمّ | [28:7](https://quran.com/28/7) |
| `akh` | أَخ | [12:8](https://quran.com/12/8) |
| `qalb` | قَلْب | [26:89](https://quran.com/26/89) |
| `ayn` | عَيْن | [90:8](https://quran.com/90/8) |
| `yad` | يَد | [111:1](https://quran.com/111/1) |
| `shams` | شَمْس | [91:1](https://quran.com/91/1) |
| `qamar` | قَمَر | [91:2](https://quran.com/91/2) |
| `ard` | أَرْض | [91:6](https://quran.com/91/6) |
| `yawm` | يَوْم | [1:4](https://quran.com/1/4) |
| `layl` | لَيْل | [92:1](https://quran.com/92/1) |
| `nahar` | نَهَار | [92:2](https://quran.com/92/2) |
| `salah` | صَلَاة | [2:43](https://quran.com/2/43) |
| `zakah` | زَكَاة | [2:43](https://quran.com/2/43) |
| `iman` | إِيمَان | [49:7](https://quran.com/49/7) |
| `akhirah` | آخِرَة | [87:17](https://quran.com/87/17) |
| `jannah` | جَنَّة | [2:35](https://quran.com/2/35) |
| `nar` | نَار | [2:24](https://quran.com/2/24) |
| `khayr` | خَيْر | [99:7](https://quran.com/99/7) |
| `sharr` | شَرّ | [99:8](https://quran.com/99/8) |
| `sabr` | صَبْر | [2:153](https://quran.com/2/153) |
| `ilm` | عِلْم | [20:114](https://quran.com/20/114) |
| `qawl` | قَوْل | [50:18](https://quran.com/50/18) |
| `kitab` | كِتَاب | [2:2](https://quran.com/2/2) |
| `qala` | قَالَ | [2:30](https://quran.com/2/30) |
| `khalaqa` | خَلَقَ | [96:1](https://quran.com/96/1) |
| `alima` | عَلِمَ | [8:66](https://quran.com/8/66) |
| `huwa` | هُوَ | [112:1](https://quran.com/112/1) |
| `anta` | أَنْتَ | [2:32](https://quran.com/2/32) |
| `nahnu` | نَحْنُ | [15:9](https://quran.com/15/9) |
| `fi` | فِي | [2:2](https://quran.com/2/2) |
| `min` | مِنْ | [113:2](https://quran.com/113/2) |
| `ila` | إِلَىٰ | [2:28](https://quran.com/2/28) |
| `ma` | مَاء | [21:30](https://quran.com/21/30) |
| `bayt` | بَيْت | [106:3](https://quran.com/106/3) |
| `rizq` | رِزْق | [2:60](https://quran.com/2/60) |

## Updating this library

Keep category and item IDs stable: stored progress and activity events refer to them. Add new
items with distinct source-specific IDs; never repurpose a published ID for different content.
Check the primary source and its full context, review the Arabic and each of the four localized
summaries, add the bibliographic label to every locale, and update documented counts. Keep scope
and provenance visible on any new review or quiz derived from these cards. Learning completion
means the user marked these specific cards learned; it does not certify mastery of the subject.

`IslamicStudyCatalogTest` guards category coverage, real offline material, ID uniqueness,
kind-isolated lookup, complete meanings/source localization and reader-script pronunciation.
`StringsTest` guards catalog parity, placeholders and Uzbek apostrophe conventions.
