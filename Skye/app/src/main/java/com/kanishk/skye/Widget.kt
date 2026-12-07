package com.kanishk.skye

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import java.time.format.DateTimeFormatter

class SkyWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SkyWidget()
}

class SkyWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(110.dp, 50.dp), DpSize(250.dp, 50.dp), DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp)))
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = Store(context); val w = s.primaryWeather(); val imp = s.imperial
        provideContent { GlanceTheme { WidgetContent(w, imp) } }
    }
}

@Composable
private fun WidgetContent(w: Weather?, imp: Boolean) {
    val size = LocalSize.current
    val root = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(24.dp)
        .appWidgetBackground().padding(12.dp).clickable(actionStartActivity(Intent(LocalContext.current, MainActivity::class.java)))
    val on = GlanceTheme.colors.onSurface; val sub = GlanceTheme.colors.onSurfaceVariant
    if (w == null) {
        Box(root, contentAlignment = Alignment.Center) { Text("Open Skye to set up", style = TextStyle(color = on, fontSize = 14.sp)) }
        return
    }
    val d = w.daily.firstOrNull()
    val hl = d?.let { "H ${deg(it.max, imp)}  L ${deg(it.min, imp)}" } ?: ""
    val emoji = emojiOf(w.code, w.isDay)
    when {
        size.height < 100.dp -> Row(root, verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, style = TextStyle(fontSize = 28.sp)); Spacer(GlanceModifier.width(8.dp))
            Text(deg(w.temp, imp), style = TextStyle(color = on, fontSize = 26.sp, fontWeight = FontWeight.Medium))
            if (size.width >= 200.dp) {
                Spacer(GlanceModifier.width(10.dp))
                Column { Text(w.name, maxLines = 1, style = TextStyle(color = on, fontSize = 13.sp)); Text(labelOf(w.code), maxLines = 1, style = TextStyle(color = sub, fontSize = 12.sp)) }
            }
        }
        size.width < 200.dp -> Column(root, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(emoji, style = TextStyle(fontSize = 30.sp)); Spacer(GlanceModifier.width(6.dp))
                Text(deg(w.temp, imp), style = TextStyle(color = on, fontSize = 30.sp, fontWeight = FontWeight.Medium))
            }
            Text(labelOf(w.code), maxLines = 1, style = TextStyle(color = on, fontSize = 13.sp))
            Text(hl, maxLines = 1, style = TextStyle(color = sub, fontSize = 12.sp))
            Text(w.name, maxLines = 1, style = TextStyle(color = sub, fontSize = 11.sp))
        }
        else -> Column(root) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(emoji, style = TextStyle(fontSize = 34.sp)); Spacer(GlanceModifier.width(8.dp))
                Text(deg(w.temp, imp), style = TextStyle(color = on, fontSize = 34.sp, fontWeight = FontWeight.Medium))
                Spacer(GlanceModifier.width(12.dp))
                Column {
                    Text(w.name, maxLines = 1, style = TextStyle(color = on, fontSize = 14.sp, fontWeight = FontWeight.Medium))
                    Text("${labelOf(w.code)} · $hl", maxLines = 1, style = TextStyle(color = sub, fontSize = 12.sp))
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            Row(GlanceModifier.fillMaxWidth()) {
                w.hourly.filterIndexed { i, _ -> i % 2 == 1 }.take(5).forEach { h ->
                    Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(h.time.format(DateTimeFormatter.ofPattern("ha")), style = TextStyle(color = sub, fontSize = 11.sp))
                        Text(emojiOf(h.code, h.isDay), style = TextStyle(fontSize = 18.sp))
                        Text(deg(h.temp, imp), style = TextStyle(color = on, fontSize = 12.sp))
                    }
                }
            }
        }
    }
}
