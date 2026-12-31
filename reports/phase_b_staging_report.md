# Phase B Preparation — Verification, Reconciliation, Candidate Staging & Device Testing Guide

**তারিখ:** 2026-12-30  
**নিরাপত্তা নিশ্চয়তা:** এই Phase-এ **Production Room Database, TSV Assets, Kotlin Source Code, Logo, Channel Name, Country, Category বা বিদ্যমান Stream URL কোনোটিই পরিবর্তন করা হয়নি**। সব Candidate শুধু আলাদা Staging ফাইলে সংরক্ষিত আছে:
- `reports/phase_b_staging_report.md` (এই রিপোর্ট)
- `reports/phase_b_candidates.json` (`2.7 MB` — সম্পূর্ণ মেশিন-রিডেবল Staging ক্যাটালগ)
- ব্যাকআপ: `backups/pre_phase_a_playback_fix_20261230.tar.gz` (`37M`) ও `backups/pre_atoz_cleanup_20261230.tar.gz` (`2.3M`)

---

## Task 1 — Phase A পরিবর্তন পুনরায় যাচাই ও টেস্ট হিসাব

### ক. Phase A-তে পরিবর্তিত ৬টি প্রোডাকশন ফাইলের অডিট
1. **`IptvOrgLiveApi.kt`**: `isSameStreamPrefix()` query/fragment বাদ দিয়ে ক্লিন পাথ ম্যাচ করে; `sanitizeHeaderMap()` `\r`/`\n` বাদ দেয়; টাইটেল ফলব্যাকে `countryCode` সাফিক্স ম্যাচিং আছে।
2. **`OfficialBroadcasterIntegration.kt`**: শেয়ারড `isSameStreamPrefix()` ব্যবহার করে এবং ক্লিয়ারটেক্সট `http://`-এ কখনো `Authorization` হেডার পাঠায় না।
3. **`MultiSourcePlaybackManager.kt`**: `Geo Restricted` / `HTTP 451` এখন `isPermanent = false`।
4. **`PooledOkHttpDataSource.kt`**: এরর বডি রিড সর্বোচ্চ `4 KB`-এ সীমিত; হেডার মার্জ কেস-ইনসেন্সিটিভ; fail-fast টাইমআউট (`5,500ms` connect / `8,000ms` read) অক্ষত।
5. **`GlobalChannelSyncService.kt`**: `checkStreamsHealth()`-এ গ্লোবাল `Semaphore(6)`-এর ভেতরে প্রতি হোস্টে **`Semaphore(2)`** ক্যাপ এবং `probeSingleStream()`-এ স্বয়ংক্রিয় `Referer`/`User-Agent` হেডার যুক্ত।
6. **`LivePlayerScreen.kt`**: মিরর সুইচের আগে ক্লিন `player.stop()` + ফার্স্ট-ফ্রেম রিসেট, নেটওয়ার্ক টিয়ার অনুযায়ী স্টল টাইমআউট (`9.5s` / `11.5s` / `13.5s`), `HTTP 429`-এ ব্যাকঅফ (`2.5s` / `4.5s` / `6s`), এবং `403`/`401` এলে অন-ডিমান্ড হেডার লোড করে একবার রিট্রাই।

### খ. ২টি ছোট Non-Blocking Edge Case (পরবর্তী কোড আপডেটের জন্য নোট — এখন পরিবর্তন করা হয়নি)
1. **`LivePlayerScreen.kt:907`:** `hadApiLoaded == true` হলেও (`403` পাওয়ার সময় হেডার ইতিমধ্যেই পাঠানো থাকলেও) `foundHeaders.isNotEmpty()` হলে একই URL আরও একবার রিট্রাই করে। লুপ হয় না (`triedHeaderReloadUrls` আটকায়), তবে Phase B কোড ফিক্সে `if (!hadApiLoaded && foundHeaders.isNotEmpty())` করলে অপ্রয়োজনীয় ১টি রিকোয়েস্ট কমবে।
2. **`LivePlayerScreen.kt:922-944`:** `ensureLoaded()` চলার সময় ব্যবহারকারী অন্য চ্যানেলে সুইচ করলে ফলব্যাক ব্রাঞ্চে `if (latestChannel.streamUrl.trim().lowercase() != normErrorUrl) return@launch` গার্ড যোগ করা ভালো।

