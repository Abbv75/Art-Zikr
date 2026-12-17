package com.prayerwatch.app.quran

data class WearSurahInfo(
  val number: Int,
  val name: String,
  val ayahCount: Int
)

data class WearReciterInfo(
  val id: String,
  val shortName: String,
  val everyAyahFolder: String
)

object WearQuranCatalog {
  const val DEFAULT_RECITER_ID = "husary"

  val RECITERS: List<WearReciterInfo> = listOf(
    WearReciterInfo("husary", "Al-Husary", "Husary_128kbps"),
    WearReciterInfo("alafasy", "Al-Afasy", "Alafasy_128kbps"),
    WearReciterInfo("minshawi", "Al-Minshawi", "Minshawy_Murattal_128kbps"),
    WearReciterInfo("sudais", "As-Sudais", "Abdurrahmaan_As-Sudais_64kbps")
  )

  val SURAHS: List<WearSurahInfo> = listOf(
    WearSurahInfo(1, "Al-Faatiha", 7),
    WearSurahInfo(2, "Al-Baqara", 286),
    WearSurahInfo(3, "Aal-i-Imraan", 200),
    WearSurahInfo(4, "An-Nisaa", 176),
    WearSurahInfo(5, "Al-Maaida", 120),
    WearSurahInfo(6, "Al-An'aam", 165),
    WearSurahInfo(7, "Al-A'raaf", 206),
    WearSurahInfo(8, "Al-Anfaal", 75),
    WearSurahInfo(9, "At-Tawba", 129),
    WearSurahInfo(10, "Yunus", 109),
    WearSurahInfo(11, "Hud", 123),
    WearSurahInfo(12, "Yusuf", 111),
    WearSurahInfo(13, "Ar-Ra'd", 43),
    WearSurahInfo(14, "Ibrahim", 52),
    WearSurahInfo(15, "Al-Hijr", 99),
    WearSurahInfo(16, "An-Nahl", 128),
    WearSurahInfo(17, "Al-Israa", 111),
    WearSurahInfo(18, "Al-Kahf", 110),
    WearSurahInfo(19, "Maryam", 98),
    WearSurahInfo(20, "Taa-Haa", 135),
    WearSurahInfo(21, "Al-Anbiyaa", 112),
    WearSurahInfo(22, "Al-Hajj", 78),
    WearSurahInfo(23, "Al-Muminoon", 118),
    WearSurahInfo(24, "An-Noor", 64),
    WearSurahInfo(25, "Al-Furqaan", 77),
    WearSurahInfo(26, "Ash-Shu'araa", 227),
    WearSurahInfo(27, "An-Naml", 93),
    WearSurahInfo(28, "Al-Qasas", 88),
    WearSurahInfo(29, "Al-Ankaboot", 69),
    WearSurahInfo(30, "Ar-Room", 60),
    WearSurahInfo(31, "Luqman", 34),
    WearSurahInfo(32, "As-Sajda", 30),
    WearSurahInfo(33, "Al-Ahzaab", 73),
    WearSurahInfo(34, "Saba", 54),
    WearSurahInfo(35, "Faatir", 45),
    WearSurahInfo(36, "Yaseen", 83),
    WearSurahInfo(37, "As-Saaffaat", 182),
    WearSurahInfo(38, "Saad", 88),
    WearSurahInfo(39, "Az-Zumar", 75),
    WearSurahInfo(40, "Ghafir", 85),
    WearSurahInfo(41, "Fussilat", 54),
    WearSurahInfo(42, "Ash-Shura", 53),
    WearSurahInfo(43, "Az-Zukhruf", 89),
    WearSurahInfo(44, "Ad-Dukhaan", 59),
    WearSurahInfo(45, "Al-Jaathiya", 37),
    WearSurahInfo(46, "Al-Ahqaf", 35),
    WearSurahInfo(47, "Muhammad", 38),
    WearSurahInfo(48, "Al-Fath", 29),
    WearSurahInfo(49, "Al-Hujuraat", 18),
    WearSurahInfo(50, "Qaaf", 45),
    WearSurahInfo(51, "Adh-Dhaariyat", 60),
    WearSurahInfo(52, "At-Tur", 49),
    WearSurahInfo(53, "An-Najm", 62),
    WearSurahInfo(54, "Al-Qamar", 55),
    WearSurahInfo(55, "Ar-Rahmaan", 78),
    WearSurahInfo(56, "Al-Waaqia", 96),
    WearSurahInfo(57, "Al-Hadid", 29),
    WearSurahInfo(58, "Al-Mujaadila", 22),
    WearSurahInfo(59, "Al-Hashr", 24),
    WearSurahInfo(60, "Al-Mumtahana", 13),
    WearSurahInfo(61, "As-Saff", 14),
    WearSurahInfo(62, "Al-Jumu'a", 11),
    WearSurahInfo(63, "Al-Munaafiqoon", 11),
    WearSurahInfo(64, "At-Taghaabun", 18),
    WearSurahInfo(65, "At-Talaaq", 12),
    WearSurahInfo(66, "At-Tahrim", 12),
    WearSurahInfo(67, "Al-Mulk", 30),
    WearSurahInfo(68, "Al-Qalam", 52),
    WearSurahInfo(69, "Al-Haaqqa", 52),
    WearSurahInfo(70, "Al-Ma'aarij", 44),
    WearSurahInfo(71, "Nooh", 28),
    WearSurahInfo(72, "Al-Jinn", 28),
    WearSurahInfo(73, "Al-Muzzammil", 20),
    WearSurahInfo(74, "Al-Muddaththir", 56),
    WearSurahInfo(75, "Al-Qiyaama", 40),
    WearSurahInfo(76, "Al-Insaan", 31),
    WearSurahInfo(77, "Al-Mursalaat", 50),
    WearSurahInfo(78, "An-Naba", 40),
    WearSurahInfo(79, "An-Naazi'aat", 46),
    WearSurahInfo(80, "Abasa", 42),
    WearSurahInfo(81, "At-Takwir", 29),
    WearSurahInfo(82, "Al-Infitaar", 19),
    WearSurahInfo(83, "Al-Mutaffifin", 36),
    WearSurahInfo(84, "Al-Inshiqaaq", 25),
    WearSurahInfo(85, "Al-Burooj", 22),
    WearSurahInfo(86, "At-Taariq", 17),
    WearSurahInfo(87, "Al-A'laa", 19),
    WearSurahInfo(88, "Al-Ghaashiya", 26),
    WearSurahInfo(89, "Al-Fajr", 30),
    WearSurahInfo(90, "Al-Balad", 20),
    WearSurahInfo(91, "Ash-Shams", 15),
    WearSurahInfo(92, "Al-Lail", 21),
    WearSurahInfo(93, "Ad-Dhuhaa", 11),
    WearSurahInfo(94, "Ash-Sharh", 8),
    WearSurahInfo(95, "At-Tin", 8),
    WearSurahInfo(96, "Al-Alaq", 19),
    WearSurahInfo(97, "Al-Qadr", 5),
    WearSurahInfo(98, "Al-Bayyina", 8),
    WearSurahInfo(99, "Az-Zalzala", 8),
    WearSurahInfo(100, "Al-Aadiyaat", 11),
    WearSurahInfo(101, "Al-Qaari'a", 11),
    WearSurahInfo(102, "At-Takaathur", 8),
    WearSurahInfo(103, "Al-Asr", 3),
    WearSurahInfo(104, "Al-Humaza", 9),
    WearSurahInfo(105, "Al-Fil", 5),
    WearSurahInfo(106, "Quraish", 4),
    WearSurahInfo(107, "Al-Maa'un", 7),
    WearSurahInfo(108, "Al-Kawthar", 3),
    WearSurahInfo(109, "Al-Kaafiroon", 6),
    WearSurahInfo(110, "An-Nasr", 3),
    WearSurahInfo(111, "Al-Masad", 5),
    WearSurahInfo(112, "Al-Ikhlaas", 4),
    WearSurahInfo(113, "Al-Falaq", 5),
    WearSurahInfo(114, "An-Naas", 6)
  )

  fun findSurah(number: Int): WearSurahInfo {
    return SURAHS.getOrNull(number - 1) ?: SURAHS.first()
  }

  fun sortedSurahs(byShortest: Boolean): List<WearSurahInfo> {
    return if (byShortest) {
      SURAHS.sortedWith(compareBy<WearSurahInfo> { it.ayahCount }.thenByDescending { it.number })
    } else {
      SURAHS
    }
  }

  fun resolveReciter(reciterId: String?): WearReciterInfo {
    return RECITERS.firstOrNull { it.id.equals(reciterId, ignoreCase = true) } ?: RECITERS.first()
  }

  fun buildAyahAudioUrl(reciterId: String, surahNumber: Int, ayahNumber: Int): String {
    val folder = resolveReciter(reciterId).everyAyahFolder
    val sss = surahNumber.coerceIn(1, 114).toString().padStart(3, '0')
    val aaa = ayahNumber.coerceIn(1, 286).toString().padStart(3, '0')
    return "https://everyayah.com/data/$folder/${sss}${aaa}.mp3"
  }
}
