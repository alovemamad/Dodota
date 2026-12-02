package ir.mmd.dodota.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast

object TelegramHelper {

    private const val TAG = "TelegramHelper"
    const val TELEGRAM_USERNAME = "momo1f"

    fun openTelegramSupport(context: Context) {
        openTelegramProfile(context, TELEGRAM_USERNAME)
    }

    fun openTelegramProfile(context: Context, username: String) {
        val targetUsername = username.removePrefix("@")
        try {
            val telegramIntent = Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=$targetUsername"))
            telegramIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(telegramIntent)
        } catch (e: Exception) {
            Log.d(TAG, "Telegram app intent failed; falling back to browser", e)
            try {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/$targetUsername"))
                browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(browserIntent)
            } catch (browserEx: Exception) {
                Log.w(TAG, "Browser intent for Telegram failed", browserEx)
                Toast.makeText(context, context.getString(ir.mmd.dodota.R.string.telegram_not_found_toast), Toast.LENGTH_LONG).show()
            }
        }
    }
}
