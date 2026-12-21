# Widget UI copy

Every user-visible string on a widget, in four languages. Widget copy is harder than app copy
because there is no room to recover from a bad sentence — a reader sees it in a glance, out of
context, beside someone else's weather.

Every string here is rendered at true widget size, in all four languages, in
[`docs/prototypes/widget-prototype.html`](prototypes/widget-prototype.html) — which is how the
longer Uzbek and Russian strings were checked against the canvas rather than against a guess.

## 1. Voice

- **Calm and plain.** Sentence case. No exclamation marks. No "Let's", no "Oops", no
  "You haven't".
- **Offer, never instruct.** "Read three ayahs", not "You should read Qur'an".
- **Name the recorded fact.** "3 of 5 prayers marked" — marked, by the reader, not judged by
  us.
- **Never score worship.** No percentage of faith, no grade, no "you're falling behind".
- **Verb + object on every action.** "Count one dhikr", "Mark Asr prayed", "Start focus
  session". Never "+1", "Done", "OK", "Submit".
- **An empty state says what belongs there and what to do**, in one sentence each.
- **Say "about" for anything the OS schedules.** Never promise a refresh interval.

## 2. Keys

Widget keys follow the catalog's existing shape and live **in the shared catalog**, generated
out to `NativeSurfaces.strings` and `strings.xml` so one parity test covers all of it (audit
finding 8).

```
widget.<kind>.title                 the gallery name and the widget's own header
widget.<kind>.description           two sentences, gallery detail
widget.<kind>.a11y                  the spoken sentence, with typed placeholders
widget.state.<state>                the six shared states
widget.action.<name>                shared actions
widget.gallery.<...>                gallery chrome
widget.category.<name>              the seventeen categories
```

Existing `surface.*` keys stay as they are — they are shipped and installed. New work uses
`widget.*`. Both tables are generated from the one catalog.

## 3. Shared states

| Key | English | Uzbek Latin | Uzbek Cyrillic | Russian |
| --- | --- | --- | --- | --- |
| `widget.state.loading` | Loading your activity. | Faoliyatingiz yuklanmoqda. | Фаолиятингиз юкланмоқда. | Загружаем вашу активность. |
| `widget.state.empty` | Nothing recorded yet. | Hali hech narsa qayd etilmagan. | Ҳали ҳеч нарса қайд этилмаган. | Пока ничего не записано. |
| `widget.state.signed_out` | Sign in to TafakkurAI to see this. | Buni koʻrish uchun TafakkurAIʼga kiring. | Буни кўриш учун TafakkurAIʼга киринг. | Войдите в TafakkurAI, чтобы увидеть это. |
| `widget.state.stale` | Open TafakkurAI to refresh. | Yangilash uchun TafakkurAIʼni oching. | Янгилаш учун TafakkurAIʼни очинг. | Откройте TafakkurAI, чтобы обновить. |
| `widget.state.private` | Hidden on this screen. | Bu ekranda yashirilgan. | Бу экранда яширилган. | Скрыто на этом экране. |
| `widget.state.error` | Something went wrong. Open TafakkurAI. | Nimadir notoʻgʻri ketdi. TafakkurAIʼni oching. | Нимадир нотўғри кетди. TafakkurAIʼни очинг. | Что-то пошло не так. Откройте TafakkurAI. |
| `widget.state.not_tracked` | Not tracked | Kuzatilmayapti | Кузатилмаяпти | Не отслеживается |
| `widget.state.no_record` | No record for this day | Bu kun uchun yozuv yoʻq | Бу кун учун ёзув йўқ | Нет записей за этот день |

`widget.state.not_tracked` is the most important string in the product's charts. It is not a
dash, not "0%", and not "No data" — a reader must be able to tell "we do not measure this"
from "you did none of this".

## 4. Shared actions

