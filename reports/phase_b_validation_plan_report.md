# Phase B Staged Candidate Validation & Real ExoPlayer Verification Plan Report

**তারিখ:** 2026-12-30  
**অবস্থা:** Read-Only Validation & Planning (কোনো Production ডাটাবেস বা মূল অ্যাপ পরিবর্তন করা হয়নি)

## নিরাপত্তা ও ডেটাবেস অখণ্ডতা নিশ্চয়তা
- **Production Room Database (`30,351` রেকর্ড):** ১০০% অপরিবর্তিত (`production_db_modified: false`)।
- **বিদ্যমান তথ্য:** নাম, লোগো, দেশ, ক্যাটাগরি এবং বর্তমান Stream URL-এর কোনোটিই পরিবর্তন করা হয়নি।
- **৩১৩টি DMCA/NSFW ব্লকলিস্ট (`309` DMCA + `4` NSFW):** কোনো Staging গ্রুপে (`9`, `8`, `4`, `660`, `2,504`) এর একটিও যুক্ত হয়নি (**Overlap = `0`**)। এগুলো স্থায়ীভাবে নিষিদ্ধ থাকবে।
- **শুধু HTTP 200 দিয়ে "Verified Working" নয়:** নিচের প্রতিটি Stream-এর ক্ষেত্রে **ExoPlayer বাস্তবে ভিডিও ফ্রেম রেন্ডার না করা পর্যন্ত** সেটিকে `VERIFIED WORKING` ঘোষণা করা হবে না।

---

## ১. PK-এর ৯টি URL Update, PK-এর ৮টি New Stream এবং IN-এর ৪টি New Stream — আলাদা যাচাই

### ক. Pakistan (PK) — ৯টি URL Update Candidate
- **মিল যাচাই:** ৯/৯টিই `30,351` ক্যাটালগে আছে (`country = PK` ১০০% সঠিক, DMCA/NSFW Overlap = `0`)।
- **টেকনিক্যাল পর্যবেক্ষণ:** পুরোনো ৯টিই ভেঙে যাওয়া বা টিকিট-নির্ভর Raw IP HTTP (`115.42.65.142:9981`, `124.109.47.101`, `103.86.135.164:9981?ticket=...`, `103.250.28.74:8000`)। নতুন ৯টিই **HTTPS HLS (`https://live.msnetworks.net/<slug>/master.m3u8`)** এবং কোনো Header/Referer ছাড়াই স্ট্যান্ডার্ড HLS।
- **সতর্কতা:** #৩ `iptv_AVTKhyber_pk` এর slug `avy-khyber` এবং #৮ `iptv_PublicNews_pk` এর slug `public-tv` — এগুলো ExoPlayer-এ প্লে করে সঠিক চ্যানেল সম্প্রচার হচ্ছে কি না অডিও/লোগোসহ যাচাই করতে হবে। `live.msnetworks.net` একটি পাবলিক কমিউনিটি রিলে; সরাসরি ব্রডকাস্টারের অফিসিয়াল CDN হিসেবে মালিকানা নিশ্চিত নয়।