### গ. টেস্ট হিসাব: আগের `257`/`259` বনাম বর্তমান `220` টেস্টের প্রমাণ
`backups/pre_atoz_cleanup_20261230.tar.gz` থেকে সরাসরি `@Test` গণনা করে পাওয়া প্রমাণ:
- **Live TV Only Cleanup-এর আগে (ব্যাকআপ):** `33`টি ফাইল, **`259`টি `@Test`** মেথড। *(আগের রিপোর্টে উল্লিখিত `257`-এর সাথে ২টি মেথডের হিসাবগত পার্থক্য থাকতে পারে, প্রকৃত ব্যাকআপ ফাইল count = `259`।)*
- **বাদ দেওয়া VOD/Movie/Anime/Download টেস্ট (`-45`টি):**
  - `EntertainmentEcosystemTest.kt` (`-13`)
  - `EntertainmentPlatformUnitTest.kt` (`-10`)
  - `InternetArchiveVodIntegrationTest.kt` (`-6`)
  - `VodPlaybackIntegrationTest.kt` (`-8`)
  - `FirestoreQuotaAndVodPlayerTest.kt` (`11 → 4`, `-7`)
  - `Phase8AuditVerificationTest.kt` (`5 → 4`, `-1`)
- **Live TV Cleanup-এর পর অবশিষ্ট:** `259 - 45 =` **`214`টি** (`29` স্যুট)।
- **Phase A-তে নতুন যোগ:** `PhaseAPlaybackFixTest.kt` (`+6`)।
- **বর্তমান ফলাফল:** `214 + 6 =` **`220`টি টেস্ট (`30` স্যুট, `0` Fail, `0` Error, `0` Skip)**।
- **Regression:** **শূন্য (কোনো Live TV Regression নেই)।**

---

## Task 2 — Database Count Reconciliation (Exact Row-ID প্রমাণ)

`FullAuditReconciliationTest.xml` ও `BundledGlobalCatalog.kt` থেকে প্রাপ্ত **১০০% প্রমাণিত** হিসাব:

```
Room DB মোট রেকর্ড           = 30,351 (dupIdGroups=0, dupUrls=0)
  ├─ URL সহ (roomWithUrl)    = 10,488 (Playable=10,429, Non-playable URL=59)
  └─ URL ছাড়া (blank URL)    = 19,863 (= 30,351 - 10,488)
```

### `19,875 → 19,829` (`46`টি) এবং `19,829 → 19,794` (`35`টি)-এর সম্পূর্ণ প্রমাণ
1. **Expansion TSV blank-URL রো:** **`19,875`** (মোট `19,942` = `19,875` blank + `67` with-URL)।
2. **মাইনাস `12`টি blank-URL রো যা Room DB-তে URL-সহ স্টার্টার রেকর্ডে সুপারসিড হয়েছে (`19,875 - 12 = 19,863`):**
   - নিচের **`11`টি BD Official YouTube Live (`ytLive`) ID** Expansion TSV-তে blank-URL হিসেবে থাকলেও Room DB-তে অফিসিয়াল YouTube URL-সহ সংরক্ষিত আছে:
     1. `iptv_ATNNews_bd`
     2. `iptv_Channel1News_bd`
     3. `iptv_Channel24_bd`
     4. `iptv_ChannelI_bd`
     5. `iptv_DeshTV_bd`
     6. `iptv_EkattorTV_bd`
     7. `iptv_IndependentTV_bd`
     8. `iptv_JamunaTV_bd`
     9. `iptv_News24_bd`
     10. `iptv_SomoyNewsTV_bd`
     11. `iptv_StarNews_bd`
   - বাকি `1`টি Room-DB URL-মার্জের পার্থক্য (`roomWithUrl = 10,488`, `tsvUrlIds = 10,469`, `extraVsTsv = 24`, `tsvMissingInRoom = 5`: `10,469 + 24 - 5 = 10,488`!)।
