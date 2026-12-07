package com.kanishk.skye

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Store(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("skye", Context.MODE_PRIVATE)
    fun locations(): List<Loc> {
        val a = JSONArray(p.getString("locs", "[]"))
        return (0 until a.length()).map { val o = a.getJSONObject(it); Loc(o.getString("n"), o.getDouble("a"), o.getDouble("o")) }
    }
    fun saveLocations(l: List<Loc>) {
        val a = JSONArray(); l.forEach { a.put(JSONObject().put("n", it.name).put("a", it.lat).put("o", it.lon)) }
        p.edit().putString("locs", a.toString()).apply()
    }
    var useGps: Boolean get() = p.getBoolean("gps", true); set(v) { p.edit().putBoolean("gps", v).apply() }
    var imperial: Boolean get() = p.getBoolean("imp", false); set(v) { p.edit().putBoolean("imp", v).apply() }
    var lockNotif: Boolean get() = p.getBoolean("lock", false); set(v) { p.edit().putBoolean("lock", v).apply() }
    var morning: Boolean get() = p.getBoolean("morn", true); set(v) { p.edit().putBoolean("morn", v).apply() }
    var morningH: Int get() = p.getInt("mh", 7); set(v) { p.edit().putInt("mh", v).apply() }
    var morningM: Int get() = p.getInt("mm", 0); set(v) { p.edit().putInt("mm", v).apply() }
    var rules: Set<String>
        get() = HashSet(p.getStringSet("rules", RULES.map { it.first }.toSet()) ?: emptySet())
        set(v) { p.edit().putStringSet("rules", HashSet(v)).apply() }
    fun lastGps(): Loc? {
        val la = p.getString("glat", null) ?: return null; val lo = p.getString("glon", null) ?: return null
        return Loc(p.getString("gname", "Current location") ?: "Current location", la.toDouble(), lo.toDouble(), true)
    }
    fun saveGps(l: Loc) { p.edit().putString("glat", l.lat.toString()).putString("glon", l.lon.toString()).putString("gname", l.name).apply() }
    fun cache(key: String): String? = p.getString("c_$key", null)
    fun saveCache(key: String, raw: String) { p.edit().putString("c_$key", raw).apply() }
    fun primary(): Loc? = (if (useGps) lastGps() else null) ?: locations().firstOrNull()
    fun primaryWeather(): Weather? {
        val l = primary() ?: return null; val raw = cache(l.key) ?: return null
        return try { parseWeather(l.name, raw) } catch (e: Exception) { null }
    }
}
