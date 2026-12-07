package com.kanishk.skye

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.TimePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale
import kotlin.math.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifs.channels(this)
        Sched.start(this)
        setContent { SkyeTheme { App() } }
    }
}

@Composable
fun SkyeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme(); val ctx = LocalContext.current
    val cs = if (Build.VERSION.SDK_INT >= 31) { if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx) } else if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = cs) { CompositionLocalProvider(LocalContentColor provides cs.onBackground, content = content) }
}

class UiState(val w: Weather?, val loading: Boolean = false, val err: Boolean = false)

@Suppress("DEPRECATION")
fun placeName(ctx: Context, lat: Double, lon: Double): String = try {
    val a = android.location.Geocoder(ctx, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
    a?.locality ?: a?.subAdminArea ?: a?.adminArea ?: "Current location"
} catch (e: Exception) { "Current location" }

class VM(app: Application) : AndroidViewModel(app) {
    val store = Store(app)
    var saved by mutableStateOf(store.locations())
    var useGps by mutableStateOf(store.useGps)
    var gps by mutableStateOf(store.lastGps())
    var imperial by mutableStateOf(store.imperial)
    var lockNotif by mutableStateOf(store.lockNotif)
    var morning by mutableStateOf(store.morning)
    var mh by mutableStateOf(store.morningH)
    var mm by mutableStateOf(store.morningM)
    var rules by mutableStateOf(store.rules)
    val ui = mutableStateMapOf<String, UiState>()
    val pages: List<Loc> get() = (if (useGps) listOfNotNull(gps) else emptyList()) + saved

    init { pages.forEach { loadCached(it) } }

    private fun loadCached(l: Loc) {
        store.cache(l.key)?.let { try { ui[l.key] = UiState(parseWeather(l.name, it)) } catch (_: Exception) {} }
    }

    fun refresh(l: Loc, force: Boolean = false) {
        val cur = ui[l.key]; val cw = cur?.w
        if (cur?.loading == true) return
        if (!force && cw != null && System.currentTimeMillis() - cw.fetchedAt < 20 * 60_000L) return
        ui[l.key] = UiState(cw, loading = true)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val raw = Api.fetch(l.lat, l.lon); store.saveCache(l.key, raw)
                val w = parseWeather(l.name, raw); ui[l.key] = UiState(w)
                if (l.key == store.primary()?.key) { SkyWidget().updateAll(getApplication()); Notifs.live(getApplication(), w, store) }
            } catch (e: Exception) { ui[l.key] = UiState(cw, err = true) }
        }
    }
    fun refreshAll(force: Boolean = false) = pages.forEach { refresh(it, force) }

    fun locate() {
        val app = getApplication<Application>()
        if (!useGps || ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        viewModelScope.launch {
            try {
                val c = LocationServices.getFusedLocationProviderClient(app)
                val loc = c.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await() ?: c.lastLocation.await() ?: return@launch
                val name = withContext(Dispatchers.IO) { placeName(app, loc.latitude, loc.longitude) }
                val l = Loc(name, loc.latitude, loc.longitude, true)
                store.saveGps(l); gps = l; loadCached(l); refresh(l, true)
            } catch (_: Exception) {}
        }
    }
    fun add(l: Loc) { if (saved.none { it.key == l.key }) { saved = saved + l; store.saveLocations(saved); loadCached(l); refresh(l, true) } }
    fun remove(l: Loc) { saved = saved - l; store.saveLocations(saved) }
    fun makeFirst(l: Loc) { saved = listOf(l) + (saved - l); store.saveLocations(saved) }
}

/* ---------- iOS-style frosted glass (real backdrop blur, Android 12+) ---------- */
class GlassState(val raw: GraphicsLayer, val blurred: GraphicsLayer) {
    var host by mutableStateOf<LayoutCoordinates?>(null)
}
val LocalGlass = compositionLocalOf<GlassState?> { null }

@Composable
fun rememberGlassState(): GlassState {
    val r = rememberGraphicsLayer(); val b = rememberGraphicsLayer()
    return remember(r, b) { GlassState(r, b) }
}

