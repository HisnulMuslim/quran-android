package com.hisnulmuslimdua.reels

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import java.util.Locale

data class DataSourceCredit(
  val title: String,
  val summary: String,
  val url: String
)

object ReelsAppInfoActions {
  const val PUBLISHER_NAME = "Muslim Akhi"
  const val WEBSITE_URL = "https://quran.hisnulmuslimdua.com/"
  const val PRIVACY_POLICY_URL = "https://hisnulmuslimdua.com/privacy"

  fun productionPackageId(context: Context): String =
    context.packageName.removeSuffix(".debug")

  fun playStoreWebUrl(context: Context): String =
    "https://play.google.com/store/apps/details?id=${productionPackageId(context)}"

  fun moreAppsMarketUrl(): String =
    "market://search?q=pub:$PUBLISHER_NAME"

  fun moreAppsWebUrl(): String =
    "https://play.google.com/store/search?q=pub:$PUBLISHER_NAME"

  fun buildSupportMailtoUri(context: Context): Uri {
    val pkg = context.packageName
    val pi = runCatching { context.packageManager.getPackageInfo(pkg, 0) }.getOrNull()
    val versionName = pi?.versionName ?: BuildConfig.VERSION_NAME
    val versionCode = pi?.let { PackageInfoCompat.getLongVersionCode(it) } ?: BuildConfig.VERSION_CODE.toLong()
    val device = "${Build.MANUFACTURER} ${Build.MODEL}"
    val androidInfo = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
    val locale = Locale.getDefault().toString()

    val toEmail = context.getString(R.string.reels_contact_email).trim()
    val subject = "${context.getString(R.string.reels_contact_email_subject)} | #${(100000..999999).random()}"
    val body = """
(Write your message here)

--- Debug info ---
App: $versionName ($versionCode)
Package: $pkg
OS: $androidInfo
Device: $device
Locale: $locale
""".trim()

    return (
      "mailto:$toEmail" +
        "?subject=${Uri.encode(subject)}" +
        "&body=${Uri.encode(body)}"
      ).toUri()
  }

  fun openContactUs(context: Context) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
      data = buildSupportMailtoUri(context)
    }
    try {
      context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
      Toast.makeText(context, R.string.reels_no_email_app_found, Toast.LENGTH_LONG).show()
    }
  }

  fun openRateApp(context: Context) {
    val pkg = productionPackageId(context)
    val marketIntent = Intent(Intent.ACTION_VIEW, "market://details?id=$pkg".toUri())
    if (runCatching { context.startActivity(marketIntent) }.isSuccess) return
    openUrl(context, playStoreWebUrl(context))
  }

  fun buildShareAppText(context: Context): String =
    context.getString(R.string.reels_share_app_message, WEBSITE_URL)

  fun shareApp(context: Context) {
    val message = buildShareAppText(context)
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.app_name))
      putExtra(Intent.EXTRA_TEXT, message)
    }
    runCatching {
      context.startActivity(
        Intent.createChooser(sendIntent, context.getString(R.string.reels_share_app_title))
      )
    }
  }

  fun openMoreApps(context: Context) {
    val marketIntent = Intent(Intent.ACTION_VIEW, moreAppsMarketUrl().toUri())
    if (runCatching { context.startActivity(marketIntent) }.isSuccess) return
    openUrl(context, moreAppsWebUrl())
  }

  fun openUrl(context: Context, url: String) {
    runCatching {
      context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    }
  }

  val dataSourceCredits: List<DataSourceCredit> = listOf(
    DataSourceCredit(
      title = "Quran.com",
      summary = "Open-source Android Quran project foundation & word-by-word timing metadata",
      url = "https://quran.com"
    ),
    DataSourceCredit(
      title = "King Fahd Quran Printing Complex",
      summary = "Uthmani Madani script typography and Mushaf text foundation",
      url = "https://github.com/quran/quran.com-images"
    ),
    DataSourceCredit(
      title = "QuranicAudio",
      summary = "Gapless MP3 Quran recitations across Qaris",
      url = "https://quranicaudio.com"
    ),
    DataSourceCredit(
      title = "EveryAyah",
      summary = "Verse-by-verse Quran audio recitations",
      url = "https://everyayah.com"
    ),
    DataSourceCredit(
      title = "Electronic Moshaf Project (KSU)",
      summary = "Arabic Tafaseer and multi-language translation sources",
      url = "https://quran.ksu.edu.sa"
    ),
    DataSourceCredit(
      title = "Noble Quran Encyclopedia (QuranEnc)",
      summary = "Verified translations across multiple languages",
      url = "https://quranenc.com"
    )
  )
}