3. **মাইনাস `34`টি Room DB blank-URL রো যা `METADATA ONLY` নয়** (`AUDIT_BLANK_URL_NON_META`):
   - `27`টি → `PENDING VERIFICATION` (`pending_stream`, `youtubeChannelId` ম্যাপ করা)
   - `5`টি → `AUTHORIZATION REQUIRED` (`auth_required`: `iptv_BTVChattogram_bd`, `iptv_BTVNational_bd`, `iptv_BTVNews_bd`, `iptv_BTVWorld_bd`, `iptv_SangsadTV_bd` — আর `iptv_TSports_bd` Live TSV-তে URL-সহ আছে)
   - `1`টি → `GEO RESTRICTED` (`auth_required`)
   - `1`টি → `VOD / OFFLINE` (`pending_stream`, `youtubeChannelId` ম্যাপ করা)
4. **চূড়ান্ত Room DB `METADATA ONLY`:** `19,863 - 34 =` **`19,829`** (`12 + 34 = 46` একদম সঠিক!)
5. **`35`টির প্রকৃত অর্থ:** `19,794` সংখ্যাটি **শুধু Expansion TSV (`19,875 - 81` API ম্যাচ)** থেকে নেওয়া; Room DB-এর `46`টি মার্জ/রি-ক্লাসিফিকেশন এতে বাদ দেওয়া হয়নি। তাই:
   - `19,829 - 19,794 = (19,875 - 46) - (19,875 - 81) = 81 - 46 =` **`35`**।
   - অর্থাৎ এটি কোনো হারিয়ে যাওয়া `35`টি চ্যানেল নয়—দুটি ভিন্ন বেসলাইনের গাণিতিক পার্থক্য।

**Room DB `30,351` রেকর্ডের পূর্ণ যোগফল:**  
`713` (Verified) + `13` (Official YT) + `9,730` (Pending) + `19,829` (Metadata Only) + `36` (Broken) + `21` (Auth Req) + `4` (Geo) + `5` (VOD/Offline) = **`30,351`** ✅

---

## Task 3 — Safe Candidate Staging Summary

সব Candidate পূর্ণ তালিকা (`channel_id`, `country`, `category`, `source`, `referrer`/`user_agent`, `dmca_blocklisted`, `authorization_status`, `verification_status`) `reports/phase_b_candidates.json`-এ সংরক্ষিত। **একটিও DMCA/NSFW ব্লকলিস্টেড সোর্স Staging-এ নেই (`0`টি)।**

| Staging গ্রুপ | সংখ্যা | উৎস | অনুমোদনের অবস্থা | ভেরিফিকেশন স্ট্যাটাস |
|---|---:|---|---|---|
| **Pakistan URL Update** | **`9`** | `iptv-org` `streams.json` (`live.msnetworks.net`) | পাবলিক ডিরেক্টরি রিলে — ব্রডকাস্টার মালিকানা যাচাই বাকি | `Device Testing Pending` |
| **Pakistan নতুন Stream** | **`8`** | `iptv-org` `streams.json` (`live.msnetworks.net` HTTPS) | পাবলিক ডিরেক্টরি রিলে — ব্রডকাস্টার মালিকানা যাচাই বাকি | `Device Testing Pending` |
| **India নতুন Stream** | **`4`** | `iptv-org` `streams.json` (`45.251.32.131:8096` HTTP) | থার্ড-পার্টি HTTP রিলে — ব্রডকাস্টার মালিকানা যাচাই বাকি | `Device Testing Pending` |
| **Header Candidates** | **`660`** | `iptv-org` `streams.json` (`513` UA, `235` Referer) | `DMCA = 0`; নিরাপদ হেডার প্রপাগেশন | `MTV (IN)` `403→200` প্রমাণিত; বাকি `Device Testing Pending` |
| **Mirror Candidates** | **`2,504`** | `iptv-org` `streams.json` | `DMCA = 0`; কান্ট্রি-সেফ ম্যাচিং সক্রিয় | `Device Testing Pending` |
| **Closed (সতর্কতা)** | **`5`** | `iptv-org` `channels.json` | ডিলিট করা হবে না | রিভিউ বাকি |
| **DMCA/NSFW Excluded** | **`313`** | `iptv-org` `blocklist.json` (`309` DMCA, `4` NSFW) | **নিষিদ্ধ — স্থায়ীভাবে বাদ** | Excluded |

