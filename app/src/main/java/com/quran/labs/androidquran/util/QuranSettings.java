package com.quran.labs.androidquran.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import com.quran.common.upgrade.PreferencesUpgrade;
import com.quran.labs.androidquran.BuildConfig;
import com.quran.labs.androidquran.R;
import com.quran.labs.androidquran.data.Constants;
import com.quran.labs.androidquran.service.QuranDownloadService;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;


public class QuranSettings {
  private static final String PREFS_FILE = "com.quran.labs.androidquran.per_installation";

  private static QuranSettings instance;

  private final Context appContext;
  private final SharedPreferences prefs;
  private final SharedPreferences perInstallationPrefs;

  public static synchronized QuranSettings getInstance(@NonNull Context context) {
    if (instance == null) {
      instance = new QuranSettings(context.getApplicationContext());
    }
    return instance;
  }

  @VisibleForTesting
  public static void setInstance(QuranSettings settings) {
    instance = settings;
  }

  private QuranSettings(@NonNull Context appContext) {
    this.appContext = appContext;
    prefs = PreferenceManager.getDefaultSharedPreferences(appContext);
    perInstallationPrefs = appContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
  }

  public void registerPreferencesListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
    prefs.registerOnSharedPreferenceChangeListener(listener);
  }

  public void unregisterPreferencesListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
    prefs.unregisterOnSharedPreferenceChangeListener(listener);
  }

  public boolean isArabicNames() {
    return prefs.getBoolean(Constants.PREF_USE_ARABIC_NAMES, false);
  }
  /*KQACR6 start*/
  public String interfaceLanguage() {
    return prefs.getString(Constants.PREF_INTERFACE_LANGUAGE, "kn");
  }

  public void setInterfaceLanguage(@NonNull String language) {
    prefs.edit().putString(Constants.PREF_INTERFACE_LANGUAGE, language).apply();
    setInitialLanguageSelected();
  }

  public boolean hasSelectedInitialLanguage() {
    return perInstallationPrefs.getBoolean(Constants.PREF_HAS_SELECTED_INITIAL_LANGUAGE, false);
  }

  public void setInitialLanguageSelected() {
    perInstallationPrefs.edit().putBoolean(Constants.PREF_HAS_SELECTED_INITIAL_LANGUAGE, true).apply();
  }

  public boolean shouldShowInitialLanguagePrompt() {
    if (hasSelectedInitialLanguage()) {
      return false;
    }
    if (prefs.contains(Constants.PREF_INTERFACE_LANGUAGE)) {
      setInitialLanguageSelected();
      return false;
    }
    return true;
  }
  /*KQACR6 end*/

  public boolean isLockOrientation() {
    return prefs.getBoolean(Constants.PREF_LOCK_ORIENTATION, false);
  }

  public boolean isLandscapeOrientation() {
    return prefs.getBoolean(Constants.PREF_LANDSCAPE_ORIENTATION, false);
  }

  public boolean navigateWithVolumeKeys() {
    return prefs.getBoolean(Constants.PREF_USE_VOLUME_KEY_NAV, false);
  }

  public boolean shouldStream() {
    return prefs.getBoolean(Constants.PREF_PREFER_STREAMING, false);
  }

  public boolean isAppInDarkMode() {
    int defaultNightMode = androidx.appcompat.app.AppCompatDelegate.getDefaultNightMode();
    if (defaultNightMode == androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES) {
      return true;
    } else if (defaultNightMode == androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO) {
      return false;
    }
    int nightModeFlags = appContext.getResources().getConfiguration().uiMode
        & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
    return nightModeFlags == android.content.res.Configuration.UI_MODE_NIGHT_YES;
  }

  public boolean isNightMode() {
    return getReadingTheme() == THEME_NIGHT;
  }

  public boolean useNewBackground() {
    return prefs.getBoolean(Constants.PREF_USE_NEW_BACKGROUND, false);
  }

  public boolean highlightBookmarks() {
    return prefs.getBoolean(Constants.PREF_HIGHLIGHT_BOOKMARKS, true);
  }

  public int getNightModeTextBrightness() {
    return prefs.getInt(Constants.PREF_NIGHT_MODE_TEXT_BRIGHTNESS,
        Constants.DEFAULT_NIGHT_MODE_TEXT_BRIGHTNESS);
  }

  public int getNightModeBackgroundBrightness() {
    return prefs.getInt(Constants.PREF_NIGHT_MODE_BACKGROUND_BRIGHTNESS,
        Constants.DEFAULT_NIGHT_MODE_BACKGROUND_BRIGHTNESS);
  }

  public boolean shouldOverlayPageInfo() {
    return prefs.getBoolean(Constants.PREF_OVERLAY_PAGE_INFO, true);
  }

  public void setShouldOverlayPageInfo(boolean shouldOverlay) {
    prefs.edit().putBoolean(Constants.PREF_OVERLAY_PAGE_INFO, shouldOverlay).apply();
  }

  public boolean shouldDisplayMarkerPopup() {
    return prefs.getBoolean(Constants.PREF_DISPLAY_MARKER_POPUP, true);
  }

  public boolean shouldHighlightBookmarks() {
    return prefs.getBoolean(Constants.PREF_HIGHLIGHT_BOOKMARKS, true);
  }

  public boolean wantArabicInTranslationView() {
    return prefs.getBoolean(Constants.PREF_AYAH_BEFORE_TRANSLATION, true);
  }

  public void setWantArabicInTranslationView(boolean want) {
    prefs.edit().putBoolean(Constants.PREF_AYAH_BEFORE_TRANSLATION, want).apply();
  }

  public boolean wantDyslexicFontInTranslationView() {
    return prefs.getBoolean(Constants.PREF_USE_DYSLEXIC_FONT, false);
  }

  public int getPreferredDownloadAmount() {
    String str = prefs.getString(Constants.PREF_DOWNLOAD_AMOUNT,
        "" + AudioUtils.LookAheadAmount.PAGE);
    int val = AudioUtils.LookAheadAmount.PAGE;
    try {
      val = Integer.parseInt(str);
    } catch (Exception e) {
      // no op
    }

    if (val > AudioUtils.LookAheadAmount.MAX ||
        val < AudioUtils.LookAheadAmount.MIN) {
      return AudioUtils.LookAheadAmount.PAGE;
    }
    return val;
  }

  public int getAyahTextSize() {
    return prefs.getInt(Constants.PREF_AYAH_TEXT_SIZE,
        Constants.DEFAULT_TEXT_SIZE);
  }

  public void setAyahTextSize(int size) {
    prefs.edit().putInt(Constants.PREF_AYAH_TEXT_SIZE, size).apply();
  }

  public int getTranslationTextSize() {
    return prefs.getInt(Constants.PREF_TRANSLATION_TEXT_SIZE,
        Constants.DEFAULT_TRANSLATION_TEXT_SIZE);
  }

  public void setTranslationTextSize(int size) {
    prefs.edit().putInt(Constants.PREF_TRANSLATION_TEXT_SIZE, size).apply();
  }

  public boolean getPreferDnsOverHttps() {
    return prefs.getBoolean(Constants.PREFS_PREFER_DNS_OVER_HTTPS, true);
  }

  public void setPreferDnsOverHttps(boolean preferDnsOverHttps) {
    prefs.edit().putBoolean(Constants.PREFS_PREFER_DNS_OVER_HTTPS, preferDnsOverHttps).apply();
  }

  public int getLastPage() {
    return prefs.getInt(Constants.PREF_LAST_PAGE, Constants.NO_PAGE);
  }

  public int getBookmarksSortOrder() {
    return prefs.getInt(Constants.PREF_SORT_BOOKMARKS, 0);
  }

  public void setBookmarksSortOrder(int sortOrder) {
    prefs.edit().putInt(Constants.PREF_SORT_BOOKMARKS, sortOrder).apply();
  }

  public boolean getBookmarksGroupedByTags() {
    return prefs.getBoolean(Constants.PREF_GROUP_BOOKMARKS_BY_TAG, true);
  }

  public void setBookmarksGroupedByTags(boolean groupedByTags) {
    prefs.edit().putBoolean(Constants.PREF_GROUP_BOOKMARKS_BY_TAG, groupedByTags).apply();
  }

  public String getPageType() {
    return prefs.getString(Constants.PREF_PAGE_TYPE, null);
  }

  // only available for Naskh, should return false by default for non-Naskh pages
  public boolean isSidelines() {
    return prefs.getBoolean(Constants.PREF_SHOW_SIDELINES, false);
  }

  public void setSidelines(boolean sidelines) {
    prefs.edit().putBoolean(Constants.PREF_SHOW_SIDELINES, sidelines).apply();
  }

  // only available for Naskh, should return false by default for non-Naskh pages
  public boolean isShowLineDividers() {
    return prefs.getBoolean(Constants.PREF_SHOW_LINE_DIVIDERS, false);
  }

  public void setShowLineDividers(boolean showLineDividers) {
    prefs.edit().putBoolean(Constants.PREF_SHOW_LINE_DIVIDERS, showLineDividers).apply();
  }

  public void setPageType(String pageType) {
    prefs.edit().putString(Constants.PREF_PAGE_TYPE, pageType).apply();
    clearDefaultImagesDirectory();
  }

  public boolean getShowRecents() {
    return prefs.getBoolean(Constants.PREF_SHOW_RECENTS, true);
  }

  public void setShowRecents(boolean minimizeRecents) {
    prefs.edit().putBoolean(Constants.PREF_SHOW_RECENTS, minimizeRecents).apply();
  }

  public boolean getShowDate() {
    return prefs.getBoolean(Constants.PREF_SHOW_DATE, false);
  }

  public void setShowDate(boolean isDateShown) {
    prefs.edit().putBoolean(Constants.PREF_SHOW_DATE, isDateShown).apply();
  }

  public boolean isQuranSplitWithTranslation() {
    return prefs.getBoolean(Constants.PREF_SPLIT_PAGE_AND_TRANSLATION, false);
  }

  public boolean isShowSuraTranslatedName() {
    return prefs.getBoolean(Constants.PREF_SURA_TRANSLATED_NAME,
        appContext.getResources().getBoolean(R.bool.show_sura_names_translation));
  }

  // probably should eventually move this to Application.onCreate..
  public void upgradePreferences(PreferencesUpgrade preferencesUpgrade) {
    int version = getVersion();
    if (version != BuildConfig.VERSION_CODE) {
      if (version == 0) {
        // try fetching from prefs instead of from per installation prefs
        version = prefs.getInt(Constants.PREF_VERSION, 0);
      }

      // allow specific flavors of the app to handle their own upgrade logic.
      // this is important because different flavors have different version codes, so
      // common code here would likely be wrong for other flavors (unless it depends on
      // relative offsets to the version code instead of the actual version code).
      if (preferencesUpgrade.upgrade(appContext, version, BuildConfig.VERSION_CODE)) {
        // make sure that the version code now says that we're up to date.
        setVersion(BuildConfig.VERSION_CODE);
      }

      // remove debug info that is no longer needed
      perInstallationPrefs.edit().remove("debugDidDownloadPages")
          .remove("debugPageDownloadedPath")
          .remove("debugPagesDownloadedTime")
          .remove("debugPagesDownloaded")
          .apply();
    }
  }

  public int getCurrentAudioRevision() {
    return perInstallationPrefs.getInt(Constants.PREF_CURRENT_AUDIO_REVISION, 1);
  }

  public void setCurrentAudioRevision(int version) {
    perInstallationPrefs.edit()
        .putInt(Constants.PREF_CURRENT_AUDIO_REVISION, version).apply();
  }

  public boolean didPresentSdcardPermissionsDialog() {
    return perInstallationPrefs.getBoolean(Constants.PREF_DID_PRESENT_PERMISSIONS_DIALOG, false);
  }

  public void setSdcardPermissionsDialogPresented() {
    perInstallationPrefs.edit()
        .putBoolean(Constants.PREF_DID_PRESENT_PERMISSIONS_DIALOG, true).apply();
  }

  public String getAppCustomLocation() {
    final String path = perInstallationPrefs.getString(Constants.PREF_APP_LOCATION, getDefaultLocation());
    if (path == null) {
      return getDefaultLocation();
    } else {
      return path;
    }
  }

  public String getDefaultLocation() {
    return appContext.getFilesDir().getAbsolutePath();
  }

  public void setAppCustomLocation(String newLocation) {
    if (newLocation == null) {
      perInstallationPrefs.edit().remove(Constants.PREF_APP_LOCATION).apply();
    } else {
      perInstallationPrefs.edit().putString(Constants.PREF_APP_LOCATION, newLocation).apply();
    }
  }

  public void setActiveTranslations(Set<String> activeTranslations) {
    perInstallationPrefs.edit()
        .putStringSet(Constants.PREF_ACTIVE_TRANSLATIONS, activeTranslations).apply();
  }

  public Set<String> getActiveTranslations() {
    if (!perInstallationPrefs.contains(Constants.PREF_ACTIVE_TRANSLATIONS)) {
      String translation = perInstallationPrefs.getString(Constants.PREF_ACTIVE_TRANSLATION, null);
      Set<String> active = new HashSet<>();
      if (translation != null) {
        active.add(translation);
      }
      return active;
    } else {
      return perInstallationPrefs.getStringSet(
          Constants.PREF_ACTIVE_TRANSLATIONS, Collections.emptySet());
    }
  }

  public int getVersion() {
    return perInstallationPrefs.getInt(Constants.PREF_VERSION, 0);
  }

  public void setVersion(int version) {
    perInstallationPrefs.edit().putInt(Constants.PREF_VERSION, version).apply();
  }

  public boolean shouldFetchPages() {
    return perInstallationPrefs.getBoolean(Constants.PREF_SHOULD_FETCH_PAGES, false);
  }

  public void setShouldFetchPages(boolean shouldFetchPages) {
    perInstallationPrefs.edit().putBoolean(Constants.PREF_SHOULD_FETCH_PAGES, shouldFetchPages)
        .apply();
  }

  public void removeShouldFetchPages() {
    perInstallationPrefs.edit().remove(Constants.PREF_SHOULD_FETCH_PAGES).apply();
  }

  public boolean haveUpdatedTranslations() {
    return perInstallationPrefs.getBoolean(Constants.PREF_HAVE_UPDATED_TRANSLATIONS, false);
  }

  public void setHaveUpdatedTranslations(boolean haveUpdatedTranslations) {
    perInstallationPrefs.edit().putBoolean(Constants.PREF_HAVE_UPDATED_TRANSLATIONS,
        haveUpdatedTranslations).apply();
  }

  public long getLastUpdatedTranslationDate() {
    return perInstallationPrefs.getLong(Constants.PREF_LAST_UPDATED_TRANSLATIONS,
        System.currentTimeMillis());
  }

  public void setLastUpdatedTranslationDate(long date) {
    perInstallationPrefs.edit().putLong(Constants.PREF_LAST_UPDATED_TRANSLATIONS, date).apply();
  }

  public int getTranslationCacheTtlHours() {
    return perInstallationPrefs.getInt(Constants.PREF_TRANSLATION_CACHE_TTL_HOURS,
        Constants.DEFAULT_TRANSLATION_CACHE_TTL_HOURS);
  }

  public void setTranslationCacheTtlHours(int hours) {
    perInstallationPrefs.edit().putInt(Constants.PREF_TRANSLATION_CACHE_TTL_HOURS, hours).apply();
  }

  public int getAudioUpdateCacheTtlHours() {
    return perInstallationPrefs.getInt(Constants.PREF_AUDIO_UPDATE_CACHE_TTL_HOURS,
        Constants.DEFAULT_AUDIO_UPDATE_CACHE_TTL_HOURS);
  }

  public void setAudioUpdateCacheTtlHours(int hours) {
    perInstallationPrefs.edit().putInt(Constants.PREF_AUDIO_UPDATE_CACHE_TTL_HOURS, hours).apply();
  }

  public String getLastDownloadItemWithError() {
    return perInstallationPrefs.getString(QuranDownloadService.PREF_LAST_DOWNLOAD_ITEM, "");
  }

  public int getLastDownloadErrorCode() {
    return perInstallationPrefs.getInt(QuranDownloadService.PREF_LAST_DOWNLOAD_ERROR, 0);
  }

  public void setLastDownloadError(String lastDownloadItem, int lastDownloadError) {
    perInstallationPrefs.edit()
        .putInt(QuranDownloadService.PREF_LAST_DOWNLOAD_ERROR, lastDownloadError)
        .putString(QuranDownloadService.PREF_LAST_DOWNLOAD_ITEM, lastDownloadItem)
        .apply();
  }

  public void clearLastDownloadError() {
    perInstallationPrefs.edit()
        .remove(QuranDownloadService.PREF_LAST_DOWNLOAD_ERROR)
        .remove(QuranDownloadService.PREF_LAST_DOWNLOAD_ITEM)
        .apply();
  }

  private void clearDefaultImagesDirectory() {
    perInstallationPrefs.edit().remove(Constants.PREF_DEFAULT_IMAGES_DIR).apply();
  }

  public boolean haveDefaultImagesDirectory() {
    return perInstallationPrefs.contains(Constants.PREF_DEFAULT_IMAGES_DIR);
  }

  public void setDefaultImagesDirectory(String directory) {
    perInstallationPrefs.edit().putString(Constants.PREF_DEFAULT_IMAGES_DIR, directory).apply();
  }

  String getDefaultImagesDirectory() {
    return perInstallationPrefs.getString(Constants.PREF_DEFAULT_IMAGES_DIR, "");
  }

  public void setWasShowingTranslation(boolean wasShowingTranslation) {
    perInstallationPrefs.edit().putBoolean(Constants.PREF_WAS_SHOWING_TRANSLATION,
        wasShowingTranslation).apply();
  }

  public boolean getWasShowingTranslation() {
    return perInstallationPrefs.getBoolean(Constants.PREF_WAS_SHOWING_TRANSLATION, true);
  }

  public boolean didCheckPartialImages(String pageType) {
    final Set<String> checkedSets =
        perInstallationPrefs.getStringSet(Constants.PREF_CHECKED_PARTIAL_IMAGES,
            Collections.emptySet());
    return checkedSets.contains(pageType);
  }

  public void setCheckedPartialImages(String pageType) {
    final Set<String> checkedSets =
        perInstallationPrefs.getStringSet(Constants.PREF_CHECKED_PARTIAL_IMAGES,
            Collections.emptySet());
    final Set<String> setToSave = new HashSet<>(checkedSets);
    setToSave.add(pageType);
    perInstallationPrefs.edit()
        .putStringSet(Constants.PREF_CHECKED_PARTIAL_IMAGES, setToSave).apply();
  }

  public boolean isIncludeTranslation() {
    return prefs.getBoolean(Constants.PREF_INCLUDE_TRANSLATION, true);
  }

  public void setIncludeTranslation(boolean include) {
    prefs.edit().putBoolean(Constants.PREF_INCLUDE_TRANSLATION, include).apply();
  }

  public boolean isInlineTranslation() {
    return  prefs.getBoolean(Constants.PREF_INLINE_TRANSLATION, false);
  }

  public boolean isIncludeInlineAyahNumber() {
    return prefs.getBoolean(Constants.PREF_INCLUDE_INLINE_AYAH_NUMBERS, false);
  }

  public boolean isIncludeNotes() {
    return prefs.getBoolean(Constants.PREF_INCLUDE_NOTES, true);
  }

  public boolean didAttemptTranslationDownload() {
    return perInstallationPrefs.getBoolean("didAttemptTranslationDownload", false);
  }

  public void setDidAttemptTranslationDownload(boolean attempted) {
    perInstallationPrefs.edit().putBoolean("didAttemptTranslationDownload", attempted).apply();
  }

  public static final int THEME_LIGHT = 0;
  public static final int THEME_SEPIA = 1;
  public static final int THEME_NIGHT = 2;
  public static final int THEME_SAGE = 3;
  public static final int THEME_SLATE = 4;

  public static final String FONT_HAFS_BOLD = "uthmanic_hafs_ver13.ttf";
  public static final String FONT_HAFS_CLASSIC = "uthmanic_hafs_ver12.otf";
  public static final String FONT_KITAB = "kitab.ttf";
  public static final String FONT_NASKH = "UthmanTN1Ver10.otf";
  public static final String FONT_SYSTEM = "system";

  public static final int DISPLAY_MODE_BOTH = 0;
  public static final int DISPLAY_MODE_ARABIC_ONLY = 1;
  public static final int DISPLAY_MODE_TRANSLATION_ONLY = 2;

  public int getTranslationViewMode() {
    boolean arabic = wantArabicInTranslationView();
    boolean translation = isIncludeTranslation();
    if (arabic && !translation) {
      return DISPLAY_MODE_ARABIC_ONLY;
    }
    if (!arabic && translation) {
      return DISPLAY_MODE_TRANSLATION_ONLY;
    }
    return DISPLAY_MODE_BOTH;
  }

  public void setTranslationViewMode(int mode) {
    if (mode == DISPLAY_MODE_ARABIC_ONLY) {
      setWantArabicInTranslationView(true);
      setIncludeTranslation(false);
    } else if (mode == DISPLAY_MODE_TRANSLATION_ONLY) {
      setWantArabicInTranslationView(false);
      setIncludeTranslation(true);
    } else {
      setWantArabicInTranslationView(true);
      setIncludeTranslation(true);
    }
  }

  public int getReadingTheme() {
    if (isAppInDarkMode()) {
      int darkTheme = prefs.getInt("lastDarkTheme", THEME_NIGHT);
      if (darkTheme != THEME_NIGHT && darkTheme != THEME_SLATE) {
        return THEME_NIGHT;
      }
      return darkTheme;
    } else {
      int lightTheme = prefs.getInt("lastDayTheme", THEME_LIGHT);
      if (lightTheme != THEME_LIGHT && lightTheme != THEME_SEPIA && lightTheme != THEME_SAGE) {
        return THEME_LIGHT;
      }
      return lightTheme;
    }
  }

  public void setReadingTheme(int theme) {
    prefs.edit().putInt("readingTheme", theme).apply();
    if (theme == THEME_NIGHT || theme == THEME_SLATE) {
      prefs.edit()
          .putInt("lastDarkTheme", theme)
          .putBoolean(Constants.PREF_NIGHT_MODE, theme == THEME_NIGHT)
          .apply();
    } else {
      prefs.edit()
          .putInt("lastDayTheme", theme)
          .putBoolean(Constants.PREF_NIGHT_MODE, false)
          .apply();
    }
  }

  public static final String TRANSLATION_FONT_SYSTEM = "system";
  public static final String TRANSLATION_FONT_SANS = "sans";
  public static final String TRANSLATION_FONT_SERIF = "serif";
  public static final String TRANSLATION_FONT_BOLD = "bold";

  public String getArabicFont() {
    return prefs.getString(Constants.PREF_ARABIC_FONT, FONT_HAFS_BOLD);
  }

  public void setArabicFont(String font) {
    prefs.edit().putString(Constants.PREF_ARABIC_FONT, font).apply();
  }

  public String getTranslationFont() {
    return prefs.getString("translationFont", TRANSLATION_FONT_SYSTEM);
  }

  public void setTranslationFont(String font) {
    prefs.edit().putString("translationFont", font).apply();
  }

  public float getTranslationLineSpacing() {
    return prefs.getFloat("translationLineSpacing", 1.0f);
  }

  public void setTranslationLineSpacing(float spacing) {
    prefs.edit().putFloat("translationLineSpacing", spacing).apply();
  }
}
