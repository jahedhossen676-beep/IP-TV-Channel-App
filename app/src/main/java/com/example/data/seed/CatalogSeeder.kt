package com.example.data.seed

import com.example.data.model.Category
import com.example.data.model.Channel
import com.example.data.model.Country

object CatalogSeeder {

    val defaultCountries: List<Country>
        get() = WorldCountriesCatalog.allCountries

    // Canonical global TV channel types
    val defaultCategories: List<Category> = listOf(
        Category(id = "national_tv", name = "National TV", bengaliName = "জাতীয় টিভি", iconKey = "national", accentHex = "#1E88FF", status = "active", displayOrder = 1),
        Category(id = "international_tv", name = "International TV", bengaliName = "আন্তর্জাতিক টিভি", iconKey = "international", accentHex = "#3B82F6", status = "active", displayOrder = 2),
        Category(id = "local_tv", name = "Local TV", bengaliName = "লোকাল টিভি", iconKey = "local", accentHex = "#64748B", status = "active", displayOrder = 3),
        Category(id = "regional_tv", name = "Regional TV", bengaliName = "আঞ্চলিক টিভি", iconKey = "regional", accentHex = "#0EA5E9", status = "active", displayOrder = 4),
        Category(id = "private_tv", name = "Private TV", bengaliName = "প্রাইভেট টিভি", iconKey = "private", accentHex = "#6366F1", status = "active", displayOrder = 5),
        Category(id = "government_tv", name = "Government TV", bengaliName = "সরকারি টিভি", iconKey = "government", accentHex = "#0284C7", status = "active", displayOrder = 6),
        Category(id = "news_tv", name = "News TV", bengaliName = "নিউজ টিভি", iconKey = "news", accentHex = "#EF4444", status = "active", displayOrder = 7),
        Category(id = "sports_tv", name = "Sports TV", bengaliName = "স্পোর্টস টিভি", iconKey = "sports", accentHex = "#10B981", status = "active", displayOrder = 8),
        Category(id = "movie_tv", name = "Movie TV", bengaliName = "সিনেমা টিভি", iconKey = "movies", accentHex = "#F59E0B", status = "active", displayOrder = 9),
        Category(id = "entertainment_tv", name = "Entertainment TV", bengaliName = "বিনোদন টিভি", iconKey = "entertainment", accentHex = "#8B5CF6", status = "active", displayOrder = 10),
        Category(id = "music_tv", name = "Music TV", bengaliName = "মিউজিক টিভি", iconKey = "music", accentHex = "#EC4899", status = "active", displayOrder = 11),
        Category(id = "islamic_tv", name = "Islamic TV", bengaliName = "ইসলামিক টিভি", iconKey = "islamic", accentHex = "#059669", status = "active", displayOrder = 12),
        Category(id = "religious_tv", name = "Religious TV", bengaliName = "ধর্মীয় টিভি", iconKey = "religious", accentHex = "#22C55E", status = "active", displayOrder = 13),
        Category(id = "kids_tv", name = "Kids TV", bengaliName = "কিডস টিভি", iconKey = "kids", accentHex = "#38BDF8", status = "active", displayOrder = 14),
        Category(id = "cartoon_tv", name = "Cartoon TV", bengaliName = "কার্টুন টিভি", iconKey = "cartoon", accentHex = "#FB923C", status = "active", displayOrder = 15),
        Category(id = "educational_tv", name = "Educational TV", bengaliName = "শিক্ষামূলক টিভি", iconKey = "educational", accentHex = "#4F46E5", status = "active", displayOrder = 16),
        Category(id = "documentary_tv", name = "Documentary TV", bengaliName = "ডকুমেন্টারি টিভি", iconKey = "documentary", accentHex = "#14B8A6", status = "active", displayOrder = 17),
        Category(id = "business_tv", name = "Business TV", bengaliName = "বিজনেস টিভি", iconKey = "business", accentHex = "#0D9488", status = "active", displayOrder = 18),
        Category(id = "lifestyle_tv", name = "Lifestyle TV", bengaliName = "লাইফস্টাইল টিভি", iconKey = "lifestyle", accentHex = "#F43F5E", status = "active", displayOrder = 19),
        Category(id = "cultural_tv", name = "Cultural TV", bengaliName = "সাংস্কৃতিক টিভি", iconKey = "cultural", accentHex = "#A855F7", status = "active", displayOrder = 20),
        Category(id = "drama_tv", name = "Drama TV", bengaliName = "ড্রামা টিভি", iconKey = "drama", accentHex = "#E11D48", status = "active", displayOrder = 21),
        Category(id = "language_based_tv", name = "Language-based TV", bengaliName = "ভাষাভিত্তিক টিভি", iconKey = "language", accentHex = "#06B6D4", status = "active", displayOrder = 22)
    )

