package com.quran.labs.androidquran.ui

import android.Manifest
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.graphics.scale
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AlertDialog.Builder
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.view.ActionMode
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentPagerAdapter
import androidx.preference.PreferenceManager
import androidx.viewpager.widget.ViewPager
import com.quran.data.core.QuranInfo
import com.quran.labs.androidquran.push.PushNotificationRouter
import com.quran.labs.androidquran.service.util.PermissionUtil
import kotlinx.coroutines.launch
import com.quran.labs.androidquran.AboutUsActivity
import com.quran.labs.androidquran.HelpActivity
import com.quran.labs.androidquran.QuranApplication
import com.quran.labs.androidquran.TajweedActivity
import com.quran.labs.androidquran.QuranPreferenceActivity
import com.quran.labs.androidquran.R
import com.quran.labs.androidquran.ShortcutsActivity
import com.quran.labs.androidquran.data.Constants
import com.quran.labs.androidquran.model.bookmark.RecentPageModel
import com.quran.labs.androidquran.presenter.data.QuranIndexEventLogger
import com.quran.labs.androidquran.presenter.translation.TranslationManagerPresenter
import com.quran.labs.androidquran.service.AudioService
import com.quran.labs.androidquran.service.QuranDownloadService
import com.quran.labs.androidquran.service.util.ServiceIntentHelper.getDownloadIntent
import com.quran.labs.androidquran.util.QuranFileUtils
import com.quran.labs.androidquran.util.SearchViewStyler
import java.io.File
import com.quran.labs.androidquran.ui.fragment.AddTagDialog
import com.quran.labs.androidquran.ui.fragment.AddTagDialog.Companion.newInstance
import com.quran.labs.androidquran.ui.fragment.BookmarksFragment
import com.quran.labs.androidquran.ui.fragment.JumpFragment
import com.quran.labs.androidquran.ui.fragment.JuzListFragment
import com.quran.labs.androidquran.ui.fragment.SuraListFragment
import com.quran.labs.androidquran.ui.fragment.TagBookmarkDialog
import com.quran.labs.androidquran.ui.fragment.TagBookmarkDialog.OnBookmarkTagsUpdateListener
import com.quran.labs.androidquran.ui.helpers.JumpDestination
import com.quran.labs.androidquran.util.AudioUtils
import com.quran.labs.androidquran.util.LanguageDialogHelper
import com.quran.labs.androidquran.util.QuranSettings
import com.quran.labs.androidquran.util.QuranUtils
import com.quran.labs.androidquran.view.SlidingTabLayout
import com.quran.mobile.di.ExtraScreenProvider
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Completable
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.disposables.CompositeDisposable
import timber.log.Timber
import java.util.concurrent.TimeUnit.MILLISECONDS
import javax.inject.Inject
import kotlin.math.abs

/**
 * The home screen activity for the app. Displays a toolbar and 3 fragments:
 *
 *  * [SuraListFragment]
 *  * [JuzListFragment]
 *  * [BookmarksFragment]
 *
 * When this activity is created, it may run a background check to see if updated translations
 * are available, and if so, show a dialog asking the user if they want to download them.
 *
 * This activity is called from several places:
 *  * [com.quran.labs.androidquran.QuranDataActivity]
 *  * [ShortcutsActivity]
 */
