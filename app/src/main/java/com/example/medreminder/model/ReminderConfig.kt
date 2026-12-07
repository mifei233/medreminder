package com.example.medreminder.model

/**
 * 提醒所属时间段
 * - MORNING 只早上提醒
 * - EVENING 只晚上提醒
 * - BOTH    早晚各提醒一次，且**分别打卡**（早上完成不影响晚上）
 */
enum class ReminderPeriod {
    MORNING, EVENING, BOTH;

    val label: String
        get() = when (this) {
            MORNING -> "早"
            EVENING -> "晚"
            BOTH -> "早晚"
        }
}

/**
 * 单项提醒
 *
 * @param text              提醒内容，如 "左氧氟沙星滴眼液"
 * @param intervalDays      每几天提醒一次。1 = 每天（默认）
 * @param period            属于早上 / 晚上 / 早晚都要
 * @param lastMorningDoneDate 上次早上完成的日期 (yyyy-MM-dd)
 * @param lastEveningDoneDate 上次晚上完成的日期 (yyyy-MM-dd)
 */
data class ReminderItem(
    val text: String,
    val intervalDays: Int = 1,
    val period: ReminderPeriod = ReminderPeriod.BOTH,
    val lastMorningDoneDate: String? = null,
    val lastEveningDoneDate: String? = null
)

/**
 * 全局提醒配置
 */
data class ReminderConfig(
    val morningStartHour: Int = 5,
    val morningStartMinute: Int = 0,
    val eveningStartHour: Int = 22,
    val eveningStartMinute: Int = 0,
    val morningIntervalMin: Int = 5,
    val eveningIntervalMin: Int = 60,
    val items: List<ReminderItem> = listOf(
        ReminderItem("生理盐水擦药", intervalDays = 1, period = ReminderPeriod.BOTH),
        ReminderItem("左氧氟沙星滴眼液", intervalDays = 1, period = ReminderPeriod.BOTH),
        ReminderItem("叶黄素补剂", intervalDays = 3, period = ReminderPeriod.EVENING)
    )
)
