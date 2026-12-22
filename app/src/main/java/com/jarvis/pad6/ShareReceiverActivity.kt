package com.jarvis.pad6

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Handles Android ACTION_SEND (text, URLs, screenshots/images) from any Xiaomi Pad 6 app
 * and forwards them into JARVIS Command Deck for instant analysis or multi-AI handoff.
 */
class ShareReceiverActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (applicationContext as JarvisApp).container
        val type = intent?.type.orEmpty()

        when {
            type.startsWith("text/") -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
                if (sharedText.isNotBlank()) {
                    container.processUserInput("Analyze this shared content:\n\n$sharedText", fromVoice = false)
                }
                openMain()
            }

            type.startsWith("image/") -> {
                val imageUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (imageUri != null) {
                    CoroutineScope(Dispatchers.IO).launch {
                        val bytes = runCatching { contentResolver.openInputStream(imageUri)?.use { it.readBytes() } }.getOrNull()
                        val b64 = bytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
                        runOnUiThread {
                            container.processUserInput(
                                rawText = "Analyze this screenshot / image from my Xiaomi Pad 6.",
                                fromVoice = false,
                                imageBase64 = b64,
                                imageMimeType = type.ifBlank { "image/jpeg" }
                            )
                            openMain()
                        }
                    }
                } else {
                    openMain()
                }
            }

            else -> openMain()
        }
    }

    private fun openMain() {
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        )
        finish()
    }
}