| # | Channel ID | নাম | ক্যাটাগরি | Candidate URL (`HTTPS`) | উৎস ও অনুমতি | চূড়ান্ত শ্রেণিবিভাগ |
|---|---|---|---|---|---|---|
| 1 | `iptv_AajNews_pk` | Aaj News | News TV | `https://live.msnetworks.net/aaj-news/master.m3u8` | `iptv-org` পাবলিক রিলে (মালিকানা অনিশ্চিত) | নিরাপদে পরীক্ষাযোগ্য + ExoPlayer প্লেব্যাক প্রয়োজন + অনুমতি নিশ্চিত নয় |
| 2 | `iptv_aurLifeHD_pk` | aurLife HD | National TV | `https://live.msnetworks.net/aur-life/master.m3u8` | ঐ | ঐ |
| 3 | `iptv_AVTKhyber_pk` | AVT Khyber | Entertainment TV | `https://live.msnetworks.net/avy-khyber/master.m3u8` | ঐ (slug যাচাই প্রয়োজন) | ঐ |
| 4 | `iptv_HumNews_pk` | Hum News | News TV | `https://live.msnetworks.net/hum-news/master.m3u8` | ঐ | ঐ |
| 5 | `iptv_Kay2HD_pk` | Kay2 HD | National TV | `https://live.msnetworks.net/kay-2/master.m3u8` | ঐ | ঐ |
| 6 | `iptv_PTVNews_pk` | PTV News | News TV | `https://live.msnetworks.net/ptv-news/master.m3u8` | ঐ | ঐ |
| 7 | `iptv_PTVSports_pk` | PTV Sports | Sports TV | `https://live.msnetworks.net/ptv-sports/master.m3u8` | ঐ | ঐ |
| 8 | `iptv_PublicNews_pk` | Public News | News TV | `https://live.msnetworks.net/public-tv/master.m3u8` | ঐ (slug যাচাই প্রয়োজন) | ঐ |
| 9 | `iptv_SunoNewsHD_pk` | Suno News HD | News TV | `https://live.msnetworks.net/suno-news/master.m3u8` | ঐ | ঐ |

### খ. Pakistan (PK) — ৮টি New Stream Candidate (বর্তমানে Blank / Metadata Only)
- **মিল যাচাই:** ৮/৮টিই ক্যাটালগে `PK` দেশ হিসেবে রয়েছে, বর্তমানে Stream URL খালি (`''`), DMCA/NSFW Overlap = `0`।
- **নোট:** `iptv_InPlusPakistan_pk`-এর ক্যাটালগ ক্যাটাগরি `Movie TV` (এটি বিদ্যমান লিনিয়ার লাইভ টিভি চ্যানেল, কোনো VOD ফিচার নয়)। ৮টিই `https://live.msnetworks.net/.../master.m3u8` হওয়ায় টেকনিক্যালি নিরাপদ HTTPS, তবে ARY Digital, A Sports, Geo News, PTV Global বাণিজ্যিক/জাতীয় চ্যানেল হওয়ায় থার্ড-পার্টি রিলের ব্যবহারের অনুমতি নিশ্চিত নয়।

| # | Channel ID | নাম | ক্যাটাগরি | Candidate URL (`HTTPS`) | শ্রেণিবিভাগ |
|---|---|---|---|---|---|
| 1 | `iptv_ARYDigital_pk` | ARY Digital | Entertainment TV | `https://live.msnetworks.net/ary-digital/master.m3u8` | নিরাপদে পরীক্ষাযোগ্য + ExoPlayer প্রয়োজন + অনুমতি নিশ্চিত নয় |
| 2 | `iptv_ASports_pk` | A Sports | Sports TV | `https://live.msnetworks.net/a-sports/master.m3u8` | ঐ |
| 3 | `iptv_City42_pk` | City 42 | News TV | `https://live.msnetworks.net/city-42/master.m3u8` | ঐ |
| 4 | `iptv_ExpressNews_pk` | Express News | News TV | `https://live.msnetworks.net/express-news/master.m3u8` | ঐ |
| 5 | `iptv_GeoNews_pk` | Geo News | News TV | `https://live.msnetworks.net/geo-news/master.m3u8` | ঐ |
| 6 | `iptv_HumSitaray_pk` | Hum Sitaray | Entertainment TV | `https://live.msnetworks.net/hum-sitaray/master.m3u8` | ঐ |
| 7 | `iptv_InPlusPakistan_pk` | InPlus Pakistan | Movie TV | `https://live.msnetworks.net/in-plus/master.m3u8` | ঐ (লিনিয়ার লাইভ টিভি; অনুমতি যাচাই জরুরি) |
| 8 | `iptv_PTVGlobal_pk` | PTV Global | National TV | `https://live.msnetworks.net/ptv-global/master.m3u8` | ঐ |

