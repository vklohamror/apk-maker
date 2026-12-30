package com.example.webapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : ComponentActivity() {

    private lateinit var webView: WebView
    private val channelId = "drexova_notifications"
    private val notificationPermissionCode = 101
    private var pendingLoginTicket: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        createNotificationChannel()
        requestNotificationPermission()

        webView = WebView(this)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = false

        webView.addJavascriptInterface(
            NativeAuth(),
            "DrexovaNativeAuth"
        )

        webView.addJavascriptInterface(
            NativeNotifications(),
            "DrexovaNative"
        )

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                deliverPendingTicket()
            }
        }

        setContentView(webView)
        handleDeepLink(intent)

        webView.loadUrl("https://drexova.in/apk-maker/")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val uri = intent?.data ?: return

        if (
            uri.scheme != "drexova-apkmaker" ||
            uri.host != "auth"
        ) return

        val ticket = uri.getQueryParameter("ticket") ?: return

        if (!ticket.matches(Regex("^[a-f0-9]{64}$"))) {
            return
        }

        pendingLoginTicket = ticket
        deliverPendingTicket()
    }

    private fun deliverPendingTicket() {
        val ticket = pendingLoginTicket ?: return

        if (!::webView.isInitialized) return

        pendingLoginTicket = null

        webView.post {
            webView.evaluateJavascript(
                "window.drexovaHandleLoginTicket && " +
                "window.drexovaHandleLoginTicket('$ticket');",
                null
            )
        }
    }

    inner class NativeAuth {

        @JavascriptInterface
        fun isNative(): Boolean = true

        @JavascriptInterface
        fun startLogin() {
            runOnUiThread {
                try {
                    val loginUrl =
                        "https://drexova.in/apk-maker/?drexova_external_login=1"

                    startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(loginUrl))
                    )
                } catch (_: Exception) {
                    webView.evaluateJavascript(
                        "if(window.showToast) showToast('Google Login नहीं खुला।', true);",
                        null
                    )
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                channelId,
                "DREXOVA Notifications",
                android.app.NotificationManager.IMPORTANCE_DEFAULT
            )

            channel.description = "APK Maker notifications"

            val manager = getSystemService(
                android.app.NotificationManager::class.java
            )

            manager.createNotificationChannel(channel)
        }
    }

    private fun requestNotificationPermission() {
        if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                notificationPermissionCode
            )
        }
    }

    inner class NativeNotifications {

        @JavascriptInterface
        fun showNotification(title: String, message: String) {
            runOnUiThread {
                if (
                    Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    requestNotificationPermission()
                    return@runOnUiThread
                }

                val notification = NotificationCompat.Builder(
                    this@MainActivity,
                    channelId
                )
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(title)
                    .setContentText(message)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()

                NotificationManagerCompat.from(this@MainActivity)
                    .notify(1001, notification)
            }
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