/** Put on the background that glass panels should blur. */
fun Modifier.glassSource(g: GlassState): Modifier = this
    .onGloballyPositioned { g.host = it }
    .drawWithContent {
        g.raw.record { this@drawWithContent.drawContent() }
        if (Build.VERSION.SDK_INT >= 31) {
            val r = 26.dp.toPx()
            g.blurred.renderEffect = BlurEffect(r, r, TileMode.Clamp)
            g.blurred.colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.6f) })
            g.blurred.record { drawLayer(g.raw) }
        }
        drawLayer(g.raw)
    }

@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp), strength: Float = 1f): Modifier {
    val cs = MaterialTheme.colorScheme
    val g = LocalGlass.current
    val blur = g != null && Build.VERSION.SDK_INT >= 31
    var own by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var m = this.clip(shape)
    if (blur && g != null) {
        m = m.onGloballyPositioned { own = it; tick++ }.drawBehind {
            val t = tick
            val h = g.host; val o = own
            if (t >= 0 && h != null && o != null && h.isAttached && o.isAttached) {
                val p = h.localPositionOf(o, Offset.Zero)
                translate(-p.x, -p.y) { drawLayer(g.blurred) }
            }
        }
    }
    val tint = (if (blur) 0.26f else 0.52f) * strength
    return m
        .background(cs.surface.copy(alpha = tint))
        .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.04f))))
        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.75f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.35f))), shape)
}

@Composable
fun App(vm: VM = viewModel()) {
    var screen by remember { mutableStateOf("home") }
    val ctx = LocalContext.current; val view = LocalView.current; val dark = isSystemInDarkTheme()
    val cs = MaterialTheme.colorScheme
    SideEffect { WindowCompat.getInsetsController((view.context as Activity).window, view).isAppearanceLightStatusBars = screen != "home" && !dark }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { vm.locate() }
    LaunchedEffect(Unit) {
        val need = buildList {
            add(Manifest.permission.ACCESS_COARSE_LOCATION); add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = need.filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) launcher.launch(missing.toTypedArray())
    }
    LifecycleResumeEffect(Unit) { vm.locate(); vm.refreshAll(); onPauseOrDispose { } }
    BackHandler(screen != "home") { screen = "home" }
    Box(Modifier.fillMaxSize().background(cs.background)) {
        Crossfade(screen, label = "nav") { s ->
            when (s) {
                "home" -> Home(vm, { screen = "locs" }, { screen = "set" })
                "locs" -> Locations(vm) { screen = "home" }
                else -> SettingsScreen(vm) { screen = "home" }
            }
        }
    }
}

@Composable
fun Home(vm: VM, onLocs: () -> Unit, onSettings: () -> Unit) {
    val pages = vm.pages
    if (pages.isEmpty()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("☁️", fontSize = 64.sp)
            Text("Welcome to Skye", fontSize = 24.sp, fontWeight = FontWeight.Medium)
            Text("Allow location access or add a city to get started.", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Button(onLocs) { Text("Add a city") }
            TextButton(onSettings) { Text("Settings") }
        }
        return
    }
    val pager = rememberPagerState(pageCount = { pages.size })
    val ink = MaterialTheme.colorScheme.onSurface
    val gstates = pages.indices.map { i -> key(i) { rememberGlassState() } }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { i -> LocPage(vm, pages[i], gstates[i]) }
        CompositionLocalProvider(LocalGlass provides gstates.getOrNull(pager.currentPage)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)
                .glass(RoundedCornerShape(28.dp), 0.9f).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onLocs) { Icon(Icons.Default.Place, "Locations", tint = ink) }
            Row(Modifier.weight(1f), Arrangement.Center) {
                repeat(pages.size) { i ->
                    val sel = i == pager.currentPage
                    Box(Modifier.padding(3.dp).size(if (sel) 8.dp else 6.dp).clip(CircleShape).background(ink.copy(alpha = if (sel) 0.9f else 0.35f)))
                }
            }
            IconButton({ pages.getOrNull(pager.currentPage)?.let { vm.refresh(it, true) } }) { Icon(Icons.Default.Refresh, "Refresh", tint = ink) }
            IconButton(onSettings) { Icon(Icons.Default.Settings, "Settings", tint = ink) }
        }
        }
    }
}

val TF: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

@Composable
fun GlassPanel(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().glass().padding(16.dp)) {
        Text(title.uppercase(), fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp)); content()
    }
}