> **সততার নোট:** `live.msnetworks.net` এবং `45.251.32.131:8096` উভয়ই কমিউনিটি-তালিকাভুক্ত `iptv-org` পাবলিক রিলে—এগুলো সরাসরি ব্রডকাস্টারের অফিসিয়াল CDN হিসেবে নিশ্চিত নয়। তাই আপনার স্পষ্ট অনুমোদন ও ডিভাইস পরীক্ষার আগে Production DB-তে প্রয়োগ করা হচ্ছে না।

---

## Task 4 — বাস্তব Android ফোনে Debug APK পরীক্ষার নির্দেশনা (সহজ বাংলায়)

1. **APK ইনস্টল করা:**
   - প্রজেক্টের `app/build/outputs/apk/debug/app-debug.apk` (`38 MB`) ফাইলটি USB বা নিরাপদ ফাইল শেয়ারে Android ফোনে নিন।
   - ফোনে **Settings → Install unknown apps** থেকে আপনার File Manager-কে অনুমতি দিন এবং APK ইনস্টল করুন।
2. **চ্যানেল ওপেন করা:**
   - অ্যাপ খুলে লগইন করুন (গুগল/ইমেইল) এবং প্রথমে **Bangladesh → India → Pakistan → Kids TV → Sports TV** ক্রমে চ্যানেল ওপেন করুন।
3. **First Frame পরীক্ষা:**
   - চ্যানেল চাপার পর লোডিং স্পিনার সরে গিয়ে সত্যিকারের চলমান ভিডিও দেখা যাচ্ছে কি না লক্ষ্য করুন।
   - শুধু কালো স্ক্রিন বা অডিও থাকলে `Channel Name + সময় + Wi-Fi/Mobile Data` নোট করে রাখুন।
4. **Buffering ও Stream Error পরীক্ষা:**
   - Wi-Fi এবং Mobile Data—উভয় নেটওয়ার্কে ২–৩ মিনিট চালিয়ে দেখুন বাফারিং কতক্ষণ হয়।
   - কোনো ত্রুটি এলে বাংলা বার্তাটি (যেমন: *অঞ্চলগত সীমাবদ্ধতা*, *অনুমোদিত অ্যাক্সেস প্রয়োজন*, *সার্ভারে সাময়িক সমস্যা*) নোট করুন।
5. **Mirror Switch পরীক্ষা:**
   - প্রাইমারি লিংক না চললে বা টাইমআউট হলে স্বয়ংক্রিয়ভাবে বিকল্প মিররে সুইচ করে কি না এবং পুরোনো ফ্রোজেন ফ্রেম না দেখিয়ে নতুন লোডিং দেখায় কি না যাচাই করুন।
6. **Header-নির্ভর চ্যানেল পরীক্ষা:**
   - যেমন **India → MTV** বা **BD → Duronto TV** খুলে দেখুন `403` এলে হেডার লোড হয়ে রিট্রাইয়ে ভিডিও চালু হয় কি না।
7. **নিরাপদভাবে Log সংগ্রহের নিয়ম (গোপনীয় তথ্য ছাড়া):**
   - PC-তে USB Debugging চালু করে শুধু প্লেয়ার লগ দেখুন:  
     `adb logcat -s LivePlayer:V LivePlaybackService:V IptvOrgLiveApi:V`
   - **সতর্কতা:** কখনোই পুরো `logcat` বা কোনো **Password, OTP, Auth Token, Email বা `.env`/API Key** শেয়ার করবেন না। স্ক্রিনশট নেওয়ার আগে ব্যক্তিগত তথ্য ঢেকে রাখুন।

---

## Task 5 — চূড়ান্ত নিরাপত্তা যাচাই

- কোনো Channel Delete করা হয়নি ✅ (`30,351` রেকর্ড অক্ষত)
- কোনো পুরোনো Stream URL, Logo, Name, Country বা Category বদলানো হয়নি ✅
- কোনো Movie/Film/Cartoon/Anime/TV Series ফিচার যোগ করা হয়নি ✅
- কোনো DMCA/NSFW/Paid/DRM সোর্স যুক্ত করা হয়নি ✅
- সব Staging কাজ আলাদা `reports/` ফোল্ডারে সংরক্ষিত ✅
