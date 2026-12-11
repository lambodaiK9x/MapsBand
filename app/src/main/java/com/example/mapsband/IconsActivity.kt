package com.example.mapsband

import android.app.Activity
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

/** Xem, đổi nhãn và xóa các icon đã học; đặt tên cho icon chưa biết. */
class IconsActivity : Activity() {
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

    private fun header(t: String) =
        root.addView(TextView(this).apply { text = t; textSize = 17f; setPadding(0, 24, 0, 8) })

    private fun build() {
        root.removeAllViews()
        val store = Store(this)
        val steps = Steps.all(this)
        val labels = steps.keys.toList()

        val unknown = store.unknown()
        header("Icon chưa đặt tên (${unknown.size})")
        for (bits in unknown) row(bits, null, labels, steps, store)

        val learned = store.labeled().sortedBy { it.second }
        header("Icon đã học (${learned.size})")
        if (learned.isEmpty()) root.addView(TextView(this).apply { text = "Chưa có icon nào." })
        for ((bits, label) in learned) row(bits, label, labels, steps, store)
    }

    private fun row(bits: String, current: String?, labels: List<String>, steps: Map<String, Step>, store: Store) {
        // Nhãn cũ không còn trong danh sách loại chỉ dẫn vẫn được giữ lại để chọn
        val options = if (current != null && current !in labels) listOf(current) + labels else labels
        val card = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 12, 0, 12) }
        card.addView(ImageView(this).apply {
            setImageBitmap(Icons.render(bits))
            layoutParams = LinearLayout.LayoutParams(160, 160)
        })
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val sp = Spinner(this).apply {
            adapter = ArrayAdapter(this@IconsActivity, android.R.layout.simple_spinner_dropdown_item, options)
            setSelection(current?.let { options.indexOf(it) } ?: 0)
        }
        col.addView(sp)
        steps[current]?.let { col.addView(TextView(this).apply { text = it.title("30 m") + " " + it.body("Âu Cơ") }) }
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(Button(this).apply {
            text = "Lưu"
            setOnClickListener {
                val l = sp.selectedItem as String
                if (current == null) store.addLabeled(bits, l) else store.relabel(bits, l)
                build()
            }
        })
        buttons.addView(Button(this).apply {
            text = "Xóa"
            setOnClickListener {
                if (current == null) store.removeUnknown(bits) else store.removeLabeled(bits)
                build()
            }
        })
        col.addView(buttons)
        card.addView(col)
        root.addView(card)
    }
}
