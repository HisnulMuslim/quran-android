# Video Quran — Google Play Store Listing & Launch Checklist

**Package Name:** `com.quran.video`  
**Release Version:** `1.0.0` (`versionCode 2`)  
**Release Bundle:** `/Users/azhar/Quran/quran-android/videoquran/release/videoquran-release.aab`  
**Icon (`512×512`):** `/Users/azhar/Quran/quran-android/videoquran/store-assets/android/app-icon-512x512.png`  
**Feature Graphic (`1024×500`):** `/Users/azhar/Quran/quran-android/videoquran/store-assets/android/feature-graphic-1024x500.png`  
**Screenshots (`1080×1920`):** `/Users/azhar/Quran/quran-android/videoquran/store-assets/android/screenshots/`  

---

## 1. Main Store Listing

### App Name (11 / 30 chars)
```text
Video Quran
```

### Short Description (78 / 80 chars)
```text
Watch Quran recitations with word-by-word highlight & create shareable reels.
```

### Full Description
```text
Video Quran brings the Noble Quran to life with full-screen recitation videos, synchronized word-by-word highlighting, and a built-in Share Studio to create and share Quran verse reels—100% free and ad-free.

KEY FEATURES

• Video Mode (Full-Screen Recitation)
Watch and listen to the Quran in an immersive vertical video experience with smooth, synchronized word-by-word highlighting and clean Uthmani Madani script.

• Share Studio (Create & Share Quran Reels)
Turn any ayah or verse range into a beautiful video reel or image card for WhatsApp Status, Instagram Reels, YouTube Shorts, and TikTok. Customize backgrounds, Arabic and translation text sizes, reciters, and end cards in seconds.

• Clean Uthmani Mushaf Reader
Read the Quran in crisp King Fahd Quran Printing Complex (Madani) typography with multi-language translations, Tafaseer, and instant jump-to-surah or ayah navigation.

• Daily Habits, Routines & Khatmah
Build a consistent daily connection with the Quran through guided morning/evening routines, Surah Al-Kahf Friday reminders, Ruqyah & Protection collections, Night Recitations, and Khatmah progress tracking.

• Prayer Times & Home Screen Widgets
Stay connected right from your home screen with 5 dedicated widgets: Daily Ayah, Today's Summary, Prayer Times, Recitations, and Journey Progress.

• Privacy-First & 100% Free
No ads, no subscriptions, and no ad tracking. Personal reflections and journal entries stay private on your device.

ATTRIBUTIONS
Built with gratitude upon open-source Quran foundations including Quran.com, King Fahd Quran Printing Complex, QuranicAudio, EveryAyah, the Electronic Moshaf Project (KSU), and Noble Quran Encyclopedia (QuranEnc.com).
```

---

## 2. Release Notes (`1.0.0 (2)`)
```text
• Initial public release of Video Quran
• Full-screen Video Mode with word-by-word recitation highlighting
• Share Studio to export and share Quran verse reels and cards
• Uthmani Madani Mushaf reader with translations and Tafaseer
• Daily routines, Khatmah tracker, Prayer Times, and 5 home screen widgets
```

---

## 3. Store Settings & Contact Details

- **App Category:** `Books & Reference`
- **Tags (up to 5):** `Quran`, `Islam`, `Audio Books`, `Reference`, `Religious`
- **Developer Email:** `hmkannada@gmail.com`
- **Website:** `https://quran.hisnulmuslimdua.com/`
- **Privacy Policy URL:** `https://hisnulmuslimdua.com/privacy`

---

## 4. App Content & Policy Declarations (Play Console)

1. **Advertising ID (`AD_ID`):**
   - Answer **No** — `com.google.gms.permission.AD_ID` is explicitly removed in `AndroidManifest.xml`, and `google_analytics_adid_collection_enabled` is `false`.
2. **Data Safety:**
   - **Data collected:**
     - *App interactions & Diagnostics* (Firebase Analytics & Firebase Crashlytics — for app stability and feature usage, no ad personalization)
     - *Device or other IDs* (Firebase Cloud Messaging push token — for optional daily verse/reminder notifications)
     - *Approximate location* (`ACCESS_COARSE_LOCATION` — optional, used only for local Prayer Times calculation)
   - **Data sharing:** No data sold or shared with third parties for advertising.
   - **Security:** All network data encrypted in transit (HTTPS).
3. **Foreground Service Permissions:**
   - `FOREGROUND_SERVICE_MEDIA_PLAYBACK` is used by `ReelsPlaybackMediaService` for continuous background Quran audio recitation with media notification controls.
   - *(If Play Console requests a video demo, record a 10-second clip showing audio playing, locking/minimizing the app, and controlling playback from the notification shade.)*
4. **Content Rating (IARC):**
   - Reference / Religious text, no violence, no mature content, no user-to-user chat/UGC → **Everyone / PEGI 3**.
5. **Target Audience & Content:**
   - Target age: `13+` / General audience (avoids Families Policy review friction unless specifically targeting children).
6. **News / Government / Health / Financial Apps:**
   - Answer **No** to all.
