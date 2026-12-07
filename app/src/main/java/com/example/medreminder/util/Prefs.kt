package com.example.medreminder.util

import android.content.Context
import android.content.SharedPreferences
import com.example.medreminder.model.ReminderConfig
import com.example.medreminder.model.ReminderItem
import com.example.medreminder.model.ReminderPeriod
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * 统一 SharedPreferences 访问层
 *
 * JSON 存储格式（向后兼容两代）：
 *   v1: ["擦药", "眼药水"]                                  → 每天 / 早晚都要
 *   v2: {"text":..., "intervalDays":..., "lastDoneDate":...} → 迁移为早晚共用同一个完成日期
 *   v3: {"text":..., "intervalDays":..., "period":"BOTH",
 *        "lastMorningDoneDate":"2026-10-10", "lastEveningDoneDate":"2026-10-09"}
 */
object Prefs {

    private const val PREFS_NAME = "med_reminder_prefs"

    private const val KEY_MORNING_HOUR = "morning_start_hour"
    private const val KEY_MORNING_MIN = "morning_start_min"
    private const val KEY_EVENING_HOUR = "evening_start_hour"
    private const val KEY_EVENING_MIN = "evening_start_min"
    private const val KEY_MORNING_INTERVAL = "morning_interval_min"
    private const val KEY_EVENING_INTERVAL = "evening_interval_min"
    private const val KEY_ITEMS = "reminder_items_json"

    private const val KEY_LAST_MORNING_DATE = "last_morning_trigger_date"
    private const val KEY_LAST_EVENING_DATE = "last_evening_trigger_date"
    private const val KEY_MORNING_CONFIRMED_DATE = "morning_confirmed_date"
    private const val KEY_EVENING_CONFIRMED_DATE = "evening_confirmed_date"

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ===================== 配置读写 =====================

    fun getConfig(ctx: Context): ReminderConfig {
        val p = prefs(ctx)
        val items = runCatching {
            val arr = JSONArray(p.getString(KEY_ITEMS, "[]") ?: "[]")
            (0 until arr.length()).map { i ->
                val elem = arr.get(i)
                when (elem) {
                    is String -> ReminderItem(text = elem.trim())
                    is JSONObject -> parseItem(elem)
                    else -> null
                }
            }.filterNotNull()
        }.getOrDefault(ReminderConfig().items)

        return ReminderConfig(
            morningStartHour = p.getInt(KEY_MORNING_HOUR, 5),
            morningStartMinute = p.getInt(KEY_MORNING_MIN, 0),
            eveningStartHour = p.getInt(KEY_EVENING_HOUR, 22),
            eveningStartMinute = p.getInt(KEY_EVENING_MIN, 0),
            morningIntervalMin = p.getInt(KEY_MORNING_INTERVAL, 5),
            eveningIntervalMin = p.getInt(KEY_EVENING_INTERVAL, 60),
            items = if (items.isEmpty()) ReminderConfig().items else items
        )
    }

    private fun parseItem(elem: JSONObject): ReminderItem {
        val period = runCatching {
            ReminderPeriod.valueOf(elem.optString("period", ReminderPeriod.BOTH.name))
        }.getOrDefault(ReminderPeriod.BOTH)

        // v2 老字段 lastDoneDate：迁移成早晚共用的完成日期
        val legacyDone = if (elem.has("lastDoneDate")) elem.optString("lastDoneDate") else null
        val lastMorning = if (elem.has("lastMorningDoneDate")) elem.optString("lastMorningDoneDate") else legacyDone
        val lastEvening = if (elem.has("lastEveningDoneDate")) elem.optString("lastEveningDoneDate") else legacyDone

        return ReminderItem(
            text = elem.getString("text"),
            intervalDays = elem.optInt("intervalDays", 1).coerceAtLeast(1),
            period = period,
            lastMorningDoneDate = lastMorning,
            lastEveningDoneDate = lastEvening
        )
    }

