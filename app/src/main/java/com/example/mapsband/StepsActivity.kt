package com.example.mapsband

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Thêm, sửa, xóa các loại chỉ dẫn: tên nhãn, ký hiệu, câu chữ. */
class StepsActivity : Activity() {
    private lateinit var root: LinearLayout
    private val symbols = "←→↑↓↖↗↙↘↰↱↶↷✔●①②③④⑤⑥⑦⑧⑨⑩⑪⑫"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 32) }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    private fun build() {
        root.removeAllViews()
        root.addView(Button(this).apply { text = "＋ Thêm loại chỉ dẫn mới"; setOnClickListener { edit(null) } })
        root.addView(Button(this).apply {
            text = "Khôi phục danh sách mặc định"
            setOnClickListener {
                AlertDialog.Builder(this@StepsActivity)
                    .setMessage("Đặt lại toàn bộ danh sách về mặc định? Các chỉnh sửa của bạn sẽ mất.")
                    .setPositiveButton("Khôi phục") { _, _ -> Steps.reset(this@StepsActivity); build() }
                    .setNegativeButton("Hủy", null).show()
            }
        })
        root.addView(TextView(this).apply {
            text = "Dòng xem trước là: tiêu đề / nội dung thông báo gửi sang band."
            setPadding(0, 16, 0, 8)
        })
        for ((label, st) in Steps.all(this)) {
            root.addView(TextView(this).apply { text = label; textSize = 16f; setPadding(0, 16, 0, 0) })
            root.addView(TextView(this).apply { text = st.title("30 m") + "   /   " + st.body("Âu Cơ") })
            val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            bar.addView(Button(this).apply { text = "Sửa"; setOnClickListener { edit(label) } })
            bar.addView(Button(this).apply {
                text = "Xóa"
                setOnClickListener {
                    AlertDialog.Builder(this@StepsActivity)
                        .setMessage("Xóa \"$label\"? Icon đã học gắn nhãn này vẫn được giữ, nhưng thông báo sẽ chỉ hiện tên nhãn.")
                        .setPositiveButton("Xóa") { _, _ ->
                            val m = Steps.all(this@StepsActivity)
                            m.remove(label)
                            Steps.save(this@StepsActivity, m)
                            build()
                        }
                        .setNegativeButton("Hủy", null).show()
                }
            })
            root.addView(bar)
        }
    }

    private fun field(hint: String, value: String) = EditText(this).apply { this.hint = hint; setText(value) }

    private fun edit(oldLabel: String?) {
        val steps = Steps.all(this)
        val old = oldLabel?.let { steps[it] }
        val fLabel = field("Tên nhãn (ví dụ: Rẽ trái)", oldLabel ?: "")
        val fArrow = field("Ký hiệu (ví dụ: ← hoặc ③)", old?.arrow ?: "")
        val fVerb = field("Cụm động từ (ví dụ: rẽ trái)", old?.verb ?: "")
        val fPrep = field("Từ nối trước tên đường (vào, trên... hoặc để trống)", old?.prep ?: "vào")
        val cb = CheckBox(this).apply {
            text = "Khoảng cách đứng trước (\"30 m nữa rẽ trái\"). Bỏ chọn: \"Đi thẳng 30 m\""
            isChecked = old?.distFirst ?: true
        }
        // Dãy ký hiệu bấm nhanh, vì bàn phím điện thoại khó gõ các ký tự này
        val symRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (c in symbols) {
            symRow.addView(TextView(this).apply {
                text = c.toString()
                textSize = 24f
                setPadding(24, 16, 24, 16)
                setOnClickListener { fArrow.setText(c.toString()) }
            })
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 16, 48, 0)
            addView(fLabel)
            addView(fArrow)
            addView(HorizontalScrollView(this@StepsActivity).apply { addView(symRow) })
            addView(fVerb)
            addView(fPrep)
            addView(cb)
        }
        AlertDialog.Builder(this)
            .setTitle(if (oldLabel == null) "Thêm loại chỉ dẫn" else "Sửa loại chỉ dẫn")
            .setView(ScrollView(this).apply { addView(form) })
            .setPositiveButton("Lưu") { _, _ ->
                val l = fLabel.text.toString().trim()
                val verb = fVerb.text.toString().trim()
                if (l.isEmpty() || verb.isEmpty()) { toast("Cần nhập tên nhãn và cụm động từ"); return@setPositiveButton }
                val st = Step(fArrow.text.toString().trim(), verb, fPrep.text.toString().trim(), cb.isChecked)
                val m = LinkedHashMap<String, Step>()
                if (oldLabel == null) {
                    for ((k, v) in steps) if (k != l) m[k] = v
                    m[l] = st
                } else {
                    for ((k, v) in steps) {
                        if (k == oldLabel) m[l] = st else if (k != l) m[k] = v
                    }
                    if (oldLabel != l) Store(this).renameLabel(oldLabel, l)
                }
                Steps.save(this, m)
                build()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
}
