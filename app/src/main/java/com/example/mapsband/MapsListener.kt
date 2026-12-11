package com.example.mapsband

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class MapsListener : NotificationListenerService() {
    private var lastKey = ""
    private var lastMark = Int.MAX_VALUE
    private var lastDist = ""
    private val handler = Handler(Looper.getMainLooper())
    private val clearRunnable = Runnable {
        Notify.clear(this@MapsListener)
        lastKey = ""
        lastMark = Int.MAX_VALUE
        lastDist = ""
    }
    private val distRe = Regex("""^\s*(\d+(?:[.,]\d+)?)\s*(km|mi|ft|m)\b""", RegexOption.IGNORE_CASE)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.google.android.apps.maps") return
        handler.removeCallbacks(clearRunnable)
        val n = sbn.notification
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()

        val titleIsDist = distRe.containsMatchIn(title)
        val textIsDist = distRe.containsMatchIn(text)
        val distText = when { titleIsDist -> title; textIsDist -> text; else -> "" }
        val street = if (textIsDist) title else if (titleIsDist) text else title
        val meters = toMeters(distText)

        val bits = iconDrawable(n)?.let { Icons.bitsOf(it) }
        val store = Store(this)
        var label: String? = null
        if (bits != null) {
            label = store.match(bits)
            if (label == null) store.addUnknown(bits) // chờ bạn đặt tên trong app
        }
        if (meters == null && label == null) return // không phải thông báo dẫn đường

        val prefs = Prefs(this)
        val mark = if (meters == null) Int.MAX_VALUE else prefs.bucket(meters)
        val key = "${label.orEmpty()}|$street"
        val send = if (prefs.followMaps) key != lastKey || distText != lastDist
                   else key != lastKey || mark < lastMark
        lastKey = key
        lastMark = mark
        lastDist = distText
        if (!send) return

        val step = label?.let { Steps.get(this, it) ?: Step("•", it.lowercase(), "") }
        val title2 = step?.title(distText) ?: if (distText.isEmpty()) "Tiếp theo" else "$distText nữa"
        val body = step?.body(street) ?: street
        Notify.post(this, title2, body)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.google.android.apps.maps") return
        // Chờ 8 giây: nếu Maps đăng lại ngay thì không xóa, còn kết thúc chuyến đi thì dọn thông báo của app
        handler.postDelayed(clearRunnable, 8000)
    }

    private fun toMeters(s: String): Int? {
        val m = distRe.find(s) ?: return null
        val v = m.groupValues[1].replace(',', '.').toDouble()
        val f = when (m.groupValues[2].lowercase()) { "km" -> 1000.0; "mi" -> 1609.34; "ft" -> 0.3048; else -> 1.0 }
        return (v * f).toInt()
    }

    @Suppress("DEPRECATION")
    private fun iconDrawable(n: Notification): Drawable? {
        try {
            n.getLargeIcon()?.loadDrawable(this)?.let { return it }
        } catch (e: Exception) { /* thử cách khác */ }
        val bmp = n.extras.getParcelable<Bitmap>(Notification.EXTRA_LARGE_ICON)
        return bmp?.let { BitmapDrawable(resources, it) }
    }
}