    fun saveConfig(ctx: Context, cfg: ReminderConfig) {
        val arr = JSONArray()
        cfg.items.forEach { item ->
            arr.put(JSONObject().apply {
                put("text", item.text)
                put("intervalDays", item.intervalDays)
                put("period", item.period.name)
                item.lastMorningDoneDate?.let { put("lastMorningDoneDate", it) }
                item.lastEveningDoneDate?.let { put("lastEveningDoneDate", it) }
            })
        }
        prefs(ctx).edit()
            .putInt(KEY_MORNING_HOUR, cfg.morningStartHour)
            .putInt(KEY_MORNING_MIN, cfg.morningStartMinute)
            .putInt(KEY_EVENING_HOUR, cfg.eveningStartHour)
            .putInt(KEY_EVENING_MIN, cfg.eveningStartMinute)
            .putInt(KEY_MORNING_INTERVAL, cfg.morningIntervalMin)
            .putInt(KEY_EVENING_INTERVAL, cfg.eveningIntervalMin)
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }

    // ===================== 到期判断（按时间段） =====================

    /** 该项目是否属于指定时间段 */
    fun ReminderItem.appliesTo(period: ReminderPeriod): Boolean =
        this.period == ReminderPeriod.BOTH || this.period == period

    /** 该项目在指定时间段的上次完成日期 */
    fun ReminderItem.lastDoneDateFor(period: ReminderPeriod): String? = when (period) {
        ReminderPeriod.MORNING -> lastMorningDoneDate
        ReminderPeriod.EVENING -> lastEveningDoneDate
        ReminderPeriod.BOTH -> lastMorningDoneDate ?: lastEveningDoneDate
    }

    /** 在指定时间段，距上次完成是否已间隔满 intervalDays */
    fun ReminderItem.isDue(period: ReminderPeriod): Boolean {
        val ld = lastDoneDateFor(period) ?: return true   // 从未完成 → 该提醒
        val lastCal = parseDate(ld) ?: return true
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // 用四舍五入抵消夏令时导致的 23/25 小时天，避免差 1 天
        val diffDays = ((today.timeInMillis - lastCal.timeInMillis + 12 * 3600_000L) / 86_400_000L).toInt()
        return diffDays >= intervalDays
    }

    /** 指定时段今天需要展示/提醒的项目（未到期但今天已勾选的也保留，便于取消勾选） */
    fun getPeriodItems(ctx: Context, period: ReminderPeriod): List<ReminderItem> {
        val checked = checkedTexts(ctx, period)
        return getConfig(ctx).items.filter { it.appliesTo(period) && (it.isDue(period) || it.text in checked) }
    }

    /** 指定时段今天需要提醒的项目 */
    fun getDueItems(ctx: Context, period: ReminderPeriod): List<ReminderItem> =
        getConfig(ctx).items.filter { it.appliesTo(period) && it.isDue(period) }

    // ===================== 今日逐项勾选 =====================

    private fun checkedKey(period: ReminderPeriod, date: String = todayStr()) =
        "checked_${period.name.lowercase()}_$date"

    fun checkedTexts(ctx: Context, period: ReminderPeriod): Set<String> =
        prefs(ctx).getStringSet(checkedKey(period), emptySet())?.toSet() ?: emptySet()

    fun isCheckedToday(ctx: Context, period: ReminderPeriod, text: String): Boolean =
        text in checkedTexts(ctx, period)

    /**
     * 勾选/取消勾选单项
     * - 勾选：写入今天日期，同时更新该时段的 lastDoneDate（"每 N 天"据此跳过）
     * - 取消：移除记录并把日期清空，让它重新回到待办
     */
    fun setItemChecked(ctx: Context, period: ReminderPeriod, text: String, checked: Boolean) {
        val p = prefs(ctx)
        val today = todayStr()
        // 清掉非今天的旧勾选记录，避免键无限增长
        p.all.keys.filter { it.startsWith("checked_") && !it.endsWith("_$today") }
            .forEach { p.edit().remove(it).apply() }

        val set = checkedTexts(ctx, period).toMutableSet()
        if (checked) set.add(text) else set.remove(text)
        p.edit().putStringSet(checkedKey(period), set).apply()

        val cfg = getConfig(ctx)
        val updated = cfg.items.map { item ->
            if (item.text != text) item else when (period) {
                ReminderPeriod.MORNING -> item.copy(lastMorningDoneDate = if (checked) today else null)
                ReminderPeriod.EVENING -> item.copy(lastEveningDoneDate = if (checked) today else null)
                ReminderPeriod.BOTH -> item
            }
        }
        saveConfig(ctx, cfg.copy(items = updated))
    }

