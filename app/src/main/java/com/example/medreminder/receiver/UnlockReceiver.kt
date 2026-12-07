package com.example.medreminder.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.medreminder.MainActivity
import com.example.medreminder.R
import com.example.medreminder.model.ReminderPeriod
import com.example.medreminder.service.ReminderOverlayService
import com.example.medreminder.util.Prefs
import com.example.medreminder.util.ReminderScheduler
import java.util.Calendar

/**
 * 监听 ACTION_USER_PRESENT（手机解锁）
 *
 * 行为：
 * 1. 首次解锁且已过早上起点（并且还没到晚上起点）→ 立即弹窗 + 排 5 分钟重提醒
 * 2. 首次解锁且已过晚上起点 → 立即弹窗 + 排 1 小时重提醒
 * 3. 同一时段只有"当天第一次解锁"会立即弹窗，后续重复提醒交给闹钟，
 *    这样「稍后再说」才不会被下一次解锁立刻打断
 */
class UnlockReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_USER_PRESENT) return

        Log.d(TAG, "USER_PRESENT received")
        val now = Calendar.getInstance()

        // 早晚分别判断到期项目（同一项可以是"早晚各一次"）
        val morningDue = Prefs.getDueItems(context, ReminderPeriod.MORNING)
        val eveningDue = Prefs.getDueItems(context, ReminderPeriod.EVENING)

        // 两个时段今天都没有到期项目 → 不需要提醒，顺手清掉残留闹钟
        if (morningDue.isEmpty() && eveningDue.isEmpty()) {
            Log.d(TAG, "no due items today → cancel all")
            ReminderScheduler.cancelAll(context)
            return
        }

        // 早上：首次解锁 + 在 [早上起点, 12:00) 内 + 该时段有到期项
        if (!Prefs.wasMorningTriggeredToday(context) &&
            ReminderScheduler.isWithinMorningWindow(context, now) &&
            !Prefs.isMorningDone(context) &&
            morningDue.isNotEmpty()
        ) {
            Log.d(TAG, "→ trigger morning series + immediate overlay")
            Prefs.recordMorningTriggered(context)
            ReminderScheduler.startMorningSeries(context)
            showOverlayNow(context, ReminderScheduler.ALARM_MORNING)
        }

        // 晚上：当天第一次解锁才立即弹窗，后续由每小时闹钟负责
        // 时间窗 [晚上起点, 23:30)，23:30 之后不再提醒
        if (ReminderScheduler.isWithinEveningWindow(context, now) &&
            !Prefs.wasEveningTriggeredToday(context) &&
            !Prefs.isEveningDone(context) &&
            eveningDue.isNotEmpty()
        ) {
            Log.d(TAG, "→ trigger evening series + immediate overlay")
            Prefs.recordEveningTriggered(context)
            ReminderScheduler.startEveningSeries(context)
            showOverlayNow(context, ReminderScheduler.ALARM_EVENING)
        }
    }

    private fun showOverlayNow(ctx: Context, alarmId: Int) {
        val svc = Intent(ctx, ReminderOverlayService::class.java)
            .apply { putExtra(ReminderOverlayService.EXTRA_ALARM_ID, alarmId) }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(svc)
            } else {
                ctx.startService(svc)
            }
        } catch (e: Exception) {
            // Android 12+ 后台启动前台服务受限，且未授予悬浮窗权限时可能被系统拒绝。
            // 这里降级成高优先级通知，避免整个解锁广播崩溃。
            Log.w(TAG, "startForegroundService failed, fallback to notification", e)
            postFallbackNotification(ctx, alarmId)
        }
    }

    private fun postFallbackNotification(ctx: Context, alarmId: Int) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val channelId = "med_fallback_channel_v2"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(
                channelId, "MedReminder 提醒（无声）", NotificationManager.IMPORTANCE_HIGH).apply {
                // 高优先级保留横幅提示，但完全静音、不震动
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
            })
        }
        val period = if (alarmId == ReminderScheduler.ALARM_EVENING)
            ReminderPeriod.EVENING else ReminderPeriod.MORNING
        val dueItems = Prefs.getDueItems(ctx, period)
        val body = if (dueItems.isEmpty()) "该时段提醒已全部完成"
        else dueItems.joinToString(" / ") { "•${it.text}" }
        val pi = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        nm.notify(9998, NotificationCompat.Builder(ctx, channelId)
            .setContentTitle(if (alarmId == ReminderScheduler.ALARM_EVENING) "🌙 睡前提醒" else "💊 用药提醒")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(pi).build())
    }

    companion object { private const val TAG = "UnlockReceiver" }
}
