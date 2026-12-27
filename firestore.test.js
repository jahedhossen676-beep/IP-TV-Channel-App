const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "jahedhossen676@gmail.com";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("channels").where("status", "in", ["active", "pending_stream"]).get());
  await assertFails(unauthDb.collection("countries").where("status", "==", "active").get());
  await assertFails(unauthDb.collection("categories").where("status", "==", "active").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("channels").doc("ch_1").set({
      name: "Test",
      logoUrl: "",
      countryCode: "BD",
      countryName: "Bangladesh",
      countryFlag: "🇧🇩",
      category: "News TV",
      language: "Bengali",
      networkType: "Private",
      streamUrl: "https://example.com/live.m3u8",
      streamFormat: "HLS",
      status: "active",
      healthStatus: "healthy",
      healthError: "",
      source: "manual",
      featured: false,
      popular: false,
      trending: false,
      viewCount: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Admin bootstrap, email spoofing protection, and active vs pending_stream validation", async () => {
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();

  const now = new Date(Date.now() - 2000);
  const channelPayload = {
    name: "Channel 24",
    logoUrl: "",
    countryCode: "BD",
    countryName: "Bangladesh",
    countryFlag: "🇧🇩",
    category: "News TV",
    language: "Bengali",
    networkType: "Private",
    streamUrl: "https://example.com/ch24.m3u8",
    streamFormat: "HLS",
    status: "active",
    healthStatus: "healthy",
    healthError: "",
    source: "manual",
    featured: true,
    popular: true,
    trending: false,
    viewCount: 0,
    createdAt: now,
    updatedAt: now,
  };

  // Unverified admin email must be rejected
  await assertFails(spoofedAdminDb.collection("channels").doc("ch_bd_1").set(channelPayload));

  // Verified bootstrapped admin succeeds
  const realAdminDb = adminContext().firestore();
  await assertSucceeds(realAdminDb.collection("channels").doc("ch_bd_1").set(channelPayload));

  // Active channel WITHOUT streamUrl must be rejected (no fake active streams!)
  await assertFails(
    realAdminDb.collection("channels").doc("ch_fake_active").set({
      ...channelPayload,
      name: "No Stream Channel",
      streamUrl: "",
      status: "active",
    })
  );

  // Pending-stream channel WITHOUT streamUrl succeeds cleanly
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_pending_bd").set({
      ...channelPayload,
      name: "BTV Directory",
      description: "Official public broadcaster metadata entry",
      nameLower: "btv directory",
      duplicateKey: "bd__btv_directory__",
      streamVerified: false,
      streamUrl: "",
      status: "pending_stream",
      healthStatus: "unknown",
    })
  );

  // streamVerified: true on pending_stream (or empty URL) MUST be rejected
  await assertFails(
    realAdminDb.collection("channels").doc("ch_spoof_verified").set({
      ...channelPayload,
      name: "Fake Verified",
      streamUrl: "",
      status: "pending_stream",
      streamVerified: true,
    })
  );

  // streamVerified: true on active HTTP stream succeeds with description & index fields
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_verified_drama").set({
      ...channelPayload,
      name: "Global Drama HD",
      category: "Drama TV",
      description: "24/7 drama series and cultural programming.",
      nameLower: "global drama hd",
      duplicateKey: "bd__global_drama_hd__example.com_drama.m3u8",
      streamUrl: "https://example.com/drama.m3u8",
      status: "active",
      streamVerified: true,
    })
  );

  // Oversized description (> 600 chars) MUST be rejected
  await assertFails(
    realAdminDb.collection("channels").doc("ch_long_desc").set({
      ...channelPayload,
      name: "Too Long Desc",
      description: "x".repeat(605),
    })
  );

  // auth_required and http_403/http_404 statuses with streamVerified: false succeed
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_auth_req").set({
      ...channelPayload,
      name: "Restricted Geo Channel",
      streamUrl: "http://edge01.cdn.omxx.net/live/test/index.m3u8",
      status: "auth_required",
      healthStatus: "http_403",
      healthError: "HTTP 403 Forbidden",
      streamVerified: false,
    })
  );
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_http_404").set({
      ...channelPayload,
      name: "Offline Stream Channel",
      streamUrl: "https://example.com/offline.m3u8",
      status: "broken",
      healthStatus: "http_404",
      healthError: "HTTP 404 Not Found",
      streamVerified: false,
    })
  );

  // streamVerified: true on auth_required MUST be rejected
  await assertFails(
    realAdminDb.collection("channels").doc("ch_auth_req_spoof").set({
      ...channelPayload,
      name: "Spoofed Auth Channel",
      streamUrl: "http://edge01.cdn.omxx.net/live/test/index.m3u8",
      status: "auth_required",
      healthStatus: "auth_required",
      streamVerified: true,
    })
  );

  // invalid_url status with streamVerified: false succeeds
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_invalid_url").set({
      ...channelPayload,
      name: "Malformed URL Channel",
      streamUrl: "",
      status: "invalid_url",
      healthStatus: "invalid_url",
      healthError: "Invalid or non-HTTP stream URL",
      streamVerified: false,
    })
  );

  // streamVerified: true on invalid_url MUST be rejected
  await assertFails(
    realAdminDb.collection("channels").doc("ch_invalid_url_spoof").set({
      ...channelPayload,
      name: "Spoofed Invalid URL Channel",
      streamUrl: "https://example.com/live.m3u8",
      status: "invalid_url",
      healthStatus: "invalid_url",
      streamVerified: true,
    })
  );

  // YouTube Live official embed channel with YOUTUBE format & YouTube IDs succeeds
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_yt_live_bd").set({
      ...channelPayload,
      name: "Somoy News TV",
      streamUrl: "https://www.youtube.com/watch?v=Gd66yq0Qy8Q",
      streamFormat: "YOUTUBE",
      playbackMethod: "YOUTUBE_EMBED",
      youtubeChannelId: "UCxHoBXkY88Tb8z1Ssj6CWsQ",
      youtubeVideoId: "Gd66yq0Qy8Q",
      status: "active",
      healthStatus: "healthy",
      isPermanentError: false,
      streamVerified: true,
    })
  );
});