@Composable
fun Gauge(frac: Float) {
    val brush = Brush.horizontalGradient(listOf(Color(0xFF4CAF50), Color(0xFFFFEB3B), Color(0xFFFF9800), Color(0xFFE53935), Color(0xFF8E24AA)))
    Box(Modifier.fillMaxWidth().height(10.dp), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(brush))
        Box(Modifier.fillMaxWidth(frac.coerceIn(0.05f, 1f)).height(10.dp), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White).border(1.dp, Color.Black.copy(alpha = 0.3f), CircleShape))
        }
    }
}

@Composable
fun Stat(title: String, value: String, sub: String, modifier: Modifier, valueColor: Color = MaterialTheme.colorScheme.onSurface, gauge: Float? = null, trailing: (@Composable () -> Unit)? = null) {
    Column(modifier.glass().padding(16.dp)) {
        Text(title.uppercase(), fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, fontSize = 28.sp, fontWeight = FontWeight.Medium, color = valueColor)
            Spacer(Modifier.weight(1f)); trailing?.invoke()
        }
        if (gauge != null) { Spacer(Modifier.height(6.dp)); Gauge(gauge); Spacer(Modifier.height(6.dp)) }
        Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SunArc(now: LocalDateTime, rise: LocalDateTime, sunset: LocalDateTime, modifier: Modifier) {
    val pri = MaterialTheme.colorScheme.primary; val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    val total = Duration.between(rise, sunset).seconds.toFloat().coerceAtLeast(1f)
    val frac = (Duration.between(rise, now).seconds / total).coerceIn(0f, 1f)
    val day = now.isAfter(rise) && now.isBefore(sunset)
    Canvas(modifier) {
        val pad = 16.dp.toPx(); val top = 10.dp.toPx(); val base = size.height - 10.dp.toPx()
        val rx = (size.width - 2 * pad) / 2f; val ry = base - top
        val tl = Offset(pad, top); val sz = Size(2 * rx, 2 * ry)
        drawLine(dim, Offset(0f, base), Offset(size.width, base), 2.dp.toPx())
        drawArc(dim, 180f, 180f, false, tl, sz, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f))))
        if (day) {
            drawArc(pri, 180f, 180f * frac, false, tl, sz, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            val a = Math.PI * frac
            val p = Offset(size.width / 2f - rx * cos(a).toFloat(), base - ry * sin(a).toFloat())
            drawCircle(Color(0x55FFC107), 16.dp.toPx(), p); drawCircle(Color(0xFFFFC107), 8.dp.toPx(), p)
        }
    }
}

