package com.example.medreminder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.medreminder.model.ReminderItem
import com.example.medreminder.model.ReminderPeriod
import com.example.medreminder.ui.Palette
import com.example.medreminder.ui.SettingsActivity
import com.example.medreminder.ui.card
import com.example.medreminder.ui.chip
import com.example.medreminder.ui.divider
import com.example.medreminder.ui.dp
import com.example.medreminder.ui.filledButton
import com.example.medreminder.ui.label
import com.example.medreminder.ui.noteCard
import com.example.medreminder.ui.outlinedButton
import com.example.medreminder.ui.roundedBg
import com.example.medreminder.ui.ruleLine
import com.example.medreminder.ui.tonalButton
import com.example.medreminder.util.PermissionHelper
import com.example.medreminder.util.Prefs
import com.example.medreminder.util.ReminderScheduler
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 主界面（Material 3）
 * - 早上 / 晚上卡片：状态、进度、可逐项勾选的清单
 * - 顶部只有设置入口，测试/取消/权限收进「更多操作」
 */
class MainActivity : AppCompatActivity() {

    private lateinit var statusMorningChip: Chip
    private lateinit var statusEveningChip: Chip
    private lateinit var morningTimeText: TextView
    private lateinit var eveningTimeText: TextView
    private lateinit var morningProgress: TextView
    private lateinit var eveningProgress: TextView
    private lateinit var morningItemsBox: LinearLayout
    private lateinit var eveningItemsBox: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildLayout())
        requestNotificationPermissionIfNeeded()
        ReminderScheduler.scheduleEveningAnchor(this)
        refresh()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val cfg = Prefs.getConfig(this)
        val morningItems = Prefs.getPeriodItems(this, ReminderPeriod.MORNING)
        val eveningItems = Prefs.getPeriodItems(this, ReminderPeriod.EVENING)

        updateChip(statusMorningChip, Prefs.isMorningDone(this), Prefs.wasMorningTriggeredToday(this))
        updateChip(statusEveningChip, Prefs.isEveningDone(this), Prefs.wasEveningTriggeredToday(this))

        morningTimeText.text = "${hhmm(cfg.morningStartHour, cfg.morningStartMinute)} – 12:00  ·  每 ${cfg.morningIntervalMin} 分钟"
        eveningTimeText.text = "${hhmm(cfg.eveningStartHour, cfg.eveningStartMinute)} – 23:30  ·  每 ${cfg.eveningIntervalMin} 分钟"

        fillItems(morningItemsBox, morningItems, ReminderPeriod.MORNING, false)
        fillItems(eveningItemsBox, eveningItems, ReminderPeriod.EVENING, true)

        updateProgress(morningProgress, morningItems, ReminderPeriod.MORNING)
        updateProgress(eveningProgress, eveningItems, ReminderPeriod.EVENING)
    }

    private fun updateProgress(view: TextView, items: List<ReminderItem>, period: ReminderPeriod) {
        val checked = items.count { Prefs.isCheckedToday(this, period, it.text) }
        view.text = if (items.isEmpty()) "" else "$checked/${items.size}"
        view.setTextColor(if (items.isNotEmpty() && checked == items.size) Palette.DONE_FG else Palette.MUTED)
    }

    private fun updateChip(chip: Chip, done: Boolean, triggered: Boolean) {
        when {
            done -> {
                chip.text = "已完成"
                chip.setTextColor(Palette.DONE_FG)
                chip.chipBackgroundColor = android.content.res.ColorStateList.valueOf(Palette.DONE_BG)
            }
            triggered -> {
                chip.text = "进行中"
                chip.setTextColor(Palette.ONGOING_FG)
                chip.chipBackgroundColor = android.content.res.ColorStateList.valueOf(Palette.ONGOING_BG)
            }
            else -> {
                chip.text = "待触发"
                chip.setTextColor(Palette.PENDING_FG)
                chip.chipBackgroundColor = android.content.res.ColorStateList.valueOf(Palette.PENDING_BG)
            }
        }
    }

    private fun fillItems(
        box: LinearLayout,
        items: List<ReminderItem>,
        period: ReminderPeriod,
        isEvening: Boolean
    ) {
        box.removeAllViews()
        if (items.isEmpty()) {
            box.addView(label("该时段今天没有需要提醒的项目", 14f, Palette.MUTED).apply {
                setPadding(0, dp(10), 0, dp(4))
            })
            return
        }
        items.forEachIndexed { index, item ->
            val checked = Prefs.isCheckedToday(this, period, item.text)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
                isClickable = true
                isFocusable = true
                setOnClickListener { toggleItem(period, item) }
            }

            // 勾选圆
            val boxView = TextView(this).apply {
                text = if (checked) "✓" else ""
                textSize = 12f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = if (checked) {
                    roundedBg(Palette.PRIMARY, 999)
                } else {
                    roundedBg(Color.TRANSPARENT, 999, 0xFFC9D4D0.toInt(), 1)
                }
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { rightMargin = dp(12) }
            }
            row.addView(boxView)

            val textView = label(item.text, 15f, if (checked) Palette.MUTED else Palette.TEXT)
            if (checked) textView.paintFlags = textView.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            row.addView(textView, LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ))

            if (item.intervalDays > 1) {
                row.addView(chip("每${item.intervalDays}天", Palette.SURFACE_VARIANT, Palette.MUTED))
            }
            box.addView(row)
            // 便签纸的横线：最后一项下面不画
            if (index != items.lastIndex) box.addView(ruleLine())
        }
    }

    /** 勾选 / 取消勾选，全部勾完自动结束该时段；取消则恢复提醒 */
    private fun toggleItem(period: ReminderPeriod, item: ReminderItem) {
        val wasAll = Prefs.allChecked(this, period)
        val nowChecked = !Prefs.isCheckedToday(this, period, item.text)

        Prefs.setItemChecked(this, period, item.text, nowChecked)

        val all = Prefs.allChecked(this, period)
        if (all) {
            if (period == ReminderPeriod.MORNING) Prefs.confirmMorningDone(this)
            else Prefs.confirmEveningDone(this)
            ReminderScheduler.cancel(
                this,
                if (period == ReminderPeriod.MORNING) ReminderScheduler.ALARM_MORNING
                else ReminderScheduler.ALARM_EVENING
            )
            if (!wasAll) Toast.makeText(this, "该时段已全部完成", Toast.LENGTH_SHORT).show()
        } else {
            Prefs.clearConfirmed(this, period)
            if (period == ReminderPeriod.MORNING) ReminderScheduler.startMorningSeries(this)
            else ReminderScheduler.startEveningSeries(this)
        }
        refresh()
    }

    // —— 布局 ——

    private fun buildLayout(): ScrollView {
        val ctx = this
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(32))
            setBackgroundColor(Palette.BG)
        }

        // 顶部：标题 + 日期 + 设置图标
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(label("用药提醒", 30f, Palette.TEXT, true))
        val dateText = SimpleDateFormat("yyyy年M月d日 · EEEE", Locale.CHINA).format(Date())
        titleCol.addView(label(dateText, 13f, Palette.MUTED).apply { setPadding(0, dp(4), 0, 0) })
        header.addView(titleCol, LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ))

        // 设置入口：文字放在标题右侧，符合便签页的轻量导航
        val settings = TextView(ctx).apply {
            text = "设置"
            textSize = 15f
            setTextColor(Palette.PRIMARY)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(14), dp(10), dp(2), dp(10))
            isClickable = true
            isFocusable = true
        }
        settings.setOnClickListener { startActivity(Intent(ctx, SettingsActivity::class.java)) }
        header.addView(settings)
        root.addView(header, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(22) })

        root.addView(buildPeriodCard("☀️", "早上", Palette.MORNING_TINT, Palette.MORNING_INK, isMorning = true))
        root.addView(buildPeriodCard("🌙", "晚上", Palette.EVENING_TINT, Palette.EVENING_INK, isMorning = false))

        // 更多操作（折叠）
        val moreHeader = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
            isClickable = true
            isFocusable = true
        }
        moreHeader.addView(label("更多操作", 14f, Palette.MUTED), LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ))
        val arrow = label("⌄", 16f, Palette.MUTED)
        moreHeader.addView(arrow)

        val moreBox = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        buildMoreContent(moreBox)

        moreHeader.setOnClickListener {
            val show = moreBox.visibility != View.VISIBLE
            moreBox.visibility = if (show) View.VISIBLE else View.GONE
            arrow.text = if (show) "⌃" else "⌄"
        }

        root.addView(moreHeader)
        root.addView(moreBox)

        return ScrollView(ctx).apply {
            addView(root)
            setBackgroundColor(Palette.BG)
        }
    }

    /** 时段卡片：图标色块 + 标题 + 状态 + 进度 + 可勾选清单 */
    private fun buildPeriodCard(
        emoji: String,
        title: String,
        tint: Int,
        ink: Int,
        isMorning: Boolean
    ): android.widget.FrameLayout {
        val ctx = this
        val (root, content) = ctx.noteCard()

        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val iconBox = TextView(ctx).apply {
            text = emoji
            textSize = 16f
            gravity = Gravity.CENTER
            background = roundedBg(tint, 12)
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { rightMargin = dp(12) }
        }
        header.addView(iconBox)

        header.addView(label(title, 18f, Palette.TEXT, true), LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ))

        val chip = ctx.chip("待触发", Palette.PENDING_BG, Palette.PENDING_FG)
        header.addView(chip)
        content.addView(header)

        // 时间与进度单独一行，避免被状态徽章挤到换行
        val metaRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        val timeText = label("", 12f, Palette.MUTED)
        metaRow.addView(timeText, LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        ))
        val progress = label("", 12f, ink, true)
        metaRow.addView(progress)
        content.addView(metaRow)
        content.addView(ctx.divider())

        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        content.addView(box)

        if (isMorning) {
            statusMorningChip = chip
            morningTimeText = timeText
            morningProgress = progress
            morningItemsBox = box
        } else {
            statusEveningChip = chip
            eveningTimeText = timeText
            eveningProgress = progress
            eveningItemsBox = box
        }
        return root
    }

    /** 折叠区：测试、取消、权限 */
    private fun buildMoreContent(container: LinearLayout) {
        val ctx = this

        val testRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val morningTest = tonalButton("测试早上") {
            ReminderScheduler.scheduleTest(ctx, isMorning = true)
            Toast.makeText(ctx, "请返回桌面，2 秒后弹出提醒", Toast.LENGTH_LONG).show()
            moveTaskToBack(true)
        }
        val eveningTest = tonalButton("测试晚上") {
            ReminderScheduler.scheduleTest(ctx, isMorning = false)
            Toast.makeText(ctx, "请返回桌面，2 秒后弹出提醒", Toast.LENGTH_LONG).show()
            moveTaskToBack(true)
        }
        listOf(morningTest, eveningTest).forEachIndexed { index, btn ->
            btn.layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                rightMargin = if (index == 0) dp(5) else 0
                leftMargin = if (index == 1) dp(5) else 0
            }
            testRow.addView(btn)
        }
        container.addView(testRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) })

        container.addView(outlinedButton("取消今日全部提醒", Palette.ERROR) {
            ReminderScheduler.cancelAll(ctx)
            Prefs.confirmMorningDone(ctx)
            Prefs.confirmEveningDone(ctx)
            refresh()
            Toast.makeText(ctx, "已取消今日提醒", Toast.LENGTH_SHORT).show()
        })

        // 权限
        val (permCard, permContent) = ctx.card()
        permContent.addView(label("权限", 13f, Palette.MUTED))
        permContent.addView(label("首次使用请开启以下权限，否则提醒可能不显示", 12f, Palette.MUTED).apply {
            setPadding(0, dp(4), 0, dp(8))
        })
        permContent.addView(permissionRow("悬浮窗权限") {
            if (!PermissionHelper.canDrawOverlays(ctx)) PermissionHelper.gotoOverlaySettings(ctx)
            else Toast.makeText(ctx, "悬浮窗权限已授权", Toast.LENGTH_SHORT).show()
        })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permContent.addView(permissionRow("精确闹钟权限") {
                if (!PermissionHelper.canScheduleExactAlarms(ctx)) PermissionHelper.gotoExactAlarmSettings(ctx)
                else Toast.makeText(ctx, "精确闹钟权限已授权", Toast.LENGTH_SHORT).show()
            })
        }
        container.addView(permCard)
    }

    private fun permissionRow(title: String, onClick: () -> Unit): LinearLayout {
        val ctx = this
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(4))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            addView(label(title, 15f, Palette.TEXT), LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ))
            addView(label("去开启  ›", 13f, Palette.PRIMARY))
        }
    }

    private fun hhmm(hour: Int, minute: Int): String = String.format("%02d:%02d", hour, minute)
}
