package com.example.mapsband

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 32) }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun text(t: String) = TextView(this).apply { text = t; textSize = 15f; setPadding(0, 12, 0, 12); root.addView(this) }

    private fun btn(t: String, f: () -> Unit) =
        Button(this).apply { text = t; setOnClickListener { f() }; root.addView(this) }

    private fun listenerOn(): Boolean =
        Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true

    private fun build() {
        root.removeAllViews()
        val store = Store(this)
        text(if (listenerOn()) "✔ Đã có quyền đọc thông báo" else "✘ Chưa có quyền đọc thông báo")
        btn("1. Cấp quyền truy cập thông báo") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        btn("2. Cho phép app gửi thông báo") {
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        btn("3. Tắt tối ưu pin (chọn Maps2Band)") {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        btn("4. Gửi thông báo thử sang band") { Notify.post(this, "← 30 m nữa rẽ trái", "vào Âu Cơ") }
        btn("5. Thử hiển thị mũi tên trên band") {
            Notify.post(this, "← → ↑ ↖ ↗ ↓ ✔", "Nếu band hiện ô vuông là font band thiếu ký tự đó")
        }
        text("Sau đó vào Honor Health > Quản lý thông báo và bật cho Maps2Band.")

        val unknown = store.unknown()
        text("Icon chưa biết: ${unknown.size} (đã học: ${store.labeled().size})")
        for (bits in unknown) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(ImageView(this).apply {
                setImageBitmap(Icons.render(bits))
                layoutParams = LinearLayout.LayoutParams(192, 192)
            })
            val sp = Spinner(this).apply {
                adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, Icons.PRESETS)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(sp)
            row.addView(Button(this).apply {
                text = "Lưu"
                setOnClickListener { store.addLabeled(bits, sp.selectedItem as String); build() }
            })
            root.addView(row)
        }
        btn("Xóa toàn bộ icon đã học") { store.clearLearned(); build() }
    }
}
