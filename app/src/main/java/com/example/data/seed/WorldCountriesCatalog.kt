package com.example.data.seed

import com.example.data.model.Country

/**
 * Comprehensive global directory of sovereign countries & key territories with ISO-2 codes,
 * English names, Bengali names, native names, flag emojis, and geographic regions.
 */
object WorldCountriesCatalog {

    private data class RawCountry(
        val code: String,
        val name: String,
        val bengaliName: String,
        val nativeName: String,
        val region: String,
        val popular: Boolean = false,
        val special: Boolean = false
    )

    fun isoToFlagEmoji(isoCode: String): String {
        val clean = isoCode.trim().uppercase()
        if (clean.length != 2 || !clean.all { it in 'A'..'Z' }) return "🌐"
        val first = Character.codePointAt(clean, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(clean, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }

    private val rawList = listOf(
        // Featured & Priority Countries
        RawCountry("BD", "Bangladesh", "বাংলাদেশ", "বাংলাদেশ", "South Asia", popular = true, special = true),
        RawCountry("IN", "India", "ভারত", "ভারত / भारत", "South Asia", popular = true, special = true),
        RawCountry("PK", "Pakistan", "পাকিস্তান", "پاکستان", "South Asia", popular = true),
        RawCountry("NP", "Nepal", "নেপাল", "नेपाल", "South Asia"),
        RawCountry("LK", "Sri Lanka", "শ্রীলঙ্কা", "ශ්‍රී ලංකාව", "South Asia"),
        RawCountry("US", "United States", "যুক্তরাষ্ট্র", "USA", "North America", popular = true),
        RawCountry("GB", "United Kingdom", "যুক্তরাজ্য", "UK", "Europe", popular = true),
        RawCountry("CA", "Canada", "কানাডা", "Canada", "North America", popular = true),
        RawCountry("AU", "Australia", "অস্ট্রেলিয়া", "Australia", "Oceania", popular = true),
        RawCountry("SA", "Saudi Arabia", "সৌদি আরব", "السعودية", "Middle East", popular = true),
        RawCountry("AE", "United Arab Emirates", "সংযুক্ত আরব আমিরাত", "الإمارات", "Middle East", popular = true),
        RawCountry("QA", "Qatar", "কাতার", "قطر", "Middle East", popular = true),
        RawCountry("MY", "Malaysia", "মালয়েশিয়া", "Malaysia", "Southeast Asia", popular = true),
        RawCountry("ID", "Indonesia", "ইন্দোনেশিয়া", "Indonesia", "Southeast Asia", popular = true),
        RawCountry("TR", "Turkey", "তুরস্ক", "Türkiye", "Eurasia", popular = true),
        RawCountry("CN", "China", "চীন", "中国", "East Asia", popular = true),
        RawCountry("JP", "Japan", "জাপান", "日本", "East Asia", popular = true),
        RawCountry("KR", "South Korea", "দক্ষিণ কোরিয়া", "대한민국", "East Asia", popular = true),
        RawCountry("DE", "Germany", "জার্মানি", "Deutschland", "Europe", popular = true),
        RawCountry("FR", "France", "ফ্রান্স", "France", "Europe", popular = true),

        // Alphabetical Sovereign States & Territories (A-Z)
        RawCountry("AF", "Afghanistan", "আফগানিস্তান", "افغانستان", "South Asia"),
        RawCountry("AL", "Albania", "আলবেনিয়া", "Shqipëria", "Europe"),
        RawCountry("DZ", "Algeria", "আলজেরিয়া", "الجزائر", "Africa"),
        RawCountry("AD", "Andorra", "অ্যান্ডোরা", "Andorra", "Europe"),
        RawCountry("AO", "Angola", "অ্যাঙ্গোলা", "Angola", "Africa"),
        RawCountry("AG", "Antigua and Barbuda", "অ্যান্টিগুয়া ও বারবুডা", "Antigua and Barbuda", "Caribbean"),
        RawCountry("AR", "Argentina", "আর্জেন্টিনা", "Argentina", "South America", popular = true),
        RawCountry("AM", "Armenia", "আর্মেনিয়া", "Հայաստան", "Eurasia"),
        RawCountry("AT", "Austria", "অস্ট্রিয়া", "Österreich", "Europe"),
        RawCountry("AZ", "Azerbaijan", "আজারবাইজান", "Azərbaycan", "Eurasia"),
        RawCountry("BS", "Bahamas", "বাহামা", "Bahamas", "Caribbean"),
        RawCountry("BH", "Bahrain", "বাহরাইন", "البحرين", "Middle East"),
        RawCountry("BB", "Barbados", "বার্বাডোস", "Barbados", "Caribbean"),
        RawCountry("BY", "Belarus", "বেলারুশ", "Беларусь", "Europe"),
        RawCountry("BE", "Belgium", "বেলজিয়াম", "België / Belgique", "Europe"),
        RawCountry("BZ", "Belize", "বেলিজ", "Belize", "Central America"),
        RawCountry("BJ", "Benin", "বেনিন", "Bénin", "Africa"),
        RawCountry("BT", "Bhutan", "ভুটান", "འབྲུག་ཡུལ", "South Asia"),
        RawCountry("BO", "Bolivia", "বলিভিয়া", "Bolivia", "South America"),
        RawCountry("BA", "Bosnia and Herzegovina", "বসনিয়া ও হার্জেগোভিনা", "Bosna i Hercegovina", "Europe"),
        RawCountry("BW", "Botswana", "বতসোয়ানা", "Botswana", "Africa"),
        RawCountry("BR", "Brazil", "ব্রাজিল", "Brasil", "South America", popular = true),
        RawCountry("BN", "Brunei", "ব্রুনাই", "Brunei Darussalam", "Southeast Asia"),
        RawCountry("BG", "Bulgaria", "বুলগেরিয়া", "България", "Europe"),
        RawCountry("BF", "Burkina Faso", "বুর্কিনা ফাসো", "Burkina Faso", "Africa"),
        RawCountry("BI", "Burundi", "বুরুন্ডি", "Burundi", "Africa"),
        RawCountry("CV", "Cabo Verde", "কাবো ভার্দে", "Cabo Verde", "Africa"),
        RawCountry("KH", "Cambodia", "কম্বোডিয়া", "កម្ពុជា", "Southeast Asia"),
        RawCountry("CM", "Cameroon", "ক্যামেরুন", "Cameroun", "Africa"),
        RawCountry("CF", "Central African Republic", "মধ্য আফ্রিকান প্রজাতন্ত্র", "Centrafrique", "Africa"),
        RawCountry("TD", "Chad", "চাদ", "Tchad / تشاد", "Africa"),
        RawCountry("CL", "Chile", "চিলি", "Chile", "South America"),
        RawCountry("CO", "Colombia", "কলম্বিয়া", "Colombia", "South America"),
        RawCountry("KM", "Comoros", "কমোরোস", "جزر القمر", "Africa"),
        RawCountry("CG", "Congo", "কঙ্গো", "République du Congo", "Africa"),
        RawCountry("CD", "DR Congo", "গণতান্ত্রিক কঙ্গো প্রজাতন্ত্র", "RD Congo", "Africa"),
        RawCountry("CR", "Costa Rica", "কোস্টা রিকা", "Costa Rica", "Central America"),
        RawCountry("CI", "Côte d'Ivoire", "আইভরি কোস্ট", "Côte d'Ivoire", "Africa"),
        RawCountry("HR", "Croatia", "ক্রোয়েশিয়া", "Hrvatska", "Europe"),
        RawCountry("CU", "Cuba", "কিউবা", "Cuba", "Caribbean"),
        RawCountry("CY", "Cyprus", "সাইপ্রাস", "Κύπρος / Kıbrıs", "Europe"),
        RawCountry("CZ", "Czechia", "চেকিয়া", "Česko", "Europe"),
        RawCountry("DK", "Denmark", "ডেনমার্ক", "Danmark", "Europe"),
        RawCountry("DJ", "Djibouti", "জিবুতি", "Djibouti", "Africa"),
        RawCountry("DM", "Dominica", "ডোমিনিকা", "Dominica", "Caribbean"),
        RawCountry("DO", "Dominican Republic", "ডোমিনিকান প্রজাতন্ত্র", "República Dominicana", "Caribbean"),
        RawCountry("EC", "Ecuador", "ইকুয়েডর", "Ecuador", "South America"),
        RawCountry("EG", "Egypt", "মিশর", "مصر", "Middle East", popular = true),
        RawCountry("SV", "El Salvador", "এল সালভাদর", "El Salvador", "Central America"),
        RawCountry("GQ", "Equatorial Guinea", "বিষুবীয় গিনি", "Guinea Ecuatorial", "Africa"),
        RawCountry("ER", "Eritrea", "ইরিত্রিয়া", "إرتريا", "Africa"),
        RawCountry("EE", "Estonia", "এস্তোনিয়া", "Eesti", "Europe"),
        RawCountry("SZ", "Eswatini", "ইসোয়াতিনি", "Eswatini", "Africa"),
        RawCountry("ET", "Ethiopia", "ইথিওপিয়া", "ኢትዮጵያ", "Africa"),
        RawCountry("FJ", "Fiji", "ফিজি", "Fiji", "Oceania"),
        RawCountry("FI", "Finland", "ফিনল্যান্ড", "Suomi", "Europe"),
        RawCountry("GA", "Gabon", "গ্যাবন", "Gabon", "Africa"),
        RawCountry("GM", "Gambia", "গাম্বিয়া", "Gambia", "Africa"),
        RawCountry("GE", "Georgia", "জর্জিয়া", "საქართველო", "Eurasia"),
        RawCountry("GH", "Ghana", "ঘানা", "Ghana", "Africa"),
        RawCountry("GR", "Greece", "গ্রিস", "Ελλάδα", "Europe"),
        RawCountry("GD", "Grenada", "গ্রেনাডা", "Grenada", "Caribbean"),
        RawCountry("GT", "Guatemala", "গুয়াতেমালা", "Guatemala", "Central America"),
        RawCountry("GN", "Guinea", "গিনি", "Guinée", "Africa"),
        RawCountry("GW", "Guinea-Bissau", "গিনি-বিসাউ", "Guiné-Bissau", "Africa"),
        RawCountry("GY", "Guyana", "গায়ানা", "Guyana", "South America"),
        RawCountry("HT", "Haiti", "হাইতি", "Haïti", "Caribbean"),
        RawCountry("HN", "Honduras", "হন্ডুরাস", "Honduras", "Central America"),
        RawCountry("HK", "Hong Kong", "হংকং", "香港", "East Asia"),
        RawCountry("HU", "Hungary", "হাঙ্গেরি", "Magyarország", "Europe"),
        RawCountry("IS", "Iceland", "আইসল্যান্ড", "Ísland", "Europe"),
        RawCountry("IR", "Iran", "ইরান", "ایران", "Middle East"),
        RawCountry("IQ", "Iraq", "ইরাক", "العراق", "Middle East"),
        RawCountry("IE", "Ireland", "আয়ারল্যান্ড", "Éire", "Europe"),
        RawCountry("IL", "Israel", "ইসরায়েল", "ישראל", "Middle East"),
        RawCountry("IT", "Italy", "ইতালি", "Italia", "Europe", popular = true),
        RawCountry("JM", "Jamaica", "জ্যামাইকা", "Jamaica", "Caribbean"),
        RawCountry("JO", "Jordan", "জর্ডান", "الأردن", "Middle East"),
        RawCountry("KZ", "Kazakhstan", "কাজাখস্তান", "Қазақстан", "Central Asia"),
        RawCountry("KE", "Kenya", "কেনিয়া", "Kenya", "Africa"),
        RawCountry("KI", "Kiribati", "কিরিবাতি", "Kiribati", "Oceania"),
        RawCountry("XK", "Kosovo", "কসোভো", "Kosova", "Europe"),
        RawCountry("KW", "Kuwait", "কুয়েত", "الكويت", "Middle East"),
        RawCountry("KG", "Kyrgyzstan", "কিরগিজস্তান", "Кыргызстан", "Central Asia"),
        RawCountry("LA", "Laos", "লাওস", "ລາວ", "Southeast Asia"),
        RawCountry("LV", "Latvia", "লাতভিয়া", "Latvija", "Europe"),
        RawCountry("LB", "Lebanon", "লেবানন", "لبنان", "Middle East"),
        RawCountry("LS", "Lesotho", "লেসোথো", "Lesotho", "Africa"),
        RawCountry("LR", "Liberia", "লাইবেরিয়া", "Liberia", "Africa"),
        RawCountry("LY", "Libya", "লিবিয়া", "ليبيا", "Africa"),
        RawCountry("LI", "Liechtenstein", "লিখটেনস্টাইন", "Liechtenstein", "Europe"),
        RawCountry("LT", "Lithuania", "লিথুয়ানিয়া", "Lietuva", "Europe"),
        RawCountry("LU", "Luxembourg", "লুক্সেমবার্গ", "Luxembourg", "Europe"),
        RawCountry("MO", "Macau", "ম্যাকাও", "澳門", "East Asia"),
        RawCountry("MG", "Madagascar", "মাদাগাস্কার", "Madagasikara", "Africa"),
        RawCountry("MW", "Malawi", "মালাউই", "Malawi", "Africa"),
        RawCountry("MV", "Maldives", "মালদ্বীপ", "ދިވެހިރާއްޖެ", "South Asia"),
        RawCountry("ML", "Mali", "মালি", "Mali", "Africa"),
        RawCountry("MT", "Malta", "মাল্টা", "Malta", "Europe"),
        RawCountry("MH", "Marshall Islands", "মার্শাল দ্বীপপুঞ্জ", "Marshall Islands", "Oceania"),
        RawCountry("MR", "Mauritania", "মৌরিতানিয়া", "موريتانيا", "Africa"),
        RawCountry("MU", "Mauritius", "মরিশাস", "Mauritius", "Africa"),
        RawCountry("MX", "Mexico", "মেক্সিকো", "México", "North America", popular = true),
        RawCountry("FM", "Micronesia", "মাইক্রোনেশিয়া", "Micronesia", "Oceania"),
        RawCountry("MD", "Moldova", "মলদোভা", "Moldova", "Europe"),
        RawCountry("MC", "Monaco", "মোনাকো", "Monaco", "Europe"),
        RawCountry("MN", "Mongolia", "মঙ্গোলিয়া", "Монгол", "East Asia"),
        RawCountry("ME", "Montenegro", "মন্টিনিগ্রো", "Crna Gora", "Europe"),
        RawCountry("MA", "Morocco", "মরক্কো", "المغرب", "Africa"),
        RawCountry("MZ", "Mozambique", "মোজাম্বিক", "Moçambique", "Africa"),
        RawCountry("MM", "Myanmar", "মিয়ানমার", "မြန်မာ", "Southeast Asia"),
        RawCountry("NA", "Namibia", "নামিবিয়া", "Namibia", "Africa"),
        RawCountry("NR", "Nauru", "নাউরু", "Nauru", "Oceania"),
        RawCountry("NL", "Netherlands", "নেদারল্যান্ডস", "Nederland", "Europe"),
        RawCountry("NZ", "New Zealand", "নিউজিল্যান্ড", "Aotearoa", "Oceania"),
        RawCountry("NI", "Nicaragua", "নিকারাগুয়া", "Nicaragua", "Central America"),
        RawCountry("NE", "Niger", "নাইজার", "Niger", "Africa"),
        RawCountry("NG", "Nigeria", "নাইজেরিয়া", "Nigeria", "Africa", popular = true),
        RawCountry("KP", "North Korea", "উত্তর কোরিয়া", "조선민주주의인민공화국", "East Asia"),
        RawCountry("MK", "North Macedonia", "উত্তর মেসিডোনিয়া", "Северна Македонија", "Europe"),
        RawCountry("NO", "Norway", "নরওয়ে", "Norge", "Europe"),
        RawCountry("OM", "Oman", "ওমান", "عمان", "Middle East"),
        RawCountry("PW", "Palau", "পালাউ", "Palau", "Oceania"),
        RawCountry("PS", "Palestine", "ফিলিস্তিন", "فلسطين", "Middle East"),
        RawCountry("PA", "Panama", "পানামা", "Panamá", "Central America"),
        RawCountry("PG", "Papua New Guinea", "পাপুয়া নিউ গিনি", "Papua New Guinea", "Oceania"),
        RawCountry("PY", "Paraguay", "প্যারাগুয়ে", "Paraguay", "South America"),
        RawCountry("PE", "Peru", "পেরু", "Perú", "South America"),
        RawCountry("PH", "Philippines", "ফিলিপাইন", "Pilipinas", "Southeast Asia"),
        RawCountry("PL", "Poland", "পোল্যান্ড", "Polska", "Europe"),
        RawCountry("PT", "Portugal", "পর্তুগাল", "Portugal", "Europe"),
        RawCountry("RO", "Romania", "রোমানিয়া", "România", "Europe"),
        RawCountry("RU", "Russia", "রাশিয়া", "Россия", "Eurasia", popular = true),
        RawCountry("RW", "Rwanda", "রুয়ান্ডা", "Rwanda", "Africa"),
        RawCountry("KN", "Saint Kitts and Nevis", "সেন্ট কিটস ও নেভিস", "Saint Kitts and Nevis", "Caribbean"),
        RawCountry("LC", "Saint Lucia", "সেন্ট লুসিয়া", "Saint Lucia", "Caribbean"),
        RawCountry("VC", "Saint Vincent and the Grenadines", "সেন্ট ভিনসেন্ট ও গ্রেনাডাইন", "Saint Vincent", "Caribbean"),
        RawCountry("WS", "Samoa", "সামোয়া", "Samoa", "Oceania"),
        RawCountry("SM", "San Marino", "সান মারিনো", "San Marino", "Europe"),
        RawCountry("ST", "Sao Tome and Principe", "সাও তোমে ও প্রিন্সিপে", "São Tomé e Príncipe", "Africa"),
        RawCountry("SN", "Senegal", "সেনেগাল", "Sénégal", "Africa"),
        RawCountry("RS", "Serbia", "সার্বিয়া", "Србија", "Europe"),
        RawCountry("SC", "Seychelles", "সেশেলস", "Seychelles", "Africa"),
        RawCountry("SL", "Sierra Leone", "সিয়েরা লিওন", "Sierra Leone", "Africa"),
        RawCountry("SG", "Singapore", "সিঙ্গাপুর", "Singapore", "Southeast Asia"),
        RawCountry("SK", "Slovakia", "স্লোভাকিয়া", "Slovensko", "Europe"),
        RawCountry("SI", "Slovenia", "স্লোভেনিয়া", "Slovenija", "Europe"),
        RawCountry("SB", "Solomon Islands", "সলোমন দ্বীপপুঞ্জ", "Solomon Islands", "Oceania"),
        RawCountry("SO", "Somalia", "সোমালিয়া", "Soomaaliya", "Africa"),
        RawCountry("ZA", "South Africa", "দক্ষিণ আফ্রিকা", "South Africa", "Africa"),
        RawCountry("SS", "South Sudan", "দক্ষিণ সুদান", "South Sudan", "Africa"),
        RawCountry("ES", "Spain", "স্পেন", "España", "Europe", popular = true),
        RawCountry("SD", "Sudan", "সুদান", "السودان", "Africa"),
        RawCountry("SR", "Suriname", "সুরিনাম", "Suriname", "South America"),
        RawCountry("SE", "Sweden", "সুইডেন", "Sverige", "Europe"),
        RawCountry("CH", "Switzerland", "সুইজারল্যান্ড", "Schweiz / Suisse", "Europe"),
        RawCountry("SY", "Syria", "সিরিয়া", "سوريا", "Middle East"),
        RawCountry("TW", "Taiwan", "তাইওয়ান", "台灣", "East Asia"),
        RawCountry("TJ", "Tajikistan", "তাজিকিস্তান", "Тоҷикистон", "Central Asia"),
        RawCountry("TZ", "Tanzania", "তানজানিয়া", "Tanzania", "Africa"),
        RawCountry("TH", "Thailand", "থাইল্যান্ড", "ประเทศไทย", "Southeast Asia"),
        RawCountry("TL", "Timor-Leste", "পূর্ব তিমুর", "Timor-Leste", "Southeast Asia"),
        RawCountry("TG", "Togo", "টোগো", "Togo", "Africa"),
        RawCountry("TO", "Tonga", "টোঙ্গা", "Tonga", "Oceania"),
        RawCountry("TT", "Trinidad and Tobago", "ত্রিনিদাদ ও টোবাগো", "Trinidad and Tobago", "Caribbean"),
        RawCountry("TN", "Tunisia", "তিউনিসিয়া", "تونس", "Africa"),
        RawCountry("TM", "Turkmenistan", "তুর্কমেনিস্তান", "Türkmenistan", "Central Asia"),
        RawCountry("TV", "Tuvalu", "টুভালু", "Tuvalu", "Oceania"),
        RawCountry("UG", "Uganda", "উগান্ডা", "Uganda", "Africa"),
        RawCountry("UA", "Ukraine", "ইউক্রেন", "Україна", "Europe"),
        RawCountry("UY", "Uruguay", "উরুগুয়ে", "Uruguay", "South America"),
        RawCountry("UZ", "Uzbekistan", "উজবেকিস্তান", "Oʻzbekiston", "Central Asia"),
        RawCountry("VU", "Vanuatu", "ভানুয়াতু", "Vanuatu", "Oceania"),
        RawCountry("VA", "Vatican City", "ভ্যাটিকান সিটি", "Città del Vaticano", "Europe"),
        RawCountry("VE", "Venezuela", "ভেনেজুয়েলা", "Venezuela", "South America"),
        RawCountry("VN", "Vietnam", "ভিয়েতনাম", "Việt Nam", "Southeast Asia"),
        RawCountry("YE", "Yemen", "ইয়েমেন", "اليمن", "Middle East"),
        RawCountry("ZM", "Zambia", "জাম্বিয়া", "Zambia", "Africa"),
        RawCountry("ZW", "Zimbabwe", "জিম্বাবুয়ে", "Zimbabwe", "Africa"),

        // Additional ISO territories present in iptv-org worldwide directory (232 total)
        RawCountry("AI", "Anguilla", "অ্যাঙ্গুইলা", "Anguilla", "Caribbean"),
        RawCountry("AS", "American Samoa", "আমেরিকান সামোয়া", "American Samoa", "Oceania"),
        RawCountry("AW", "Aruba", "আরুবা", "Aruba", "Caribbean"),
        RawCountry("AX", "Åland Islands", "অলান্দ দ্বীপপুঞ্জ", "Åland", "Europe"),
        RawCountry("BM", "Bermuda", "বারমুডা", "Bermuda", "North America"),
        RawCountry("BQ", "Bonaire, Sint Eustatius and Saba", "বোনায়ার, সিন্ট ইউস্টাটিয়াস ও সাবা", "Caribisch Nederland", "Caribbean"),
        RawCountry("CK", "Cook Islands", "কুক দ্বীপপুঞ্জ", "Kūki 'Āirani", "Oceania"),
        RawCountry("CW", "Curaçao", "কুরাসাও", "Curaçao", "Caribbean"),
        RawCountry("EH", "Western Sahara", "পশ্চিম সাহারা", "الصحراء الغربية", "Africa"),
        RawCountry("FK", "Falkland Islands", "ফকল্যান্ড দ্বীপপুঞ্জ", "Falkland Islands", "South America"),
        RawCountry("FO", "Faroe Islands", "ফ্যারো দ্বীপপুঞ্জ", "Føroyar", "Europe"),
        RawCountry("GF", "French Guiana", "ফ্রেঞ্চ গায়ানা", "Guyane française", "South America"),
        RawCountry("GI", "Gibraltar", "জিব্রাল্টার", "Gibraltar", "Europe"),
        RawCountry("GL", "Greenland", "গ্রিনল্যান্ড", "Kalaallit Nunaat", "North America"),
        RawCountry("GP", "Guadeloupe", "গুয়াদেলুপ", "Guadeloupe", "Caribbean"),
        RawCountry("GU", "Guam", "গুয়াম", "Guåhan", "Oceania"),
        RawCountry("KY", "Cayman Islands", "কেম্যান দ্বীপপুঞ্জ", "Cayman Islands", "Caribbean"),
        RawCountry("MP", "Northern Mariana Islands", "উত্তর মারিয়ানা দ্বীপপুঞ্জ", "Northern Mariana Islands", "Oceania"),
        RawCountry("MQ", "Martinique", "মার্তিনিক", "Martinique", "Caribbean"),
        RawCountry("MS", "Montserrat", "মন্টসেরাট", "Montserrat", "Caribbean"),
        RawCountry("NC", "New Caledonia", "নিউ ক্যালেডোনিয়া", "Nouvelle-Calédonie", "Oceania"),
        RawCountry("NU", "Niue", "নিউয়ে", "Niuē", "Oceania"),
        RawCountry("PF", "French Polynesia", "ফ্রেঞ্চ পলিনেশিয়া", "Polynésie française", "Oceania"),
        RawCountry("PM", "Saint Pierre and Miquelon", "সেন্ট পিয়েরে ও মিকেলন", "Saint-Pierre-et-Miquelon", "North America"),
        RawCountry("PR", "Puerto Rico", "পুয়ের্তো রিকো", "Puerto Rico", "Caribbean"),
        RawCountry("RE", "Réunion", "রেউনিওঁ", "La Réunion", "Africa"),
        RawCountry("SH", "Saint Helena", "সেন্ট হেলেনা", "Saint Helena", "Africa"),
        RawCountry("SX", "Sint Maarten", "সিন্ট মার্টেন", "Sint Maarten", "Caribbean"),
        RawCountry("TC", "Turks and Caicos Islands", "টার্কস ও কাইকোস দ্বীপপুঞ্জ", "Turks and Caicos Islands", "Caribbean"),
        RawCountry("VG", "British Virgin Islands", "ব্রিটিশ ভার্জিন দ্বীপপুঞ্জ", "British Virgin Islands", "Caribbean"),
        RawCountry("VI", "U.S. Virgin Islands", "মার্কিন ভার্জিন দ্বীপপুঞ্জ", "U.S. Virgin Islands", "Caribbean"),
        RawCountry("WF", "Wallis and Futuna", "ওয়ালিস ও ফুটুনা", "Wallis-et-Futuna", "Oceania"),
        RawCountry("YT", "Mayotte", "মায়োত", "Mayotte", "Africa")
    )

    val allCountries: List<Country> by lazy {
        rawList.mapIndexed { idx, r ->
            Country(
                id = r.code,
                code = r.code,
                name = r.name,
                nativeName = r.nativeName,
                flagEmoji = isoToFlagEmoji(r.code),
                region = r.region,
                popular = r.popular,
                specialSection = r.special,
                status = "active",
                displayOrder = (idx + 1).toLong(),
                bengaliName = r.bengaliName
            )
        }
    }

    private val byCodeMap: Map<String, Country> by lazy {
        allCountries.associateBy { it.code.uppercase() }
    }

    fun findByCode(code: String): Country? = byCodeMap[code.trim().uppercase()]

    fun bengaliNameFor(code: String): String =
        findByCode(code)?.bengaliName.orEmpty()

    fun bilingualDisplayName(code: String, fallbackName: String = ""): String {
        val country = findByCode(code)
        val en = country?.name?.ifBlank { fallbackName } ?: fallbackName.ifBlank { code }
        val bn = country?.bengaliName.orEmpty()
        return when {
            en.isNotBlank() && bn.isNotBlank() && !en.equals(bn, ignoreCase = true) -> "$en ($bn)"
            en.isNotBlank() -> en
            bn.isNotBlank() -> bn
            else -> code.uppercase()
        }
    }

    fun findCountryCodesMatchingQuery(rawQuery: String): Set<String> {
        val q = rawQuery.trim()
        if (q.length < 2) return emptySet()
        return allCountries.asSequence()
            .filter { c ->
                c.name.contains(q, ignoreCase = true) ||
                    c.bengaliName.contains(q, ignoreCase = true) ||
                    c.nativeName.contains(q, ignoreCase = true) ||
                    c.code.equals(q, ignoreCase = true)
            }
            .map { it.code.uppercase() }
            .toSet()
    }
}