### গ. India (IN) — ৪টি New Stream Candidate (উচ্চ ঝুঁকি)
- **মিল যাচাই:** ৪/৪টিই ক্যাটালগে `IN` দেশ হিসেবে রয়েছে (DMCA/NSFW Overlap = `0`)।
- **গুরুতর ঝুঁকি চিহ্নিত:** ৪টিই এনক্রিপশনবিহীন **Cleartext `http://`** এবং একটি **Raw IPv4 পোর্ট (`45.251.32.131:8096`)** থেকে আসছে। পাশাপাশি সবগুলোই আন্তর্জাতিক পে-টিভি নেটওয়ার্ক (Warner Bros. Discovery)—তাই এদের উৎস ও লাইসেন্স অনুমতি সম্পূর্ণ অনিশ্চিত।

| # | Channel ID | নাম | ক্যাটাগরি | Candidate URL (`HTTP Raw IP`) | শ্রেণিবিভাগ ও সুপারিশ |
|---|---|---|---|---|---|
| 1 | `iptv_AnimalPlanet_in` | Animal Planet | Documentary TV | `http://45.251.32.131:8096/ANIMAL_PLANET_HD/index.m3u8` | অনুমতি নিশ্চিত নয় + Cleartext IP — **বাদ দেওয়া / আটকে রাখা উচিত** |
| 2 | `iptv_DiscoveryKids_in` | Discovery Kids | Kids TV | `http://45.251.32.131:8096/DISCOVERY_KIDS/index.m3u8` | ঐ (**বাদ দেওয়া উচিত**) |
| 3 | `iptv_DiscoveryTurbo_in` | Discovery Turbo | Lifestyle TV | `http://45.251.32.131:8096/DISCOVERY_TURBO/index.m3u8` | ঐ (**বাদ দেওয়া উচিত**) |
| 4 | `iptv_InvestigationDiscovery_in` | Investigation Discovery | Documentary TV | `http://45.251.32.131:8096/INVESTIGATION_DISCOVERY_HD/index.m3u8` | ঐ (**বাদ দেওয়া উচিত**) |

---

## ২. বাস্তব ExoPlayer ভিডিও প্লেব্যাক যাচাই পরিকল্পনা (HTTP 200 ছাড়াই প্রকৃত পরীক্ষা)

অ্যাপের `RealPlaybackVerifier.kt` ও `LivePlayerScreen.kt` অনুযায়ী প্রতিটি Candidate-কে **৫ ধাপের গেট** পার হতে হবে:

1. **ধাপ ১ — URL ও নিরাপত্তা প্রি-চেক (`isSafeHttpUrl` + Blocklist + Header Sanitizer):**
   - `rtsp://`, `udp/rtp`, `.mp4`, DRM-পাথ, এবং localhost/private IP বাদ দেওয়া।
   - `313` DMCA/NSFW তালিকায় নেই তা নিশ্চিত করা; `Referer` থাকলে `http://`/`https://` ফরম্যাট ও CRLF মুক্ত কি না দেখা।
2. **ধাপ ২ — হোস্ট-সেফ হেডার ও ম্যানিফেস্ট প্রোব (Host Cap = ২টি সমান্তরাল, HTTP 429 বিরতিসহ):**
   - কেবল HTTPS `200`/`206` যথেষ্ট নয়; রেসপন্স বডি আসলেই `#EXTM3U` (HLS) বা `<MPD` (DASH) ম্যানিফেস্ট এবং ভেতরে লাইভ মিডিয়া সেগমেন্ট (`.ts`/`.m4s`/`.aac`) আছে কি না যাচাই করা।
   - `403`/`401` এলে কেবল তখনই স্যানিটাইজড `Referer`/`User-Agent` যুক্ত করে একবার রিট্রাই করা; `451`/Geo-block চিহ্নিত হলে `GEO RESTRICTED` রাখা।
