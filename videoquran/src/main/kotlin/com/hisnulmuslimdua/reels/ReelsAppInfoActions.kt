package com.hisnulmuslimdua.reels

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    ),
    DataSourceCredit(
      title = "Tanzil Project",
      summary = "Verified Quran text & translations",
      url = "https://tanzil.net"
    )
  )
}

@Composable
fun AboutUsDialog(
  palette: ReelsUiPalette,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val versionLabel = remember(context) {
    runCatching {
      context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: BuildConfig.VERSION_NAME
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.cardSurface,
    titleContentColor = palette.textPrimary,
    textContentColor = palette.textSecondary,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Surface(
          shape = CircleShape,
          color = palette.emeraldAccent.copy(alpha = 0.14f),
          modifier = Modifier.size(36.dp)
        ) {
          Icon(
            imageVector = Icons.Filled.Info,
            contentDescription = null,
            tint = palette.emeraldAccent,
            modifier = Modifier.padding(8.dp)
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
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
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
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text(
          text = stringResource(R.string.reels_about_close),
          color = palette.emeraldAccent,
          fontWeight = FontWeight.SemiBold
        )
      }
    }
  )
}

@Composable
fun AboutSourcesDialog(
  palette: ReelsUiPalette,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = palette.cardSurface,
    titleContentColor = palette.textPrimary,
    textContentColor = palette.textSecondary,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.Public,
          contentDescription = null,
          tint = palette.emeraldAccent,
          modifier = Modifier.size(22.dp)
        )
        Text(
          text = stringResource(R.string.reels_about_sources_title),
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          color = palette.textPrimary
        )
      }
    },
    text = {
      Column(
        modifier = Modifier
          .heightIn(max = 380.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
          text = stringResource(R.string.reels_about_sources_intro),
          fontSize = 12.5.sp,
          lineHeight = 18.sp,
          color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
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
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text(
          text = stringResource(R.string.reels_about_close),
          color = palette.emeraldAccent,
          fontWeight = FontWeight.SemiBold
        )
      }
    }
  )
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