@Composable
fun AboutScreen(
  palette: ReelsUiPalette,
  onDismiss: () -> Unit
) {
  BackHandler(onBack = onDismiss)
  val context = LocalContext.current
  val versionLabel = remember(context) {
    runCatching {
      context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: BuildConfig.VERSION_NAME
  }

  Surface(
    modifier = Modifier.fillMaxSize(),
    color = palette.background,
    contentColor = palette.textPrimary
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Surface(color = palette.toolbarBg) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .padding(start = 6.dp, end = 12.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
            Icon(
              Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.reels_about_close),
              tint = palette.textPrimary
            )
          }
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(R.string.reels_about_us_title),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
        }
      }

      HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)

      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Surface(
            shape = CircleShape,
            color = palette.emeraldAccent.copy(alpha = 0.14f),
            modifier = Modifier.size(42.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Info,
              contentDescription = null,
              tint = palette.emeraldAccent,
              modifier = Modifier.padding(10.dp)
            )
          }
          Column {
            Text(
              text = stringResource(R.string.app_name),
              fontSize = 18.sp,
              fontWeight = FontWeight.Bold,
              color = palette.textPrimary
            )
            Text(
              text = stringResource(R.string.reels_about_version_format, versionLabel),
              fontSize = 12.sp,
              color = palette.textSecondary
            )
          }
        }

        Text(
          text = stringResource(R.string.reels_about_us_body),
          fontSize = 13.5.sp,
          lineHeight = 20.sp,
          color = palette.textPrimary
        )
        Text(
          text = stringResource(R.string.reels_about_us_publisher),
          fontSize = 12.5.sp,
          lineHeight = 18.sp,
          color = palette.textSecondary
        )

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = palette.surfaceElevated,
          border = BorderStroke(1.dp, palette.cardStroke)
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            AboutLinkRow(
              title = stringResource(R.string.reels_about_website_label),
              subtitle = ReelsAppInfoActions.WEBSITE_URL,
              palette = palette,
              onClick = { ReelsAppInfoActions.openUrl(context, ReelsAppInfoActions.WEBSITE_URL) }
            )
            HorizontalDivider(color = palette.rowDivider, thickness = 0.7.dp)
            AboutLinkRow(
              title = stringResource(R.string.reels_about_privacy_label),
              subtitle = ReelsAppInfoActions.PRIVACY_POLICY_URL,
              palette = palette,
              onClick = { ReelsAppInfoActions.openUrl(context, ReelsAppInfoActions.PRIVACY_POLICY_URL) }
            )
          }
        }

        HorizontalDivider(color = palette.rowDivider, thickness = 0.8.dp)

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.Public,
            contentDescription = null,
            tint = palette.emeraldAccent,
            modifier = Modifier.size(20.dp)
          )
          Text(
            text = stringResource(R.string.reels_about_sources_title),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
          )
        }
        Text(
          text = stringResource(R.string.reels_about_sources_intro),
          fontSize = 12.5.sp,
          lineHeight = 18.sp,
          color = palette.textSecondary
        )

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = palette.surfaceElevated,
          border = BorderStroke(1.dp, palette.cardStroke)
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            ReelsAppInfoActions.dataSourceCredits.forEachIndexed { index, credit ->
              if (index > 0) {
                HorizontalDivider(color = palette.rowDivider, thickness = 0.7.dp)
              }
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .clickable { ReelsAppInfoActions.openUrl(context, credit.url) }
                  .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Text(
                    text = credit.title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    modifier = Modifier.weight(1f)
                  )
                  Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(16.dp)
                  )
                }
                Text(
                  text = credit.summary,
                  fontSize = 11.5.sp,
                  lineHeight = 15.5.sp,
                  color = palette.textSecondary
                )
                Text(
                  text = credit.url,
                  fontSize = 11.sp,
                  color = palette.emeraldAccent
                )
              }
            }
          }
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = palette.surfaceElevated,
          border = BorderStroke(1.dp, palette.cardStroke),
          modifier = Modifier
            .fillMaxWidth()
            .clickable { ReelsAppInfoActions.openContactUs(context) }
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Email,
              contentDescription = null,
              tint = palette.iconNeutral,
              modifier = Modifier.size(19.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.reels_contact_us_title),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
              )
              Text(
                text = stringResource(R.string.reels_contact_email),
                fontSize = 11.5.sp,
                color = palette.textSecondary
              )
            }
            Icon(
              imageVector = Icons.Filled.ChevronRight,
              contentDescription = null,
              tint = palette.textSecondary,
              modifier = Modifier.size(16.dp)
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AboutLinkRow(
  title: String,
  subtitle: String,
  palette: ReelsUiPalette,
  onClick: () -> Unit
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.textPrimary
      )
      Text(
        text = subtitle,
        fontSize = 11.5.sp,
        color = palette.emeraldAccent
      )
    }
    Icon(
      imageVector = Icons.Filled.ChevronRight,
      contentDescription = null,
      tint = palette.textSecondary,
      modifier = Modifier.size(16.dp)
    )
  }
}
