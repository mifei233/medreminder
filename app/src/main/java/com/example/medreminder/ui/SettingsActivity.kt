package com.example.medreminder.ui

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.medreminder.model.ReminderConfig
import com.example.medreminder.model.ReminderItem
import com.example.medreminder.model.ReminderPeriod
import com.example.medreminder.util.Prefs
import com.example.medreminder.util.ReminderScheduler
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat

/**
 * 设置页（Material 3）
 * - 时间用 MaterialTimePicker 弹窗选择
 * - 每个提醒项：内容 / 间隔天数 / 早·晚·早晚 / 删除
 */
class SettingsActivity : AppCompatActivity() {

    private var morningHour = 5
    private var morningMinute = 0
    private var eveningHour = 22
    private var eveningMinute = 0

    private lateinit var morningTimeValue: TextView
    private lateinit var eveningTimeValue: TextView
    private lateinit var morningIntervalField: android.widget.EditText
    private lateinit var eveningIntervalField: android.widget.EditText
    private lateinit var itemsContainer: LinearLayout

    private class ItemRow(
        val container: LinearLayout,
        val content: android.widget.EditText,
        val interval: android.widget.EditText,
        val periodChip: com.google.android.material.chip.Chip
    )

    private val itemRows = mutableListOf<ItemRow>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildLayout())
        loadConfig()
    }

    private fun loadConfig() {
        val cfg = Prefs.getConfig(this)
        morningHour = cfg.morningStartHour
        morningMinute = cfg.morningStartMinute
        eveningHour = cfg.eveningStartHour
        eveningMinute = cfg.eveningStartMinute
        morningTimeValue.text = hhmm(morningHour, morningMinute)
        eveningTimeValue.text = hhmm(eveningHour, eveningMinute)
        morningIntervalField.setText(cfg.morningIntervalMin.toString())
        eveningIntervalField.setText(cfg.eveningIntervalMin.toString())

        cfg.items.forEach { addItemRow(it.text, it.intervalDays, it.period) }
        if (itemRows.isEmpty()) addItemRow("", 1, ReminderPeriod.BOTH)
    }

    // —— 时间选择 ——

    private fun pickTime(title: String, hour: Int, minute: Int, onPicked: (Int, Int) -> Unit) {
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(hour)
            .setMinute(minute)
            .setTitleText(title)
            .build()
        picker.addOnPositiveButtonClickListener { onPicked(picker.hour, picker.minute) }
        picker.show(supportFragmentManager, title)
    }

    // —— 清单行 ——

    private fun addItemRow(text: String, intervalDays: Int, period: ReminderPeriod) {
        val ctx = this
        // 用浅色圆角块，避免在卡片里再套一层 MaterialCard
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            // 很浅的底色块，不再用白底 + 描边，避免在白卡片里再套一层"白盒子"
            background = roundedBg(0xFFF7F9F8.toInt(), 14)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }

        val (contentField, contentEdit) = ctx.outlinedField(
            hint = "提醒内容",
            value = text
        )
        container.addView(contentField, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val bottomRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }

        val (intervalField, intervalEdit) = ctx.outlinedField(
            hint = "间隔天",
            value = intervalDays.toString(),
            numeric = true
        )
        intervalField.layoutParams = LinearLayout.LayoutParams(dp(96), dp(56))
        bottomRow.addView(intervalField)

        bottomRow.addView(android.view.View(ctx), LinearLayout.LayoutParams(0, 1, 1f))

        var currentPeriod = period
        val periodChip = ctx.chip(currentPeriod.label, Palette.PRIMARY_CONTAINER, Palette.PRIMARY, clickable = true).apply {
            tag = currentPeriod
            textSize = 13f
            setOnClickListener {
                currentPeriod = when (currentPeriod) {
                    ReminderPeriod.BOTH -> ReminderPeriod.MORNING
                    ReminderPeriod.MORNING -> ReminderPeriod.EVENING
                    ReminderPeriod.EVENING -> ReminderPeriod.BOTH
                }
                setText(currentPeriod.label)
                tag = currentPeriod
            }
        }
        bottomRow.addView(periodChip)

        val delete = TextView(ctx).apply {
            setText("删除")
            textSize = 13f
            setTextColor(Palette.ERROR)
            setPadding(dp(16), dp(8), dp(6), dp(8))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                itemRows.indexOfFirst { it.container === container }
                    .takeIf { it >= 0 }
                    ?.let { itemRows.removeAt(it) }
                itemsContainer.removeView(container)
            }
        }
        bottomRow.addView(delete)

        container.addView(bottomRow)
        itemRows.add(ItemRow(container, contentEdit, intervalEdit, periodChip))
        itemsContainer.addView(container)
    }

    private fun save() {
        // 保留已有完成历史：按内容匹配旧配置，避免保存后打卡记录丢失
        val oldItems = Prefs.getConfig(this).items
        val items = itemRows.mapNotNull { row ->
            val text = row.content.text?.toString()?.trim().orEmpty()
            if (text.isEmpty()) return@mapNotNull null
            val interval = row.interval.text?.toString()?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val old = oldItems.firstOrNull { it.text == text }
            ReminderItem(
                text = text,
                intervalDays = interval,
                period = row.periodChip.tag as? ReminderPeriod ?: ReminderPeriod.BOTH,
                lastMorningDoneDate = old?.lastMorningDoneDate,
                lastEveningDoneDate = old?.lastEveningDoneDate
            )
        }
        if (items.isEmpty()) {
            Toast.makeText(this, "请至少添加一项提醒内容", Toast.LENGTH_SHORT).show(); return
        }

        val cfg = ReminderConfig(
            morningStartHour = morningHour,
            morningStartMinute = morningMinute,
            eveningStartHour = eveningHour,
            eveningStartMinute = eveningMinute,
            morningIntervalMin = morningIntervalField.text?.toString()?.toIntOrNull()?.coerceIn(1, 120) ?: 5,
            eveningIntervalMin = eveningIntervalField.text?.toString()?.toIntOrNull()?.coerceIn(1, 240) ?: 60,
            items = items
        )
        Prefs.saveConfig(this, cfg)
        ReminderScheduler.cancelAll(this)
        ReminderScheduler.rescheduleAfterBoot(this)

        Toast.makeText(this, "已保存", Toast.LENGTH_SHORT).show()
        finish()
    }

    // —— 布局 ——

    private fun buildLayout(): ScrollView {
        val ctx = this
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
            setBackgroundColor(Palette.BG)
        }

        root.addView(label("设置", 30f, Palette.TEXT, true))
        root.addView(label("调整提醒时间与内容", 13f, Palette.MUTED).apply {
            setPadding(0, dp(4), 0, dp(22))
        })

        // 时间卡片
        val (timeCard, timeContent) = ctx.card()
        timeContent.addView(sectionLabel("提醒时间"))

        val morningValue = label("", 15f, Palette.PRIMARY, true)
        morningTimeValue = morningValue
        timeContent.addView(settingRow("☀️  早上开始", morningValue) {
            pickTime("早上开始时间", morningHour, morningMinute) { h, m ->
                morningHour = h; morningMinute = m
                morningTimeValue.text = hhmm(h, m)
            }
        })

        val eveningValue = label("", 15f, Palette.PRIMARY, true)
        eveningTimeValue = eveningValue
        timeContent.addView(settingRow("🌙  晚上开始", eveningValue) {
            pickTime("晚上开始时间", eveningHour, eveningMinute) { h, m ->
                eveningHour = h; eveningMinute = m
                eveningTimeValue.text = hhmm(h, m)
            }
        })

        timeContent.addView(label("早上提醒截止 12:00  ·  晚上提醒截止 23:30", 12f, Palette.MUTED).apply {
            setPadding(0, dp(8), 0, 0)
        })
        root.addView(timeCard)

        // 间隔卡片
        val (intervalCard, intervalContent) = ctx.card()
        intervalContent.addView(sectionLabel("提醒间隔"))
        val intervalRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val (morningField, morningEdit) = ctx.outlinedField(hint = "早上（分钟）", numeric = true)
        morningField.layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f).apply { rightMargin = dp(10) }
        morningIntervalField = morningEdit
        intervalRow.addView(morningField)

        val (eveningField, eveningEdit) = ctx.outlinedField(hint = "晚上（分钟）", numeric = true)
        eveningField.layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f)
        eveningIntervalField = eveningEdit
        intervalRow.addView(eveningField)

        intervalContent.addView(intervalRow)
        root.addView(intervalCard)

        // 清单卡片
        val (listCard, listContent) = ctx.card()
        listContent.addView(sectionLabel("提醒清单"))
        listContent.addView(label("点标签切换：早 → 晚 → 早晚（早晚各自打卡）", 12f, Palette.MUTED).apply {
            setPadding(0, 0, 0, dp(12))
        })
        itemsContainer = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        listContent.addView(itemsContainer)

        val addBtn = TextView(ctx).apply {
            text = "＋  添加一项"
            textSize = 14f
            setTextColor(Palette.PRIMARY)
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            background = roundedBg(Palette.SURFACE_VARIANT, 12)
            setPadding(0, dp(12), 0, dp(12))
            isClickable = true
            isFocusable = true
            setOnClickListener { addItemRow("", 1, ReminderPeriod.BOTH) }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(2) }
        }
        listContent.addView(addBtn)
        root.addView(listCard)

        root.addView(filledButton("保存并生效") { save() })

        return ScrollView(ctx).apply {
            addView(root)
            setBackgroundColor(Palette.BG)
        }
    }

    /** 可点击的设置行：左侧标题，右侧值 + › */
    private fun settingRow(title: String, value: TextView, onClick: () -> Unit): LinearLayout {
        val ctx = this
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, dp(14))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            addView(label(title, 15f, Palette.TEXT), LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ))
            addView(value)
            addView(label("  ›", 15f, Palette.MUTED))
        }
    }

    private fun hhmm(hour: Int, minute: Int): String = String.format("%02d:%02d", hour, minute)
}
