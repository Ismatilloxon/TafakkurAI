# TafakkurAI — barcha ekranlarning matnli UI/UX tavsifi

Sana: 2026-09-08. Til: o‘zbek lotin.

Bu hujjat loyihaning joriy mobil UI kodi, navigatsiyasi va tarjima kataloglari asosida yozildi. Ekranlar bilan birga ichki tablar, formalar, pastdan ochiladigan panellar va natija holatlari ham qamrab olingan. Raqamlar alohida navigatsiya manzillari sonini emas, dizaynda tavsiflangan ko‘rinishlarni bildiradi.

**“Tuzilishi” va “Amallar”** kodda ko‘rinadigan interfeysni ifodalaydi. **“UX talabi”** dizayn va ishlash uchun talab bo‘lib, uning to‘liq amalga oshirilgani bu hujjatda tasdiqlanmaydi. Tugma nomlari ayrim joylarda ma’nosiga ko‘ra soddalashtirilgan. Bu piksel aniqligidagi ekran auditi emas: Simulator ishga tushirilmadi, build va testlar bajarilmadi.

## Umumiy vizual til

TafakkurAI — ibodat, o‘rganish, kundalik hayot va shaxsiy rivojlanishni birlashtiradigan sokin mobil yordamchi. Interfeysning asosiy ifodasi: yumaloq kartalar, katta o‘qiladigan sarlavhalar, yumshoq aksentlar, doiraviy progress va mazmun atrofidagi bo‘sh joy.

- Asosiy qorong‘i tema: **Sukut**. Fon `#0B0E16`, karta `#141826`, asosiy matn `#F4F6FB`, aksent `#8AA0E8`.
- Asosiy yorug‘ tema: **Noor**. Fon `#F4EEE2`, karta `#FFFFFF`, asosiy matn `#2A2620`, aksent `#1F7A5C`.
- Qo‘shimcha temalar: Fajr, Maghrib, Zumurrad, Sama va Sahifa.
- Koddagi odatiy ritm: ekran chetlarida taxminan 16–24 dp bo‘shliq; kartalar orasida 8–16 dp; kartalarda ko‘pincha 12–18 dp yumaloqlik. Bu barcha komponentlarga bir xil tatbiq etilgan qat’iy tokenlar jadvali emas.
- Oddiy matn va boshqaruvlar: tizim shriftlari. Tafakkur mazmunida serif; vaqt va ayrim raqamlarda monospace. SF Pro yoki Inter alohida paketlangan deb hisoblanmasin.
- Asosiy amal: aksentli to‘liq tugma. Ikkinchi darajali amal: sokin fonli yoki konturli tugma. O‘chirish: xavf rangi va tasdiqlash dialogi.
- Asosiy ekranlarda pastki menyu: **Bugun · O‘rganish · Bajarish · Fikrlar · Yana**.
- Ichki ekranlarda: yuqorida Orqaga, nom, kerak bo‘lsa o‘ng tomonda amal. Ayrim ekranlarda AI yordamchi tugmasi mavjud.

**Barcha ekranlar uchun UX talabi:** safe area va klaviatura hisobga olinadi; katta shrift matnni kesmaydi; ikonkalarda VoiceOver/TalkBack yorliqlari bo‘ladi; holat faqat rang bilan ifodalanmaydi; iOS bosish maydoni kamida 44×44 pt; arabcha matn o‘ngdan chapga to‘g‘ri ko‘rsatiladi. O‘zbek lotin, o‘zbek kirill, rus va ingliz tillari bir xil imkoniyatlarni taqdim etadi.

## Navigatsiya xaritasi

```text
Til tanlash → Tanishtiruv → Kirish → Bugun
                           ├─ Telegram
                           ├─ Telefon → SMS kod
                           ├─ Apple tizim oynasi
                           └─ Google brauzer oqimi

Bugun → Namoz / Qur’on / Odatlar / Shukronalik / Uyqu / boshqa modullar
      → Profil / Bosh sahifani moslash / AI yordamchi
O‘rganish → Fan → Dars → Natija
          → Kartochkalar to‘plamlari → To‘plam → Takrorlash → Natija
Bajarish → Vazifalar / Odatlar qisqa ko‘rinishi / Fokus
Fikrlar → Post yozish / Doiralar
Yana → Ruhiy / Jismoniy / Ta’lim / Ijtimoiy / Moliya / Sozlamalar

Qur’on → Suralar → O‘qish → O‘qish sozlamalari
       → Zikr / Azkor
       → Hifz → Sura qo‘shish / Takrorlash
       → Testlar → Test → Natija
       → Qur’on ma’nolari / Hadis / Arab tili

Odatlar → Tafsilot / Yaratish / Statistika / Taqvim / Yutuqlar
Shukronalik → Yozish / Tarix / Qidirish / Xotiralar / Mashqlar / Tahlil
Uyqu → Tarix / Statistika / Kechki tartib / Ertalabki tartib / Maqsadlar
Sozlamalar → Ko‘rinish / Til / AI / Sinxronlash / Hisobdan chiqish
```

## A. Birinchi kirish va autentifikatsiya

### 01. Til tanlash

**Tuzilishi:** tanishtiruvchi kichik yozuv → katta sarlavha → izoh → to‘rtta til qatori → Davom etish.

**Amallar:** o‘zbek lotin, o‘zbek kirill, rus yoki ingliz tilini tanlash. Tanlangan qatorda belgi ko‘rinadi. Keyingi tanishtiruv shu tilda ochiladi.

### 02. Tanishtiruv — TafakkurAI

**Tuzilishi:** O‘tkazib yuborish → yoritilgan orb illustratsiyasi → ilova g‘oyasi yozilgan sarlavha va izoh → sahifa nuqtalari → Davom etish.

**UX talabi:** birinchi ko‘rishdayoq ilovaning kundalik hayotdagi vazifasi tushunarli bo‘lsin.

### 03. Tanishtiruv — hayot muvozanati

**Tuzilishi:** radar illustratsiyasi → ruhiy, jismoniy, ta’lim, ijtimoiy va moliyaviy yo‘nalishlar → tushuntirish → navigatsiya tugmalari.

**UX talabi:** tanishtiruvdagi diagramma foydalanuvchining haqiqiy natijasi sifatida talqin qilinmasin. Asosiy mahsulotda unumdorlik ham hisobga olinadigan yo‘nalishdir.

### 04. Tanishtiruv — ruhiy hayot

**Tuzilishi:** namoz doirasi va vaqtlar illustratsiyasi → ruhiy yo‘nalish sarlavhasi → namoz, tafakkur, Qur’on/zikr va shukronalik belgilari.

**Amallar:** keyingi sahifaga o‘tish yoki tanishtiruvni tugatib kirishga o‘tish.

### 05. Tanishtiruv — jismoniy hayot

**Tuzilishi:** Odatlar, Fokus, Uyqu va Sport kartalari → tushuntiruvchi matn → Davom etish.

**UX talabi:** bu kartalar imkoniyatlar tanishtiruvi ekanligi aniq bo‘lsin.

### 06. Tanishtiruv — o‘rganish

**Tuzilishi:** fanlar, AI darslari, testlar va kartochkalar illustratsion kartalari → sarlavha → izoh → Davom etish.

**UX talabi:** tanishtiruv matni amalda mavjud imkoniyatlar bilan mos kelishi tekshirilsin.

### 07. Tanishtiruv — ijtimoiy hayot

