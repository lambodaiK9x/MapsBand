package com.example.mapsband

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** Một loại chỉ dẫn: mũi tên, cụm động từ, giới từ trước tên đường, và có đặt khoảng cách lên trước không. */
data class Step(
    val arrow: String,
    val verb: String,
    val prep: String = "vào",
    val distFirst: Boolean = true
) {
    /** Ví dụ: "← 30 m nữa rẽ trái" hoặc "↑ Đi thẳng 500 m" */
    fun title(dist: String): String {
        val body = when {
            dist.isEmpty() -> verb
            distFirst -> "$dist nữa $verb"
            else -> "$verb $dist"
        }
        return "$arrow " + body.replaceFirstChar { it.uppercase() }
    }

    /** Ví dụ: "vào Âu Cơ" */
    fun body(street: String): String =
        if (street.isBlank()) "" else if (prep.isEmpty()) street else "$prep $street"
}

/** Chuyển icon thành chuỗi 24x24 bit (đen/trắng) và so khớp bằng khoảng cách Hamming. */
object Icons {
    const val N = 24
    const val MAX_DIFF = 60 // tối đa 60/576 bit khác nhau vẫn coi là cùng icon

    /** Nhãn -> mũi tên + cách đọc. Muốn đổi mũi tên hoặc câu chữ thì sửa ở đây. */
    val STEPS = linkedMapOf(
        "Rẽ trái" to Step("←", "rẽ trái"),
        "Rẽ phải" to Step("→", "rẽ phải"),
        "Chếch sang trái" to Step("↖", "đi chếch sang trái"),
        "Chếch sang phải" to Step("↗", "đi chếch sang phải"),
        "Ngoặt gắt trái" to Step("←", "ngoặt gắt trái"),
        "Ngoặt gắt phải" to Step("→", "ngoặt gắt phải"),
        "Đi thẳng" to Step("↑", "đi thẳng", "trên", false),
        "Quay đầu" to Step("↓", "quay đầu", ""),
        "Nhập làn trái" to Step("↖", "nhập làn trái"),
        "Nhập làn phải" to Step("↗", "nhập làn phải"),
        "Giữ bên trái" to Step("↖", "giữ bên trái"),
        "Giữ bên phải" to Step("↗", "giữ bên phải"),
        "Vào vòng xuyến" to Step("↑", "vào vòng xuyến", ""),
        "Ra vòng xuyến lối 1" to Step("→", "ra vòng xuyến lối 1"),
        "Ra vòng xuyến lối 2" to Step("↑", "ra vòng xuyến lối 2"),
        "Ra vòng xuyến lối 3" to Step("←", "ra vòng xuyến lối 3"),
        "Ra vòng xuyến lối 4" to Step("↓", "ra vòng xuyến lối 4"),
        "Đã đến nơi" to Step("✔", "đã đến nơi", "", false),
        "Bắt đầu đi" to Step("↑", "bắt đầu đi", "trên", false),
        "Lên phà" to Step("↑", "lên phà", "", false)
    )
    val PRESETS = STEPS.keys.toList()

    fun bitsOf(d: Drawable): String? {
        val b = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, N, N)
        d.draw(Canvas(b))
        val bg = b.getPixel(0, 0)
        val sb = StringBuilder(N * N)
        for (y in 0 until N) for (x in 0 until N) sb.append(if (ink(b.getPixel(x, y), bg)) '1' else '0')
        val s = sb.toString()
        return if (s.count { it == '1' } < 15) null else s // icon trống
    }

    private fun ink(p: Int, bg: Int): Boolean {
        if (Color.alpha(p) < 40) return false
        if (Color.alpha(bg) < 40) return true
        val d = abs(Color.red(p) - Color.red(bg)) + abs(Color.green(p) - Color.green(bg)) +
            abs(Color.blue(p) - Color.blue(bg))
        return d > 120
    }

    fun dist(a: String, b: String): Int {
        var d = 0
        for (i in a.indices) if (a[i] != b[i]) d++
        return d
    }

    fun render(bits: String): Bitmap {
        val b = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888)
        for (i in bits.indices) b.setPixel(i % N, i / N, if (bits[i] == '1') Color.BLACK else Color.WHITE)
        return Bitmap.createScaledBitmap(b, 192, 192, false)
    }
}

/** Lưu mẫu icon đã đặt tên và icon lạ chờ đặt tên. */
class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("store", Context.MODE_PRIVATE)

    fun labeled(): List<Pair<String, String>> {
        val a = JSONArray(sp.getString("labeled", "[]"))
        return (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("bits") to o.getString("label") } }
    }

    fun unknown(): List<String> {
        val a = JSONArray(sp.getString("unknown", "[]"))
        return (0 until a.length()).map { a.getString(it) }
    }

    fun match(bits: String): String? =
        labeled().minByOrNull { Icons.dist(it.first, bits) }
            ?.takeIf { Icons.dist(it.first, bits) <= Icons.MAX_DIFF }?.second

    fun addUnknown(bits: String) {
        val u = unknown()
        if (u.size >= 40 || u.any { Icons.dist(it, bits) <= Icons.MAX_DIFF }) return
        sp.edit().putString("unknown", JSONArray(u + bits).toString()).apply()
    }

    fun addLabeled(bits: String, label: String) {
        val a = JSONArray()
        labeled().forEach { a.put(JSONObject().put("bits", it.first).put("label", it.second)) }
        a.put(JSONObject().put("bits", bits).put("label", label))
        val rest = unknown().filter { Icons.dist(it, bits) > Icons.MAX_DIFF }
        sp.edit().putString("labeled", a.toString()).putString("unknown", JSONArray(rest).toString()).apply()
    }

    fun clearLearned() = sp.edit().clear().apply()
}

/** Đăng thông báo thường, ưu tiên cao để Honor Health chuyển sang band. */
object Notify {
    private var id = 100

    fun post(ctx: Context, title: String, text: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("band_nav", "Chỉ dẫn gửi sang band", NotificationManager.IMPORTANCE_HIGH)
        )
        nm.cancel(id)
        id = if (id >= 107) 100 else id + 1 // đổi ID để app band không bỏ qua bản cập nhật
        val n = Notification.Builder(ctx, "band_nav")
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setTimeoutAfter(15_000)
            .build()
        nm.notify(id, n)
    }
}