class QuranActivity : AppCompatActivity(),
    OnBookmarkTagsUpdateListener,
    JumpDestination {
  private var upgradeDialog: AlertDialog? = null
  private var showedTranslationUpgradeDialog = false
  private var isRtl = false
  private var isPaused = false
  private var searchItem: MenuItem? = null
  private var supportActionMode: ActionMode? = null
  private val compositeDisposable = CompositeDisposable()
  lateinit var latestPageObservable: Observable<Int>

  private var backStackListener: FragmentManager.OnBackStackChangedListener? = null
  private lateinit var indexPager: ViewPager
  private lateinit var searchItemCollapserCallback: OnBackPressedCallback
  private lateinit var supportActionModeClearingCallback: OnBackPressedCallback
  private val pushNotificationPermissionLauncher =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

  @Inject
  lateinit var settings: QuranSettings
  @Inject
  lateinit var audioUtils: AudioUtils
  @Inject
  lateinit var recentPageModel: RecentPageModel
  @Inject
  lateinit var translationManagerPresenter: TranslationManagerPresenter
  @Inject
  lateinit var quranIndexEventLogger: QuranIndexEventLogger
  @Inject
  lateinit var extraScreens: Set<@JvmSuppressWildcards ExtraScreenProvider>
  @Inject
  lateinit var quranFileUtils: QuranFileUtils
  @Inject
  lateinit var translationsDataSource: com.quran.mobile.translation.data.TranslationsDataSource
  @Inject
  lateinit var quranInfo: QuranInfo

  public override fun onCreate(savedInstanceState: Bundle?) {
    val quranApp = application as QuranApplication
    quranApp.refreshLocale(this, false)

    // override these to always be dark since the app doesn't really
    // have a light theme until now. without this, the clock color in
    // the status bar will be dark on a dark background.
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
    )
    super.onCreate(savedInstanceState)
    quranApp.applicationComponent
      .activityComponentFactory()
      .generate(this)
      .quranActivityComponentFactory()
      .generate()
      .inject(this)

    registerBackPressedCallbacks()
    setContentView(R.layout.quran_index)
    isRtl = isRtl()

    val root = findViewById<ViewGroup>(R.id.root)
    val contentFrame = findViewById<android.widget.FrameLayout>(android.R.id.content)
    val statusBarScrim = android.view.View(this).apply {
      setBackgroundColor(ContextCompat.getColor(this@QuranActivity, R.color.home_toolbar_background))
    }
    contentFrame.addView(
      statusBarScrim,
      android.widget.FrameLayout.LayoutParams(
        android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
        0,
        android.view.Gravity.TOP
      )
    )
    ViewCompat.setOnApplyWindowInsetsListener(root) { _, windowInsets ->
      val insets = windowInsets.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
      )
      statusBarScrim.updateLayoutParams {
        height = insets.top
      }
      root.updateLayoutParams<ViewGroup.MarginLayoutParams> {
        topMargin = insets.top
        bottomMargin = insets.bottom
        leftMargin = insets.left
        rightMargin = insets.right
      }

      // if we return WindowInsetsCompat.CONSUMED, the SnackBar won't
      // be properly positioned on Android 29 and below (will be under
      // the navigation bar).
      windowInsets
    }

    val tb = findViewById<Toolbar>(R.id.toolbar)
    setSupportActionBar(tb)
    val ab = supportActionBar
    ab?.setTitle(R.string.app_name)

    val logoDrawable = ContextCompat.getDrawable(this, R.mipmap.icon)
    if (logoDrawable is BitmapDrawable) {
      val resizePercentage = 0.75f
      val bitmap = logoDrawable.bitmap
      val newWidth = (bitmap.width * resizePercentage).toInt()
      val newHeight = (bitmap.height * resizePercentage).toInt()

      val resizedBitmap = bitmap.scale(newWidth, newHeight, true) // KTX extension
      val resizedDrawable = BitmapDrawable(resources, resizedBitmap)

      ab?.apply {
        setDisplayUseLogoEnabled(true)
        setDisplayShowHomeEnabled(true)
        setLogo(resizedDrawable)
      }
    }


    val pager = findViewById<ViewPager>(R.id.index_pager)
    indexPager = pager
    pager.offscreenPageLimit = 3
    val pagerAdapter = PagerAdapter(supportFragmentManager)
    pager.adapter = pagerAdapter
    val indicator = findViewById<SlidingTabLayout>(R.id.indicator)
    indicator.setViewPager(pager)
    if (isRtl) {
      pager.currentItem = TITLES.size - 1
    }

    if (savedInstanceState != null) {
      showedTranslationUpgradeDialog = savedInstanceState.getBoolean(
          SI_SHOWED_UPGRADE_DIALOG, false
      )
    }

    latestPageObservable = recentPageModel.getLatestPageObservable()
    val intent = intent
    if (intent != null) {
      val extras = intent.extras
      if (extras != null) {
        if (extras.getBoolean(EXTRA_SHOW_TRANSLATION_UPGRADE, false)) {
          if (!showedTranslationUpgradeDialog) {
            showTranslationsUpgradeDialog()
          }
        }
      }
      if (ShortcutsActivity.ACTION_JUMP_TO_LATEST == intent.action) {
        jumpToLastPage()
      }
    }
    updateTranslationsListAsNeeded()
    quranIndexEventLogger.logAnalytics()
    checkAndAutoDownloadTranslation()
    requestPushNotificationPermissionIfNeeded()
    handlePushRouteIntent(intent)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handlePushRouteIntent(intent)
  }

  private fun requestPushNotificationPermissionIfNeeded() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (PermissionUtil.havePostNotificationPermission(this)) return
    val prefs = PreferenceManager.getDefaultSharedPreferences(this)
    if (!prefs.getBoolean(PREF_REQUESTED_PUSH_NOTIFICATION_PERMISSION, false)) {
      prefs.edit().putBoolean(PREF_REQUESTED_PUSH_NOTIFICATION_PERMISSION, true).apply()
      pushNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }

  private fun handlePushRouteIntent(targetIntent: Intent?) {
    val route = PushNotificationRouter.parseRoute(targetIntent?.extras) ?: return
    PushNotificationRouter.clearRouteExtras(targetIntent)

    when (route.target) {
      PushNotificationRouter.TARGET_TRANSLATIONS -> {
        val i = Intent(this, TranslationManagerActivity::class.java).apply {
          putExtra(TranslationManagerActivity.EXTRA_FORCE_REFRESH, true)
        }
        startActivity(i)
      }
      PushNotificationRouter.TARGET_SURAH -> {
        val surah = route.surah ?: return
        val maxAyah = quranInfo.getNumberOfAyahs(surah).coerceAtLeast(1)
        val clampedAyah = route.ayah.coerceIn(1, maxAyah)
        val page = quranInfo.getPageFromSuraAyah(surah, clampedAyah)
        jumpToAndHighlight(page, surah, clampedAyah)
      }
      PushNotificationRouter.TARGET_JUZ -> {
        val juz = route.juz ?: return
        val page = quranInfo.getStartingPageForJuz(juz)
        jumpTo(page)
      }
      PushNotificationRouter.TARGET_PAGE -> {
        val page = route.page?.coerceIn(1, quranInfo.numberOfPages) ?: return
        jumpTo(page)
      }
      PushNotificationRouter.TARGET_AUDIO -> {
        startActivity(
          Intent(this, com.quran.mobile.feature.downloadmanager.AudioManagerActivity::class.java)
        )
      }
      PushNotificationRouter.TARGET_BOOKMARKS -> {
        indexPager.currentItem = if (isRtl) 0 else BOOKMARKS_LIST
      }
      PushNotificationRouter.TARGET_SEARCH -> {
        startActivity(Intent(this, com.quran.labs.androidquran.SearchActivity::class.java))
      }
      PushNotificationRouter.TARGET_SETTINGS -> {
        startActivity(Intent(this, QuranPreferenceActivity::class.java))
      }
      PushNotificationRouter.TARGET_SHARE_IMAGE,
      PushNotificationRouter.TARGET_SHARE_VIDEO -> {
        val surah = (route.surah ?: 1).coerceIn(1, Constants.SURAS_COUNT)
        val maxAyah = quranInfo.getNumberOfAyahs(surah).coerceAtLeast(1)
        val startAyah = route.ayah.coerceIn(1, maxAyah)
        val endAyah = (route.endAyah ?: startAyah).coerceIn(startAyah, maxAyah)
        val page = quranInfo.getPageFromSuraAyah(surah, startAyah)
        val autoMode = if (route.target == PushNotificationRouter.TARGET_SHARE_VIDEO) {
          PagerActivity.AUTO_SHARE_MODE_VIDEO
        } else {
          PagerActivity.AUTO_SHARE_MODE_IMAGE
        }
        val shareIntent = Intent(this, PagerActivity::class.java).apply {
          putExtra("page", page)
          putExtra(PagerActivity.EXTRA_HIGHLIGHT_SURA, surah)
          putExtra(PagerActivity.EXTRA_HIGHLIGHT_AYAH, startAyah)
          putExtra(PagerActivity.EXTRA_SHARE_END_AYAH, endAyah)
          putExtra(PagerActivity.EXTRA_AUTO_SHARE_MODE, autoMode)
          route.qariId?.let { putExtra(PagerActivity.EXTRA_SHARE_QARI_ID, it) }
          route.backgroundId?.let { putExtra(PagerActivity.EXTRA_SHARE_BACKGROUND_ID, it) }
        }
        startActivity(shareIntent)
      }
      PushNotificationRouter.TARGET_MESSAGE -> {
        val dialogTitle = route.title ?: getString(R.string.app_name)
        val dialogBody = route.message ?: return
        Builder(this)
          .setTitle(dialogTitle)
          .setMessage(dialogBody)
          .setPositiveButton(R.string.push_message_share) { _, _ ->
            val shareText = "$dialogTitle\n\n$dialogBody"
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
              type = "text/plain"
              putExtra(Intent.EXTRA_TEXT, shareText)
            }
            startActivity(Intent.createChooser(sendIntent, dialogTitle))
          }
          .setNegativeButton(android.R.string.ok, null)
          .show()
      }
      PushNotificationRouter.TARGET_URL -> {
        val url = route.url ?: return
        try {
          startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
          Timber.w(e, "Failed to open push URL: %s", url)
        }
      }
      PushNotificationRouter.TARGET_HOME -> Unit
    }
  }

  public override fun onResume() {
    compositeDisposable.add(latestPageObservable.subscribe())
    super.onResume()
    val isRtl = isRtl()
    /*KQACR6 start*/
    if (isRtl != this.isRtl || shouldRecreate) {
      shouldRecreate = false
      /*KQACR6 end*/
      val i = intent
      finish()
      startActivity(i)
    } else {
      compositeDisposable.add(
          Completable.timer(500, MILLISECONDS)
              .observeOn(AndroidSchedulers.mainThread())
              .subscribe {
                try {
                  startService(
                    audioUtils.getAudioIntent(this@QuranActivity, AudioService.ACTION_STOP)
                  )
                } catch (illegalStateException: IllegalStateException) {
                  // do nothing, we might be in the background
                  // onPause should have stopped us from needing this, but it sometimes happens
                }
              }
      )
    }
    isPaused = false
  }

  override fun onPause() {
    compositeDisposable.clear()
    isPaused = true
    super.onPause()
  }

  override fun onDestroy() {
    // only set to handle Android Q memory leaks
    backStackListener?.let {
      supportFragmentManager.removeOnBackStackChangedListener(it)
    }
    super.onDestroy()
  }

  // on back pressed, these are run in reverse order of registration
  private fun registerBackPressedCallbacks() {
    // this block works around a memory leak in Android Q
    // https://issuetracker.google.com/issues/139738913
    if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && isTaskRoot) {
      val enabled = (supportFragmentManager.primaryNavigationFragment?.childFragmentManager?.backStackEntryCount ?: 0) == 0 &&
          supportFragmentManager.backStackEntryCount == 0
      val callback = object : OnBackPressedCallback(enabled) {
        override fun handleOnBackPressed() {
          finishAfterTransition()
        }
      }
      onBackPressedDispatcher.addCallback(this, callback)

      val listener = FragmentManager.OnBackStackChangedListener {
        callback.isEnabled =
          (supportFragmentManager.primaryNavigationFragment?.childFragmentManager?.backStackEntryCount
            ?: 0) == 0 &&
              supportFragmentManager.backStackEntryCount == 0
      }
      backStackListener = listener
      supportFragmentManager.addOnBackStackChangedListener(listener)
    }

    // collapse the search view if it's expanded on back press
    val searchItemExpanded = searchItem?.isActionViewExpanded ?: false
    searchItemCollapserCallback = object : OnBackPressedCallback(searchItemExpanded) {
      override fun handleOnBackPressed() {
        val searchItem = searchItem
        if (searchItem != null && searchItem.isActionViewExpanded) {
          searchItem.collapseActionView()
        }
        // once it's collapsed, disable it
        isEnabled = false
      }
    }

    // clear the action mode if it's active on back press
    val supportActionModeEnabled = supportActionMode != null
    supportActionModeClearingCallback = object : OnBackPressedCallback(supportActionModeEnabled) {
      override fun handleOnBackPressed() {
        supportActionMode?.finish()
      }
    }
  }

  private fun isRtl(): Boolean {
    return settings.isArabicNames || QuranUtils.isRtl()
  }

  override fun onCreateOptionsMenu(menu: Menu): Boolean {
    super.onCreateOptionsMenu(menu)
    val inflater = menuInflater
    inflater.inflate(R.menu.home_menu, menu)
    searchItem = menu.findItem(R.id.search)
    SearchViewStyler.configure(
      activity = this,
      menu = menu,
      searchItem = searchItem,
      hasAlwaysDarkToolbarSurface = false,
      expandToFullToolbarWidth = true,
      onExpandChanged = { expanded -> searchItemCollapserCallback.isEnabled = expanded }
    )

    // Add additional injected screens (if any)
    extraScreens
      .sortedBy { it.order }
      .forEach { menu.add(Menu.NONE, it.id, Menu.NONE, it.titleResId) }

    return true
  }

  override fun onPrepareOptionsMenu(menu: Menu): Boolean {
    val nightModeItem = menu.findItem(R.id.night_mode)
    if (nightModeItem != null) {
      val isDark = settings.isAppInDarkMode
      nightModeItem.isChecked = isDark
      nightModeItem.setIcon(if (isDark) R.drawable.ic_night_mode else R.drawable.ic_day_mode)
    }
    return super.onPrepareOptionsMenu(menu)
  }

  override fun onOptionsItemSelected(item: MenuItem): Boolean {
    when (val itemId = item.itemId) {
      R.id.settings -> {
        startActivity(Intent(this, QuranPreferenceActivity::class.java))
      }
      R.id.language -> {
        showLanguageDialog()
      }
      R.id.night_mode -> {
        val targetDark = !settings.isAppInDarkMode
        val nextAppTheme = if (targetDark) "dark" else "light"
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
          .edit()
          .putString(com.quran.labs.androidquran.data.Constants.PREF_APP_THEME, nextAppTheme)
          .apply()
        QuranApplication.applyAppTheme(nextAppTheme)
      }
      R.id.page_type -> {
        startActivity(Intent(this, com.quran.labs.androidquran.pageselect.PageSelectActivity::class.java))
      }
      R.id.last_page -> {
        jumpToLastPage()
      }
      /*R.id.tajweed -> {
        startActivity(Intent(this, TajweedActivity::class.java))
      }*/
      R.id.help -> {
        startActivity(Intent(this, HelpActivity::class.java))
      }
      R.id.about -> {
        startActivity(Intent(this, AboutUsActivity::class.java))
      }
      R.id.jump -> {
        gotoPageDialog()
      }
      R.id.other_apps -> {
        val intent = Intent(Intent.ACTION_VIEW)
        intent.data = Uri.parse("market://search?q=pub:Muslim Akhi") /*KQACR9*/
        if (packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) == null) {
          intent.data = Uri.parse("https://play.google.com/store/search?q=pub:Muslim Akhi") /*KQACR9*/
        }
        startActivity(intent)
      }
      else -> {
        val handled = extraScreens.firstOrNull { it.id == itemId }?.onClick(this) ?: false
        return handled || super.onOptionsItemSelected(item)
      }
    }
    return true
  }

  override fun onSupportActionModeFinished(mode: ActionMode) {
    supportActionMode = null
    supportActionModeClearingCallback.isEnabled = false
    super.onSupportActionModeFinished(mode)
  }

  override fun onSupportActionModeStarted(mode: ActionMode) {
    supportActionMode = mode
    supportActionModeClearingCallback.isEnabled = true
    super.onSupportActionModeStarted(mode)
  }

  override fun onSaveInstanceState(outState: Bundle) {
    outState.putBoolean(
        SI_SHOWED_UPGRADE_DIALOG,
        showedTranslationUpgradeDialog
    )
    super.onSaveInstanceState(outState)
  }

  private fun jumpToLastPage() {
    compositeDisposable.add(
        latestPageObservable
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe { recentPage: Int ->
              jumpTo(
                  if (recentPage == Constants.NO_PAGE) 1 else recentPage
              )
            }
    )
  }

  private fun updateTranslationsListAsNeeded() {
   /* if (!updatedTranslations) {*/
      translationManagerPresenter.checkForUpdates()
     /* updatedTranslations = true
    }*/
  }

  private fun showTranslationsUpgradeDialog() {
    showedTranslationUpgradeDialog = true

    val builder = Builder(this)
    builder.setMessage(R.string.translation_updates_available)
    builder.setCancelable(false)
    builder.setPositiveButton(R.string.translation_dialog_yes) { dialog: DialogInterface, _: Int ->
      dialog.dismiss()
      upgradeDialog = null
      launchTranslationActivity()
    }

    builder.setNegativeButton(R.string.translation_dialog_later) { dialog: DialogInterface, _: Int ->
      dialog.dismiss()
      upgradeDialog = null
      // pretend we don't have updated translations.  we'll
      // check again after 1 day.TODO
      settings.setHaveUpdatedTranslations(false)
    }

    val dialog = builder.create()
    dialog.show()
    upgradeDialog = dialog
  }

  private fun launchTranslationActivity() {
    val i = Intent(this, TranslationManagerActivity::class.java)
    startActivity(i)
  }

  private fun copyAssetDatabaseIfMissing(databaseDir: File, fileName: String) {
    val dbFile = File(databaseDir, fileName)
    if (dbFile.exists()) return
    val availableAssets = assets.list("") ?: return
    if (!availableAssets.contains(fileName)) return

    if (!databaseDir.exists()) {
      databaseDir.mkdirs()
    }
    val tempFile = File(databaseDir, "$fileName.tmp")
    assets.open(fileName).use { input ->
      tempFile.outputStream().use { output ->
        input.copyTo(output)
      }
    }
    if (!dbFile.exists()) {
      tempFile.renameTo(dbFile)
    } else {
      tempFile.delete()
    }
  }

  private fun checkAndAutoDownloadTranslation() {
    val databaseDir = quranFileUtils.getQuranDatabaseDirectory()

    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
      try {
        copyAssetDatabaseIfMissing(databaseDir, "quran.kannada.hamzah.db")
        copyAssetDatabaseIfMissing(
          databaseDir,
          com.quran.labs.androidquran.data.QuranDataProvider.QURAN_ARABIC_DATABASE
        )

        val existing = translationsDataSource.translations().value.orEmpty()
        val staleIds = existing
          .filter { it.filename == "quran.kannada.hamzah.db" && it.id != 1L }
          .map { it.id }
        if (staleIds.isNotEmpty()) {
          translationsDataSource.removeTranslationsById(staleIds)
        }

        if (existing.none {
            it.id == 1L &&
              it.filename == "quran.kannada.hamzah.db" &&
              it.version >= 15 &&
              it.minimumVersion >= 5
          }) {
          translationsDataSource.updateTranslations(
            listOf(
              com.quran.mobile.translation.model.LocalTranslation(
                id = 1,
                filename = "quran.kannada.hamzah.db",
                name = "ಕಿಂಗ್ ಫಹದ್ ಕುರ್ ಆನ್ ಪ್ರಿಂಟಿಂಗ್ ಕಾಂಪ್ಲೆಕ್ಸ್ . ಮದೀನಾ, ಸೌದಿ ಅರೇಬಿಯಾ",
                translator = "ಹಂಝಾ ಪುತ್ತೂರು ",
                translatorForeign = null,
                url = "https://quran-files.hisnulmuslimdua.com/data/databases/quran.kannada.hamzah.db.zip",
                languageCode = "kn",
                version = 15,
                minimumVersion = 5,
                displayOrder = 1
              )
            )
          )
          settings.setHaveUpdatedTranslations(false)
        }

        if (settings.activeTranslations.isEmpty()) {
          settings.activeTranslations = setOf("quran.kannada.hamzah.db")
        }
        settings.setDidAttemptTranslationDownload(true)
      } catch (e: Exception) {
        Timber.e(e, "Failed to install bundled databases")
      }
    }
  }

  override fun jumpTo(page: Int) {
    val i = Intent(this, PagerActivity::class.java)
    i.putExtra("page", page)
    i.putExtra(PagerActivity.EXTRA_JUMP_TO_TRANSLATION, settings.wasShowingTranslation)
    startActivity(i)
  }

  override fun jumpToAndHighlight(page: Int, sura: Int, ayah: Int) {
    val i = Intent(this, PagerActivity::class.java)
    i.putExtra("page", page)
    i.putExtra(PagerActivity.EXTRA_HIGHLIGHT_SURA, sura)
    i.putExtra(PagerActivity.EXTRA_HIGHLIGHT_AYAH, ayah)
    startActivity(i)
  }

  private fun gotoPageDialog() {
    if (!isPaused) {
      val fm = supportFragmentManager
      val jumpDialog = JumpFragment()
      jumpDialog.show(fm, JumpFragment.TAG)
    }
  }

  private fun showLanguageDialog() {
    LanguageDialogHelper.show(this, settings)
  }

  fun addTag() {
    if (!isPaused) {
      val fm = supportFragmentManager
      val addTagDialog = AddTagDialog()
      addTagDialog.show(fm, AddTagDialog.TAG)
    }
  }

  fun editTag(id: Long, name: String?) {
    if (!isPaused) {
      val fm = supportFragmentManager
      val addTagDialog = newInstance(id, name!!)
      addTagDialog.show(fm, AddTagDialog.TAG)
    }
  }

  fun tagBookmarks(ids: LongArray?) {
    if (ids != null && ids.size == 1) {
      tagBookmark(ids[0])
      return
    }

    if (!isPaused) {
      val fm = supportFragmentManager
      val tagBookmarkDialog = TagBookmarkDialog.newInstance(ids)
      tagBookmarkDialog.show(fm, TagBookmarkDialog.TAG)
    }
  }

  private fun tagBookmark(id: Long) {
    if (!isPaused) {
      val fm = supportFragmentManager
      val tagBookmarkDialog = TagBookmarkDialog.newInstance(id)
      tagBookmarkDialog.show(fm, TagBookmarkDialog.TAG)
    }
  }

  override fun onAddTagSelected() {
    val fm = supportFragmentManager
    val dialog = AddTagDialog()
    dialog.show(fm, AddTagDialog.TAG)
  }

  private inner class PagerAdapter(fm: FragmentManager) :
      FragmentPagerAdapter(fm) {

    override fun getCount() = 3

    override fun getItem(position: Int): Fragment {
      var pos = position
      if (isRtl) {
        pos = abs(position - 2)
      }
      return when (pos) {
        SURA_LIST -> SuraListFragment.newInstance()
        JUZ2_LIST -> JuzListFragment.newInstance()
        BOOKMARKS_LIST -> BookmarksFragment.newInstance()
        else -> BookmarksFragment.newInstance()
      }
    }

    override fun getItemId(position: Int): Long {
      val pos = if (isRtl) abs(position - 2) else position
      return when (pos) {
        SURA_LIST -> SURA_LIST.toLong()
        JUZ2_LIST -> JUZ2_LIST.toLong()
        BOOKMARKS_LIST -> BOOKMARKS_LIST.toLong()
        else -> BOOKMARKS_LIST.toLong()
      }
    }

    override fun getPageTitle(position: Int): CharSequence {
      val resId = if (isRtl) ARABIC_TITLES[position] else TITLES[position]
      return getString(resId)
    }
  }

  companion object {
    var shouldRecreate = false/*KQACR6*/
    private val TITLES = intArrayOf(
        R.string.quran_sura,
        R.string.quran_juz2,
        R.string.menu_bookmarks
    )
    private val ARABIC_TITLES = intArrayOf(
        R.string.menu_bookmarks,
        R.string.quran_juz2,
        R.string.quran_sura
    )
    const val EXTRA_SHOW_TRANSLATION_UPGRADE = "transUp"
    private const val PREF_REQUESTED_PUSH_NOTIFICATION_PERMISSION =
      "pref_requested_push_notification_permission"
    private const val SI_SHOWED_UPGRADE_DIALOG = "si_showed_dialog"
    private const val SURA_LIST = 0
    private const val JUZ2_LIST = 1
    private const val BOOKMARKS_LIST = 2
    private var updatedTranslations = false
  }
}