**Tuzilishi:** fikrlar, doiralar va yaqinlar bilan aloqa kartalari → qisqa izoh → Davom etish.

**UX talabi:** ommaviy post va shaxsiy aloqa qaydi orasidagi farq matnda ochiq bo‘lsin.

### 08. Tanishtiruv — moliya

**Tuzilishi:** kirim-chiqim, budjet va balans kartalari → sarlavha va izoh → Davom etish.

**UX talabi:** foydalanuvchi kiritmagan pul miqdorlari haqiqiy hisob sifatida ko‘rsatilmasin.

### 09. Tanishtiruv — AI yordamchi

**Tuzilishi:** yordamchi illustratsiyasi → kundalik reja, motivatsiya va qurilmadagi yordam haqida matn → sahifa indikatori → Boshlash.

**Amallar:** autentifikatsiya ekraniga o‘tish.

### 10. Kirish

**Tuzilishi:** orb → katta sarlavha → qisqa izoh → Telegram, telefon, Apple, Google tugmalari → maxfiylik va shartlar matni.

**Amallar:** provayder tanlash. Apple tizim oqimini, Google tashqi brauzer oqimini ochadi; telefon va Telegram ichki ekranlarga olib boradi.

**Holatlar:** kirish davom etmoqda, provayder sozlanmagan, xato, Google kutish vaqti tugagan. Apple oynasini bekor qilish xato sifatida berilmaydi.

### 11. Telegram orqali kirish

**Tuzilishi:** Orqaga → sarlavha → botdan foydalanish yo‘riqnomasi → Telegramni ochish → kod kiritish maydoni → tekshirish holati.

**Amallar:** botda jarayonni bajarish, olingan bir martalik kodni ilovaga kiritish. Noto‘g‘ri kod uchun qayta urinish mavjud.

### 12. Telefon raqami

**Tuzilishi:** Orqaga → telefon belgisi → sarlavha → izoh → telefon maydoni → Kod yuborish.

**Amallar:** raqamni kiritish va yuborish. Joriy kodda O‘zbekiston raqamini formatlash mavjud.

**UX talabi:** format yoki xizmat xatosida kiritilgan raqam saqlansin; yuborilmagan SMS yuborildi deb ko‘rsatilmasin.

### 13. SMS kodni tasdiqlash

**Tuzilishi:** Orqaga → sarlavha → kod yuborilgan raqam → kod kataklari → qayta yuborish taymeri/tugmasi.

**Holatlar:** tekshirish, tasdiqlandi, noto‘g‘ri yoki eskirgan kod, qayta yuborishni kutish. Muvaffaqiyatdan so‘ng asosiy ilova ochiladi.

## B. Bosh sahifa va modullar

### 14. Bugun

**Tuzilishi, yuqoridan pastga:** Bismillah yozuvi, salomlashuv va sana → Moslash tugmasi va avatar → keyingi namozga bog‘langan katta progress doirasi → foydalanuvchi tartiblagan kartalar → pastki menyu.

**Kartalar:** namoz, Qur’on/zikr, AI, bugungi reja, balans, odatlar, shukronalik, ijtimoiy aloqa, moliya va uyqu.

**Amallar:** tegishli modulni ochish, mavjud tezkor amallarni bajarish, profilga kirish yoki kartalarni moslash.

**UX talabi:** boshlamagan foydalanuvchiga sun’iy statistika o‘rniga birinchi amal ko‘rsatiladi. Bir moduldagi o‘zgarish shu yerdagi tegishli kartalarni ham yangilaydi.

### 15. Bugun — kartalarni moslash

**Tuzilishi:** Tayyor tugmasi → ko‘rinadigan bloklar ro‘yxati → har blokda yuqoriga/pastga ko‘chirish va olib tashlash → qo‘shish mumkin bo‘lgan bloklar → dastlabki tartibni tiklash.

**Amallar:** bloklarni ko‘rsatish, yashirish va tartiblash. Bu alohida sahifa emas, Bugun ekranining tahrirlash holati.

### 16. Bugun — kun rejasi va balans

**Tuzilishi:** reja kartasida faoliyat nomi, modul belgisi, vaqt yoki navbat va bajarilganlik; balans kartasida qayd qilingan yo‘nalishlar va yetarli ma’lumot bo‘lmagan sohalar.

**Amallar:** reja elementi orqali uning moduliga o‘tish.

**UX talabi:** kuzatilmagan soha “0 natija” bilan tenglashtirilmasin. Bu ikki karta alohida to‘liq ekran sifatida navigatsiyada mavjud emas.

### 17. Hub — muqobil boshlang‘ich ko‘rinish

**Tuzilishi:** salomlashuv va avatar → yordamchi haqida karta → modullar launcher’i.

**Amallar:** modulga yoki profilga o‘tish.

**Izoh:** kodda muqobil `hub` navigatsiya rejimi bor. Ko‘rinish sozlamalarida uni tanlash tugmasi bor deb hisoblanmasin.

### 18. Yana — barcha modullar

**Tuzilishi:** katta sarlavha → qisqa izoh → guruhlangan bo‘limlar → Sozlamalar qatori.

**Bo‘limlar:** ruhiy: Namoz, Kundalik, Shukronalik, Qur’on; jismoniy: Odatlar, Fokus, Uyqu, Sport; ta’lim: O‘rganish, Hifz, Qur’on testlari, Qur’on ma’nolari, Hadis, Arab tili; ijtimoiy: Fikrlar va Aloqalar; moliyaviy: Moliya.

**Amallar:** ikonka, nom va qisqa izohli qatorni bosib modulni ochish.

## C. Namoz, Qur’on, zikr va azkor

### 19. Namoz kuzatuvchisi

**Tuzilishi:** Orqaga → namoz sarlavhasi → katta ruhiy/progress bloki → keyingi namoz va taymer → qayd etilgan, jamoat, vaqtida statistikasi → besh namoz ro‘yxati → mulohaza → maxfiylik izohi.

**Amallar:** namoz holatini belgilash; holat tugmasi orqali uni almashtirish.

**UX talabi:** vaqt va joylashuv mavjud bo‘lmaganda bu ochiq aytiladi; bajarish holatlari matn va belgi bilan farqlanadi.

### 20. Qur’on — suralar kutubxonasi

**Tuzilishi:** Orqaga va nom → Qur’on / Zikr / Azkor segmentlari → boshlash yoki davom ettirish kartasi → umumiy o‘qish progressi → Hifz, test va o‘rganish kirishlari → qidiruv → suralar ro‘yxati.

**Sura qatori:** raqam, nom, oyatlar soni, Makkiy/Madaniy ma’lumoti va mavjud progress.

**Holatlar:** yuklanmoqda, qidiruv natijasi yo‘q, hali o‘qilmagan, oxirgi joydan davom etish.

### 21. Sura o‘qish — oyatlar ko‘rinishi

**Tuzilishi:** Orqaga → sura nomi va sozlamalar → sura ma’lumoti/progress → kerak bo‘lsa yuklash holati → arabcha oyatlar va tarjima → pastda audio boshqaruv.

**Amallar:** oyatni tinglash, tarjimani ko‘rsatish/yashirish, oldingi/keyingi audioga o‘tish, ijroni to‘xtatish/davom ettirish, sozlamalarni ochish.

**UX talabi:** faol oyat ajralib tursin; arabcha matn va tarjima o‘qishga qulay farqlansin; matn yoki audio yo‘qligi alohida ko‘rsatilsin.