3. **ধাপ ৩ — আসল Android ফোনে ExoPlayer প্লেব্যাক গেট (`RealPlaybackVerifier`):**
   - `Player.STATE_READY` এবং `onIsPlayingChanged(true)` নিশ্চিত করা।
   - **কালো স্ক্রিন ও অডিও-অনলি আটকাতে:** `Tracks` callback-এ `videoTrackDetected == true` ও `audioTrackDetected == true` যাচাই, এবং **`onRenderedFirstFrame()`** + **`videoWidth > 0 && videoHeight > 0`** বাধ্যতামূলক।
   - H.264/HEVC ও AAC/AC-3 ডিকোডার ফেল করলে (`DECODER_ERROR` / `UNSUPPORTED_FORMAT`) তা `BROKEN` বা `UNSUPPORTED` হিসেবে চিহ্নিত করা।
4. **ধাপ ৪ — ১৫–৩০ সেকেন্ড স্থায়িত্ব ও নেটওয়ার্ক পরীক্ষা:**
   - Wi-Fi এবং Mobile Data উভয় নেটওয়ার্কে অন্তত ১৫–৩০ সেকেন্ড চালিয়ে দেখা স্টল/বাফারিং (`timeout 9.5s–13.5s`), অডিও-ভিডিও সিঙ্ক, ও চ্যানেল আইডেন্টিটি (স্ক্রিনে দেখানো লোগো ক্যাটালগের নামের সাথে মেলে কি না) যাচাই করা।
5. **ধাপ ৫ — স্ট্যাটাস নির্ধারণ নীতি:**
   - কেবল **১–৪ ধাপ সফল হলেই** প্রোডাকশন স্টেট-এ `VERIFIED WORKING` হবে। বাকি সব `PENDING VERIFICATION` বা নির্দিষ্ট এরর (`GEO RESTRICTED`, `AUTHORIZATION REQUIRED`, `BROKEN / UNAVAILABLE`) হিসেবে থাকবে।

---

## ৩. ৬৬০টি Header Candidate আলাদাভাবে যাচাই

- **মোট:** `660`টি ইউনিক চ্যানেল (`BD = 1`, `PK = 1`, `IN = 101`, অন্যান্য `557`; Kids/Cartoon = `39`, Sports = `30`, News = `87`)।
- **অখণ্ডতা:** ডুপ্লিকেট `channel_id` = `0`, ভুল দেশ = `0`, ভুল ক্যাটাগরি = `0`, DMCA/NSFW Overlap = `0`, CRLF (`\r`/`\n`) ইনজেকশন = `0`।
- **বাংলাদেশ, পাকিস্তান ও ভারত:**
  - `BD (1)`: `iptv_DurontoTV_bd` (**Duronto TV**, Kids TV) — `https://box.bbaria.net/DurontoTV/index.m3u8` (UA প্রয়োজন; তবে স্ট্রিংয়ে সেমিকোলন বাদ পড়া ফরম্যাট `Windows NT 10.0 Win64 x64` রয়েছে)।
  - `PK (1)`: `iptv_ARYMusik_pk` (**ARY Musik**, Music TV) — `https://arymusik.aryzap.com/.../main.m3u8` (`Referer: https://live.arydigital.tv/` — এটি অফিসিয়াল `arydigital.tv` ডোমেইন Referer!)।
  - `IN (101)`: প্রধানত National (`49`), News (`18`), Movie (`14`), Music (`10`)। (Kids/Sports = `0`)।
- **শনাক্তকৃত সমস্যা:**
  1. **৪টি ত্রুটিপূর্ণ Referer (অবিলম্বে বাদ/সংশোধনযোগ্য):**
     - `iptv_Gen_py` (`PY`): `https%3A//gentv.desdepylabs.com/External/gentv` (URL-encoded `https%3A`)
     - `iptv_SalamTV_id` (`ID`): `salamtelevisi.com` (`https://` স্কিম নেই)
     - `iptv_SelaparangTV_id` (`ID`): `selaparangtv.net` (`https://` স্কিম নেই)
     - `iptv_SriwijayaTV_id` (`ID`): `sriwijayatv.tv` (`https://` স্কিম নেই)
  2. **১০টি এনক্রিপশনহীন নয় এমন কিন্তু ত্রুটিপূর্ণ User-Agent (যেমন `Windows NT 10.0 Win64 x64`, `Safari/537.3` কাটা স্ট্রিং, বা শুধু `'Chrome'`)** — `47`টি HTTP ও `3`টি অতিরিক্তসহ মোট `50`টি UA স্ট্রিং পরিষ্কার/যাচাই করা দরকার (`10`টি HTTPS-এ পড়েছে)।
  3. **১৭০টি Cleartext `http://` URL** (যার মধ্যে **`156`টি Raw IP** ও `8`টিতে HTTP-র ভেতর `Referer` পাঠানো হয়) — এগুলোর উৎস/মালিকানা নিশ্চিত নয়।

