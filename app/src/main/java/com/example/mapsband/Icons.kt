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
    /** Ví dụ: "← 30 m nữa rẽ trái (↶⟲)" hoặc "↑ Đi thẳng 500 m" */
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
        labeled().filter { it.first != bits }.forEach { a.put(JSONObject().put("bits", it.first).put("label", it.second)) }
        a.put(JSONObject().put("bits", bits).put("label", label))
        val rest = unknown().filter { Icons.dist(it, bits) > Icons.MAX_DIFF }
        sp.edit().putString("labeled", a.toString()).putString("unknown", JSONArray(rest).toString()).apply()
    }

    private fun write(list: List<Pair<String, String>>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("bits", it.first).put("label", it.second)) }
        sp.edit().putString("labeled", a.toString()).apply()
    }

    fun removeLabeled(bits: String) = write(labeled().filter { it.first != bits })

    fun relabel(bits: String, label: String) =
        write(labeled().map { if (it.first == bits) bits to label else it })

    /** Khi đổi tên một loại chỉ dẫn, đổi luôn nhãn của các icon đã học gắn với nó. */
    fun renameLabel(old: String, new: String) =
        write(labeled().map { if (it.second == old) it.first to new else it })

    fun removeUnknown(bits: String) {
        sp.edit().putString("unknown", JSONArray(unknown().filter { it != bits }).toString()).apply()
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
            .build()
        nm.notify(id, n)
    }

    fun clear(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).cancel(id)
    }
}

/** Cài đặt tần suất báo khoảng cách. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    /** true: gửi mọi cập nhật như Google Maps. false: chỉ gửi theo mốc/chu kỳ. */
    var followMaps: Boolean
        get() = sp.getBoolean("follow", false)
        set(v) { sp.edit().putBoolean("follow", v).apply() }

    /** Cứ mỗi interval mét báo một lần (0 = tắt). */
    var interval: Int
        get() = sp.getInt("interval", 0)
        set(v) { sp.edit().putInt("interval", v).apply() }

    /** Danh sách mốc riêng, ví dụ "500,200,100,50,20,10,5". */
    var marksText: String
        get() = sp.getString("marks", "500,200,100,50,20,10,5") ?: ""
        set(v) { sp.edit().putString("marks", v).apply() }

    private fun marks(): List<Int> =
        marksText.split(',', ' ', ';').mapNotNull { it.trim().toIntOrNull() }.filter { it > 0 }

    /** Mốc ứng với khoảng cách m. Giá trị nhỏ dần khi tiến gần điểm rẽ; mỗi lần nhỏ đi là một lần báo. */
    fun bucket(m: Int): Int {
        var b = marks().filter { it >= m }.minOrNull() ?: Int.MAX_VALUE
        if (interval > 0) b = minOf(b, (m + interval - 1) / interval * interval)
        return b
    }
}

/** Sao lưu / khôi phục icon đã học và cài đặt, dưới dạng file JSON. */
object Backup {
    fun export(ctx: Context): String {
        val store = Store(ctx)
        val p = Prefs(ctx)
        val labeled = JSONArray()
        store.labeled().forEach { labeled.put(JSONObject().put("bits", it.first).put("label", it.second)) }
        return JSONObject()
            .put("version", 1)
            .put("labeled", labeled)
            .put("unknown", JSONArray(store.unknown()))
            .put("followMaps", p.followMaps)
            .put("interval", p.interval)
            .put("marks", p.marksText)
            .put("steps", Steps.toJson(Steps.all(ctx)))
            .toString(2)
    }