### 22. Sura o‘qish — Mushaf ko‘rinishi

**Tuzilishi:** sahifa sarlavhasi → mushaf tartibidagi arabcha satrlar va oyat belgilari → sahifa pastki ma’lumoti → oldingi/keyingi sahifa boshqaruvi.

**Amallar:** sahifalar orasida yurish va mavjud o‘qish boshqaruvlaridan foydalanish. Bu sura o‘quvchisining ichki ko‘rinishi.

**Holatlar:** sahifa ochilmoqda/yuklanmoqda. Matn joylashuvi va arabcha belgilar mosligi alohida vizual tekshirilishi kerak.

### 23. Qur’on o‘qish sozlamalari

**Tuzilishi:** yopish → nom → Mushaf ko‘rinishi sozlamasi → qori tanlovi → tarjima ko‘rsatish/arabcha matn rejimi → izoh.

**Amallar:** o‘qish ko‘rinishi, qori va tarjima holatini o‘zgartirish.

**UX talabi:** panelni yopganda o‘qilayotgan joy yo‘qolmasin; tanlangan parametrlar aniq belgilansin.

### 24. Zikr sanagichi

**Tuzilishi:** umumiy Qur’on/Zikr/Azkor segmentlari → tanlangan zikr → katta sanagich va maqsad progressi → oshirish/qayta boshlash → zikrlar va sevimlilar.

**Amallar:** sanash, zikr almashtirish, sevimliga qo‘shish/olib tashlash, hisobni qayta boshlash.

**UX talabi:** asosiy sanash maydoni bir qo‘l bilan qulay bosilsin; tasodifiy resetdan himoya masalasi ko‘rib chiqilsin.

### 25. Azkor — ertalab va kechqurun

**Tuzilishi:** vaqt kategoriyasi → zikr/duolar ro‘yxati → har qatorda bajarilganlik → ochilganda arabcha matn, transliteratsiya va ma’no → pastda izoh.

**Amallar:** ertalabki/kechki guruhga o‘tish, matnni yoyish/yig‘ish, bajarildi belgisini qo‘yish yoki olib tashlash.

## D. Hifz va Qur’on testlari

### 26. Hifz — bosh sahifa

**Tuzilishi:** Orqaga → yodlangan, qo‘shilgan suralar va ketma-ketlik statistikasi → bugungi yangi/takrorlash kartasi → suralar ro‘yxati → Sura qo‘shish → o‘rganish sur’ati sozlamalari.

**Amallar:** sessiyani boshlash, yangi sura qo‘shish, surani o‘qishga o‘tish, surani rejadan olib tashlash. Bo‘sh holatda boshlash taklifi ko‘rinadi.

### 27. Hifz — sura va oyat oralig‘ini tanlash

**Tuzilishi:** qidiruv → suralar ro‘yxati → sura tanlangach boshlang‘ich/tugash oyati → qamrov va taxminiy davomiylik → Qo‘shish.

**Amallar:** aniq oyatlar oralig‘ini rejaga qo‘shish yoki boshqa surani tanlash.

**Holatlar:** mos sura yo‘q, mavjud reja bilan kesishuvchi oraliq. Takroran bir xil niyat uchun dublikat reja yaratmaslik talab qilinadi.

### 28. Hifz — sessiya, eslash holati

**Tuzilishi:** sessiya nomi → sura/oyat manbasi → eslashga yordam beruvchi ishora → og‘zaki takrorlash yo‘riqnomasi → Javobni ochish.

**Amallar:** oyatni eslab aytish va javobni tekshirishga o‘tish. Navbat bo‘sh bo‘lsa sessiya boshlash o‘rniga bo‘sh holat ko‘rsatiladi.

### 29. Hifz — javob va o‘zini baholash

**Tuzilishi:** arabcha oyat → audio ijro va takrorlar progressi → Qayta / Qiyin / Yaxshi / Oson baholari.

**Amallar:** tinglash, qayta tinglash, eslab qolish darajasini belgilash.

**UX talabi:** bu foydalanuvchining o‘z bahosi; mikrofon orqali avtomatik qiroat baholash mavjud deb tasvirlanmasin.

### 30. Hifz — sessiya natijasi

**Tuzilishi:** tugallangan sessiya sarlavhasi → ko‘rilgan oyatlar soni → to‘rtta baho bo‘yicha taqsimot → takrorlash haqida izoh → Tayyor.

**Amallar:** Hifz bosh sahifasiga qaytish. Surani rejadan olib tashlash alohida tasdiqlash dialogidan foydalanadi.

### 31. Qur’on testlari — kutubxona

**Tuzilishi:** Orqaga va nom → qamrov izohi → qidiruv → boshlangan suralarga tegishli testlar → oxirgi natija → manba haqida eslatma.

**Amallar:** sura testini ochish. Bo‘sh holat avval Qur’on o‘rganishni boshlash kerakligini tushuntiradi.

### 32. Qur’on testi — savol

**Tuzilishi:** savol progressi → savol → javob variantlari → tanlashdan keyin to‘g‘ri/noto‘g‘ri izohi → Keyingi yoki Yakunlash → manba.

**Amallar:** javobni tanlash va ketma-ket davom etish.

**UX talabi:** test qaysi sura va manbaga asoslangani ko‘rinadi; javob holati rangga qo‘shimcha matn bilan ifodalanadi.

### 33. Qur’on testi — natija

**Tuzilishi:** natijaga mos sarlavha → to‘g‘ri javoblar ulushi → Takrorlash → Tayyor.

**Amallar:** qayta yechish yoki kutubxonaga qaytish. Qayta urinish ilgari berilgan XPni takroriy berishga olib kelmasligi talab qilinadi.

## E. Qur’on ma’nolari, hadis va arab tili

### 34. Qur’on ma’nolari — kutubxona

**Tuzilishi:** nom → mazmun haqida kirish → qidiruv → mavzu kartalari va o‘zlashtirish progressi → qamrov/manba izohi.

**Amallar:** mavzuni ochish. Ushbu bo‘lim Qur’on o‘quvchisidan alohida ta’lim kutubxonasidir.

### 35. Hadis — kutubxona

**Tuzilishi:** Hadis sarlavhasi → kirish → qidiruv → mavzu kategoriyalari → mavjud progress → manbalar haqida izoh.

**Amallar:** mavzuni tanlash; faqat mavjud katalog doirasidagi materiallar bilan ishlash.

### 36. Arab tili — kutubxona

**Tuzilishi:** Arab tili sarlavhasi → kirish → qidiruv → o‘rganish mavzulari → progress → qamrov izohi.

**Amallar:** mavzu tanlash va kartochkalar orqali o‘rganishga o‘tish.

### 37. Islomiy ta’lim — mavzuni ko‘rib chiqish

**Tuzilishi:** mavzu sarlavhasi → o‘zlashtirilgan/jami elementlar → Boshlash yoki davom ettirish taklifi → materiallar preview’i → manbalar.

**Amallar:** aniq qamrovni ko‘rib, o‘rganishni boshlash. Mavzuni shunchaki ochish boshlash amali bilan tenglashtirilmaydi.

**Variantlar:** Qur’on ma’nolari, Hadis va Arab tili bir xil ekran tuzilishidan foydalanadi.

### 38. Islomiy ta’lim — kartochka sessiyasi

**Tuzilishi:** mavzu → progress → joriy kartochka → Javobni ochish → arabcha matn, ma’no va mavjud talaffuz ko‘magi/manba → O‘rgandim yoki Yana.

