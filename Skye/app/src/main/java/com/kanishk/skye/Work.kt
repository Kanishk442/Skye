package com.kanishk.skye

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.glance.appwidget.updateAll
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object Notifs {
    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("morning", "Morning advice", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel("live", "Current weather", NotificationManager.IMPORTANCE_LOW).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC; setShowBadge(false)
        })
    }
    private fun open(ctx: Context) = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    @SuppressLint("MissingPermission")
    private fun post(ctx: Context, id: Int, n: Notification) {
        try { val nm = NotificationManagerCompat.from(ctx); if (nm.areNotificationsEnabled()) nm.notify(id, n) } catch (_: SecurityException) {}
    }

    fun morning(ctx: Context, w: Weather, s: Store) {
        val imp = s.imperial; val d = w.daily.firstOrNull()
        val tips = tipsFor(w, imp, s.rules)
        val head = "${emojiOf(w.code, w.isDay)} ${deg(w.temp, imp)} ${labelOf(w.code)}" + (d?.let { " · H ${deg(it.max, imp)} L ${deg(it.min, imp)}" } ?: "")
        val body = if (tips.isEmpty()) "Looks like an easy day — nothing special to prepare for. 🙂" else tips.joinToString("\n")
        val n = NotificationCompat.Builder(ctx, "morning").setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Good morning · ${w.name}").setContentText(tips.firstOrNull() ?: head)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$head\n$body")).setContentIntent(open(ctx)).setAutoCancel(true).build()
        post(ctx, 1, n)
    }

    fun live(ctx: Context, w: Weather, s: Store) {
        if (!s.lockNotif) { NotificationManagerCompat.from(ctx).cancel(2); return }
        val imp = s.imperial; val d = w.daily.firstOrNull()
        val n = NotificationCompat.Builder(ctx, "live").setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("${emojiOf(w.code, w.isDay)} ${deg(w.temp, imp)} · ${labelOf(w.code)}")
            .setContentText(w.name + (d?.let { " · H ${deg(it.max, imp)} L ${deg(it.min, imp)}" } ?: ""))
            .setOngoing(true).setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW).setContentIntent(open(ctx)).build()
        post(ctx, 2, n)
    }
}

class RefreshWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val s = Store(applicationContext); val l = s.primary() ?: return Result.success()
        try { withContext(Dispatchers.IO) { s.saveCache(l.key, Api.fetch(l.lat, l.lon)) } } catch (e: Exception) { return Result.retry() }
        s.primaryWeather()?.let { Notifs.live(applicationContext, it, s) }
        SkyWidget().updateAll(applicationContext)
        return Result.success()
    }
}

class MorningWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val s = Store(applicationContext); if (!s.morning) return Result.success()
        val l = s.primary() ?: return Result.success()
        withContext(Dispatchers.IO) { try { s.saveCache(l.key, Api.fetch(l.lat, l.lon)) } catch (_: Exception) {} }
        val w = s.primaryWeather()
        if (w != null && System.currentTimeMillis() - w.fetchedAt < 6 * 3600_000L) Notifs.morning(applicationContext, w, s)
        SkyWidget().updateAll(applicationContext)
        return Result.success()
    }
}

object Sched {
    fun start(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        wm.enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
        scheduleMorning(ctx, false)
    }
    fun scheduleMorning(ctx: Context, replace: Boolean) {
        val s = Store(ctx); val wm = WorkManager.getInstance(ctx)
        if (!s.morning) { wm.cancelUniqueWork("morning"); return }
        val now = LocalDateTime.now(); var t = now.toLocalDate().atTime(s.morningH, s.morningM)
        if (!t.isAfter(now)) t = t.plusDays(1)
        val req = PeriodicWorkRequestBuilder<MorningWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(Duration.between(now, t).toMillis(), TimeUnit.MILLISECONDS).build()
        wm.enqueueUniquePeriodicWork("morning", if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP, req)
    }
}