---

## ৪. ২,৫০৪টি Mirror Candidate আলাদাভাবে যাচাই (ভুল দেশ / ভুল চ্যানেল সুরক্ষা)

- **মোট:** `2,504`টি চ্যানেল, মোট **`5,762`টি** বিকল্প Mirror URL (`BD = 6`, `PK = 15`, `IN = 449` [`1,166` মিরর]; Kids/Cartoon = `119`, Sports = `108`, News = `408`)।
- **ভুল দেশ ও ভুল চ্যানেল সুরক্ষা অডিট ফলাফল:**
  - ক্যাটালগের বিপরীতে দেশ অমিল (**Wrong Country**): **`0`টি** ✅
  - ডুপ্লিকেট বা প্রাইমারি URL-এর হুবহু কপি: **`0`টি** ✅
  - একাধিক ভিন্ন `channel_id`-তে একই Mirror URL শেয়ার (**Cross-Channel Mirror Leak**): **`0`টি** ✅
  - ৩১৩টি DMCA/NSFW ব্লকলিস্টের ID বা হোস্ট Overlap: **`0`টি** ✅
- **সর্তকতা ও বাদ দেওয়ার মতো টেকনিক্যাল ত্রুটি (মোট `17`টি চ্যানেল প্রভাবিত, `18`টি URL ফ্ল্যাগড):**
  - **অবশ্যই বাদ দিতে হবে (`Reject`, `3`টি URL / `1`টি চ্যানেলের সব মিরর বাতিল):**
    1. `iptv_TVPSport_pl` (`PL`): `rtsp://213.189.46.75/wmt-14963-1.sdp` — অসমর্থিত `rtsp://` প্রোটোকল (`isSafeHttpUrl` ব্লক করে)।
    2. `iptv_Canal12Web_ar` (`AR`, **সব মিরর বাতিল**): `https://nd106.republicaservers.com:4433/c7827.mp4` — সরাসরি `.mp4` VOD ফাইল, লাইভ স্ট্রিম নয়।
    3. `iptv_Eurosport1_fr` (`FR`): `https://vavoo.alwaysdata.net/resolver.php?url=https%3A%2F%2Fvavoo.to%2F...` — অননুমোদিত তৃতীয়-পক্ষ রিজলভার প্রক্সি।
  - **উচ্চ ঝুঁকি / DRM বা টেস্ট টোকেন — বাদ/আলাদা রাখুন (`14`টি URL):**
    - `11`টি DRM-চিহ্নিত URL (`iptv_QTV1/3/4/6_cn`, `iptv_JayaTV_lk`, `iptv_VerbumTV_lk`, `iptv_VTV1/4/7/8/9_vn`) — লাইসেন্স কী ছাড়া ExoPlayer চালাতে পারে না।
    - `3`টি `?token=test` Raw IP URL (`iptv_9XTashan_in`, `iptv_Dangal2_in`, `iptv_FuboSportsNetwork_us` on `107.167.16.138`)।
  - **অতিরিক্ত পর্যবেক্ষণযোগ্য ত্রুটি (`19`টি বিশেষ প্রোটোকল/র‍্যাপার):** `13`টি UDP/RTP মাল্টিকাস্ট প্রক্সি (`/udp/` বা `/rtp/`), `2`টি `.flv`, `4`টি `rundle.tv/proxy5.php` (হবে না/অননুমোদিত প্রক্সি) এবং `4`টি RAI `.htm` রিলে। পাশাপাশি `121`টি `.mpd` (DASH) মিরর ও `34`টি `hdnts=` টোকেনযুক্ত URL-এ ExoPlayer ও জিও-ব্লক পরীক্ষা প্রয়োজন।
  - **Cleartext `http://` মিরর:** `1,367`টি (যার `1,084`টি Raw IP)। এগুলোর উৎস নিশ্চিত নয়।