**Holatlar:** saqlash xatosi bo‘lsa qayta urinish; sessiya o‘zlashtirish holatini ko‘rsatadi.

### 39. Islomiy ta’lim — yakun

**Tuzilishi:** tugallanganlik kartasi → o‘rganilgan elementlar soni → Tayyor → Takrorlash → qamrov izohi.

**Amallar:** kutubxonaga qaytish yoki shu mavzuni qayta ko‘rish.

## F. Tafakkur kundaligi

### 40. Kundalik — bosh ko‘rinish

**Tuzilishi:** Orqaga → nom va izoh → qidiruv → tafakkur uchun savol kartasi → yozish formasi → avvalgi yozuvlar → maxfiylik izohi.

**Amallar:** savolni almashtirish, matn yozish, kayfiyat tanlash, saqlash, eski yozuvni qidirish.

**Izoh:** `tafakkur` va eski `reflect` yo‘llari shu umumiy kundalik ekranini ochadi; ular ikki mustaqil kundalik emas.

### 41. Kundalik — yozish va tahrirlash

**Tuzilishi:** tanlangan savol yoki tahrirlash holati → kayfiyat tanlovi → ko‘p qatorli matn → belgilar soni → Saqlash/Yangilash → tahrirni bekor qilish.

**Holatlar:** bo‘sh matn, saqlash xatosi, yozuvni yuklash xatosi.

**UX talabi:** xatoda yozilgan matn yo‘qolmasin; muvaffaqiyatdan keyin ro‘yxat va bog‘liq kun ko‘rsatkichlari yangilansin.

### 42. Kundalik — tarix va qidiruv natijalari

**Tuzilishi:** qidiruv maydoni → sana va mazmunli yozuv kartalari → Tahrirlash/O‘chirish amallari.

**Holatlar:** kundalik hali bo‘sh; qidiruvga mos yozuv yo‘q; ma’lumotni yuklashda xato. O‘chirish tasdiqlash dialogi orqali bajariladi.

## G. Shukronalik

### 43. Shukronalik — bosh sahifa

**Tuzilishi:** Orqaga, qidiruv va tarix tugmalari → Shukronalik va arabcha bezak yozuvi → bugungi savol → savolni almashtirish → yozuv qo‘shish → ketma-ketlik/statistika → avvalgi xotira → oxirgi yozuvlar → xotiralar idishi, mashqlar va tahlil kirishlari.

**Amallar:** tezda yozish, yozuvni ochish yoki ichki bo‘limga o‘tish.

### 44. Shukronalik — yangi yozuv

**Tuzilishi:** Bekor qilish va Saqlash → savol → shukr qilinayotgan narsa → nima uchun muhimligi → mulohaza maydoni va yordam → kayfiyat → hissiyotlar → kategoriya → saqlash.

**Amallar:** yo‘naltirilgan matn yozish, savolni almashtirish, refleksiya uchun yordamchi izoh olish.

**UX talabi:** bu yerda ko‘rsatilgan matn yordamining mahalliy/shablon yoki AI ekanligi foydalanuvchiga rost tushuntirilsin.

### 45. Shukronalik — saqlandi

**Tuzilishi:** xiralashgan fon ustida yashil tasdiq belgisi va qisqa muvaffaqiyat matni.

**Amallar:** yangi yozuvdan keyin bosh sahifaga, tahrirdan keyin tegishli oldingi ko‘rinishga qaytish.

**UX talabi:** animatsiya kamaytirilgan harakat sozlamasini hurmat qilsin; saqlash muvaffaqiyatsiz bo‘lsa bu ko‘rinish chiqmasin.

### 46. Shukronalik — tarix, vaqt chizig‘i

**Tuzilishi:** Orqaga → Tarix → vaqt chizig‘i/taqvim segmenti → sana bo‘yicha yozuvlar.

**Amallar:** yozuvni ochish, qidiruvga yoki taqvimga o‘tish.

### 47. Shukronalik — tarix, taqvim

**Tuzilishi:** oy taqvimi → yozuv bor kunlar belgisi → tanlangan kun → shu kundagi yozuvlar yoki bo‘sh holat.

**Amallar:** oy/kun tanlash va yozuvni ochish. Bu Tarix ekranining ikkinchi tabi.

### 48. Shukronalik — qidiruv

**Tuzilishi:** Orqaga → qidirish va tozalash → topilgan xotiralar soni → yozuv kartalari.

**Holatlar:** mos yozuvlar yoki natija yo‘q. Natijani bosish yozuv tafsilotini ochadi.

### 49. Shukronalik — xotiralar idishi

**Tuzilishi:** sarlavha → xotira/idish ko‘rinishi → xotira tanlash tugmasi → tanlangan avvalgi yozuv → yana boshqa xotira ko‘rish.

**Amallar:** oldingi shukronalik yozuvlarini qayta eslash.

**Holatlar:** xotiralar mavjud yoki idish bo‘sh. Xotira mavjud yozuvlardan olinadi.

### 50. Shukronalik — mashqlar/sayohatlar

**Tuzilishi:** sarlavha va izoh → yo‘naltirilgan mashq kartalari → kun/davomiylik belgisi → Qo‘shilish yoki qo‘shilganlik holati.

**Amallar:** tanlangan mashqqa qo‘shilish.

**UX talabi:** mashqqa qo‘shilishning o‘zi barcha kunlar bajarildi degani emas.

### 51. Shukronalik — tahlil

**Tuzilishi:** ketma-ketlik, yozuvlar va faol kunlar → haftalik kayfiyat → kategoriyalar taqsimoti → qaydlarga asoslangan mulohaza → oylik xulosa kirishi.

**Amallar:** shaxsiy qaydlardagi takrorlanishlarni ko‘rish va oylik hisobotni ochish.

**UX talabi:** ma’lumot kam bo‘lsa tahlil cheklangani aytiladi; hissiy holat haqida isbotsiz tashxis chiqarilmaydi.

### 52. Shukronalik — oylik xulosa

**Tuzilishi:** oy → yozuvlar soni → mashq qilingan kunlar → eng uzun ketma-ketlik → asosiy kategoriya → matnli xulosa.

**Holatlar:** yetarli qayd bor yoki oy hali bo‘sh. Faqat shu foydalanuvchi yozuvlariga tayanadi.

### 53. Shukronalik — yozuv tafsiloti va tahrir

**Tuzilishi:** Orqaga → sana/kategoriya/kayfiyat → yozuv va mulohaza → sevimli belgisi → Tahrirlash → O‘chirish.

**Amallar:** sevimliga saqlash, mavjud matn bilan formani ochish, tasdiqlab o‘chirish.

**Izoh:** alohida “Shukronalik sozlamalari” yo‘li joriy ichki routerda yo‘q; eski kod izohidagi nom mustaqil ekran sifatida olinmadi.

## H. Bajarish, vazifalar va fokus

### 54. Bajarish — vazifalar

**Tuzilishi:** katta sarlavha → Vazifalar / Odatlar / Fokus segmentlari → bajarilmaganlar → vazifa qo‘shish formasi yoki tugmasi → bajarilganlar.

**Vazifa qatori:** bajarish belgisi, nom, ustuvorlik rangi, kategoriya va sana.

**Amallar:** bajarish holatini almashtirish, vazifa qo‘shish.