@Composable
fun LocPage(vm: VM, loc: Loc, g: GlassState) {
    val st = vm.ui[loc.key]; val w = st?.w
    LaunchedEffect(loc.key) { vm.refresh(loc) }
    if (w == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            if (st?.err == true) Text("Couldn't load weather.\nCheck your connection.", textAlign = TextAlign.Center) else CircularProgressIndicator()
        }
        return
    }
    val cs = MaterialTheme.colorScheme
    val imp = vm.imperial; val kind = kindOf(w.code); val d = w.daily[0]
    val dusk = w.isDay && (abs(Duration.between(w.now, d.sunrise).toMinutes()) < 40 || abs(Duration.between(w.now, d.sunset).toMinutes()) < 40)
    val moon = moonPhase(w.now.toLocalDate())
    val pad = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    val sv = cs.onSurfaceVariant
    val lines = listOfNotNull(rainSoon(w)) + tipsFor(w, imp, vm.rules)
    val sb = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val fadePx = with(LocalDensity.current) { (sb + 64.dp + 36.dp).toPx() }
    val shadow = androidx.compose.ui.text.TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.3f), Offset(0f, 2f), 10f))
    CompositionLocalProvider(LocalGlass provides g) {
    Box(Modifier.fillMaxSize()) {
        SkyScene(kind, w.isDay, dusk, moon, Modifier.fillMaxSize().glassSource(g))
        LazyColumn(
            Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.75f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = fadePx),
                    size = Size(size.width, fadePx), blendMode = BlendMode.DstIn)
            },
            contentPadding = PaddingValues(bottom = 32.dp + nav)
        ) {
            item {
                Box(Modifier.fillMaxWidth().height(450.dp)) {
                    Column(Modifier.padding(top = sb + 84.dp, start = 28.dp, end = 28.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (loc.gps) Icon(Icons.Default.Place, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text(loc.name, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = Color.White, style = shadow)
                        }
                        Text(deg(w.temp, imp), fontSize = 104.sp, fontWeight = FontWeight.ExtraLight, color = Color.White, style = shadow)
                        Text("${emojiOf(w.code, w.isDay)} ${labelOf(w.code)}", fontSize = 20.sp, color = Color.White, style = shadow)
                        Text("H ${deg(d.max, imp)}  L ${deg(d.min, imp)} · Feels like ${deg(w.feels, imp)}", fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f), style = shadow)
                    }
                    Mascot(kind, w.temp, w.aqi, w.isDay, Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 12.dp).size(110.dp, 160.dp))
                }
            }
            item {
                GlassPanel("✨ Today", pad) {
                    if (st?.err == true) Text("Offline — showing last update", fontSize = 12.sp, color = cs.error)
                    if (lines.isEmpty()) Text("Nothing to worry about today 🙂", fontSize = 15.sp)
                    lines.forEach { Text(it, fontSize = 15.sp, modifier = Modifier.padding(vertical = 3.dp)) }
                }
            }
            item {
                GlassPanel("Hourly forecast", pad) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        itemsIndexed(w.hourly) { i, h ->
                            Column(
                                Modifier.clip(RoundedCornerShape(20.dp)).background(if (i == 0) cs.primary.copy(alpha = 0.22f) else Color.Transparent).padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(if (i == 0) "Now" else h.time.format(DateTimeFormatter.ofPattern("h a")), fontSize = 12.sp, color = sv)
                                Text(emojiOf(h.code, h.isDay), fontSize = 22.sp, modifier = Modifier.padding(vertical = 4.dp))
                                Text(deg(h.temp, imp), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(if (h.pop >= 20) "${h.pop}%" else " ", fontSize = 11.sp, color = cs.primary)
                            }
                        }
                    }
                }
            }
            item {
                val lo = w.daily.minOf { it.min }; val hi = w.daily.maxOf { it.max }; val span = (hi - lo).coerceAtLeast(1.0)
                val bar = Brush.horizontalGradient(listOf(Color(0xFF64B5F6), Color(0xFFFFB74D)))
                GlassPanel("10-day forecast", pad) {
                    w.daily.forEachIndexed { i, day ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (i == 0) "Today" else day.date.dayOfWeek.getDisplayName(JTextStyle.SHORT, Locale.getDefault()), Modifier.width(56.dp), fontSize = 15.sp)
                            Text(emojiOf(day.code, true), fontSize = 20.sp, modifier = Modifier.width(32.dp))
                            Text(if (day.pop >= 20) "${day.pop}%" else "", Modifier.width(40.dp), fontSize = 11.sp, color = cs.primary)
                            Spacer(Modifier.weight(1f))
                            Text(deg(day.min, imp), Modifier.width(38.dp), fontSize = 14.sp, color = sv, textAlign = TextAlign.End)
                            Box(Modifier.padding(horizontal = 8.dp).width(80.dp).height(5.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.12f))) {
                                val s0 = ((day.min - lo) / span).toFloat(); val e0 = ((day.max - lo) / span).toFloat()
                                Box(Modifier.padding(start = 80.dp * s0).width(80.dp * (e0 - s0).coerceAtLeast(0.1f)).fillMaxHeight().clip(CircleShape).background(bar))
                            }
                            Text(deg(day.max, imp), Modifier.width(38.dp), fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End)
                        }
                    }
                }
            }
            item {
                val aqi = w.aqi
                val aqiCol = when { aqi == null -> cs.onSurface; aqi <= 50 -> Color(0xFF2E9E5B); aqi <= 100 -> Color(0xFFC9A400); aqi <= 150 -> Color(0xFFE67E22); else -> Color(0xFFD32F2F) }
                val vk = w.visM / 1000.0
                Column(pad, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Stat("☀️ UV index", d.uv.roundToInt().toString(), uvLabel(d.uv), Modifier.weight(1f), gauge = (d.uv / 11.0).toFloat())
                        Stat("🍃 Air quality", aqi?.toString() ?: "–", if (aqi != null) aqiLabel(aqi) + (w.pm25?.let { " · PM2.5 ${it.roundToInt()}" } ?: "") else "Unavailable", Modifier.weight(1f), aqiCol, gauge = aqi?.let { it / 300f })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Stat("💧 Humidity", "${w.humidity}%", "Dew point ${deg(w.dew, imp)}", Modifier.weight(1f))
                        Stat("🌬️ Wind", speed(w.windKmh, imp), "From ${compass(w.windDeg)}", Modifier.weight(1f), trailing = {
                            Text("↑", fontSize = 26.sp, color = cs.primary, modifier = Modifier.rotate(w.windDeg + 180f))
                        })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Stat("👁️ Visibility", if (imp) "%.1f mi".format(Locale.US, vk * 0.621371) else "%.1f km".format(Locale.US, vk), if (vk >= 10) "Clear" else if (vk >= 4) "Good" else if (vk >= 1) "Hazy" else "Poor", Modifier.weight(1f))
                        Stat("🧭 Pressure", "${w.pressure.roundToInt()} hPa", "Feels like ${deg(w.feels, imp)}", Modifier.weight(1f))
                    }
                }
            }
            item {
                GlassPanel("🌅 Sunrise & sunset", pad) {
                    SunArc(w.now, d.sunrise, d.sunset, Modifier.fillMaxWidth().height(120.dp))
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Text("Rise ${d.sunrise.format(TF)}"); Text("Set ${d.sunset.format(TF)}") }
                    val m = Duration.between(d.sunrise, d.sunset).toMinutes()
                    Text("Daylight ${m / 60}h ${m % 60}m", fontSize = 12.sp, color = sv, modifier = Modifier.padding(top = 4.dp))
                }
            }
            item {
                val ill = (moonIllum(moon) * 100).roundToInt()
                val hidden = kind != Kind.CLEAR && kind != Kind.PARTLY
                GlassPanel("🌙 Moon", pad) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MoonView(moon, Modifier.size(72.dp)); Spacer(Modifier.width(16.dp))
                        Column {
                            Text(moonName(moon), fontSize = 20.sp, fontWeight = FontWeight.Medium)
                            Text("$ill% illuminated", fontSize = 13.sp, color = sv)
                            Text(if (moon < 0.03 || moon > 0.97) "New moon — not visible" else if (hidden) "Likely hidden by clouds tonight" else "Clear view tonight", fontSize = 13.sp, color = sv)
                            Text("Full moon in ${daysTo(moon, 0.5)}d · New moon in ${daysTo(moon, 1.0).let { if (it >= 30) 0 else it }}d", fontSize = 12.sp, color = sv)
                        }
                    }
                }
            }
            item {
                val mins = ((System.currentTimeMillis() - w.fetchedAt) / 60000).coerceAtLeast(0)
                Text("Updated ${if (mins < 1) "just now" else "$mins min ago"} · Data by Open-Meteo", Modifier.fillMaxWidth().padding(16.dp), textAlign = TextAlign.Center, fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
            }
        }
    }
    }
}

