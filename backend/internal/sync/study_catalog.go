package sync

// Stable source scopes from the bundled offline IslamicStudyCatalog. Only source
// identifiers cross the event boundary; Arabic text and meanings are never uploaded.
// Expanding that catalog also requires adding the corresponding validated scope here.
var studyScopes = map[string]map[string][]string{
	"quran_meaning": {
		"daily-conduct": {"quran:33:41"}, "obligations": {"quran:2:43"},
		"heart": {"quran:13:28"}, "manners": {"quran:17:53"},
		"knowledge": {"quran:20:114"}, "patience": {"quran:2:153"},
		"tawheed": {"quran:112:1"}, "mercy": {"quran:39:53"},
		"dua": {"quran:2:201"}, "prophets": {"quran:21:107"},
		"accountability": {"quran:99:7"}, "akhirah": {"quran:87:17"},
		"jannah": {"quran:56:25"}, "jahannam": {"quran:25:65"},
	},
	"hadith": {
		"intentions": {"hadith:bukhari:1"}, "daily-worship": {"hadith:muslim:223"},
		"manners": {"hadith:bukhari:13"}, "knowledge": {"hadith:muslim:2699a"},
		"patience": {"hadith:muslim:2999"}, "mercy": {"hadith:bukhari:6013"},
		"dua": {"hadith:bukhari:6340"}, "hereafter": {"hadith:bukhari:6416"},
		"adhkar": {"hadith:bukhari:6406"}, "sleep": {"hadith:bukhari:6324"},
		"eating": {"hadith:bukhari:5376"}, "anger": {"hadith:bukhari:6116"},
	},
	"arabic": {
		"names":     {"arabic:allah", "arabic:rahman", "arabic:rahim"},
		"prophets":  {"arabic:adam", "arabic:nuh", "arabic:ibrahim"},
		"people":    {"arabic:nas", "arabic:malik", "arabic:insan"},
		"family":    {"arabic:ab", "arabic:umm", "arabic:akh"},
		"body":      {"arabic:qalb", "arabic:ayn", "arabic:yad"},
		"nature":    {"arabic:shams", "arabic:qamar", "arabic:ard"},
		"time":      {"arabic:yawm", "arabic:layl", "arabic:nahar"},
		"worship":   {"arabic:salah", "arabic:zakah", "arabic:iman"},
		"hereafter": {"arabic:akhirah", "arabic:jannah", "arabic:nar"},
		"ethics":    {"arabic:khayr", "arabic:sharr", "arabic:sabr"},
		"speech":    {"arabic:ilm", "arabic:qawl", "arabic:kitab"},
		"verbs":     {"arabic:qala", "arabic:khalaqa", "arabic:alima"},
		"pronouns":  {"arabic:huwa", "arabic:anta", "arabic:nahnu"},
		"particles": {"arabic:fi", "arabic:min", "arabic:ila"},
		"more":      {"arabic:ma", "arabic:bayt", "arabic:rizq"},
	},
}