**UX talabi:** vazifalar umuman yo‘q bo‘lganda ham birinchi vazifani qo‘shish amali ko‘rinishi tekshirilsin; bo‘sh xabar yagona chiqish bo‘lib qolmasin.

### 55. Vazifa qo‘shish

**Tuzilishi:** ro‘yxat ichidagi karta → vazifa nomi → ustuvorlik tanlovi → Saqlash → Bekor qilish.

**Amallar:** yangi vazifa yaratish. Bu alohida to‘liq ekran emas; joriy forma nom va ustuvorlikni kiritadi.

**UX talabi:** bo‘sh nom saqlanmaydi; saqlashdan keyin yangi vazifa ro‘yxatda ko‘rinadi.

### 56. Bajarish — odatlar qisqa ko‘rinishi

**Tuzilishi:** bugunga rejalangan odat kartalari → progress/bajarilganlik → odatlarni boshqarish tugmasi.

**Amallar:** bugungi bajarishni belgilash yoki to‘liq Odatlar moduliga o‘tish. Bugun odat yo‘q bo‘lsa izoh ko‘rsatiladi.

### 57. Fokus — taymer

**Tuzilishi:** Fokus yoki Tanaffus belgisi → katta doiraviy progress va `mm:ss` vaqt → qayta boshlash → Boshlash/Pauza → rejim boshqaruvi → bugungi sessiyalar → navbatdagi vazifalar.

**Amallar:** 25 daqiqalik fokus yoki 5 daqiqalik tanaffusni boshqarish.

**Izoh:** Bajarish ichki tabi va alohida Fokus yo‘li bir xil UI tanasidan foydalanadi. Fon rejimi va ekrandan chiqishda taymer davomiyligi bu hujjatda tekshirilmagan.

## I. Odatlar

### 58. Odatlar — birinchi foydalanish

**Tuzilishi:** kirish matni → Birinchi odatni yaratish → tayyor shablonlar.

**Amallar:** bo‘sh forma orqali odat yaratish yoki shablondan boshlash.

### 59. Odatlar — bosh sahifa

**Tuzilishi:** sarlavha/boshqaruvlar → kunlik progress va ketma-ketlik → filtrlar/kategoriyalar → odatlar ro‘yxati → statistika, taqvim va yutuqlar kirishlari → pauzadagi odatlar.

**Amallar:** bajarishni qayd qilish, miqdorli maqsad progressini oshirish, tafsilotni ochish, uzoq bosib menyuni ochish, tartiblash.

**Holatlar:** bajarildi, bajarilmadi, qisman, o‘tkazib yuborildi, pauzada. Mavjud snackbar ortga qaytarish amalini taklif qiladi.

### 60. Odat yaratish/tahrirlash

**Tuzilishi:** Bekor qilish va Saqlash → nom → kategoriya → ikonka → rang → takrorlanish → kun vaqti → eslatma → qiyinlik → qo‘shimcha variantlar: maqsad, son/daqiqa, motivatsiya.

**Amallar:** yangi odatni saqlash yoki tanlangan odatni yangilash.

**UX talabi:** tahrirlash mavjud bajarish tarixini saqlab qoladi; bir faoliyatdan qayta-qayta yangi odat yaratilmaydi.

### 61. Odat tafsiloti — umumiy

**Tuzilishi:** Orqaga va menyu → ikonka bilan katta progress doirasi → nom → kategoriya va ketma-ketlik → bugungi bajarish tugmasi → Umumiy / Taqvim / Izohlar tablari.

**Umumiy tab:** statistika, maqsad va boshqarish amallari: Tahrirlash, Eslatma, Pauza, O‘chirish.

### 62. Odat tafsiloti — taqvim

**Tuzilishi:** odat sarlavhasi saqlanadi → shu odatning kunlik bajarilish xaritasi → holatlar izohi.

**Amallar:** odatning vaqt bo‘yicha izchilligini ko‘rish. Butun odatlar taqvimidan alohida, bitta odatga tegishli tab.

### 63. Odat tafsiloti — izohlar

**Tuzilishi:** shu odatga tegishli izohlar va izoh kiritish boshqaruvi.

**Amallar:** jarayon haqida qayd yozish va avvalgi qaydlarni ko‘rish.

**UX talabi:** izoh shaxsiy qoladi va ommaviy Fikrlar lentasiga aylanmaydi.

### 64. Odatlar — statistika

**Tuzilishi:** umumiy ko‘rsatkichlar → bajarilish ulushi → ketma-ketlik va tendensiyalar → odat/kategoriya kesimidagi grafiklar.

**Amallar:** umumiy rivojlanishni tahlil qilish.

**UX talabi:** grafiklar matnli qiymatlar bilan o‘qilishi mumkin bo‘lsin; yetarli tarix yo‘q bo‘lsa xulosa kuchi cheklansin.

### 65. Odatlar — umumiy taqvim

**Tuzilishi:** oy navigatsiyasi → kunlar panjarasi → bajarish zichligi → kun bo‘yicha ma’lumot ochish.

**Amallar:** kunni bosib undagi odatlar va holatlarni pastki panelda ko‘rish.

### 66. Odatlar — yutuqlar

**Tuzilishi:** yutuqlar haqida qisqa statistika → ochilgan va hali olinmagan yutuq kartalari.

**Amallar:** yutuq kartasini bosib nomi, sharti va holatini ko‘rish.

### 67. Odatlar — tartiblash va kontekst menyusi

**Tuzilishi:** tartiblash holatida ko‘chirish tutqichlari; kontekst menyusida odat haqida qisqa ma’lumot va tegishli amallar.

**Amallar:** bajarish/bekor qilish, bugun o‘tkazish, tahrirlash, eslatma, pauza/davom ettirish, o‘chirish.

### 68. Odat — bugun o‘tkazib yuborish paneli

**Tuzilishi:** odat nomi → izoh → sabab tanlovi → tasdiqlash.

**Amallar:** aynan bugungi odatni o‘tkazib yuborilgan deb belgilash.

### 69. Odat — pauza paneli

**Tuzilishi:** sarlavha → pauzaning ma’nosi → muddat tanlovi → Pauza qilish.

**Amallar:** odatni vaqtincha to‘xtatish; keyinchalik davom ettirish. Tarix o‘chirilmaydi.

### 70. Odat — eslatma paneli

**Tuzilishi:** yoqish/o‘chirish → vaqt → aqlli eslatma parametri → Saqlash.

**UX talabi:** parametr saqlanishi va OS bildirishnomasi yetib borishi alohida tekshiriladi; tizim ruxsati bo‘lmasa ishlayotgandek va’da berilmaydi.

### 71. Odatlar — kun/yutuq tafsiloti va o‘chirish dialogi

**Kun paneli:** sana, shu kundagi odatlar, bajarilgan/o‘tkazilgan holatlar yoki bo‘sh xabar.

**Yutuq paneli:** belgi, nom, ochilganlik va talab.

**O‘chirish dialogi:** odatni o‘chirish mazmuni → Bekor qilish → O‘chirish. Bular uchta alohida overlay turi.

## J. Uyqu va dam olish

### 72. Uyqu — bosh sahifa

**Tuzilishi:** Orqaga va sozlamalar → kechagi uyqu/qayta tiklanish baholari → yotish/uyg‘onish va samaradorlik → uyqu bosqichlari → mavjud bo‘lsa fiziologik ma’lumotlar → kechki/ertalabki tartib → tavsiyalar → haftalik ko‘rsatkichlar → kunduzgi uyqu → bugungi kecha rejasi.