    // Complete 30 worldwide categories specification
    val worldwide30Categories: List<Category> = listOf(
        Category(id = "entertainment", name = "Entertainment", bengaliName = "বিনোদন", iconKey = "entertainment", accentHex = "#8B5CF6", status = "active", displayOrder = 1),
        Category(id = "sports", name = "Sports", bengaliName = "স্পোর্টস", iconKey = "sports", accentHex = "#10B981", status = "active", displayOrder = 2),
        Category(id = "cricket", name = "Cricket", bengaliName = "ক্রিকেট", iconKey = "sports", accentHex = "#059669", status = "active", displayOrder = 3),
        Category(id = "football", name = "Football", bengaliName = "ফুটবল", iconKey = "sports", accentHex = "#047857", status = "active", displayOrder = 4),
        Category(id = "news", name = "News", bengaliName = "নিউজ", iconKey = "news", accentHex = "#EF4444", status = "active", displayOrder = 5),
        Category(id = "international_news", name = "International News", bengaliName = "আন্তর্জাতিক নিউজ", iconKey = "international", accentHex = "#DC2626", status = "active", displayOrder = 6),
        Category(id = "movies", name = "Movies", bengaliName = "মুভিজ / সিনেমা", iconKey = "movies", accentHex = "#F59E0B", status = "active", displayOrder = 7),
        Category(id = "music", name = "Music", bengaliName = "মিউজিক / গান", iconKey = "music", accentHex = "#EC4899", status = "active", displayOrder = 8),
        Category(id = "kids", name = "Kids", bengaliName = "কিডস", iconKey = "kids", accentHex = "#38BDF8", status = "active", displayOrder = 9),
        Category(id = "cartoon", name = "Cartoon", bengaliName = "কার্টুন", iconKey = "cartoon", accentHex = "#FB923C", status = "active", displayOrder = 10),
        Category(id = "documentary", name = "Documentary", bengaliName = "ডকুমেন্টারি", iconKey = "documentary", accentHex = "#14B8A6", status = "active", displayOrder = 11),
        Category(id = "educational", name = "Educational", bengaliName = "শিক্ষামূলক", iconKey = "educational", accentHex = "#4F46E5", status = "active", displayOrder = 12),
        Category(id = "religious", name = "Religious", bengaliName = "ধর্মীয়", iconKey = "religious", accentHex = "#22C55E", status = "active", displayOrder = 13),
        Category(id = "islamic", name = "Islamic", bengaliName = "ইসলামিক", iconKey = "islamic", accentHex = "#059669", status = "active", displayOrder = 14),
        Category(id = "lifestyle", name = "Lifestyle", bengaliName = "লাইফস্টাইল", iconKey = "lifestyle", accentHex = "#F43F5E", status = "active", displayOrder = 15),
        Category(id = "fashion", name = "Fashion", bengaliName = "ফ্যাশন", iconKey = "lifestyle", accentHex = "#E11D48", status = "active", displayOrder = 16),
        Category(id = "cooking", name = "Cooking", bengaliName = "রান্নাবান্না / কুকিং", iconKey = "lifestyle", accentHex = "#EA580C", status = "active", displayOrder = 17),
        Category(id = "travel", name = "Travel", bengaliName = "ভ্রমণ / ট্রাভেল", iconKey = "travel", accentHex = "#0284C7", status = "active", displayOrder = 18),
        Category(id = "wildlife", name = "Wildlife", bengaliName = "ওয়াইল্ডলাইফ", iconKey = "nature", accentHex = "#15803D", status = "active", displayOrder = 19),
        Category(id = "science", name = "Science", bengaliName = "বিজ্ঞান / সায়েন্স", iconKey = "science", accentHex = "#6366F1", status = "active", displayOrder = 20),
        Category(id = "technology", name = "Technology", bengaliName = "প্রযুক্তি / টেকনোলজি", iconKey = "technology", accentHex = "#2563EB", status = "active", displayOrder = 21),
        Category(id = "business", name = "Business", bengaliName = "ব্যবসা / বিজনেস", iconKey = "business", accentHex = "#0D9488", status = "active", displayOrder = 22),
        Category(id = "financial_news", name = "Financial News", bengaliName = "আর্থিক সংবাদ", iconKey = "business", accentHex = "#047857", status = "active", displayOrder = 23),
        Category(id = "government", name = "Government", bengaliName = "সরকারি", iconKey = "government", accentHex = "#0284C7", status = "active", displayOrder = 24),
        Category(id = "public_broadcasting", name = "Public Broadcasting", bengaliName = "পাবলিক ব্রডকাস্টিং", iconKey = "national", accentHex = "#1D4ED8", status = "active", displayOrder = 25),
        Category(id = "regional_tv", name = "Regional TV", bengaliName = "আঞ্চলিক টিভি", iconKey = "regional", accentHex = "#0EA5E9", status = "active", displayOrder = 26),
        Category(id = "local_tv", name = "Local TV", bengaliName = "লোকাল টিভি", iconKey = "local", accentHex = "#64748B", status = "active", displayOrder = 27),
        Category(id = "general_entertainment", name = "General Entertainment", bengaliName = "সাধারণ বিনোদন", iconKey = "entertainment", accentHex = "#9333EA", status = "active", displayOrder = 28),
        Category(id = "reality_shows", name = "Reality Shows", bengaliName = "রিয়েলিটি শো", iconKey = "entertainment", accentHex = "#C026D3", status = "active", displayOrder = 29),
        Category(id = "special_events", name = "Special Events", bengaliName = "বিশেষ অনুষ্ঠান", iconKey = "events", accentHex = "#F43F5E", status = "active", displayOrder = 30)
    )