@Composable
fun ScreenBg(content: @Composable BoxScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    val g = rememberGlassState()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(cs.primaryContainer, cs.background))).drawBehind {
            fun blob(c: Color, cx: Float, cy: Float, r: Float) =
                drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.55f), Color.Transparent), Offset(size.width * cx, size.height * cy), r), r, Offset(size.width * cx, size.height * cy))
            blob(cs.primary, 0.15f, 0.12f, size.width * 0.8f)
            blob(cs.tertiary, 0.95f, 0.45f, size.width * 0.7f)
            blob(cs.secondary, 0.2f, 0.85f, size.width * 0.75f)
        }.glassSource(g))
        CompositionLocalProvider(LocalGlass provides g) { Box(Modifier.fillMaxSize(), content = content) }
    }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp).glass().padding(horizontal = 16.dp, vertical = 8.dp), content = content)
}

@Composable
fun Locations(vm: VM, back: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var res by remember { mutableStateOf<List<Loc>>(emptyList()) }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(q) {
        if (q.trim().length < 2) { res = emptyList(); msg = ""; return@LaunchedEffect }
        delay(400); msg = "Searching…"
        val r = withContext(Dispatchers.IO) { runCatching { Api.search(q.trim()) } }
        r.onSuccess { res = it; msg = if (it.isEmpty()) "No results" else "" }
        r.onFailure { msg = "Search failed (${it.javaClass.simpleName}). Check your connection." }
    }
    ScreenBg {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.Default.ArrowBack, "Back") }
                Text("Locations", fontSize = 26.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(8.dp))
            TextField(q, { q = it }, Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)), label = { Text("Search city") }, singleLine = true,
                colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                trailingIcon = { Icon(Icons.Default.Search, "Search") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { }))
            if (msg.isNotEmpty()) Text(msg, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.padding(top = 8.dp)) {
                items(res) { l ->
                    GlassCard {
                        Row(Modifier.fillMaxWidth().clickable { vm.add(l); res = emptyList(); q = "" }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp)); Text(l.name)
                        }
                    }
                }
                item { Text("SAVED", Modifier.padding(top = 20.dp, bottom = 6.dp, start = 8.dp), fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (vm.useGps) item { GlassCard { Text("📍 ${vm.gps?.name ?: "Current location"}  ·  GPS", Modifier.padding(vertical = 12.dp)) } }
                if (vm.saved.isEmpty() && !vm.useGps) item { Text("Nothing saved yet — search above.", Modifier.padding(8.dp)) }
                items(vm.saved) { l ->
                    GlassCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(l.name, Modifier.weight(1f).padding(vertical = 8.dp))
                            IconButton({ vm.makeFirst(l) }) { Icon(Icons.Default.Star, "Make primary") }
                            IconButton({ vm.remove(l) }) { Icon(Icons.Default.Delete, "Delete") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SwitchRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 16.sp)
            if (sub != null) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}

@Composable
fun SettingsScreen(vm: VM, back: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    fun widgets() { scope.launch { SkyWidget().updateAll(ctx) } }
    ScreenBg {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.Default.ArrowBack, "Back") }
                Text("Settings", fontSize = 26.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(8.dp))
            GlassCard {
                SwitchRow("Use my location", "First page follows your GPS", vm.useGps) { vm.useGps = it; vm.store.useGps = it; if (it) vm.locate(); widgets() }
                SwitchRow("Imperial units", "°F and mph", vm.imperial) { vm.imperial = it; vm.store.imperial = it; widgets() }
                SwitchRow("Lock-screen notification", "Ongoing temperature card on the lock screen", vm.lockNotif) {
                    vm.lockNotif = it; vm.store.lockNotif = it; vm.store.primaryWeather()?.let { w -> Notifs.live(ctx, w, vm.store) }
                }
            }
            GlassCard {
                SwitchRow("Morning advice", "Sunscreen, umbrella, jacket… in one notification", vm.morning) { vm.morning = it; vm.store.morning = it; Sched.scheduleMorning(ctx, true) }
                if (vm.morning) {
                    OutlinedButton({
                        TimePickerDialog(ctx, { _, h, m -> vm.mh = h; vm.mm = m; vm.store.morningH = h; vm.store.morningM = m; Sched.scheduleMorning(ctx, true) }, vm.mh, vm.mm, false).show()
                    }) { Text("Time: %02d:%02d".format(vm.mh, vm.mm)) }
                    RULES.forEach { (k, label) ->
                        SwitchRow(label, null, k in vm.rules) { on -> vm.rules = if (on) vm.rules + k else vm.rules - k; vm.store.rules = vm.rules }
                    }
                    TextButton({
                        val w = vm.store.primaryWeather()
                        if (w != null) Notifs.morning(ctx, w, vm.store) else Toast.makeText(ctx, "Load a location first", Toast.LENGTH_SHORT).show()
                    }) { Text("Send a test notification") }
                }
            }
            GlassCard {
                Button({
                    val mgr = AppWidgetManager.getInstance(ctx)
                    if (mgr.isRequestPinAppWidgetSupported) mgr.requestPinAppWidget(ComponentName(ctx, SkyWidgetReceiver::class.java), null, null)
                    else Toast.makeText(ctx, "Long-press home screen → Widgets → Skye", Toast.LENGTH_LONG).show()
                }, Modifier.padding(vertical = 8.dp)) { Text("Add widget to home screen") }
            }
            Text("Weather data: Open-Meteo (no ads, no tracking).", Modifier.padding(12.dp), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