**Amallar:** tarix, statistika, maqsadlar yoki tartibni ochish.

**UX talabi:** HealthKit manbasi va qo‘lda yozuv farqlanadi. Qurilma bermagan bosqichlar, yurak urishi yoki HRV o‘ylab topilmaydi.

### 73. Uyqu — kechki tartib

**Tuzilishi:** kechki tartib nomi → bajarilgan qadamlar progressi → qadamlar/checklist → qolgan vaqt → mavjud ruhiy amallar uchun kirishlar → yakun holati.

**Amallar:** qadamlarni belgilash, bog‘langan Qur’on/azkor bo‘limiga o‘tish, tartibni yakunlash.

### 74. Uyqu — ertalabki tartib

**Tuzilishi:** ertalabki tartib nomi → uyqu haqida mavjud xulosa → qadamlar → bajarilish progressi va ketma-ketlik.

**Amallar:** ertalabki qadamlarni bajarildi deb belgilash. Qadam yoqilmagan bo‘lsa moslashga yo‘naltiruvchi holat ko‘rsatiladi.

### 75. Uyqu — statistika

**Tuzilishi:** o‘rtacha davomiylik/baho va tunlar soni → yotish/uyg‘onish → mavjud bosqichlar → davomiylik grafigi → izchillik → 13 haftalik xarita → ketma-ketlik va eng yaxshi/qiyin tunlar → baho tarkibi.

**Holatlar:** statistika uchun ma’lumot yo‘q, boshlang‘ich shaxsiy norma shakllanmoqda yoki yetarli tarix bor.

### 76. Uyqu — tarix va qo‘lda qayd

**Tuzilishi:** Orqaga → tarix → qo‘lda qayd formasi → yotish/uyg‘onish boshqaruvlari → kechagi uyquni saqlash → manba izohi → tunlar ro‘yxati.

**Amallar:** qo‘lda uyqu yozish va tarixni ko‘rish.

**Holatlar:** saqlandi/saqlanmadi; tarix bo‘sh. Qo‘lda yozuv qurilmadan olingan bosqichli uyqu bilan bir xil ko‘rsatilmaydi.

### 77. Uyqu — maqsadlar va sozlamalar

**Tuzilishi:** uyqu ehtiyoji → maqsad yotish va uyg‘onish vaqti → tinchlanish muddati → Maqsadni saqlash → Bomdodga moslash → avtomatik health sinxroni → kunduzgi uyqu → health ulanishi → 24 soatlik format.

**Amallar:** stepper va switch’lar bilan sozlash, tizim sog‘liq ruxsatini so‘rash.

**Holatlar:** ruxsat berilgan, qisman, mavjud emas yoki ulanish kerak. Tizim ruxsat oynasi ilova ichida soxta chizilmaydi.

## K. Sport

### 78. Sport — dastlabki profil

**Tuzilishi:** nom → tushuntirish → bo‘y → vazn → yosh → hisoblangan BMI ko‘rsatkichi → maqsad tanlovi → Davom etish.

**Amallar:** sonlarni oshirish/kamaytirish va profilni saqlash.

**UX talabi:** birliklar ko‘rsatiladi; BMI tibbiy tashxis kabi taqdim etilmaydi. Bu modulning dastlabki/tahrirlash holati.

### 79. Sport — faoliyatlar

**Tuzilishi:** profilni tahrirlash → bugungi taxminiy kkal, daqiqalar va sessiyalar → Faoliyat qo‘shish → bugungi qaydlar → haftalik ko‘rinish → qaydlarga asoslangan izoh.

**Amallar:** faoliyat kiritish va noto‘g‘ri qaydni olib tashlash.

### 80. Sport — faoliyat kiritish

**Tuzilishi:** sport turi → davomiylik → taxminiy kkal → qayd qilish tugmasi.

**Amallar:** tanlangan faoliyatni saqlash.

**UX talabi:** hisoblangan energiya sarfi “taxminiy” deb belgilanadi; sensor o‘lchovi sifatida ko‘rsatilmaydi.

## L. Umumiy o‘rganish va kartochkalar

### 81. O‘rganish — bosh sahifa

**Tuzilishi:** katta sarlavha → kartochkalar kirish kartasi → mavjud bo‘lsa davom ettirish → fanlar ro‘yxati.

**Amallar:** fanni ochish, darsni davom ettirish yoki kartochkalarga o‘tish.

**Holatlar:** fanlar yuklanmoqda, xato/qayta urinish, fanlar bo‘sh.

### 82. Fan tafsiloti

**Tuzilishi:** Orqaga → fan nomi → fan haqida mazmun → kartochkalarga kirish → darslar ro‘yxati.

**Amallar:** mavjud darsni ochish yoki shu fan to‘plamlariga o‘tish.

**Holatlar:** yuklash, xato, darslar yo‘q.

### 83. Dars

**Tuzilishi:** Orqaga → dars nomi/raqami → mazmun → Tugatish tugmasi.

**Amallar:** darsni o‘qish va tugatishni qayd qilish.

**Holatlar:** yuklanmoqda, mazmun yo‘q, tugatish jarayonida. Darslar orasidagi aniq ma’lumot bog‘lanishi ishlash auditisiz tasdiqlanmaydi.

### 84. Dars — tugallangan holat

**Tuzilishi:** muvaffaqiyat sarlavhasi → qisqa izoh → XP, daraja va ketma-ketlik → Fanga qaytish.

**UX talabi:** natijalar haqiqiy tasdiqlangan o‘zgarishlardan olinadi; tugatish tugmasini qayta bosish XPni ikki marta bermaydi.

### 85. Kartochkalar — to‘plamlar

**Tuzilishi:** Orqaga → nom → to‘plam kartalari → takrorlash vaqti kelgan/yangi/qiyin kartalar soni → yangi to‘plam yaratish.

**Amallar:** to‘plamni ochish yoki nom kiritib yaratish. Bo‘sh holatda boshlash izohi bor.

### 86. Kartochkalar — to‘plam tafsiloti

**Tuzilishi:** to‘plam nomi → mashq filtrlari: muddati kelgan, qiyin, yangi, yulduzli, barcha → old/orqa, orqa/old, aralash yo‘nalish → O‘rganish → kartalar soni va ro‘yxati → Karta qo‘shish.

**Amallar:** mashq boshlash; kartani tahrirlash, yulduzlash, mashqqa qo‘shish/chiqarish yoki tasdiqlab o‘chirish.

### 87. Kartochka yaratish/tahrirlash

**Tuzilishi:** sarlavha → old tomon matni → orqa tomon matni → teglar → Saqlash/Bekor qilish.

**Amallar:** mavjud to‘plamda kartani yaratish yoki yangilash.

**UX talabi:** kerakli tomonlar to‘ldirilmagan bo‘lsa tushunarli tekshiruv ko‘rsatiladi.

### 88. Kartochkalar — takrorlash

**Tuzilishi:** sessiya nomi → joriy karta/savol → Javobni ochish → javob → Qayta / Qiyin / Yaxshi / Oson va takrorlash intervallari.

**Amallar:** javobni eslash, ochish va o‘zini baholash. Tanlangan filtrga mos karta bo‘lmasa bo‘sh holat ko‘rinadi.

### 89. Kartochkalar — sessiya yakuni

**Tuzilishi:** ko‘rilgan kartalar soni → baholar taqsimoti → takrorlash haqida izoh → Tayyor.

