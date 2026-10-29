# Offline Quran source

All 114 surahs and 6,236 ayahs of Arabic are packaged in the Android/iOS shared
module. Reading and local AI retrieval need neither the app backend nor a public
Quran API. The text is source material, not generated model output.

- Publisher: **Tanzil Project**, <https://tanzil.net>.
- Edition: Uthmani, version 1.1.
- Original downloaded 2026-09-08 from the official
  [download form](https://tanzil.net/download/) using `quranType=uthmani`,
  `outType=txt-2`, `marks=true`, `sajdah=true`, `rub=true`, `tatweel=true`.
- Exact original: `tanzil-uthmani-v1.1.txt`, including the publisher's notice.
- SHA-256: `7f30c647331a61100ebf24a80507dc0fcdd9f2df97f1312b5b2dfcb982a7f326`.
- [License and terms](https://tanzil.net/docs/text_license): Creative Commons
  Attribution 3.0; preserve the text verbatim, identify Tanzil Project and link to
  Tanzil in the application, retain the copyright notice in copies/derived files.

`tools/bundle_quran.py` generates `TanzilQuranText.kt` from this local source. It
does not download anything, execute external code, or run during builds. It
checks the pinned SHA-256, all 114 contiguous surahs, 6,236 ayahs, and the existing
Hafs surah counts before generating. Every runtime Arabic string is unchanged
from the publisher's file. The generated Kotlin includes the full source notice.

Run `python3 tools/bundle_quran.py --check` to verify the source and generated
bundle without modifying either. Run without `--check` only when regenerating a
reviewed source. Updates require reviewing the new official text and license,
then deliberately updating the pinned checksum; there is no automatic update.

`BundledQuranKnowledgeSource` supports validated `surah:ayah` references (including
bounded ranges), surah names, and lexical search with inverse document frequency
ranking. Arabic spelling/marks are normalized only in the search index; returned
source text remains verbatim. Search is not a semantic embedding model and the
rank is not model confidence. Run its lazy index/search on a background dispatcher.

Existing reviewed English meaning excerpts remain limited to the old bundle.
There is no licensed full translation or tafsir packaged here. Missing meanings,
including Uzbek and Russian, are reported as unavailable; English is never
presented as the selected Uzbek/Russian translation. AI must not manufacture a
translation, tafsir, citation, or explanation from an absent source. QuranEvidence
separates Arabic source metadata from the optional English translation edition.

This bundle covers the Uthmani script. Recitation audio and other mushaf scripts
are separate resources; this change does not claim that those are packaged or
available without a prior download.
