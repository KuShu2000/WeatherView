package com.weatherview.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.material3.LocalTextStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SkyTop = Color(0xFF247EAA)
private val SkyBottom = Color(0xFF102B50)
private val Glass = Color(0x553B7196)
private val SoftWhite = Color(0xFFEAF7FF)
private val Muted = Color(0xFFC3DCEC)

data class Place(val name: String, val country: String, val lat: Double, val lon: Double) {
    fun storageValue() = listOf(name, country, lat.toString(), lon.toString()).joinToString("|")
}
data class HourWeather(val time: String, val temp: Double?, val humidity: Int?, val pressure: Double?, val code: Int?)
data class WeatherData(
    val place: Place, val currentTemp: Double?, val feels: Double?, val humidity: Int?,
    val pressure: Double?, val code: Int?, val hourly: List<HourWeather>
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WeatherApp(applicationContext) }
    }
}

@Composable
fun WeatherApp(appContext: Context) {
    val scope = rememberCoroutineScope()
    val prefs = remember { appContext.getSharedPreferences("weatherview", Context.MODE_PRIVATE) }
    var query by remember { mutableStateOf("东京") }
    var weather by remember { mutableStateOf<WeatherData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var favorites by remember {
        mutableStateOf(prefs.getStringSet("favorites", emptySet())!!.mapNotNull { decodePlace(it) })
    }
    var selectedDate by remember { mutableStateOf(LocalDate.now().toString()) }
    var chartRange by remember { mutableStateOf("24小时") }
    var chartMetric by remember { mutableStateOf("气温") }
    var isAppForeground by remember { mutableStateOf(true) }
    var lastUpdated by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isAppForeground = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_PAUSE -> isAppForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun saveFavorites(updated: List<Place>) {
        favorites = updated
        prefs.edit().putStringSet("favorites", updated.map { it.storageValue() }.toSet()).apply()
    }
    fun load(place: Place, resetDate: Boolean = true) {
        loading = true
        error = null
        scope.launch {
            try {
                weather = withContext(Dispatchers.IO) { WeatherApi.getWeather(place) }
                lastUpdated = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                query = place.name
                if (resetDate) selectedDate = LocalDate.now().toString()
            } catch (e: Exception) {
                error = e.message ?: "获取天气失败，请检查网络后重试"
            } finally { loading = false }
        }
    }
    fun searchAndLoad(city: String) {
        if (city.isBlank()) return
        loading = true
        error = null
        scope.launch {
            try {
                val place = withContext(Dispatchers.IO) { WeatherApi.searchPlace(city) }
                weather = withContext(Dispatchers.IO) { WeatherApi.getWeather(place) }
                lastUpdated = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                query = place.name
                selectedDate = LocalDate.now().toString()
            } catch (e: Exception) {
                error = e.message ?: "没有找到该城市"
            } finally { loading = false }
        }
    }

    LaunchedEffect(Unit) { searchAndLoad("东京") }

    // Refresh the currently displayed city every 30 minutes while the app is in the foreground.
    LaunchedEffect(weather?.place, isAppForeground) {
        val place = weather?.place
        if (place != null && isAppForeground) {
            while (true) {
                delay(30 * 60 * 1000L)
                load(place, resetDate = false)
            }
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = SoftWhite, background = SkyBottom, surface = Glass,
        onPrimary = SkyBottom, onBackground = SoftWhite, onSurface = SoftWhite
    ), typography = Typography(defaultFontFamily = FontFamily.SansSerif)) {
        CompositionLocalProvider(
            LocalTextStyle provides LocalTextStyle.current.copy(
                fontFamily = FontFamily.SansSerif,
                localeList = LocaleList(Locale("zh-CN"))
            )
        ) {
        val currentHour = java.time.LocalTime.now().hour
        val skyColors = skyPalette(weather?.code, currentHour)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(skyColors)
            )
        ) {
            // Atmospheric sky accent changes with weather conditions and local time.
            Text(
                text = skyEmoji(weather?.code, currentHour),
                fontSize = 116.sp,
                color = SoftWhite.copy(alpha = 0.12f),
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 78.dp, end = 14.dp)
            )
            Column(
                Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 17.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Cloud, null, tint = SoftWhite, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text("天气视界", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = SoftWhite)
                        Text("把天空装进口袋 · 每30分钟自动更新", fontSize = 11.sp, color = Muted)
                        Text(lastUpdated?.let { "上次更新 $it" } ?: "等待天气数据", fontSize = 10.sp, color = Muted.copy(alpha = 0.85f))
                    }
                    IconButton(onClick = { weather?.place?.let { load(it) } }, enabled = !loading) {
                        Icon(Icons.Default.Refresh, "刷新", tint = SoftWhite)
                    }
                }

                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("搜索城市：上海、东京、London", color = Muted) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { searchAndLoad(query) }, enabled = !loading) {
                            Icon(Icons.Default.Search, "搜索", tint = SoftWhite)
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { searchAndLoad(query) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SoftWhite, unfocusedTextColor = SoftWhite,
                        focusedBorderColor = SoftWhite, unfocusedBorderColor = Muted,
                        cursorColor = SoftWhite, focusedPlaceholderColor = Muted,
                        unfocusedPlaceholderColor = Muted
                    )
                )
                Spacer(Modifier.height(10.dp))

                if (favorites.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, null, tint = Color(0xFFFFD889), modifier = Modifier.size(16.dp))
                        Text("收藏城市", color = SoftWhite, fontSize = 13.sp, modifier = Modifier.padding(start = 5.dp))
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        favorites.forEach { place ->
                            AssistChip(
                                onClick = { load(place) },
                                label = { Text(place.name, color = SoftWhite) },
                                colors = AssistChipDefaults.assistChipColors(containerColor = Glass),
                                border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = Muted)
                            )
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                }

                if (loading && weather == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = SoftWhite)
                    }
                } else if (weather != null) {
                    val w = weather!!
                    val isFavorite = favorites.any { it.name == w.place.name && it.lat == w.place.lat }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${w.place.name}, ${w.place.country}", color = Muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            if (isFavorite) saveFavorites(favorites.filterNot { it.name == w.place.name && it.lat == w.place.lat })
                            else saveFavorites(favorites + w.place)
                        }) {
                            Icon(if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null,
                                tint = if (isFavorite) Color(0xFFFFA6B7) else SoftWhite)
                            Spacer(Modifier.width(5.dp))
                            Text(if (isFavorite) "已收藏" else "收藏城市", color = SoftWhite)
                        }
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Glass),
                        shape = RoundedCornerShape(26.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                            Text(weatherText(w.code), color = SoftWhite, fontSize = 17.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${w.currentTemp?.let { it.toInt() } ?: "--"}°", fontSize = 68.sp,
                                    fontWeight = FontWeight.Light, color = SoftWhite)
                                Spacer(Modifier.weight(1f))
                                Text(weatherEmoji(w.code), fontSize = 58.sp)
                            }
                            Text("体感 ${w.feels?.let { "${it.toInt()}°C" } ?: "--"}", color = Muted)
                            Spacer(Modifier.height(18.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Metric("湿度", w.humidity?.let { "$it%" } ?: "--")
                                Metric("气压", w.pressure?.let { "${it.toInt()} hPa" } ?: "--")
                                Metric("逐小时", "历史30天")
                            }
                        }
                    }
                    Spacer(Modifier.height(13.dp))
                    Text("天气变化曲线", color = SoftWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("查看气温、湿度和气压的历史变化", color = Muted, fontSize = 11.sp)
                    Spacer(Modifier.height(7.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        listOf("24小时", "30天").forEach { option ->
                            FilterChip(
                                selected = chartRange == option,
                                onClick = { chartRange = option },
                                label = { Text(option) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SoftWhite, selectedLabelColor = SkyBottom,
                                    containerColor = Glass, labelColor = SoftWhite
                                )
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("气温", "湿度", "气压").forEach { metric ->
                            FilterChip(
                                selected = chartMetric == metric,
                                onClick = { chartMetric = metric },
                                label = { Text(metric) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SoftWhite, selectedLabelColor = SkyBottom,
                                    containerColor = Glass, labelColor = SoftWhite
                                )
                            )
                        }
                    }
                    val chartRows = if (chartRange == "24小时") {
                        w.hourly.takeLast(24)
                    } else {
                        w.hourly.filter {
                            it.time.substringBefore("T") >= LocalDate.now().minusDays(29).toString() &&
                            it.time.substringBefore("T") <= LocalDate.now().toString()
                        }
                    }
                    val chartPoints: List<Pair<String, Double>> = if (chartRange == "24小时") {
                        chartRows.mapNotNull { row ->
                            val v = when (chartMetric) {
                                "湿度" -> row.humidity?.toDouble()
                                "气压" -> row.pressure
                                else -> row.temp
                            }
                            v?.let { row.time.substringAfter("T").take(5) to it }
                        }
                    } else {
                        chartRows.groupBy { it.time.substringBefore("T") }.toSortedMap().mapNotNull { (date, dayRows) ->
                            val values = dayRows.mapNotNull { row ->
                                when (chartMetric) {
                                    "湿度" -> row.humidity?.toDouble()
                                    "气压" -> row.pressure
                                    else -> row.temp
                                }
                            }
                            if (values.isEmpty()) null else date.substring(5) to values.average()
                        }
                    }
                    WeatherLineChart(chartPoints, chartMetric, chartRange)
                    Spacer(Modifier.height(13.dp))
                    Text("逐小时天气记录", color = SoftWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("选择日期，查看当天每小时气温、湿度与气压", color = Muted, fontSize = 11.sp)
                    Spacer(Modifier.height(8.dp))

                    val dates = w.hourly.map { it.time.substringBefore("T") }.distinct()
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        dates.forEach { date ->
                            val d = runCatching { LocalDate.parse(date) }.getOrNull()
                            val label = d?.let {
                                if (it == LocalDate.now()) "今天" else it.format(DateTimeFormatter.ofPattern("M/d"))
                            } ?: date
                            FilterChip(
                                selected = selectedDate == date,
                                onClick = { selectedDate = date },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SoftWhite, selectedLabelColor = SkyBottom,
                                    containerColor = Glass, labelColor = SoftWhite
                                )
                            )
                        }
                    }
                    val dayRows = w.hourly.filter { it.time.substringBefore("T") == selectedDate }
                    Text(
                        runCatching { LocalDate.parse(selectedDate).format(DateTimeFormatter.ofPattern("yyyy年M月d日")) }.getOrDefault(selectedDate),
                        color = SoftWhite, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 7.dp)
                    )
                    if (dayRows.isEmpty()) {
                        Text("该日期暂无逐小时数据", color = Muted)
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                            contentPadding = PaddingValues(bottom = 22.dp)
                        ) {
                            items(dayRows) { hour -> HourRow(hour) }
                        }
                    }
                } else if (error != null) {
                    Text(error!!, color = Color(0xFFFFD2D2), modifier = Modifier.padding(12.dp))
                }
            }
            if (loading && weather != null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter), color = SoftWhite)
            }
        }
        }
    }
}