**Amallar:** to‘plamga qaytish.

## M. Fikrlar va ijtimoiy aloqalar

### 90. Fikrlar — lenta

**Tuzilishi:** katta sarlavha → fikr yozish taklifi → doiralar → postlar lentasi → yana yuklash.

**Post kartasi:** muallif ma’lumoti, matn va mavjud reaksiya boshqaruvlari.

**Amallar:** post yozish, yoqtirish/olib tashlash, xatcho‘pga saqlash/olib tashlash, keyingi postlarni yuklash.

**Holatlar:** birinchi yuklash, lenta bo‘sh, umumiy xato, keyingi sahifani yuklash xatosi. Izoh yozish yoki shaxsiy chat alohida ekran sifatida mavjud deb olinmadi.

### 91. Fikr yozish

**Tuzilishi:** Orqaga → yangi fikr sarlavhasi → matn maydoni → belgilar soni → kim ko‘rishi haqida izoh → Nashr qilish.

**Amallar:** matnni yozib nashr etish.

**UX talabi:** bu tashqariga ko‘rinadigan amal; nashrdan oldin matn va auditoriya tushunarli. Xatoda matn saqlanib qolishi kerak.

### 92. Ijtimoiy — doiralar

**Tuzilishi:** Orqaga → Doiralar / Aloqalar tablari → kirish matni → doiralar ro‘yxati → Qo‘shilish/Chiqish → maxfiylik izohi.

**Amallar:** doiraga a’zo bo‘lish yoki a’zolikni tugatish.

### 93. Ijtimoiy — aloqalar

**Tuzilishi:** aloqa qo‘shish → ism → munosabat turi → Saqlash → yaqinlar ro‘yxati → oxirgi aloqa sanasi/belgilanmagan holati → Bugun aloqada bo‘ldim → O‘chirish.

**Amallar:** shaxsiy aloqa qaydini yuritish, bugungi check-inni belgilash, tasdiqlab olib tashlash.

**UX talabi:** check-in boshqa odamga xabar yubormaydi; bu foydalanuvchining shaxsiy qaydi ekanligi ko‘rinadi.

## N. Moliya

### 94. Moliya — umumiy sahifa

**Tuzilishi:** Orqaga → joriy oy → balans, kirim va chiqim → valyuta → qayd formasi → budjetlar → maqsadlar → tarix → maxfiylik izohi.

**Amallar:** pul qaydini saqlash, budjet belgilash, jamg‘arma maqsadini yaratish va to‘ldirish.

**Holatlar:** yuklash xatosi, tarix/budjet/maqsadlar bo‘sh. Quyidagi formalar shu ekran ichidagi bloklar; mustaqil navigatsiya yo‘llari emas.

### 95. Moliya — kirim yoki chiqim qo‘shish

**Tuzilishi:** Kirim/Chiqim → miqdor → kategoriya → izoh → Saqlash.

**Amallar:** haqiqiy tranzaksiyani qayd qilish.

**UX talabi:** noto‘g‘ri miqdor matnli xato beradi; valyuta aniq; muvaffaqiyatdan keyin tarix va oylik jami yangilanadi.

### 96. Moliya — budjet

**Tuzilishi:** kategoriya bo‘yicha sarflangan/limit ko‘rsatkichi → yangi limit uchun kategoriya va miqdor → Saqlash → budjetni o‘chirish.

**Amallar:** kategoriya budjetini yaratish yoki almashtirish; tasdiqlab olib tashlash.

### 97. Moliya — jamg‘arma maqsadi

**Tuzilishi:** maqsad nomi va kerakli summa formasi → saqlangan maqsad kartasi → yig‘ilgan/jami summa → progress → qo‘shimcha mablag‘ maydoni → Qo‘shish → o‘chirish.

**Holatlar:** nom/miqdor xatosi, saqlash xatosi, maqsad tugallangan.

**UX talabi:** maqsadga mablag‘ qo‘shishning balansga qanday ta’sir qilishi tushunarli bo‘lsin; bir summani ikki marta hisoblamaslik tekshirilsin.

### 98. Moliya — tarix va o‘chirish

**Tuzilishi:** tranzaksiya qatorlari → kirim/chiqim, kategoriya, summa va izoh → ko‘proq qaydlar → o‘chirish amali.

**Amallar:** qaydlarni ko‘rish va xato kiritilganini tasdiqlab o‘chirish. Tranzaksiya, budjet va maqsad uchun alohida mazmundagi dialoglar ishlatiladi.

## O. AI yordamchi

### 99. AI — qisqa panel

**Tuzilishi:** yordamchi tugmasi bosilganda pastdan panel → nom/rejim → imkoniyat haqida izoh → to‘liq yordamchini ochish → yopish.

**Amallar:** to‘liq AI ekraniga o‘tish. Bu panel to‘liq chat bilan bir xil funksiyalarni bajaradi deb hisoblanmasin.

### 100. AI — to‘liq suhbat

**Tuzilishi:** Orqaga → orb, yordamchi nomi va rejim → suhbat xabarlari → boshlash takliflari → matn kiritish va yuborish.

**Takliflar:** vazifa, odat, Hifz rejasi, kartochkalar. Zarur holatda cloud AI o‘chirilgani yoki mavjud emasligi va Sozlamalarga kirish ko‘rsatiladi.

**UX talabi:** ishlov berish holati ochiq ko‘rinadi; mahalliy buyruq bilan masofaviy suhbat o‘rtasidagi farq yashirilmaydi.

### 101. AI — amal preview’i

**Tuzilishi:** tavsiya etilgan amal kartasi → nima yaratilishi/yozilishi → tegishli nom, vaqt, davomiylik yoki qamrov → Tasdiqlash → Bekor qilish.

**Amallar:** tekshirilgan buyruqni tasdiqlash yoki rad etish. Vazifa, faoliyat, odat, shukronalik, Hifz va kartochkalar uchun mazmun turiga mos tavsif beriladi.

### 102. AI — manba kiritish va bajarish natijasi

**Manba holati:** nima yetishmayotgani → matnni joylashtirish maydoni → Tekshirish/Qo‘shish → qamrov natijasi.

**Natija holati:** yaratilgan obyektlar yoki bajarilgan amallar; bajarib bo‘lmagan buyruq uchun sabab.

**UX talabi:** manba yo‘q, qamrov noaniq, material katta, juftlik topilmadi, yangi karta yo‘q yoki sura noma’lum kabi holatlar tushunarli aytiladi. Mavjud bo‘lmagan kitob mazmuni uydirilmaydi.

## P. Profil va sozlamalar

### 103. Profil

**Tuzilishi:** Orqaga → katta avatar va Rasmni o‘zgartirish → foydalanuvchi nomi → ketma-ketlik, Daraja va XP → yetishmayotgan kontakt formasi → mavjud profil ma’lumotlari → til tanlovi → hisobdan chiqish.

**Amallar:** tizim rasm tanlagichi orqali avatar almashtirish, kontaktni to‘ldirish, tilni o‘zgartirish, chiqish.

**Holatlar:** profil yuklanmoqda, xato/qayta urinish, rasm yuborilmoqda. Mavjud bo‘lmagan shahar yoki kontakt uydirilmaydi.

### 104. Profil — telefon/emailni to‘ldirish

**Tuzilishi:** yetishmayotgan ma’lumotga qarab email maydoni va Saqlash yoki telefon maydoni, Kod yuborish, kod maydoni, Tasdiqlash, Raqamni o‘zgartirish.