| Key | English | Uzbek Latin | Uzbek Cyrillic | Russian |
| --- | --- | --- | --- | --- |
| `widget.action.start` | Start | Boshlash | Бошлаш | Начать |
| `widget.action.another` | Show another | Boshqasini koʻrsatish | Бошқасини кўрсатиш | Показать другое |
| `widget.action.add_to_plan` | Add to today's plan | Bugungi rejaga qoʻshish | Бугунги режага қўшиш | Добавить в план на сегодня |
| `widget.action.save_for_later` | Save for later | Keyinroqqa saqlash | Кейинроққа сақлаш | Сохранить на потом |
| `widget.action.dismiss` | Dismiss | Yopish | Ёпиш | Закрыть |
| `widget.action.hide_kind` | Not this kind | Bunday taklif kerak emas | Бундай таклиф керак эмас | Не предлагать такое |
| `widget.action.count_dhikr` | Count one dhikr | Bitta zikr sanash | Битта зикр санаш | Засчитать один зикр |
| `widget.action.change_dhikr` | Change dhikr | Zikrni almashtirish | Зикрни алмаштириш | Сменить зикр |
| `widget.action.reset_count` | Reset count | Hisobni nolga qaytarish | Ҳисобни нолга қайтариш | Сбросить счёт |
| `widget.action.mark_prayer` | Mark %1$@ prayed | %1$@ni oʻqildi deb belgilash | %1$@ни ўқилди деб белгилаш | Отметить %1$@ прочитанным |
| `widget.action.open_ayah` | Open full ayah | Toʻliq oyatni ochish | Тўлиқ оятни очиш | Открыть аят полностью |
| `widget.action.bookmark_ayah` | Bookmark this ayah | Oyatni saqlash | Оятни сақлаш | Сохранить аят |
| `widget.action.next_ayah` | Next ayah | Keyingi oyat | Кейинги оят | Следующий аят |
| `widget.action.listen` | Listen | Tinglash | Тинглаш | Слушать |
| `widget.action.open_source` | Open source | Manbani ochish | Манбани очиш | Открыть источник |
| `widget.action.review_cards` | Review cards | Kartochkalarni takrorlash | Карточкаларни такрорлаш | Повторить карточки |
| `widget.action.reveal_answer` | Reveal answer | Javobni koʻrsatish | Жавобни кўрсатиш | Показать ответ |
| `widget.action.add_expense` | Add expense | Xarajat qoʻshish | Харажат қўшиш | Добавить расход |
| `widget.action.add_contribution` | Add contribution | Jamgʻarmaga qoʻshish | Жамғармага қўшиш | Пополнить накопление |
| `widget.action.write_gratitude` | Write gratitude | Shukronalik yozish | Шукроналик ёзиш | Записать благодарность |
| `widget.action.start_focus` | Start focus session | Diqqat mashgʻulotini boshlash | Диққат машғулотини бошлаш | Начать сессию фокуса |

Flashcard grades keep the app's own words so the widget and the review screen agree:
`widget.action.again` / `hard` / `good` / `easy` → Qayta / Qiyin / Yaxshi / Oson ·
Қайта / Қийин / Яхши / Осон · Снова / Трудно / Хорошо / Легко.

## 5. Categories

| Key | English | Uzbek Latin | Uzbek Cyrillic | Russian |
| --- | --- | --- | --- | --- |
| `widget.category.smart` | Smart | Aqlli | Ақлли | Умные |
| `widget.category.prayer` | Prayer | Namoz | Намоз | Намаз |
| `widget.category.quran` | Qur'an | Qurʼon | Қурʼон | Коран |
| `widget.category.hadith` | Hadith | Hadis | Ҳадис | Хадис |
| `widget.category.dhikr` | Dhikr | Zikr | Зикр | Зикр |
| `widget.category.adhkar` | Adhkar | Azkor | Азкор | Азкар |
| `widget.category.hijri` | Hijri calendar | Hijriy taqvim | Ҳижрий тақвим | Календарь хиджры |
| `widget.category.ramadan` | Ramadan | Ramazon | Рамазон | Рамадан |
| `widget.category.learning` | Learning | Oʻqish | Ўқиш | Обучение |
| `widget.category.finance` | Finance | Moliya | Молия | Финансы |
| `widget.category.activities` | Activities | Faoliyatlar | Фаолиятлар | Активности |
| `widget.category.balance` | Balance | Muvozanat | Мувозанат | Баланс |
| `widget.category.habits` | Habits | Odatlar | Одатлар | Привычки |
| `widget.category.productivity` | Productivity | Samaradorlik | Самарадорлик | Продуктивность |
| `widget.category.journal` | Journal | Tafakkur | Тафаккур | Дневник |
| `widget.category.sleep` | Sleep | Uyqu | Уйқу | Сон |
| `widget.category.progression` | Progression | Daraja | Даража | Прогресс |

