package com.example.medreminder.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.medreminder.model.ReminderPeriod
import com.example.medreminder.receiver.AlarmReceiver
import java.util.Calendar

/**
 * 闹钟调度统一入口
 *
 * 时间规则：
 * - 早上：首次解锁时启动，只在 [早上起点, 12:00) 内提醒
 * - 晚上：每天 [晚上起点, 23:30) 内提醒，由 22:00 锚点自动启动，不依赖解锁
 * - 任何时段内只要手动确认（或没有到期项目）就立即停止
 */
object ReminderScheduler {

    private const val TAG = "ReminderScheduler"

    const val ALARM_MORNING = 1001
    const val ALARM_EVENING = 1002
    const val ALARM_EVENING_ANCHOR = 1003   // 每天晚间起点的启动闹钟
    const val ALARM_TEST_MORNING = 1101      // 一次性测试（不触发循环）
    const val ALARM_TEST_EVENING = 1102
    const val ALARM_ACTION = "com.example.medreminder.ALARM_TRIGGERED"

    /** 早上最晚提醒到 12:00（不含） */
    private const val MORNING_END_HOUR = 12
    /** 晚上最晚提醒到 23:30（不含） */
    private const val EVENING_END_HOUR = 23
    private const val EVENING_END_MINUTE = 30

    /** 触发早上的提醒序列（第一次由 UnlockReceiver 调） */
    fun startMorningSeries(ctx: Context) {
        val cfg = Prefs.getConfig(ctx)
        scheduleNextInWindow(ctx, ALARM_MORNING, cfg.morningIntervalMin * 60L * 1000L)
    }

    /** 触发晚上的提醒序列 */
    fun startEveningSeries(ctx: Context) {
        val cfg = Prefs.getConfig(ctx)
        scheduleNextInWindow(ctx, ALARM_EVENING, cfg.eveningIntervalMin * 60L * 1000L)
    }

    /** 闹钟触发时排下一次；超出该时段截止时间则自动取消，不再打扰 */
    fun scheduleNextInWindow(ctx: Context, alarmId: Int, intervalMs: Long): Boolean {
        val next = Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() + intervalMs }
        val inside = when (alarmId) {
            ALARM_MORNING -> isWithinMorningWindow(ctx, next)
            ALARM_EVENING -> isWithinEveningWindow(ctx, next)
            else -> true
        }
        if (!inside) {
            cancel(ctx, alarmId)
            Log.d(TAG, "next alarm outside window, stop alarmId=$alarmId next=${next.time}")
            return false
        }
        setAlarm(ctx, alarmId, next.timeInMillis)
        Log.d(TAG, "scheduleNextInWindow alarmId=$alarmId next=${next.time}")
        return true
    }

    /** 取消单个时段的闹钟（避免早上的闹钟误把晚上的也取消掉） */
    fun cancel(ctx: Context, alarmId: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntentFor(ctx, alarmId))
        Log.d(TAG, "cancel alarmId=$alarmId")
    }

    /** 手动确认 → 取消今天所有提醒序列（保留每天晚间的启动锚点） */
    fun cancelAll(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntentFor(ctx, ALARM_MORNING))
        am.cancel(pendingIntentFor(ctx, ALARM_EVENING))
        am.cancel(pendingIntentFor(ctx, ALARM_TEST_MORNING))
        am.cancel(pendingIntentFor(ctx, ALARM_TEST_EVENING))
        Log.d(TAG, "cancelAll (anchor kept)")
    }

    /**
     * 一次性测试：delayMs 后触发悬浮窗，不排后续循环闹钟。
     */
    fun scheduleTest(ctx: Context, isMorning: Boolean, delayMs: Long = 2000L) {
        val alarmId = if (isMorning) ALARM_TEST_MORNING else ALARM_TEST_EVENING
        val triggerAt = System.currentTimeMillis() + delayMs
        setAlarm(ctx, alarmId, triggerAt)
        Log.d(TAG, "scheduleTest isMorning=$isMorning triggerAt=$triggerAt")
    }

    // ===================== 时间窗口 =====================

    fun isWithinMorningWindow(ctx: Context, cal: Calendar = Calendar.getInstance()): Boolean {
        val cfg = Prefs.getConfig(ctx)
        val start = cal.cloneAt(cfg.morningStartHour, cfg.morningStartMinute)
        val end = cal.cloneAt(MORNING_END_HOUR, 0)
        // 早上起点若被配置到 12:00 之后，视为没有早上窗口
        return start.before(end) && !cal.before(start) && cal.before(end)
    }

    fun isWithinEveningWindow(ctx: Context, cal: Calendar = Calendar.getInstance()): Boolean {
        val cfg = Prefs.getConfig(ctx)
        val start = cal.cloneAt(cfg.eveningStartHour, cfg.eveningStartMinute)
        val end = cal.cloneAt(EVENING_END_HOUR, EVENING_END_MINUTE)
        return start.before(end) && !cal.before(start) && cal.before(end)
    }

    private fun Calendar.cloneAt(hour: Int, minute: Int): Calendar =
        (clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    // ===================== 晚间锚点 =====================

    /**
     * 每天在晚间起点排一个启动闹钟，保证 22:00 一到就自动开始晚上提醒，
     * 不依赖用户是否解锁手机。
     */
    fun scheduleEveningAnchor(ctx: Context) {
        val cfg = Prefs.getConfig(ctx)
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, cfg.eveningStartHour)
            set(Calendar.MINUTE, cfg.eveningStartMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(now)) add(Calendar.DAY_OF_MONTH, 1)
        }
        setAlarm(ctx, ALARM_EVENING_ANCHOR, target.timeInMillis)
        Log.d(TAG, "evening anchor scheduled at ${target.time}")
    }

    /**
     * 开机 / 应用更新 / 保存设置后恢复调度
     */
    fun rescheduleAfterBoot(ctx: Context) {
        // 每晚的启动锚点始终恢复
        scheduleEveningAnchor(ctx)

        val cfg = Prefs.getConfig(ctx)
        val now = Calendar.getInstance()

        // 早上：如果已在窗口内、且今天还没触发过、有到期项 → 继续早上序列
        if (!Prefs.isMorningDone(ctx) &&
            isWithinMorningWindow(ctx, now) &&
            Prefs.getDueItems(ctx, ReminderPeriod.MORNING).isNotEmpty()
        ) {
            if (!Prefs.wasMorningTriggeredToday(ctx)) Prefs.recordMorningTriggered(ctx)
            scheduleNextInWindow(ctx, ALARM_MORNING, cfg.morningIntervalMin * 60L * 1000L)
        }

        // 晚上：如果已在窗口内且有到期项 → 继续晚上序列
        if (!Prefs.isEveningDone(ctx) &&
            isWithinEveningWindow(ctx, now) &&
            Prefs.getDueItems(ctx, ReminderPeriod.EVENING).isNotEmpty()
        ) {
            if (!Prefs.wasEveningTriggeredToday(ctx)) Prefs.recordEveningTriggered(ctx)
            scheduleNextInWindow(ctx, ALARM_EVENING, cfg.eveningIntervalMin * 60L * 1000L)
        }
    }

    // ===================== 内部 =====================

    private fun setAlarm(ctx: Context, alarmId: Int, triggerAtMs: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntentFor(ctx, alarmId)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
                return
            }
        }
        // 降级：不精确但可靠
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
    }

    private fun pendingIntentFor(ctx: Context, alarmId: Int): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).apply {
            action = ALARM_ACTION
            putExtra("alarm_id", alarmId)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(ctx, alarmId, intent, flags)
    }
}