    fun normalizeCategoryName(raw: String): String {
        val clean = raw.trim().lowercase()
        return when {
            clean in listOf("news", "live news", "news tv", "international news", "breaking news") -> "News TV"
            clean in listOf("sports", "sport", "sports tv", "cricket", "football", "soccer", "motorsport") -> "Sports TV"
            clean in listOf("movies", "movie", "cinema", "movie tv", "films") -> "Movie TV"
            clean in listOf("drama", "series", "soap", "telenovela", "drama tv") -> "Drama TV"
            clean in listOf("entertainment", "general", "entertainment tv", "general entertainment", "reality shows", "special events") -> "Entertainment TV"
            clean in listOf("music", "music tv", "songs") -> "Music TV"
            clean in listOf("islamic", "islamic tv", "quran", "sunnah") -> "Islamic TV"
            clean in listOf("religious", "religion", "religious tv", "spiritual", "faith") -> "Religious TV"
            clean in listOf("kids", "family", "kids tv", "children") -> "Kids TV"
            clean in listOf("animation", "cartoon", "cartoon tv", "anime") -> "Cartoon TV"
            clean in listOf("education", "educational", "science", "educational tv", "technology") -> "Educational TV"
            clean in listOf("documentary", "nature", "documentary tv", "wildlife", "history") -> "Documentary TV"
            clean in listOf("business", "finance", "economy", "business tv", "financial news") -> "Business TV"
            clean in listOf("lifestyle", "cooking", "travel", "lifestyle tv", "fashion") -> "Lifestyle TV"
            clean in listOf("culture", "cultural", "classic", "cultural tv") -> "Cultural TV"
            clean in listOf("national", "national tv", "public broadcasting", "public broadcaster") -> "National TV"
            clean in listOf("international", "international tv") -> "International TV"
            clean in listOf("local", "local tv", "community") -> "Local TV"
            clean in listOf("regional", "regional tv") -> "Regional TV"
            clean in listOf("private", "private tv") -> "Private TV"
            clean in listOf("government", "legislative", "public", "government tv") -> "Government TV"
            clean in listOf("language", "language-based", "language-based tv") -> "Language-based TV"
            else -> defaultCategories.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }?.name
                ?: "International TV"
        }
    }

    // Authorized, publicly accessible free-to-air official HLS broadcasts.
    // Admins can auto-sync public directories, edit, verify, or add new channels anytime.
    val starterVerifiedChannels: List<Channel> = listOf(
        Channel(
            id = "ch_aje_qa",
            name = "Al Jazeera English",
            logoUrl = "https://upload.wikimedia.org/wikipedia/en/thumb/f/f2/Aljazeera_eng.svg/320px-Aljazeera_eng.svg.png",
            countryCode = "QA",
            countryName = "Qatar",
            countryFlag = "🇶🇦",
            category = "News TV",
            language = "English",
            networkType = "International",
            streamUrl = "https://live-hls-v3-aje.getaj.net/AJE/index.m3u8",
            streamFormat = "HLS",
            status = "active",
            healthStatus = "healthy",
            source = "starter",
            featured = true,
            popular = true,
            trending = true,
            viewCount = 1280
        ),
        Channel(
            id = "ch_dw_de",
            name = "DW English",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/7/75/Deutsche_Welle_symbol_2012.svg/320px-Deutsche_Welle_symbol_2012.svg.png",
            countryCode = "DE",
            countryName = "Germany",
            countryFlag = "🇩🇪",
            category = "International TV",
            language = "English",
            networkType = "Government",
            streamUrl = "https://dwamdstream102.akamaized.net/hls/live/2015525/dwstream102/index.m3u8",
            streamFormat = "HLS",
            status = "active",
            healthStatus = "healthy",
            source = "starter",
            featured = true,
            popular = true,
            trending = true,
            viewCount = 960
        ),
        Channel(
            id = "ch_france24_fr",
            name = "France 24 English",
            logoUrl = "https://upload.wikimedia.org/wikipedia/en/thumb/6/65/FRANCE_24_logo.svg/320px-FRANCE_24_logo.svg.png",
            countryCode = "FR",
            countryName = "France",
            countryFlag = "🇫🇷",
            category = "News TV",
            language = "English",
            networkType = "International",
            streamUrl = "https://live.france24.com/hls/live/2037218/F24_EN_HI_HLS/master_5000.m3u8",
            streamFormat = "HLS",
            status = "active",
            healthStatus = "healthy",
            source = "starter",
            featured = true,
            popular = true,
            trending = false,
            viewCount = 740
        ),
        Channel(
            id = "ch_trt_tr",
            name = "TRT World",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/4/49/TRT_World_logo.svg/320px-TRT_World_logo.svg.png",
            countryCode = "TR",
            countryName = "Turkey",
            countryFlag = "🇹🇷",
            category = "News TV",
            language = "English",
            networkType = "Government",
            streamUrl = "https://tv-trtworld.medya.trt.com.tr/master.m3u8",
            streamFormat = "HLS",
            status = "active",
            healthStatus = "healthy",
            source = "starter",
            featured = false,
            popular = true,
            trending = true,
            viewCount = 680
        ),
        Channel(
            id = "ch_nhk_jp",
            name = "NHK World Japan",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/7/7b/NHK_World.svg/320px-NHK_World.svg.png",
            countryCode = "JP",
            countryName = "Japan",
            countryFlag = "🇯🇵",
            category = "Documentary TV",
            language = "English",
            networkType = "National",
            streamUrl = "https://masterpl.hls.nhkworld.jp/hls/w/live/smarttv.m3u8",
            streamFormat = "HLS",
            status = "active",
            healthStatus = "healthy",
            source = "starter",
            featured = true,
            popular = true,
            trending = true,
            viewCount = 890
        ),
        Channel(
            id = "ch_arirang_kr",
            name = "Arirang TV",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/e/e5/Arirang_TV_logo.svg/320px-Arirang_TV_logo.svg.png",
            countryCode = "KR",
            countryName = "South Korea",
            countryFlag = "🇰🇷",
            category = "Cultural TV",
            language = "English",
            networkType = "National",
            streamUrl = "https://amdlive-ch01-ctnd-com.akamaized.net/arirang_1ch/smil:arirang_1ch.smil/playlist.m3u8",
            streamFormat = "HLS",
            status = "active",
            healthStatus = "healthy",
            source = "starter",
            featured = false,
            popular = true,
            trending = true,
            viewCount = 620
        ),
        Channel(
            id = "ch_nasa_us",
            name = "NASA TV Public",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/e/e5/NASA_logo.svg/320px-NASA_logo.svg.png",
            countryCode = "US",
            countryName = "United States",
            countryFlag = "🇺🇸",
            category = "Educational TV",
            language = "English",
            networkType = "Government",
            streamUrl = "https://ntv2.akamaized.net/hls/live/2013923/NASA-NTV2-HLS/master.m3u8",
            streamFormat = "HLS",
            status = "broken",
            healthStatus = "broken",
            healthError = "HTTP 404 Not Found (legacy linear HLS feed retired; migrated to NASA+)",
            source = "starter",
            featured = false,
            popular = false,
            trending = false,
            viewCount = 1120
        ),
        Channel(
            id = "ch_redbull_us",
            name = "Red Bull TV",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/7/75/Red_Bull_TV_logo.svg/320px-Red_Bull_TV_logo.svg.png",
            countryCode = "US",
            countryName = "United States",
            countryFlag = "🇺🇸",
            category = "Sports TV",
            language = "English",
            networkType = "Private",
            streamUrl = "https://769a97d9.wurl.com/master/f36d25e7e52f1ba8d7e56eb859c636563214f541/UmFrdXRlblRWLWV1X1JlZEJ1bGxUVl9ITFM/playlist.m3u8",
            streamFormat = "HLS",
            status = "active",
            healthStatus = "healthy",
            source = "starter",
            featured = false,
            popular = true,
            trending = true,
            viewCount = 815
        ),
        Channel(
            id = "ch_cgtn_cn",
            name = "CGTN Global",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/4/45/CGTN.svg/320px-CGTN.svg.png",
            countryCode = "CN",
            countryName = "China",
            countryFlag = "🇨🇳",
            category = "International TV",
            language = "English",
            networkType = "International",
            streamUrl = "https://english-livebkali.cgtn.com/live/encgtn.m3u8",
            streamFormat = "HLS",
            status = "active",
            healthStatus = "healthy",
            source = "starter",
            featured = false,
            popular = false,
            trending = false,
            viewCount = 410
        ),
        Channel(
            id = "ch_ajm_qa",
            name = "Al Jazeera Mubasher",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/b/ba/Al_Jazeera_Mubasher_logo.svg/320px-Al_Jazeera_Mubasher_logo.svg.png",
            countryCode = "QA",
            countryName = "Qatar",
            countryFlag = "🇶🇦",
            category = "News TV",
            language = "Arabic",
            networkType = "International",
            streamUrl = "https://live-hls-web-ajm.getaj.net/AJM/index.m3u8",
            streamFormat = "HLS",
            status = "active",
            healthStatus = "healthy",
            source = "starter",
            featured = false,
            popular = true,
            trending = false,
            viewCount = 530
        )
    )

    private fun enrichChannelIndexMetadata(ch: Channel): Channel {
        val normName = ch.name.trim().lowercase()
        val normCode = ch.countryCode.trim().uppercase().ifBlank { "INT" }
        val urlKey = ch.streamUrl.trim().lowercase()
            .substringAfter("://", "")
            .substringBefore("?")
            .take(64)
        val slugName = normName.replace("+", " plus ").replace(Regex("[^a-z0-9]+"), "_").trim('_').take(50)
        val dupKey = "${normCode.lowercase()}__${slugName}__${urlKey.replace(Regex("[^a-z0-9.]+"), "_").trim('_').take(40)}".take(128)
        val autoDesc = ch.description.ifBlank {
            buildString {
                append(ch.countryName.ifBlank { normCode })
                if (ch.category.isNotBlank()) append(" • ${ch.category}")
                if (ch.language.isNotBlank()) append(" • ${ch.language}")
                if (ch.networkType.isNotBlank()) append(" (${ch.networkType})")
            }.take(240)
        }
        return ch.copy(
            nameLower = ch.nameLower.ifBlank { normName.take(120) },
            duplicateKey = ch.duplicateKey.ifBlank { dupKey },
            description = autoDesc,
            streamVerified = ch.isLivePlayable && (ch.streamVerified || ch.healthStatus == "healthy")
        )
    }

    val starterGlobalLiveChannels: List<Channel> by lazy {
        val byId = LinkedHashMap<String, Channel>()
        starterVerifiedChannels.forEach { ch -> byId[ch.id] = enrichChannelIndexMetadata(ch) }
        BundledGlobalCatalog.bangladeshLiveChannels.forEach { ch -> byId.putIfAbsent(ch.id, enrichChannelIndexMetadata(ch)) }
        BundledGlobalCatalog.indiaLiveChannels.forEach { ch -> byId.putIfAbsent(ch.id, enrichChannelIndexMetadata(ch)) }
        BundledGlobalCatalog.worldLiveChannels.forEach { ch -> byId.putIfAbsent(ch.id, enrichChannelIndexMetadata(ch)) }
        byId.values.toList()
    }

    val starterAllDirectoryChannels: List<Channel> by lazy {
        val byId = LinkedHashMap<String, Channel>()
        starterGlobalLiveChannels.forEach { byId[it.id] = it }
        BundledGlobalCatalog.bangladeshPendingDirectory.forEach { ch -> byId.putIfAbsent(ch.id, enrichChannelIndexMetadata(ch)) }
        byId.values.toList()
    }

    /**
     * Ensures signed-in viewers never get stuck on a stale/empty Firestore snapshot
     * (e.g. old alphabetical 180-channel sync with 0 BD and 2 IN channels).
     * When the remote catalog already has live BD and IN coverage, remote wins untouched.
     */
    fun mergeWithBaselineIfStale(remote: List<Channel>): List<Channel> {
        val baselineById = starterAllDirectoryChannels.associateBy { it.id }
        val liveTotalCount = remote.count { it.isLivePlayable }
        val totalBdCount = remote.count { it.countryCode.equals("BD", ignoreCase = true) }
        val liveBdCount = remote.count { it.countryCode.equals("BD", ignoreCase = true) && it.isLivePlayable }
        val liveInCount = remote.count { it.countryCode.equals("IN", ignoreCase = true) && it.isLivePlayable }

        val upgradedRemote = remote
            .filterNot { it.id == "iptv_BTVChittagong_bd" }
            .map { existing ->
                val baseline = baselineById[existing.id] ?: return@map existing
                if (existing.source == "manual") return@map existing
                val shouldPromoteFromStale =
                    (!existing.isLivePlayable && baseline.isLivePlayable &&
                        existing.healthStatus in listOf("unknown", "broken", "http_404")) ||
                    (existing.status == "pending_stream" && existing.healthStatus == "unknown" &&
                        (baseline.status != "pending_stream" || baseline.healthError.isNotBlank()))
                when {
                    shouldPromoteFromStale -> baseline.copy(viewCount = maxOf(existing.viewCount, baseline.viewCount))
                    existing.youtubeChannelId.isBlank() && baseline.youtubeChannelId.isNotBlank() ->
                        existing.copy(
                            youtubeChannelId = baseline.youtubeChannelId,
                            youtubeVideoId = existing.youtubeVideoId.ifBlank { baseline.youtubeVideoId },
                            playbackMethod = if (existing.playbackMethod == "DIRECT_HLS" && baseline.playbackMethod != "DIRECT_HLS") {
                                baseline.playbackMethod
                            } else {
                                existing.playbackMethod
                            },
                            officialWebsite = existing.officialWebsite.ifBlank { baseline.officialWebsite },
                            isPermanentError = existing.isPermanentError || baseline.isPermanentError
                        )
                    else -> existing
                }
            }

        if (liveTotalCount >= 50 && liveBdCount >= 10 && totalBdCount >= 75 && liveInCount >= 20) {
            return upgradedRemote.distinctBy { ch ->
                normalizedIdentityKey(ch).ifBlank { ch.id }
            }
        }
        val byId = LinkedHashMap<String, Channel>()
        val seenUrls = HashSet<String>(upgradedRemote.size)
        val seenNormNames = HashSet<String>(upgradedRemote.size)
        upgradedRemote.forEach { ch ->
            if (ch.id == "iptv_BTVChittagong_bd") return@forEach
            byId[ch.id] = ch
            val normUrl = ch.streamUrl.trim().lowercase()
            if (normUrl.isNotEmpty()) seenUrls.add(normUrl)
            val normKey = normalizedIdentityKey(ch)
            if (normKey.isNotEmpty()) seenNormNames.add(normKey)
        }
        starterAllDirectoryChannels.forEach { baseline ->
            if (baseline.id in byId) return@forEach
            val normUrl = baseline.streamUrl.trim().lowercase()
            if (normUrl.isNotEmpty() && !seenUrls.add(normUrl)) return@forEach
            val normKey = normalizedIdentityKey(baseline)
            if (normKey.isNotEmpty() && !seenNormNames.add(normKey)) return@forEach
            byId[baseline.id] = baseline
        }
        return byId.values.toList()
    }

    fun normalizedIdentityKey(ch: Channel): String {
        val cc = ch.countryCode.trim().uppercase()
        val normName = ch.name.trim().lowercase()
            .replace("chittagong", "chattogram")
            .replace("+", " plus ")
            .replace(Regex("[^a-z0-9]"), "")
        return if (cc.isNotEmpty() && normName.isNotEmpty()) "${cc}__$normName" else ""
    }

    val indiaLanguages = listOf(
        "All",
        "Bengali",
        "Hindi",
        "English",
        "Tamil",
        "Telugu",
        "Malayalam",
        "Kannada",
        "Urdu",
        "Marathi",
        "Punjabi",
        "Gujarati"
    )

    val bangladeshCategories = listOf(
        "All",
        "National TV",
        "News TV",
        "Entertainment TV",
        "Sports TV",
        "Movie TV",
        "Music TV",
        "Islamic TV",
        "Religious TV",
        "Kids TV",
        "Educational TV",
        "Documentary TV",
        "Business TV",
        "Lifestyle TV",
        "Cultural TV",
        "Private TV",
        "Government TV",
        "Local TV"
    )
}