**Amallar:** hisobning yetishmayotgan kontaktini qo‘shish. To‘ldirishdan keyin karta yo‘qolishi mumkin.

**UX talabi:** xizmat ishlamasa sabab ko‘rsatiladi; raqam faqat haqiqiy tekshiruvdan so‘ng tasdiqlangan deb belgilanadi.

### 105. Sozlamalar

**Tuzilishi:** Orqaga → nom va izoh → AI bo‘limi → cloud AI switch’i va mahalliy ishlash izohi → Ko‘rinish → Til → sinxron holati va Hozir sinxronlash → maxfiylik → hisobdan chiqish.

**Amallar:** AI parametrini o‘zgartirish, tema ekranini ochish, til almashtirish, sinxronlash.

### 106. Ko‘rinish — tema tanlash

**Tuzilishi:** Orqaga → sarlavha/izoh → Qorong‘i/Yorug‘ segmenti → ikki ustunli tema preview kartalari → tanlanganlik belgisi.

**Variantlar:** qorong‘i — Sukut, Fajr, Maghrib, Zumurrad, Sama; yorug‘ — Noor, Sahifa.

**Amallar:** temani bir bosishda tanlash. Joriy ko‘rinish ekranida alohida font yoki navigatsiya uslubi tanlovi ko‘rsatilmagan.

### 107. Tilni almashtirish

**Tuzilishi:** Profil yoki Sozlamalar ichidagi til tanlovlari → joriy til belgisi.

**Amallar:** tilni almashtirganda ilova matnlari shu tanlovga moslashadi. Bu birinchi ishga tushirishdagi Til tanlash ekranidan boshqa foydalanish konteksti.

### 108. Sinxronlash holati

**Tuzilishi:** Sozlamalar ichida holat, qisqa izoh, zarur bo‘lsa navbatdagi o‘zgarishlar va sinxronlash tugmasi.

**Holatlar:** tayyor, kutilmoqda, jarayonda, yakunlandi, ayrim o‘zgarishlar qolgan, xato, hisobga kirilmagan.

**UX talabi:** lokal saqlash bilan serverga yetkazish holati farqlanadi; xatoda qayd yo‘qolgandek ko‘rsatilmaydi.

### 109. Hisobdan chiqish

**Tuzilishi:** Profil/Sozlamalardagi chiqish bo‘limi va tegishli tasdiqlash/jarayon holati.

**Amallar:** chiqish bajarilgach autentifikatsiya ekraniga qaytish.

**UX talabi:** boshqa hisob ochilganda oldingi hisobning shaxsiy kundaligi, moliyasi, salomatlik yoki AI ma’lumotlari ko‘rinmasin.

## Barcha modullar uchun holatlar va bog‘lanishlar

Quyidagilar umumiy UX talablari; har birining joriy ilovada to‘liq mavjudligi alohida tekshirilishi kerak.

| Holat | Interfeys talabi |
|---|---|
| Birinchi foydalanish | Mazmunli bo‘sh holat va birinchi amal |
| Yuklash | Nima yuklanayotgani haqida qisqa matn va indikator |
| Qidiruv natijasi yo‘q | So‘rovni o‘zgartirish/tozalash imkoniyati |
| Lokal saqlanmoqda | Tugmada jarayon; takroriy bosishga himoya |
| Saqlandi | Qisqa tasdiq va yangilangan tegishli ko‘rsatkichlar |
| Internet yo‘q | Mavjud lokal ma’lumot va keyin sinxronlash haqida rost holat |
| Saqlash xatosi | Sabab/qayta urinish; foydalanuvchi matnini saqlash |
| Ruxsat yo‘q | Zarurat izohi, haqiqiy tizim ruxsati, mumkin bo‘lsa qo‘lda yo‘l |
| O‘chirish | Aniq obyekt va oqibat; Bekor qilish/O‘chirish |
| AI tashqi yoki ommaviy amal | Bajarishdan oldin ko‘rinadigan mazmun va tasdiq |
| Ma’lumot yetarli emas | Noma’lum/kuzatilmagan; sun’iy raqam yoki xulosa yo‘q |

**Bir amal — bog‘langan natijalar:** foydalanuvchi qilgan mazmunli faoliyat tegishli manba holatini saqlaydi va bugungi reja, balans, odatlar, XP, ketma-ketlik, daraja hamda kerakli ta’lim maqsadlarini yangilaydi. Barcha amallar barcha sohalarga bir xil ball qo‘shadi degani emas; faqat tegishli qaydlar ta’sir qiladi. Takroriy yuborish ikki marta mukofot bermaydi.

- Sura boshlash: Qur’on odati va reja bilan bog‘lanish, ruhiy/ta’lim yo‘nalishiga tegishli qayd, shu sura bo‘yicha test imkoniyati.
- Shukronalik saqlash: yozuv, mos odat, bugungi reja, tegishli balans va bir martalik XP.
- Uyqu qaydi: tiklanish rejasi va jismoniy yo‘nalish; qurilma bermagan health ma’lumoti qo‘shilmaydi.
- Xarajat qaydi: moliya tarixi, tegishli budjet/maqsad va balans hamda kun rejasi.
- Fokus, sport, aloqa, dars yoki ibodat: bir xil izchil qayd va bog‘lanish talabi.

## Koddagi qamrov manbalari

Yo‘llar repozitoriy ildiziga nisbatan berilgan; ular dizayn tavsifini kod bilan solishtirish uchun.

- `shared/src/commonMain/kotlin/com/example/tafakkurai/App.kt` — asosiy navigatsiya, autentifikatsiya va ekran yo‘llari.
- `shared/src/commonMain/kotlin/com/example/tafakkurai/onboarding/` — til, sakkiz tanishtiruv slaydi, kirish, Telegram, telefon va OTP.
- `shared/src/commonMain/kotlin/com/example/tafakkurai/screens/` — Bugun, Yana, Qur’on, Hifz, testlar, kundalik, shukronalik, produktivlik, sport, o‘rganish, kartochkalar, moliya, fikrlar, AI, profil va sozlamalar.
- `shared/src/commonMain/kotlin/com/example/tafakkurai/habits/ui/` — odatlar ichki navigatsiyasi, formalar va panellar.
- `shared/src/commonMain/kotlin/com/example/tafakkurai/sleep/ui/` — uyqu ekranlari va komponentlari.
- `shared/src/commonMain/kotlin/com/example/tafakkurai/learning/presentation/IslamicStudyScreens.kt` — uch ta’lim kutubxonasi va umumiy sessiya ko‘rinishlari.
- `shared/src/commonMain/kotlin/com/example/tafakkurai/ui/Theme.kt` va `ui/Chrome.kt` — temalar, shrift rollari, menyu va yordamchi paneli.
- `shared/src/commonMain/kotlin/com/example/tafakkurai/i18n/CatalogUzLatn.kt` — o‘zbekcha UI yorliqlari.

Qamrovda bir xil sura/fan/to‘plam uchun takrorlanadigan dinamik ekranlar shablon sifatida yozildi. Barcha 114 sura uchun 114 alohida dizayn tavsifi kerak emas: ular bir xil sura o‘quvchisidan foydalanadi. Alohida balance, bildirishnomalar markazi, chatlar, obuna yoki akkauntni o‘chirish ekrani joriy asosiy routerda ko‘rinmagani uchun mavjud ekran sifatida qo‘shilmadi.