fun skyPalette(code: Int?, hour: Int): List<Color> {
    val night = hour < 6 || hour >= 19
    return when {
        code == 95 || code == 96 || code == 99 ->
            listOf(Color(0xFF46536F), Color(0xFF303D59), Color(0xFF18263F))
        code == 71 || code == 73 || code == 75 || code == 85 || code == 86 ->
            listOf(Color(0xFF789BB8), Color(0xFF527C9D), Color(0xFF294C70))
        code == 51 || code == 53 || code == 55 || code == 61 || code == 63 || code == 65 || code == 80 || code == 81 || code == 82 ->
            listOf(Color(0xFF668BAA), Color(0xFF3F6688), Color(0xFF203F63))
        night -> listOf(Color(0xFF172D54), Color(0xFF203E69), Color(0xFF101D3A))
        code == 0 -> listOf(Color(0xFF53B6E5), Color(0xFF2787BD), Color(0xFF17517F))
        else -> listOf(Color(0xFF73C4E8), Color(0xFF398FBF), Color(0xFF1B5A86))
    }
}

fun skyEmoji(code: Int?, hour: Int): String {
    if (hour < 6 || hour >= 19) return "🌙"
    return when (code) {
        0 -> "☀️"
        1, 2 -> "🌤️"
        3 -> "☁️"
        45, 48 -> "🌫️"
        51, 53, 55, 61, 63, 65, 80, 81, 82 -> "🌧️"
        71, 73, 75, 85, 86 -> "❄️"
        95, 96, 99 -> "⛈️"
        else -> "☁️"
    }
}