    /** Trả về số icon đã đặt tên được nhập vào. */
    fun import(ctx: Context, json: String): Int {
        val o = JSONObject(json)
        val store = Store(ctx)
        o.optJSONArray("steps")?.let { Steps.save(ctx, Steps.fromJson(it)) }
        val a = o.optJSONArray("labeled") ?: JSONArray()
        var n = 0
        for (i in 0 until a.length()) {
            val e = a.getJSONObject(i)
            val bits = e.getString("bits")
            if (bits.length != Icons.N * Icons.N) continue
            store.addLabeled(bits, e.getString("label"))
            n++
        }
        val u = o.optJSONArray("unknown") ?: JSONArray()
        for (i in 0 until u.length()) {
            val bits = u.getString(i)
            if (bits.length == Icons.N * Icons.N) store.addUnknown(bits)
        }
        val p = Prefs(ctx)
        if (o.has("followMaps")) p.followMaps = o.getBoolean("followMaps")
        if (o.has("interval")) p.interval = o.getInt("interval")
        if (o.has("marks")) p.marksText = o.getString("marks")
        return n
    }
}

/** Danh sách loại chỉ dẫn (nhãn -> ký hiệu + câu chữ), người dùng sửa được và lưu trong máy. */
object Steps {
    private const val CIRCLED = "①②③④⑤⑥⑦⑧⑨⑩⑪⑫"

    /** Vòng xuyến theo hướng kim đồng hồ: 12h là thẳng phía trước, 3h bên phải, 6h quay đầu, 9h bên trái. */
    fun defaults(): LinkedHashMap<String, Step> {
        val m = LinkedHashMap<String, Step>()
        m["Rẽ trái"] = Step("←", "rẽ trái")
        m["Rẽ phải"] = Step("→", "rẽ phải")
        m["Chếch sang trái"] = Step("↖", "đi chếch sang trái")
        m["Chếch sang phải"] = Step("↗", "đi chếch sang phải")
        m["Ngoặt gắt trái"] = Step("←", "ngoặt gắt trái")
        m["Ngoặt gắt phải"] = Step("→", "ngoặt gắt phải")
        m["Đi thẳng"] = Step("↑", "đi thẳng", "trên", false)
        m["Quay đầu"] = Step("↓", "quay đầu", "")
        m["Nhập làn trái"] = Step("↖", "nhập làn trái")
        m["Nhập làn phải"] = Step("↗", "nhập làn phải")
        m["Giữ bên trái"] = Step("↖", "giữ bên trái")
        m["Giữ bên phải"] = Step("↗", "giữ bên phải")
        m["Vào vòng xuyến"] = Step("↑", "vào vòng xuyến", "")
        for (h in 1..12) m["Ra vòng xuyến ${h}h"] = Step(CIRCLED[h - 1].toString(), "ra vòng xuyến hướng ${h}h")
        m["Đã đến nơi"] = Step("✔", "đã đến nơi", "", false)
        m["Bắt đầu đi"] = Step("↑", "bắt đầu đi", "trên", false)
        m["Lên phà"] = Step("↑", "lên phà", "", false)
        return m
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("steps", Context.MODE_PRIVATE)

    fun all(ctx: Context): LinkedHashMap<String, Step> {
        val raw = sp(ctx).getString("list", null) ?: return defaults()
        return try { fromJson(JSONArray(raw)) } catch (e: Exception) { defaults() }
    }

    fun get(ctx: Context, label: String): Step? = all(ctx)[label]

    fun save(ctx: Context, m: Map<String, Step>) {
        sp(ctx).edit().putString("list", toJson(m).toString()).apply()
    }

    fun reset(ctx: Context) {
        sp(ctx).edit().remove("list").apply()
    }

    fun toJson(m: Map<String, Step>): JSONArray {
        val a = JSONArray()
        for ((k, v) in m) {
            a.put(
                JSONObject().put("label", k).put("arrow", v.arrow).put("verb", v.verb)
                    .put("prep", v.prep).put("distFirst", v.distFirst)
            )
        }
        return a
    }

    fun fromJson(a: JSONArray): LinkedHashMap<String, Step> {
        val m = LinkedHashMap<String, Step>()
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            m[o.getString("label")] = Step(
                o.getString("arrow"), o.getString("verb"),
                o.optString("prep", "vào"), o.optBoolean("distFirst", true)
            )
        }
        return m
    }
}