---

## ৫. ৪ শ্রেণির চূড়ান্ত সামারি ম্যাট্রিক্স (সব Candidate-এর জন্য)

| Staging গ্রুপ | মোট আইটেম | ১. নিরাপদে পরীক্ষাযোগ্য (HTTPS + বৈধ গঠন) | ২. বাস্তবে ExoPlayer চালিয়ে দেখা প্রয়োজন | ৩. উৎস / ব্যবহারের অনুমতি নিশ্চিত নয় | ৪. বাদ দেওয়া উচিত (Reject / Hold) |
|---|---:|---:|---:|---:|---:|
| **PK URL Update** | `9` | `9` (HTTPS `msnetworks`) | `9` (বিশেষত `avy-khyber`, `public-tv`) | `9` (কমিউনিটি রিলে; অফিসিয়াল CDN নয়) | `0` (কেবল অনুমতি নিশ্চিত হলে ব্যবহারযোগ্য) |
| **PK New Stream** | `8` | `8` (HTTPS `msnetworks`) | `8` (ফ্রেম+অডিও+ব্র্যান্ড ম্যাচ) | `8` (ARY/Geo/ASports/PTV — তৃতীয়-পক্ষ রিলে) | `0` (মালিকানা যাচাই ছাড়া লাইভ নয়) |
| **IN New Stream** | `4` | `0` (সব Raw IP `http://:8096`) | `4` (টেস্ট করলে শুধু বিচ্ছিন্ন ল্যাবে) | `4` (Discovery Pay-TV; উচ্চ ঝুঁকি) | **`4`** (Cleartext Raw IP + কপিরাইট ঝুঁকি — **বাদ/হোল্ড**) |
| **Header Candidates** | `660` | `476` (ক্লিন HTTPS; `BD=1`, `PK=1`, `IN=96`সহ) | `486` (`476` + `10` UA পরিষ্কার সাপেক্ষে) | `170` (`156` HTTP Raw IP + `14` HTTP) + বেশিরভাগ কমিউনিটি উৎস | **`4`** ত্রুটিপূর্ণ Referer (`Gen_py`, `SalamTV`, `SelaparangTV`, `SriwijayaTV`) + `10`টি ভাঙা UA আগে ঠিক করা দরকার |
| **Mirror Candidates (চ্যানেল / URL)** | `2,504` চ্যানেল (`5,762` URL) | `1,911` চ্যানেল (`4,378` HTTPS URL) | `1,911+` চ্যানেল (DASH `.mpd`, `hdnts=` ও `BD 6`/`PK 15`/`IN 449`) | `582` চ্যানেল (কেবল `http://`/Raw IP) ও তৃতীয়-পক্ষ `5,762`টিই রিভিউযোগ্য | **`1` চ্যানেল সম্পূর্ণ বাতিল** (`Canal12Web_ar`), **`10` চ্যানেল শুধু DRM/হাই-রিস্ক**, মোট **`17` ফ্ল্যাগড + `4` `rundle.tv` + `13` UDP/RTP + `2` `.flv`** মিরর URL বাদ দেওয়ার যোগ্য |
| **Closed Channels** | `5` | — | রিভিউ বাকি (`closed_date` অনুযায়ী) | ডিলিট করা হবে না | আপাতত অক্ষত |
| **DMCA / NSFW Blocklist** | `313` | `0` | `0` (নিষিদ্ধ) | নিষিদ্ধ (`309` DMCA, `4` NSFW) | **`313` সম্পূর্ণ স্থায়ীভাবে বাদ** ✅ |