@Composable
fun WeatherLineChart(points: List<Pair<String, Double>>, metric: String, range: String) {
    val unit = when (metric) { "湿度" -> "%"; "气压" -> "hPa"; else -> "°C" }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Glass),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(13.dp)) {
            val latest = points.lastOrNull()?.second
            Text(
                latest?.let { "当前所选曲线：${String.format(Locale.getDefault(), "%.1f", it)} $unit" }
                    ?: "暂无足够数据绘制曲线",
                color = SoftWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.sp
            )
            if (points.size >= 2) {
                val values = points.map { it.second }
                val minV = values.minOrNull() ?: 0.0
                val maxV = values.maxOrNull() ?: 1.0
                val span = (maxV - minV).coerceAtLeast(if (metric == "气压") 1.0 else 0.5)
                Canvas(Modifier.fillMaxWidth().height(112.dp).padding(top = 9.dp)) {
                    val left = 8f
                    val right = size.width - 8f
                    val top = 8f
                    val bottom = size.height - 8f
                    for (i in 0..3) {
                        val y = top + (bottom - top) * i / 3f
                        drawLine(Muted.copy(alpha = 0.22f), Offset(left, y), Offset(right, y), 1f)
                    }
                    val path = Path()
                    val pts = values.mapIndexed { index, value ->
                        val x = left + (right - left) * index / (values.size - 1).coerceAtLeast(1)
                        val y = bottom - ((value - minV) / span).toFloat() * (bottom - top)
                        Offset(x, y)
                    }
                    pts.forEachIndexed { index, point ->
                        if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                    }
                    drawPath(path, SoftWhite, style = Stroke(width = 3f))
                    pts.forEach { drawCircle(Color(0xFFFFE4A6), 3.5f, it) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(points.first().first, color = Muted, fontSize = 10.sp)
                    Text(if (range == "24小时") "逐小时" else "按日均值", color = Muted, fontSize = 10.sp)
                    Text(points.last().first, color = Muted, fontSize = 10.sp)
                }
            } else {
                Text("数据点不足，暂时无法绘制曲线", color = Muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun Metric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(value, color = SoftWhite, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

@Composable
fun HourRow(h: HourWeather) {
    val time = runCatching {
        LocalDateTime.parse(h.time).format(DateTimeFormatter.ofPattern("HH:mm"))
    }.getOrDefault(h.time.substringAfter("T", h.time))
    Card(colors = CardDefaults.cardColors(containerColor = Glass), shape = RoundedCornerShape(15.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(.7f)) {
                Text(time, color = SoftWhite, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Text(weatherText(h.code), color = Muted, fontSize = 11.sp)
            }
            Text(h.temp?.let { "${it.toInt()}°" } ?: "--", color = SoftWhite, fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(.5f))
            Column(Modifier.weight(.9f)) {
                Text("湿度 ${h.humidity?.let { "$it%" } ?: "--"}", color = Muted, fontSize = 11.sp)
                Text("气压 ${h.pressure?.let { "${it.toInt()} hPa" } ?: "--"}", color = Muted, fontSize = 11.sp)
            }
        }
    }
}

fun decodePlace(value: String): Place? = runCatching {
    val p = value.split("|")
    Place(p[0], p[1], p[2].toDouble(), p[3].toDouble())
}.getOrNull()

fun weatherEmoji(code: Int?): String = when (code) {
    0 -> "☀️"; 1, 2 -> "🌤️"; 3 -> "☁️"; 45, 48 -> "🌫️"
    51, 53, 55, 61, 63, 65, 80, 81, 82 -> "🌧️"
    71, 73, 75, 85, 86 -> "❄️"; 95, 96, 99 -> "⛈️"; else -> "🌤️"
}
fun weatherText(code: Int?): String = when (code) {
    0 -> "晴朗"; 1, 2 -> "晴间多云"; 3 -> "阴天"; 45, 48 -> "雾"
    51, 53, 55 -> "毛毛雨"; 61, 63, 65 -> "降雨"; 71, 73, 75 -> "降雪"
    80, 81, 82 -> "阵雨"; 95, 96, 99 -> "雷暴"; else -> "天气情况"
}

object WeatherApi {
    private fun get(url: String): JSONObject {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 20000
        conn.requestMethod = "GET"
        try {
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            if (conn.responseCode !in 200..299) error("天气服务暂时不可用：HTTP ${conn.responseCode}")
            return JSONObject(body)
        } finally { conn.disconnect() }
    }

    fun searchPlace(name: String): Place {
        val q = URLEncoder.encode(name, "UTF-8")
        val json = get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=1&language=zh&format=json")
        val results = json.optJSONArray("results") ?: error("没有找到这个城市，请换个名称试试")
        if (results.length() == 0) error("没有找到这个城市，请换个名称试试")
        val p = results.getJSONObject(0)
        return Place(p.optString("name", name), p.optString("country", ""),
            p.getDouble("latitude"), p.getDouble("longitude"))
    }

    private fun parseHours(json: JSONObject): List<HourWeather> {
        val hourly = json.optJSONObject("hourly") ?: return emptyList()
        val times = hourly.optJSONArray("time") ?: return emptyList()
        val temps = hourly.optJSONArray("temperature_2m")
        val hums = hourly.optJSONArray("relative_humidity_2m")
        val pressures = hourly.optJSONArray("pressure_msl")
        val codes = hourly.optJSONArray("weather_code")
        return (0 until times.length()).map { i ->
            HourWeather(
                times.optString(i),
                temps?.optDouble(i)?.takeIf { !it.isNaN() },
                hums?.optDouble(i)?.takeIf { !it.isNaN() }?.toInt(),
                pressures?.optDouble(i)?.takeIf { !it.isNaN() },
                codes?.optInt(i)
            )
        }
    }

    fun getWeather(place: Place): WeatherData {
        val today = LocalDate.now()
        val archiveStart = today.minusDays(30).toString()
        val archiveEnd = today.minusDays(6).toString()
        val archiveUrl = "https://archive-api.open-meteo.com/v1/archive?latitude=${place.lat}&longitude=${place.lon}" +
            "&start_date=$archiveStart&end_date=$archiveEnd" +
            "&hourly=temperature_2m,relative_humidity_2m,pressure_msl,weather_code&timezone=auto"
        val forecastUrl = "https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,pressure_msl" +
            "&hourly=temperature_2m,relative_humidity_2m,pressure_msl,weather_code" +
            "&past_days=7&forecast_days=7&timezone=auto"

        val forecast = get(forecastUrl)
        val archiveHours = runCatching { parseHours(get(archiveUrl)) }.getOrDefault(emptyList())
        val forecastHours = parseHours(forecast)
        val merged = (archiveHours + forecastHours).distinctBy { it.time }.sortedBy { it.time }
        val current = forecast.optJSONObject("current") ?: JSONObject()
        return WeatherData(
            place,
            current.optDouble("temperature_2m").takeUnless { it.isNaN() },
            current.optDouble("apparent_temperature").takeUnless { it.isNaN() },
            current.optDouble("relative_humidity_2m").takeUnless { it.isNaN() }?.toInt(),
            current.optDouble("pressure_msl").takeUnless { it.isNaN() },
            current.optInt("weather_code"),
            merged
        )
    }
}
