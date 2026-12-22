package com.jarvis.pad6.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import com.jarvis.pad6.model.AiProvider
import com.jarvis.pad6.model.OpenTargetPreference

/**
 * 100% TOS-safe, ban-safe Sign-In Portal launcher.
 * Never scrapes cookies, spoofs client IDs, or routes consumer subscriptions through unauthorized proxies.
 * Uses Chrome Custom Tabs (supports Google OAuth natively without disallowed_useragent errors)
 * or official installed native apps via Intent/Share handoff.
 */
object PortalAuthLauncher {

    fun isNativeAppInstalled(context: Context, provider: AiProvider): Boolean {
        val pkg = provider.androidPackage ?: return false
        return runCatching {
            context.packageManager.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            true
        }.getOrElse {
            runCatching {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(pkg, 0)
                true
            }.getOrDefault(false)
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun readClipboard(context: Context): String {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val item = cm.primaryClip?.getItemAt(0) ?: return ""
        return item.coerceToText(context)?.toString().orEmpty()
    }

    /**
     * Opens the official sign-in page for the selected AI using Chrome Custom Tabs
     * so the user's real browser cookies & Google/Apple/SSO passkeys work seamlessly.
     */
    fun openSignInCustomTab(context: Context, url: String) {
        openCustomTabInternal(context, url, overlaySheet = false)
    }

    /**
     * Opens a partial-height Chrome Custom Tab overlay sheet right on top of JARVIS
     * so Google OAuth / passkey sign-in feels seamless inside the same app.
     */
    fun openSignInOverlaySheet(context: Context, url: String) {
        openCustomTabInternal(context, url, overlaySheet = true)
    }

    private fun openCustomTabInternal(context: Context, url: String, overlaySheet: Boolean) {
        if (url.isBlank()) return
        val uri = Uri.parse(url)
        val colorParams = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(0xFF070B12.toInt())
            .setSecondaryToolbarColor(0xFF0E1522.toInt())
            .build()

        runCatching {
            val builder = CustomTabsIntent.Builder()
                .setDefaultColorSchemeParams(colorParams)
                .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
                .setShowTitle(true)
                .setUrlBarHidingEnabled(true)

            if (overlaySheet) {
                val heightPx = (context.resources.displayMetrics.heightPixels * 0.84f).toInt()
                builder.setInitialActivityHeightPx(heightPx, CustomTabsIntent.ACTIVITY_HEIGHT_ADJUSTABLE)
            }

            val customTabsIntent = builder.build()
            customTabsIntent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            customTabsIntent.launchUrl(context, uri)
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.onFailure {
                Toast.makeText(context, "Could not open browser for $url", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * Opens the official native Android app (ChatGPT, Claude, Gemini) if installed,
     * optionally sending text directly via ACTION_SEND.
     */
    fun launchNativeApp(context: Context, provider: AiProvider, promptToSend: String? = null): Boolean {
        val pkg = provider.androidPackage ?: return false
        if (!promptToSend.isNullOrBlank()) {
            copyToClipboard(context, "JARVIS Prompt", promptToSend)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, promptToSend)
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (shareIntent.resolveActivity(context.packageManager) != null) {
                runCatching {
                    context.startActivity(shareIntent)
                    Toast.makeText(context, "Prompt sent to ${provider.shortName}", Toast.LENGTH_SHORT).show()
                    return true
                }
            }
        }

        val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launch)
            if (!promptToSend.isNullOrBlank()) {
                Toast.makeText(context, "Prompt copied — paste in ${provider.shortName}", Toast.LENGTH_SHORT).show()
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Dispatches a prompt safely to the user's preferred signed-in session (App / Custom Tab / In-App Portal).
     * Returns a short status message.
     */
    fun dispatchPromptToPortal(
        context: Context,
        provider: AiProvider,
        prompt: String,
        preferredTarget: OpenTargetPreference,
        onOpenInAppPortal: (AiProvider, String) -> Unit
    ): String {
        copyToClipboard(context, "JARVIS → ${provider.shortName}", prompt)
        return when (preferredTarget) {
            OpenTargetPreference.NATIVE_APP -> {
                if (launchNativeApp(context, provider, prompt)) {
                    "Opened ${provider.shortName} app with prompt ready."
                } else {
                    openSignInCustomTab(context, provider.webUrl)
                    "Copied prompt and opened ${provider.shortName} in Chrome Tab."
                }
            }

            OpenTargetPreference.IN_APP_PORTAL -> {
                if (provider.supportsEmbeddedLogin) {
                    onOpenInAppPortal(provider, prompt)
                    "Copied prompt and opened ${provider.shortName} inside Split Portal."
                } else {
                    openSignInCustomTab(context, provider.webUrl)
                    "Google requires Chrome Tab for safe sign-in — copied prompt and opened ${provider.shortName}."
                }
            }

            OpenTargetPreference.CUSTOM_TAB -> {
                openSignInCustomTab(context, provider.webUrl)
                "Copied prompt and opened ${provider.shortName} in Chrome Tab — just paste & send."
            }
        }
    }
}
