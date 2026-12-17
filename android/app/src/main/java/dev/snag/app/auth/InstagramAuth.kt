package dev.snag.app.auth

import android.webkit.CookieManager
import android.webkit.WebStorage

/**
 * Instagram session state lives only in the app's WebView cookie jar.
 * We never see or store the password; signing out removes the cookies.
 */
object InstagramAuth {
    const val COOKIE_URL = "https://www.instagram.com"
    const val LOGIN_URL = "https://www.instagram.com/accounts/login/"

    fun isSignedIn(): Boolean {
        val cookies = CookieManager.getInstance().getCookie(COOKIE_URL) ?: return false
        return cookies.split(';').any { part ->
            val kv = part.trim().split('=', limit = 2)
            kv.size == 2 && kv[0] == "sessionid" && kv[1].isNotBlank()
        }
    }

    fun signOut() {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies(null)
        cm.flush()
        WebStorage.getInstance().deleteAllData()
    }
}