test("Channels: public whereIn(active, pending_stream, broken, auth_required) succeeds; invalid_url/disabled hidden from non-admin", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = new Date(Date.now() - 5000);
    const base = {
      logoUrl: "",
      countryCode: "DE",
      countryName: "Germany",
      countryFlag: "🇩🇪",
      category: "News TV",
      language: "English",
      networkType: "Public",
      streamFormat: "HLS",
      healthStatus: "unknown",
      healthError: "",
      source: "manual",
      featured: false,
      popular: false,
      trending: false,
      viewCount: 10,
      createdAt: now,
      updatedAt: now,
    };

    await db.collection("channels").doc("ch_active").set({
      ...base,
      name: "DW English",
      streamUrl: "https://dwamdstream102.akamaized.net/hls/live/2015525/dwstream102/index.m3u8",
      status: "active",
      healthStatus: "healthy",
    });
    await db.collection("channels").doc("ch_pending").set({
      ...base,
      name: "Pending Info TV",
      streamUrl: "",
      status: "pending_stream",
    });
    await db.collection("channels").doc("ch_broken").set({
      ...base,
      name: "Broken TV",
      streamUrl: "https://example.com/offline.m3u8",
      status: "broken",
      healthStatus: "http_404",
      healthError: "HTTP 404",
    });
    await db.collection("channels").doc("ch_invalid").set({
      ...base,
      name: "Invalid URL TV",
      streamUrl: "",
      status: "invalid_url",
      healthStatus: "invalid_url",
      healthError: "Non-HLS HTML response",
    });
    await db.collection("channels").doc("ch_disabled").set({
      ...base,
      name: "Disabled TV",
      streamUrl: "",
      status: "disabled",
      healthStatus: "unknown",
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  // Filtered query for active, pending_stream, broken, and auth_required succeeds
  await assertSucceeds(
    aliceDb.collection("channels").where("status", "in", ["active", "pending_stream", "broken", "auth_required"]).get()
  );
  // Unfiltered list query fails because invalid_url/disabled channels exist and non-admin cannot read them
  await assertFails(aliceDb.collection("channels").get());
  // Direct get of broken status succeeds for transparent UI reporting; invalid_url and disabled fail for non-admin
  await assertSucceeds(aliceDb.collection("channels").doc("ch_broken").get());
  await assertFails(aliceDb.collection("channels").doc("ch_invalid").get());
  await assertFails(aliceDb.collection("channels").doc("ch_disabled").get());

  // Non-admin cannot modify channel metadata, only increment viewCount by +1 on active channel
  await assertFails(
    aliceDb.collection("channels").doc("ch_active").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("channels").doc("ch_active").update({
      viewCount: 11,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin can list all channels including broken and mark them active or disabled
  const realAdminDb = adminContext().firestore();
  await assertSucceeds(realAdminDb.collection("channels").get());
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_broken").update({
      status: "active",
      healthStatus: "healthy",
      healthError: "",
      lastCheckedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Countries & Categories: active query succeeds for users, writes restricted to admins", async () => {
  const realAdminDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    realAdminDb.collection("countries").doc("BD").set({
      code: "BD",
      name: "Bangladesh",
      nativeName: "বাংলাদেশ",
      flagEmoji: "🇧🇩",
      region: "South Asia",
      popular: true,
      specialSection: true,
      status: "active",
      displayOrder: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    realAdminDb.collection("categories").doc("national_tv").set({
      name: "National TV",
      bengaliName: "জাতীয় টিভি",
      iconKey: "national",
      accentHex: "#1E88FF",
      status: "active",
      displayOrder: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("countries").where("status", "==", "active").get());
  await assertSucceeds(aliceDb.collection("categories").where("status", "==", "active").get());

  await assertFails(
    aliceDb.collection("countries").doc("XX").set({
      code: "XX",
      name: "Fake",
      nativeName: "",
      flagEmoji: "🏳️",
      region: "Other",
      popular: false,
      specialSection: false,
      status: "active",
      displayOrder: 99,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Users PII isolation, role escalation prevention, favorites & watch history", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 4000);

  // Self-assigning admin role must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      photoUrl: "",
      preferredLanguage: "en",
      darkMode: true,
      role: "admin",
      status: "active",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid user profile creation succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      photoUrl: "",
      preferredLanguage: "en",
      darkMode: true,
      role: "user",
      status: "active",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read or list Alice's PII profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Alice cannot escalate her own role via update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice can update her own preferences
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "bn",
      darkMode: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Favorites subcollection
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("ch_1").set({
      channelId: "ch_1",
      channelName: "Al Jazeera",
      logoUrl: "",
      countryCode: "QA",
      countryName: "Qatar",
      category: "News TV",
      language: "English",
      streamUrl: "https://live-hls-web-aje.getaj.net/AJE/index.m3u8",
      streamFormat: "HLS",
      createdAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").get());

  // Watch history subcollection
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchHistory").doc("ch_1").set({
      channelId: "ch_1",
      channelName: "Al Jazeera",
      logoUrl: "",
      countryCode: "QA",
      countryName: "Qatar",
      category: "News TV",
      language: "English",
      streamUrl: "https://live-hls-web-aje.getaj.net/AJE/index.m3u8",
      streamFormat: "HLS",
      watchCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchHistory").doc("ch_1").update({
      watchCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchHistory").get());
});

test("Activity logs: append-only, anti-spoofing, admin-only read & delete", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const realAdminDb = adminContext().firestore();
  const now = new Date(Date.now() - 1500);

  const aliceWatchLog = {
    userId: ALICE_UID,
    userEmail: "alice@example.com",
    userName: "Alice",
    userRole: "user",
    actionType: "WATCH_CHANNEL",
    targetName: "DW English",
    details: "Started live stream (DE • News TV)",
    createdAt: now,
  };

  // Unauthenticated cannot write or read
  await assertFails(unauthDb.collection("activityLogs").doc("log_unauth").set(aliceWatchLog));
  await assertFails(unauthDb.collection("activityLogs").get());

  // Regular user can append their own activity log
  await assertSucceeds(aliceDb.collection("activityLogs").doc("log_alice_1").set(aliceWatchLog));

  // Regular user CANNOT spoof another user's email, UID, admin role, or ADMIN_* action
  await assertFails(
    aliceDb.collection("activityLogs").doc("log_spoof_email").set({
      ...aliceWatchLog,
      userEmail: "victim@example.com",
    })
  );
  await assertFails(
    aliceDb.collection("activityLogs").doc("log_spoof_uid").set({
      ...aliceWatchLog,
      userId: BOB_UID,
    })
  );
  await assertFails(
    aliceDb.collection("activityLogs").doc("log_spoof_role").set({
      ...aliceWatchLog,
      userRole: "admin",
    })
  );
  await assertFails(
    aliceDb.collection("activityLogs").doc("log_spoof_action").set({
      ...aliceWatchLog,
      actionType: "ADMIN_CHANNEL_DELETE",
    })
  );
  await assertFails(
    aliceDb.collection("activityLogs").doc("log_future_ts").set({
      ...aliceWatchLog,
      createdAt: new Date(Date.now() + 60000),
    })
  );

  // Regular users cannot read, list, update, or delete activity logs
  await assertFails(aliceDb.collection("activityLogs").doc("log_alice_1").get());
  await assertFails(aliceDb.collection("activityLogs").get());
  await assertFails(bobDb.collection("activityLogs").get());
  await assertFails(
    aliceDb.collection("activityLogs").doc("log_alice_1").update({ details: "tampered" })
  );
  await assertFails(aliceDb.collection("activityLogs").doc("log_alice_1").delete());

  // Admin can log ADMIN_* actions, read/list all logs, cannot update (immutable), and can delete
  await assertSucceeds(
    realAdminDb.collection("activityLogs").doc("log_admin_1").set({
      userId: ADMIN_UID,
      userEmail: ADMIN_EMAIL,
      userName: "Admin",
      userRole: "admin",
      actionType: "ADMIN_SYNC",
      targetName: "BD",
      details: "Synced Bangladesh directory",
      createdAt: now,
    })
  );
  await assertSucceeds(
    realAdminDb.collection("activityLogs").orderBy("createdAt", "desc").limit(200).get()
  );
  await assertSucceeds(realAdminDb.collection("activityLogs").doc("log_alice_1").get());
  await assertFails(
    realAdminDb.collection("activityLogs").doc("log_alice_1").update({ details: "edited" })
  );
  await assertSucceeds(realAdminDb.collection("activityLogs").doc("log_alice_1").delete());
});

test("appConfig/update allows admin publish with valid SHA-256 and blocks tampering or non-admin writes", async () => {
  const realAdminDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);
  const validSha = "1fdb7fdf5a5dd12a284ea93b2fe0a19efe394026433e42a328eae810008d293a";

  const validUpdatePayload = {
    latestVersionCode: 2,
    latestVersionName: "1.1",
    updateTitle: "Global Mega Update",
    releaseNotes: "Security & playback improvements",
    updateUrl: "https://example.com/releases/live_tv_files.apk",
    forceUpdate: false,
    sha256: validSha,
    fileSize: 31960645,
    minSupportedVersion: 1,
    publishedAt: Date.now() - 2000,
    updatedAt: now,
  };

  // Admin can publish update with SHA-256 and metadata fields
  await assertSucceeds(realAdminDb.collection("appConfig").doc("update").set(validUpdatePayload));

  // Public / authenticated can read update metadata but cannot list
  await assertSucceeds(unauthDb.collection("appConfig").doc("update").get());
  await assertSucceeds(aliceDb.collection("appConfig").doc("update").get());
  await assertFails(aliceDb.collection("appConfig").get());

  // Non-admin cannot write or delete update metadata
  await assertFails(aliceDb.collection("appConfig").doc("update").set(validUpdatePayload));
  await assertFails(aliceDb.collection("appConfig").doc("update").delete());

  // Invalid HTTP URL or invalid non-hex SHA-256 must be rejected even for admin
  await assertFails(
    realAdminDb.collection("appConfig").doc("update").set({
      ...validUpdatePayload,
      updateUrl: "http://example.com/live_tv_files.apk",
    })
  );
  await assertFails(
    realAdminDb.collection("appConfig").doc("update").set({
      ...validUpdatePayload,
      sha256: "zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz",
    })
  );
  await assertFails(
    realAdminDb.collection("appConfig").doc("update").set({
      ...validUpdatePayload,
      sha256: "abc123",
    })
  );

  // Admin can delete update config
  await assertSucceeds(realAdminDb.collection("appConfig").doc("update").delete());
});

test("channels accept optional accessType and playbackType fields", async () => {
  const realAdminDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_access_meta_1").set({
      name: "Sports FTA",
      logoUrl: "",
      countryCode: "GB",
      countryName: "United Kingdom",
      countryFlag: "🇬🇧",
      category: "Sports TV",
      language: "English",
      networkType: "Public",
      streamUrl: "https://example.com/sports.m3u8",
      streamFormat: "HLS",
      status: "active",
      healthStatus: "healthy",
      healthError: "",
      source: "manual",
      accessType: "Free",
      playbackType: "Live Stream",
      featured: false,
      popular: false,
      trending: false,
      viewCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("channels accept metadata_only, region_restricted, and vod_offline healthStatus with streamVerified false", async () => {
  const realAdminDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);
  const base = {
    name: "Global Directory TV",
    logoUrl: "",
    countryCode: "IN",
    countryName: "India",
    countryFlag: "🇮🇳",
    category: "News TV",
    language: "Hindi",
    networkType: "Public",
    streamUrl: "",
    streamFormat: "HLS",
    status: "pending_stream",
    healthError: "",
    source: "iptv_org",
    featured: false,
    popular: false,
    trending: false,
    viewCount: 0,
    streamVerified: false,
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(realAdminDb.collection("channels").doc("ch_meta_only").set({ ...base, healthStatus: "metadata_only" }));
  await assertSucceeds(realAdminDb.collection("channels").doc("ch_geo_block").set({ ...base, healthStatus: "region_restricted" }));
  await assertSucceeds(realAdminDb.collection("channels").doc("ch_vod_off").set({ ...base, healthStatus: "vod_offline" }));
});

test("channels allow real playback verification updates with lastCheckedMs, lastSuccessfulPlaybackMs, embed_disabled, unsupported_format, and decoder_error", async () => {
  const realAdminDb = adminContext().firestore();
  const nowMs = Date.now() - 2000;
  const now = new Date(nowMs);
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_real_pb_1").set({
      name: "Live News HD",
      logoUrl: "",
      countryCode: "BD",
      countryName: "Bangladesh",
      countryFlag: "🇧🇩",
      category: "News TV",
      language: "Bengali",
      networkType: "Public",
      streamUrl: "https://example.com/live.m3u8",
      streamFormat: "HLS",
      status: "pending_stream",
      healthStatus: "unknown",
      healthError: "",
      source: "manual",
      featured: false,
      popular: false,
      trending: false,
      viewCount: 0,
      streamVerified: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin real playback verification passes
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_real_pb_1").update({
      status: "active",
      healthStatus: "healthy",
      healthError: "",
      isPermanentError: false,
      streamVerified: true,
      lastCheckedAt: now,
      lastCheckedMs: nowMs,
      lastSuccessfulPlaybackMs: nowMs,
      updatedAt: now,
    })
  );

  // Detailed playback error statuses persist cleanly with streamVerified: false
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_real_pb_1").update({
      status: "broken",
      healthStatus: "unsupported_format",
      healthError: "Unsupported Stream Format",
      isPermanentError: true,
      streamVerified: false,
      lastCheckedAt: now,
      lastCheckedMs: nowMs,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_real_pb_1").update({
      status: "broken",
      healthStatus: "decoder_error",
      healthError: "Hardware Decoder Error",
      isPermanentError: true,
      streamVerified: false,
      lastCheckedAt: now,
      lastCheckedMs: nowMs,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    realAdminDb.collection("channels").doc("ch_real_pb_1").update({
      status: "auth_required",
      healthStatus: "embed_disabled",
      healthError: "Embed restricted (152)",
      isPermanentError: true,
      streamVerified: false,
      lastCheckedAt: now,
      lastCheckedMs: nowMs,
      updatedAt: now,
    })
  );
});

test("mediaItems, seasons & episodes: admin-only writes, URL validation, archived hidden from users", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const realAdminDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);

  const moviePayload = {
    contentId: "movie_alpha",
    originalTitle: "Alpha Feature",
    displayTitle: "Alpha Feature",
    titleLower: "alpha feature",
    contentType: "movie",
    mediaForm: "standalone",
    subCategory: "",
    country: "Bangladesh",
    language: "Bengali",
    releaseYear: 2025,
    genre: "Drama",
    durationMinutes: 112,
    posterUrl: "https://example.com/poster.jpg",
    backdropUrl: "https://example.com/backdrop.jpg",
    description: "Authorized movie entry.",
    cast: ["Actor A", "Actor B"],
    director: "Director X",
    seasonsCount: 0,
    episodesCount: 0,
    availabilityStatus: "available",
    reviewStatus: "approved",
    archived: false,
    duplicateKey: "movie__alpha_feature__2025",
    authorizedPlaybackSource: "https://example.com/movies/alpha.mp4",
    metadataSource: "admin_curated",
    featured: true,
    popular: true,
    trending: false,
    viewCount: 0,
    createdAt: now,
    updatedAt: now,
  };

  // Non-admin & unauth cannot create mediaItems
  await assertFails(unauthDb.collection("mediaItems").doc("movie_alpha").set(moviePayload));
  await assertFails(aliceDb.collection("mediaItems").doc("movie_alpha").set(moviePayload));

  // Admin creating standalone available movie WITHOUT playback URL MUST fail
  await assertFails(
    realAdminDb.collection("mediaItems").doc("movie_bad").set({
      ...moviePayload,
      contentId: "movie_bad",
      authorizedPlaybackSource: "",
      availabilityStatus: "available",
    })
  );

  // Admin creating standalone movie with non-HTTP URL MUST fail
  await assertFails(
    realAdminDb.collection("mediaItems").doc("movie_bad_scheme").set({
      ...moviePayload,
      contentId: "movie_bad_scheme",
      authorizedPlaybackSource: "javascript:alert(1)",
      availabilityStatus: "available",
    })
  );

  // Admin creates valid available movie & archived movie
  await assertSucceeds(realAdminDb.collection("mediaItems").doc("movie_alpha").set(moviePayload));
  await assertSucceeds(
    realAdminDb.collection("mediaItems").doc("movie_archived").set({
      ...moviePayload,
      contentId: "movie_archived",
      displayTitle: "Old Archived Film",
      titleLower: "old archived film",
      duplicateKey: "movie__old_archived_film__2020",
      archived: true,
      reviewStatus: "archived",
    })
  );

  // Unauthenticated cannot read mediaItems
  await assertFails(unauthDb.collection("mediaItems").doc("movie_alpha").get());

  // Signed-in user can read non-archived movie, CANNOT read archived movie or run unfiltered list
  await assertSucceeds(aliceDb.collection("mediaItems").doc("movie_alpha").get());
  await assertSucceeds(
    aliceDb.collection("mediaItems").where("archived", "==", false).where("contentType", "==", "movie").get()
  );
  await assertFails(aliceDb.collection("mediaItems").doc("movie_archived").get());
  await assertFails(aliceDb.collection("mediaItems").get());

  // Non-admin cannot update or delete movie
  await assertFails(aliceDb.collection("mediaItems").doc("movie_alpha").update({ displayTitle: "Hacked", updatedAt: now }));
  await assertFails(aliceDb.collection("mediaItems").doc("movie_alpha").delete());

  // Series with Season and Episode
  await assertSucceeds(
    realAdminDb.collection("mediaItems").doc("series_one").set({
      ...moviePayload,
      contentId: "series_one",
      displayTitle: "Series One",
      titleLower: "series one",
      contentType: "series",
      mediaForm: "episodic",
      authorizedPlaybackSource: "",
      availabilityStatus: "source_missing",
      duplicateKey: "series__series_one__2025",
    })
  );

  await assertSucceeds(
    realAdminDb.collection("mediaItems").doc("series_one").collection("seasons").doc("s1").set({
      seriesContentId: "series_one",
      seasonNumber: 1,
      title: "Season 1",
      description: "First season",
      posterUrl: "",
      episodeCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-admin cannot write episode
  const episodePayload = {
    seriesContentId: "series_one",
    seasonId: "s1",
    seasonNumber: 1,
    episodeNumber: 1,
    episodeTitle: "Pilot",
    thumbnailUrl: "",
    durationMinutes: 42,
    description: "Opening episode",
    playbackUrl: "https://example.com/series/s1e1.m3u8",
    availabilityStatus: "available",
    createdAt: now,
    updatedAt: now,
  };
  await assertFails(
    aliceDb.collection("mediaItems").doc("series_one").collection("episodes").doc("s1e1").set(episodePayload)
  );

  // Admin episode marked 'available' without playbackUrl MUST fail
  await assertFails(
    realAdminDb.collection("mediaItems").doc("series_one").collection("episodes").doc("s1e_bad").set({
      ...episodePayload,
      playbackUrl: "",
      availabilityStatus: "available",
    })
  );

  // Valid episode succeeds and is readable by signed-in users
  await assertSucceeds(
    realAdminDb.collection("mediaItems").doc("series_one").collection("episodes").doc("s1e1").set(episodePayload)
  );
  await assertSucceeds(
    aliceDb.collection("mediaItems").doc("series_one").collection("seasons").get()
  );
  await assertSucceeds(
    aliceDb.collection("mediaItems").doc("series_one").collection("episodes").get()
  );
});

test("mediaWatchlist, playbackProgress & recentlyViewed: strict owner-only isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  const watchItem = {
    mediaId: "movie_alpha",
    contentType: "movie",
    title: "Alpha Feature",
    posterUrl: "https://example.com/poster.jpg",
    country: "Bangladesh",
    language: "Bengali",
    genre: "Drama",
    releaseYear: 2025,
    availabilityStatus: "available",
    createdAt: now,
  };

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("mediaWatchlist").doc("movie_alpha").set(watchItem));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("mediaWatchlist").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("mediaWatchlist").doc("movie_alpha").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("mediaWatchlist").doc("movie_alpha").set(watchItem));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("mediaWatchlist").doc("movie_alpha").delete());

  const progressItem = {
    progressId: "series_one__s1e1",
    mediaId: "series_one",
    contentType: "series",
    episodeId: "s1e1",
    seasonNumber: 1,
    episodeNumber: 1,
    title: "Series One",
    episodeTitle: "Pilot",
    posterUrl: "",
    playbackUrl: "https://example.com/series/s1e1.m3u8",
    positionMs: 120000,
    durationMs: 2520000,
    completed: false,
    updatedAt: now,
  };

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("playbackProgress").doc("series_one__s1e1").set(progressItem));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("playbackProgress").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("playbackProgress").doc("bad_neg").set({
      ...progressItem,
      progressId: "bad_neg",
      positionMs: -10,
    })
  );

  const recentItem = {
    mediaId: "movie_alpha",
    contentType: "movie",
    title: "Alpha Feature",
    posterUrl: "",
    country: "Bangladesh",
    language: "Bengali",
    genre: "Drama",
    releaseYear: 2025,
    viewedAt: now,
  };

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("recentlyViewed").doc("movie_alpha").set(recentItem));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("recentlyViewed").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("recentlyViewed").doc("movie_alpha").delete());
});