## 6. The signature widgets

### What should I do now?

| Key | English | Uzbek Latin | Uzbek Cyrillic | Russian |
| --- | --- | --- | --- | --- |
| `widget.do_now.title` | What should I do now? | Hozir nima qilay? | Ҳозир нима қилай? | Чем заняться сейчас? |
| `widget.do_now.description` | One activity worth doing right now, chosen from what you have recorded. Tap to start it. | Ayni damda qilishga arzigulik bitta ish — qayd etgan maʼlumotlaringiz asosida tanlanadi. Boshlash uchun bosing. | Айни дамда қилишга арзигулик битта иш — қайд этган маълумотларингиз асосида танланади. Бошлаш учун босинг. | Одно дело, которым стоит заняться сейчас, выбранное по вашим записям. Нажмите, чтобы начать. |
| `widget.do_now.reason.prayer` | %1$@ in %2$@ | %2$@ dan soʻng %1$@ | %2$@ дан сўнг %1$@ | %1$@ через %2$@ |
| `widget.do_now.reason.due` | %1$d cards due | %1$d ta kartochka navbatda | %1$d та карточка навбатда | %1$d карточек к повторению |
| `widget.do_now.reason.balance` | Your lowest tracked area is %1$@ | Eng past kuzatilayotgan yoʻnalish — %1$@ | Энг паст кузатилаётган йўналиш — %1$@ | Ниже всего отслеживается: %1$@ |
| `widget.do_now.reason.habit` | %1$@ is not marked today | %1$@ bugun belgilanmagan | %1$@ бугун белгиланмаган | %1$@ сегодня не отмечено |
| `widget.do_now.empty` | Nothing to suggest yet. Record an activity and this will fill. | Hozircha taklif yoʻq. Faoliyat qayd eting, shunda bu yerda paydo boʻladi. | Ҳозирча таклиф йўқ. Фаолият қайд этинг, шунда бу ерда пайдо бўлади. | Пока нечего предложить. Запишите активность, и здесь появится подсказка. |
| `widget.do_now.balance_unavailable` | Balance suggestions need at least three tracked areas. | Muvozanat bo'yicha takliflar uchun kamida uchta kuzatiladigan yoʻnalish kerak. | Мувозанат бўйича таклифлар учун камида учта кузатиладиган йўналиш керак. | Для подсказок по балансу нужно минимум три отслеживаемые области. |

Duration labels use the catalog's plural rules, never a concatenated "5" + "min":
`widget.duration.minutes` → "%1$d minutes" / "%1$d daqiqa" / "%1$d дақиқа" / "%1$d минут",
plus `widget.duration.any` → "Any length" / "Istalgan davomiylik" / "Исталган давомийлик" /
"Любая длительность".

### Tafakkur Mix

| Key | English | Uzbek Latin | Uzbek Cyrillic | Russian |
| --- | --- | --- | --- | --- |
| `widget.mix.title` | Tafakkur Mix | Tafakkur Mix | Тафаккур Mix | Tafakkur Mix |
| `widget.mix.description` | Rotates through the content you choose — ayah, hadith, dhikr, a card, your plan. Tap to open what is showing. | Siz tanlagan mazmun almashib turadi: oyat, hadis, zikr, kartochka, rejangiz. Koʻringan narsani ochish uchun bosing. | Сиз танлаган мазмун алмашиб туради: оят, ҳадис, зикр, карточка, режангиз. Кўринган нарсани очиш учун босинг. | Чередует выбранный вами контент: аят, хадис, зикр, карточку, ваш план. Нажмите, чтобы открыть показанное. |
| `widget.mix.no_categories` | Choose what this widget should show. | Bu vidjet nimani koʻrsatishini tanlang. | Бу виджет нимани кўрсатишини танланг. | Выберите, что показывать в этом виджете. |

