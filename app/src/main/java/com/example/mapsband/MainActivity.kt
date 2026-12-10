package com.example.mapsband

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.text.InputType
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

private const val REQ_EXPORT = 11
private const val REQ_IMPORT = 12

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

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        try {
            if (requestCode == REQ_EXPORT) {
                contentResolver.openOutputStream(uri, "wt")?.use { it.write(Backup.export(this).toByteArray()) }
                toast("Đã xuất dữ liệu")
            } else if (requestCode == REQ_IMPORT) {
                val json = contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                val n = Backup.import(this, json)
                toast("Đã nhập $n icon và cài đặt")
                build()
            }
        } catch (e: Exception) {
            toast("Lỗi: ${e.message}")
        }
    }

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

        val prefs = Prefs(this)
        text("Tần suất báo khoảng cách")
        val mode = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Theo mốc khoảng cách (tùy chỉnh)", "Theo Google Maps (mọi cập nhật)")
            )
            setSelection(if (prefs.followMaps) 1 else 0)
        }
        root.addView(mode)
        text("Báo định kỳ mỗi (khi chọn theo mốc), ví dụ mỗi 100 m báo một lần:")
        val intervals = listOf(0, 50, 100, 200, 500)
        val iv = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                intervals.map { if (it == 0) "Không" else "$it m" }
            )
            setSelection(intervals.indexOf(prefs.interval).coerceAtLeast(0))
        }
        root.addView(iv)
        text("Mốc riêng (m), cách nhau dấu phẩy. Ví dụ \"100\" chỉ báo ở 100 m; \"200,50,10\" báo ở 3 mốc:")
        val et = EditText(this).apply {
            setText(prefs.marksText)
            inputType = InputType.TYPE_CLASS_TEXT
        }
        root.addView(et)
        btn("Lưu cài đặt") {
            prefs.followMaps = mode.selectedItemPosition == 1
            prefs.interval = intervals[iv.selectedItemPosition]
            prefs.marksText = et.text.toString()
            Toast.makeText(this, "Đã lưu", Toast.LENGTH_SHORT).show()
        }

        text("Sao lưu / khôi phục (dùng khi cài lại app)")
        btn("Xuất dữ liệu ra file") {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
                putExtra(Intent.EXTRA_TITLE, "maps2band-backup.json")
            }, REQ_EXPORT)
        }
        btn("Nhập dữ liệu từ file") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }, REQ_IMPORT)
        }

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