test("blockedEmails: persistent Gmail block list enforcement & owner protection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "Alice@Example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const realAdminDb = testEnv.authenticatedContext("real_admin_uid", {
    email: "jahedhossen676@gmail.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);
  const aliceDocId = "alice_block_hash_01";

  // Non-admin and unauth cannot block emails or list block list
  await assertFails(unauthDb.collection("blockedEmails").doc(aliceDocId).get());
  await assertFails(bobDb.collection("blockedEmails").get());
  await assertFails(
    bobDb.collection("blockedEmails").doc(aliceDocId).set({
      emailLower: "alice@example.com",
      reason: "Unauthorized block attempt",
      blockedBy: "bob@example.com",
      createdAt: now,
    })
  );

  // Admin cannot block bootstrap owner email
  await assertFails(
    realAdminDb.collection("blockedEmails").doc("owner_block").set({
      emailLower: "jahedhossen676@gmail.com",
      reason: "Self block forbidden",
      blockedBy: "jahedhossen676@gmail.com",
      createdAt: now,
    })
  );

  // Before block exists: Alice can observe her own non-existent block doc (resource == null) without error
  await assertSucceeds(aliceDb.collection("blockedEmails").doc(aliceDocId).get());

  // Admin blocks Alice's lowercase Gmail
  await assertSucceeds(
    realAdminDb.collection("blockedEmails").doc(aliceDocId).set({
      emailLower: "alice@example.com",
      reason: "Policy violation",
      blockedBy: "jahedhossen676@gmail.com",
      createdAt: now,
    })
  );

  // Alice can read her own block record (case-insensitive email match) so app enforces block screen
  await assertSucceeds(aliceDb.collection("blockedEmails").doc(aliceDocId).get());
  // Bob CANNOT read Alice's block record or list block records
  await assertFails(bobDb.collection("blockedEmails").doc(aliceDocId).get());
  await assertFails(bobDb.collection("blockedEmails").get());
  // Alice CANNOT unblock herself
  await assertFails(aliceDb.collection("blockedEmails").doc(aliceDocId).delete());

  // Admin can list and unblock Alice
  await assertSucceeds(realAdminDb.collection("blockedEmails").get());
  await assertSucceeds(realAdminDb.collection("blockedEmails").doc(aliceDocId).delete());
});

test("appConfig/liveSync: admin real-time update broadcast & read-only for clients", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const realAdminDb = testEnv.authenticatedContext("real_admin_uid", {
    email: "jahedhossen676@gmail.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  const liveSyncPayload = {
    syncVersion: 1,
    versionLabel: "1.0.5",
    message: "Live TV & Movies updated",
    updatedBy: "jahedhossen676@gmail.com",
    updatedAt: now,
  };

  // Non-admin cannot push live sync
  await assertFails(aliceDb.collection("appConfig").doc("liveSync").set(liveSyncPayload));

  // Admin can publish live sync
  await assertSucceeds(realAdminDb.collection("appConfig").doc("liveSync").set(liveSyncPayload));

  // Clients & guests can read liveSync document directly (no list)
  await assertSucceeds(unauthDb.collection("appConfig").doc("liveSync").get());
  await assertSucceeds(aliceDb.collection("appConfig").doc("liveSync").get());
  await assertFails(aliceDb.collection("appConfig").get());
});

test("mediaItems: anime contentType and extended VOD metadata fields (rating, tracks, DRM)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const realAdminDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);

  const animePayload = {
    contentId: "anime_dragon_blade",
    originalTitle: "Dragon Blade Zero",
    displayTitle: "Dragon Blade Zero (Anime)",
    titleLower: "dragon blade zero anime",
    contentType: "anime",
    mediaForm: "standalone",
    subCategory: "Action",
    country: "JP",
    language: "Japanese",
    releaseYear: 2025,
    genre: "Action / Fantasy",
    durationMinutes: 94,
    posterUrl: "https://example.com/anime_poster.jpg",
    backdropUrl: "https://example.com/anime_bg.jpg",
    description: "Authorized anime feature with multi-audio and subtitles.",
    cast: ["Actor Voice 1"],
    director: "Director Anime",
    rating: 8.9,
    trailerUrl: "https://example.com/trailer.mp4",
    availableAudioTracks: ["Japanese", "English", "Hindi", "Bengali"],
    availableSubtitles: ["English", "Bengali", "Hindi"],
    availableResolutions: ["1080p Full HD", "720p HD", "480p"],
    providerId: "public_open_catalog",
    downloadAllowed: true,
    drmProtected: false,
    drmScheme: "",
    seasonsCount: 0,
    episodesCount: 0,
    availabilityStatus: "available",
    reviewStatus: "approved",
    archived: false,
    duplicateKey: "anime__dragon_blade_zero__2025",
    authorizedPlaybackSource: "https://example.com/anime/dragon_blade.mp4",
    metadataSource: "admin_curated",
    featured: true,
    popular: true,
    trending: true,
    viewCount: 100,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(realAdminDb.collection("mediaItems").doc("anime_dragon_blade").set(animePayload));
  await assertSucceeds(
    realAdminDb.collection("mediaItems").doc("anime_dragon_blade").update({
      rating: 9.1,
      availableAudioTracks: ["Japanese", "Bengali (Dubbed)"],
      updatedAt: now,
    })
  );
  // Rating out of bounds fails
  await assertFails(
    realAdminDb.collection("mediaItems").doc("anime_dragon_blade").update({
      rating: 12.5,
      updatedAt: now,
    })
  );

  // Signed-in user can read anime item and save anime watchlist/progress/recentlyViewed
  await assertSucceeds(aliceDb.collection("mediaItems").where("archived", "==", false).where("contentType", "==", "anime").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("mediaWatchlist").doc("anime_dragon_blade").set({
      mediaId: "anime_dragon_blade",
      contentType: "anime",
      title: "Dragon Blade Zero (Anime)",
      posterUrl: "https://example.com/anime_poster.jpg",
      country: "JP",
      language: "Japanese",
      genre: "Action / Fantasy",
      releaseYear: 2025,
      availabilityStatus: "available",
      createdAt: now,
    })
  );
});

test("mediaItems & user subcollections: web_series contentType is permitted across all validators", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const realAdminDb = adminContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    realAdminDb.collection("mediaItems").doc("ser_sherlock_holmes").set({
      contentId: "ser_sherlock_holmes",
      originalTitle: "Sherlock Holmes",
      displayTitle: "Sherlock Holmes",
      titleLower: "sherlock holmes",
      contentType: "web_series",
      mediaForm: "episodic",
      subCategory: "Web Series",
      country: "UK",
      language: "English",
      releaseYear: 1954,
      genre: "Mystery, Crime",
      durationMinutes: 28,
      posterUrl: "https://example.com/sherlock.jpg",
      backdropUrl: "https://example.com/sherlock_bg.jpg",
      description: "Classic public-domain Sherlock Holmes web series.",
      cast: ["Ronald Howard"],
      director: "Sheldon Reynolds",
      seasonsCount: 1,
      episodesCount: 4,
      availabilityStatus: "available",
      reviewStatus: "approved",
      archived: false,
      duplicateKey: "web_series__sherlock_holmes_1954",
      authorizedPlaybackSource: "",
      metadataSource: "admin_curated",
      featured: true,
      popular: true,
      trending: true,
      viewCount: 10,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("mediaWatchlist").doc("ser_sherlock_holmes").set({
      mediaId: "ser_sherlock_holmes",
      contentType: "web_series",
      title: "Sherlock Holmes",
      posterUrl: "https://example.com/sherlock.jpg",
      country: "UK",
      language: "English",
      genre: "Mystery, Crime",
      releaseYear: 1954,
      availabilityStatus: "available",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("playbackProgress").doc("ser_sherlock_holmes__ep1").set({
      progressId: "ser_sherlock_holmes__ep1",
      mediaId: "ser_sherlock_holmes",
      contentType: "web_series",
      episodeId: "ep1",
      seasonNumber: 1,
      episodeNumber: 1,
      title: "Sherlock Holmes",
      episodeTitle: "The Case of the Cunningham Heritage",
      posterUrl: "https://example.com/sherlock.jpg",
      playbackUrl: "https://example.com/sherlock_ep1.mp4",
      positionMs: 15000,
      durationMs: 1680000,
      completed: false,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recentlyViewed").doc("ser_sherlock_holmes").set({
      mediaId: "ser_sherlock_holmes",
      contentType: "web_series",
      title: "Sherlock Holmes",
      posterUrl: "https://example.com/sherlock.jpg",
      country: "UK",
      language: "English",
      genre: "Mystery, Crime",
      releaseYear: 1954,
      viewedAt: now,
    })
  );
});

test("mediaItems & episodes accept tmdbId and backupPlaybackSources for multi-source playback", async () => {
  const realAdminDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    realAdminDb.collection("mediaItems").doc("tmdb_movie_550").set({
      contentId: "tmdb_movie_550",
      tmdbId: 550,
      originalTitle: "TMDB Bound Movie",
      displayTitle: "TMDB Bound Movie",
      titleLower: "tmdb bound movie",
      contentType: "movie",
      mediaForm: "standalone",
      subCategory: "Hollywood",
      country: "US",
      language: "English",
      releaseYear: 2025,
      genre: "Drama",
      durationMinutes: 139,
      posterUrl: "https://image.tmdb.org/t/p/w500/poster.jpg",
      backdropUrl: "https://image.tmdb.org/t/p/w1280/backdrop.jpg",
      description: "TMDB item with admin-bound authorized HLS primary + MP4 backup.",
      cast: ["Actor 1"],
      director: "Director 1",
      seasonsCount: 0,
      episodesCount: 0,
      availabilityStatus: "available",
      reviewStatus: "approved",
      archived: false,
      duplicateKey: "movie__tmdb_bound_movie_2025",
      authorizedPlaybackSource: "https://cdn.example.com/movie/master.m3u8",
      backupPlaybackSources: ["https://cdn-backup.example.com/movie/720p.mp4"],
      metadataSource: "tmdb_v3",
      featured: false,
      popular: true,
      trending: false,
      viewCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    realAdminDb.collection("mediaItems").doc("tmdb_series_1399").set({
      contentId: "tmdb_series_1399",
      tmdbId: 1399,
      originalTitle: "TMDB Bound Series",
      displayTitle: "TMDB Bound Series",
      titleLower: "tmdb bound series",
      contentType: "series",
      mediaForm: "episodic",
      subCategory: "",
      country: "US",
      language: "English",
      releaseYear: 2025,
      genre: "Drama",
      durationMinutes: 50,
      posterUrl: "https://image.tmdb.org/t/p/w500/s_poster.jpg",
      backdropUrl: "",
      description: "TMDB series with episode backup sources.",
      cast: [],
      director: "",
      seasonsCount: 1,
      episodesCount: 1,
      availabilityStatus: "available",
      reviewStatus: "approved",
      archived: false,
      duplicateKey: "series__tmdb_bound_series_2025",
      authorizedPlaybackSource: "",
      backupPlaybackSources: [],
      metadataSource: "tmdb_v3",
      featured: false,
      popular: true,
      trending: false,
      viewCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    realAdminDb.collection("mediaItems").doc("tmdb_series_1399").collection("episodes").doc("tmdb_s1_e1").set({
      seriesContentId: "tmdb_series_1399",
      seasonId: "tmdb_s1",
      seasonNumber: 1,
      episodeNumber: 1,
      episodeTitle: "Episode 1",
      thumbnailUrl: "",
      durationMinutes: 50,
      description: "First episode",
      playbackUrl: "https://cdn.example.com/s1e1/master.m3u8",
      backupPlaybackSources: ["https://cdn-backup.example.com/s1e1/720p.mp4"],
      availabilityStatus: "available",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("mediaItems").doc("tmdb_movie_550").get());
  await assertSucceeds(aliceDb.collection("mediaItems").doc("tmdb_series_1399").collection("episodes").doc("tmdb_s1_e1").get());
});

