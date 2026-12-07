package com.example.medreminder.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.medreminder.model.ReminderPeriod
import com.example.medreminder.service.ReminderOverlayService
import com.example.medreminder.util.Prefs
import com.example.medreminder.util.ReminderScheduler

/**
 * AlarmManager 触发 → 启动悬浮窗 Service → 排下一次闹钟
 *
 * 时间规则：
 * - 早上序列只在 12:00 前有效
 * - 晚上序列只在 23:30 前有效
 * - 22:00 锚点负责自动启动晚上序列，并在启动时结束仍然挂着的早上序列
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val rawId = intent.getIntExtra("alarm_id", 0)
        Log.d(TAG, "AlarmReceiver fired rawId=$rawId")

        // 每晚 22:00 的锚点：自动启动晚上提醒
        if (rawId == ReminderScheduler.ALARM_EVENING_ANCHOR) {
            handleEveningAnchor(context)
            return
        }

        // 测试闹钟（1101/1102）映射成正式 ID（1001/1002）
        val isTest = rawId == ReminderScheduler.ALARM_TEST_MORNING ||
                rawId == ReminderScheduler.ALARM_TEST_EVENING
        val alarmId = when (rawId) {
            ReminderScheduler.ALARM_TEST_MORNING -> ReminderScheduler.ALARM_MORNING
            ReminderScheduler.ALARM_TEST_EVENING -> ReminderScheduler.ALARM_EVENING
            else -> rawId
        }
        val period = if (alarmId == ReminderScheduler.ALARM_EVENING)
            ReminderPeriod.EVENING else ReminderPeriod.MORNING

        if (!isTest) {
            // 超出该时段的截止时间 → 不再提醒（早上 12:00 / 晚上 23:30 截止）
            val insideWindow = when (period) {
                ReminderPeriod.MORNING -> ReminderScheduler.isWithinMorningWindow(context)
                else -> ReminderScheduler.isWithinEveningWindow(context)
            }
            if (!insideWindow) {
                Log.d(TAG, "outside $period window → stop")
                ReminderScheduler.cancel(context, alarmId)
                return
            }

            // 该时段今天已确认
            if (period == ReminderPeriod.MORNING && Prefs.isMorningDone(context)) {
                ReminderScheduler.cancel(context, ReminderScheduler.ALARM_MORNING); return
            }
            if (period == ReminderPeriod.EVENING && Prefs.isEveningDone(context)) {
                ReminderScheduler.cancel(context, ReminderScheduler.ALARM_EVENING); return
            }

            // 该时段今天没有到期项目
            if (Prefs.getDueItems(context, period).isEmpty()) {
                Log.d(TAG, "no due items for $period → stop")
                ReminderScheduler.cancel(context, alarmId); return
            }
        }

        showOverlay(context, alarmId, isTest)

        // 只有正式闹钟才排下一次，且不越过截止时间
        if (!isTest) {
            val cfg = Prefs.getConfig(context)
            val interval = when (alarmId) {
                ReminderScheduler.ALARM_EVENING -> cfg.eveningIntervalMin
                else -> cfg.morningIntervalMin
            }
            ReminderScheduler.scheduleNextInWindow(context, alarmId, interval * 60L * 1000L)
        }
    }

    /** 22:00 锚点：启动晚上序列，并结束可能还挂着的早上序列 */
    private fun handleEveningAnchor(context: Context) {
        // 不管今天是否提醒，先把明天的锚点排上，保证每天都能自动启动
        ReminderScheduler.scheduleEveningAnchor(context)

        if (Prefs.isEveningDone(context) ||
            Prefs.getDueItems(context, ReminderPeriod.EVENING).isEmpty()
        ) {
            Log.d(TAG, "evening anchor: nothing to remind")
            return
        }
        // 晚间开始 → 早上序列作废，避免两个窗口交替弹
        ReminderScheduler.cancel(context, ReminderScheduler.ALARM_MORNING)

        if (Prefs.wasEveningTriggeredToday(context)) {
            // 已经在解锁时弹过，只保证序列继续
            ReminderScheduler.startEveningSeries(context)
            return
        }
        Prefs.recordEveningTriggered(context)
        showOverlay(context, ReminderScheduler.ALARM_EVENING, isTest = false)
        ReminderScheduler.startEveningSeries(context)
    }

    private fun showOverlay(context: Context, alarmId: Int, isTest: Boolean) {
        val svcIntent = Intent(context, ReminderOverlayService::class.java)
            .apply {
                putExtra(ReminderOverlayService.EXTRA_ALARM_ID, alarmId)
                putExtra(ReminderOverlayService.EXTRA_IS_TEST, isTest)
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(svcIntent)
        } else {
            context.startService(svcIntent)
        }
    }

    companion object { private const val TAG = "AlarmReceiver" }
}