### Balance radar

| Key | English | Uzbek Latin | Uzbek Cyrillic | Russian |
| --- | --- | --- | --- | --- |
| `widget.balance.a11y` | Balance today. %1$@ | Bugungi muvozanat. %1$@ | Бугунги мувозанат. %1$@ | Баланс за сегодня. %1$@ |
| `widget.balance.axis_value` | %1$@ %2$d percent | %1$@ %2$d foiz | %1$@ %2$d фоиз | %1$@ %2$d процентов |
| `widget.balance.axis_untracked` | %1$@ not tracked | %1$@ kuzatilmayapti | %1$@ кузатилмаяпти | %1$@ не отслеживается |
| `widget.balance.tracked_count` | %1$d of 6 areas tracked | 6 yoʻnalishdan %1$d tasi kuzatilmoqda | 6 йўналишдан %1$d таси кузатилмоқда | Отслеживается %1$d из 6 областей |
| `widget.balance.too_few` | Record activity in three areas to see your balance. | Muvozanatni koʻrish uchun uchta yoʻnalishda faoliyat qayd eting. | Мувозанатни кўриш учун учта йўналишда фаолият қайд этинг. | Запишите активность в трёх областях, чтобы увидеть баланс. |

The six dimension names move out of `Balance.kt` into the catalog (audit finding 7):
`balance.dimension.productivity` / `physical` / `social` / `financial` / `educational` /
`spiritual` → Samaradorlik · Jismoniy · Ijtimoiy · Moliyaviy · Taʼlim · Maʼnaviy, and the
Cyrillic and Russian equivalents.

## 7. Gallery copy

| Key | English | Uzbek Latin | Uzbek Cyrillic | Russian |
| --- | --- | --- | --- | --- |
| `widget.gallery.title` | Widgets | Vidjetlar | Виджетлар | Виджеты |
| `widget.gallery.configured` | %1$d configured | %1$d ta sozlangan | %1$d та созланган | Настроено: %1$d |
| `widget.gallery.yours` | Your widgets | Sizning vidjetlaringiz | Сизнинг виджетларингиз | Ваши виджеты |
| `widget.gallery.featured` | Featured | Tanlangan | Танланган | Избранное |
| `widget.gallery.recommended` | Recommended for you | Siz uchun tavsiya | Сиз учун тавсия | Рекомендуем вам |
| `widget.gallery.categories` | Categories | Toifalar | Тоифалар | Категории |
| `widget.gallery.search` | Search widgets | Vidjetlarni qidirish | Виджетларни қидириш | Поиск виджетов |
| `widget.gallery.configure` | Configure | Sozlash | Созлаш | Настроить |
| `widget.gallery.duplicate` | Duplicate | Nusxalash | Нусхалаш | Дублировать |
| `widget.gallery.add` | Add to home screen | Bosh ekranga qoʻshish | Бош экранга қўшиш | Добавить на главный экран |
| `widget.gallery.uses` | What it uses | Nimadan foydalanadi | Нимадан фойдаланади | Что использует |
| `widget.gallery.refresh_note` | Your device decides exactly when widgets refresh. These are preferences, not guarantees. | Vidjetlar aniq qachon yangilanishini qurilmangiz hal qiladi. Bular — afzalliklar, kafolat emas. | Виджетлар аниқ қачон янгиланишини қурилмангиз ҳал қилади. Булар — афзалликлар, кафолат эмас. | Когда именно обновляются виджеты, решает ваше устройство. Это предпочтения, а не гарантии. |
| `widget.gallery.lock_screen_support` | Available if your device supports lock screen widgets. | Qurilmangiz qulf ekrani vidjetlarini qoʻllasa, mavjud boʻladi. | Қурилмангиз қулф экрани виджетларини қўлласа, мавжуд бўлади. | Доступно, если ваше устройство поддерживает виджеты на экране блокировки. |
| `widget.gallery.empty_category` | No widgets in this category on this device yet. | Bu qurilmada bu toifada hali vidjetlar yoʻq. | Бу қурилмада бу тоифада ҳали виджетлар йўқ. | В этой категории пока нет виджетов для этого устройства. |

