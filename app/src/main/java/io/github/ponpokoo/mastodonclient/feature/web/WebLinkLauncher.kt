package io.github.ponpokoo.mastodonclient.feature.web

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri

/** Opens browsing links only. Page navigation and intent: links belong to the browser. */
internal class WebLinkLauncher(
    private val context: Context,
    private val customTabsPackage: () -> String? = { findCustomTabsPackage(context) },
) {
    /** Restrict resolution to browser apps, bypassing app links and Custom Tabs preferences. */
    fun openInBrowser(uri: Uri): Boolean {
        if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) return false
        return tryStart {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE).apply {
                selector = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
            })
        }
    }

    fun open(uri: Uri, inApp: Boolean, preferNonBrowser: Boolean = false): Boolean {
        if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) return false

        if (preferNonBrowser && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Intent.ACTION_VIEW, uri)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
            if (tryStart { context.startActivity(intent) }) return true
        }

        if (inApp) {
            val browserPackage = customTabsPackage()
            if (browserPackage != null) {
                val tab = CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .setShareState(CustomTabsIntent.SHARE_STATE_ON)
                    // Do not opt initial redirects into external default handling.
                    // The browser owns the policy for subsequent navigation.
                    .setSendToExternalDefaultHandlerEnabled(false)
                    .build()
                tab.intent.setPackage(browserPackage)
                // Use the calling Activity's task so closing the tab returns to the same screen.
                if (tryStart { tab.launchUrl(context, uri) }) return true
            }
        }

        // Non-supporting browsers and unavailable providers use Android's normal URL handling.
        return tryStart {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
        }
    }

    private fun tryStart(action: () -> Unit): Boolean = try {
        action()
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

@Suppress("DEPRECATION")
private fun findCustomTabsPackage(context: Context): String? {
    val browserIntent = Intent(Intent.ACTION_VIEW, "https://www.example.com".toUri())
        .addCategory(Intent.CATEGORY_BROWSABLE)
    val candidates = context.packageManager
        .queryIntentActivities(browserIntent, PackageManager.MATCH_DEFAULT_ONLY)
        .map { it.activityInfo.packageName }
        .distinct()
    // AndroidX prefers the user's default browser, then another supporting browser.
    return CustomTabsClient.getPackageName(context, candidates)
}