    /** 该时段今天展示的项目是否已全部勾选 */
    fun allChecked(ctx: Context, period: ReminderPeriod): Boolean {
        val items = getPeriodItems(ctx, period)
        if (items.isEmpty()) return false
        val checked = checkedTexts(ctx, period)
        return items.all { it.text in checked }
    }

    /** 撤销该时段的"已完成"标记（取消某项勾选时用，让提醒恢复） */
    fun clearConfirmed(ctx: Context, period: ReminderPeriod) {
        when (period) {
            ReminderPeriod.MORNING ->
                prefs(ctx).edit().putString(KEY_MORNING_CONFIRMED_DATE, "").apply()
            ReminderPeriod.EVENING ->
                prefs(ctx).edit().putString(KEY_EVENING_CONFIRMED_DATE, "").apply()
            ReminderPeriod.BOTH -> Unit
        }
    }

    // ===================== 运行时状态 =====================

    fun todayStr(): String {
        val cal = Calendar.getInstance()
        return "%04d-%02d-%02d".format(cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    /**
     * 标记指定时段到期项目为已完成（只写该时段的日期，
     * 早晚都要的项目晚上还会再提醒一次）
     */
    fun markDueItemsDone(ctx: Context, period: ReminderPeriod) {
        val cfg = getConfig(ctx)
        val today = todayStr()
        val dueTexts = cfg.items.filter { it.appliesTo(period) && it.isDue(period) }.map { it.text }
        val updated = cfg.items.map { item ->
            if (!item.appliesTo(period) || !item.isDue(period)) item
            else when (period) {
                ReminderPeriod.MORNING -> item.copy(lastMorningDoneDate = today)
                ReminderPeriod.EVENING -> item.copy(lastEveningDoneDate = today)
                ReminderPeriod.BOTH -> item
            }
        }
        saveConfig(ctx, cfg.copy(items = updated))

        // 同步写入今日勾选集合，悬浮窗确认后主界面也显示为已勾选
        if (dueTexts.isNotEmpty()) {
            val set = checkedTexts(ctx, period).toMutableSet().apply { addAll(dueTexts) }
            prefs(ctx).edit().putStringSet(checkedKey(period), set).apply()
        }
    }

    fun recordMorningTriggered(ctx: Context) {
        prefs(ctx).edit().putString(KEY_LAST_MORNING_DATE, todayStr()).apply()
    }

    fun wasMorningTriggeredToday(ctx: Context): Boolean {
        return prefs(ctx).getString(KEY_LAST_MORNING_DATE, "") == todayStr()
    }

    fun recordEveningTriggered(ctx: Context) {
        prefs(ctx).edit().putString(KEY_LAST_EVENING_DATE, todayStr()).apply()
    }

    fun wasEveningTriggeredToday(ctx: Context): Boolean {
        return prefs(ctx).getString(KEY_LAST_EVENING_DATE, "") == todayStr()
    }

    fun confirmMorningDone(ctx: Context) {
        prefs(ctx).edit().putString(KEY_MORNING_CONFIRMED_DATE, todayStr()).apply()
    }

    fun isMorningDone(ctx: Context): Boolean {
        return prefs(ctx).getString(KEY_MORNING_CONFIRMED_DATE, "") == todayStr()
    }

    fun confirmEveningDone(ctx: Context) {
        prefs(ctx).edit().putString(KEY_EVENING_CONFIRMED_DATE, todayStr()).apply()
    }

    fun isEveningDone(ctx: Context): Boolean {
        return prefs(ctx).getString(KEY_EVENING_CONFIRMED_DATE, "") == todayStr()
    }

    // ===================== 工具 =====================

    private fun parseDate(s: String): Calendar? {
        return runCatching {
            val parts = s.split("-").map { it.toInt() }
            Calendar.getInstance().apply {
                set(parts[0], parts[1] - 1, parts[2], 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
        }.getOrNull()
    }
}