### Privacy copy

| Key | English | Uzbek Latin | Uzbek Cyrillic | Russian |
| --- | --- | --- | --- | --- |
| `widget.privacy.hide_amounts` | Hide amounts | Summalarni yashirish | Суммаларни яшириш | Скрывать суммы |
| `widget.privacy.hide_amounts_note` | Amounts are hidden by default. Anyone who can see your screen can see them when this is off. | Summalar sukut boʻyicha yashiriladi. Bu oʻchirilganda, ekraningizni koʻra olgan har kim ularni koʻradi. | Суммалар сукут бўйича яширилади. Бу ўчирилганда, экранингизни кўра олган ҳар ким уларни кўради. | Суммы скрыты по умолчанию. Когда это выключено, их увидит любой, кто видит ваш экран. |
| `widget.privacy.hide_on_lock` | Hide on lock screen | Qulf ekranida yashirish | Қулф экранида яшириш | Скрывать на экране блокировки |
| `widget.privacy.entry_text` | Journal text never appears on a widget. | Kundalik matni hech qachon vidjetda koʻrinmaydi. | Кундалик матни ҳеч қачон виджетда кўринмайди. | Текст дневника никогда не показывается в виджете. |

### Translation availability

| Key | English | Uzbek Latin | Uzbek Cyrillic | Russian |
| --- | --- | --- | --- | --- |
| `widget.quran.translation_missing` | %1$@ translation is not available offline. Showing Arabic only. | %1$@ tarjimasi oflayn mavjud emas. Faqat arabcha matn koʻrsatilmoqda. | %1$@ таржимаси офлайн мавжуд эмас. Фақат арабча матн кўрсатилмоқда. | Перевод (%1$@) недоступен офлайн. Показан только арабский текст. |
| `widget.quran.continues` | Ayah continues | Oyat davom etadi | Оят давом этади | Аят продолжается |

## 8. Rules for translators

- **Never concatenate.** A sentence is one key with placeholders. "5" + "min" breaks in
  Russian and in both Uzbek scripts.
- **Plurals are catalog plurals.** Russian needs few/many/other; Uzbek needs none but the
  number still takes a measure word.
- **Uzbek Latin uses `oʻ` and `gʻ` (U+02BB)** and `ʼ` (U+02BC) for the apostrophe, matching
  the existing tables. Not `'`, not `‘`.
- **Religious terms keep their established form** in each script: Qurʼon / Қурʼон / Коран,
  namoz / намоз / намаз, azkor / азкор / азкар. These are already fixed in the app catalog;
  the widget never coins a second form.
- **Arabic scripture is never translated by us** and never regenerated. It is quoted from the
  bundled Tanzil source with its reference.
- **Leave room.** Russian runs 25–35% longer than English, Uzbek Cyrillic longer again. Every
  widget string is checked at its longest translation at AX3, and a label that only fits in
  English is the wrong label.

## 9. Checklist

- [ ] Every string in the shared catalog, generated to both native tables.
- [ ] Identical key sets in `CatalogEn`, `CatalogUzLatn`, `CatalogUzCyrl`, `CatalogRu`; the
      parity test covers the generated widget tables too.
- [ ] No literal user-facing text in `commonMain` domain code, `Balance.kt` included.
- [ ] Every action is verb + object.
- [ ] Every empty state names what belongs there and what to do.
- [ ] "Not tracked" is distinguishable from zero everywhere it appears.
- [ ] No refresh interval is promised.
- [ ] No worship is scored or graded.
- [ ] Longest translation fits at AX3 in the smallest size that string appears in.
