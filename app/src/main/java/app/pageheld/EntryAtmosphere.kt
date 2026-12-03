package app.pageheld

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import java.text.NumberFormat

internal val emotionNames = linkedMapOf("Happy" to "행복", "Excited" to "설렘", "Peaceful" to "평온",
    "Grateful" to "감사", "Loved" to "사랑받음", "Hopeful" to "희망", "Motivated" to "의욕",
    "Proud" to "뿌듯함", "Neutral" to "무덤덤", "Tired" to "피곤", "Sad" to "슬픔", "Lonely" to "외로움",
    "Anxious" to "불안", "Frustrated" to "답답함", "Angry" to "화남", "Overwhelmed" to "벅참",
    "Mixed feelings" to "복잡한 마음")
private val legacyEmotions = mapOf("Joyful" to "기쁨", "Content" to "편안", "Uneasy" to "불안감", "Low" to "울적")
@Composable internal fun emotionName(value: String) = wording(value, emotionNames[value] ?: legacyEmotions[value] ?: value)
@Composable internal fun weatherName(value: String) = wording(if (value == "Stormy") "Thunderstorm" else value, weatherFor(value).korean)
internal fun Page.emotions(): List<String> {
    val extras = JSONArray(otherEmotions)
    return (listOf(mood) + List(extras.length()) { extras.getString(it) }).filter(String::isNotBlank).distinct()
}
internal fun Page.withEmotions(labels: List<String>): Page {
    val ordered = labels.map(String::trim).filter(String::isNotBlank).distinct()
    return copy(mood = ordered.firstOrNull().orEmpty(), otherEmotions = JSONArray(ordered.drop(1)).toString())
}

private val faceColors = listOf(0xffefd499, 0xffeeb99f, 0xffbecdb1, 0xffd5c6a9, 0xffe7b5b1,
    0xffb7d1bb, 0xffd6c486, 0xffc7c8a9, 0xffd6cbbb, 0xffbebdc8, 0xffb8cbd8, 0xffc9bfd1,
    0xffd3c4aa, 0xffd5bba8, 0xffdeb29e, 0xffc3bfd1, 0xffced1be)

@Composable internal fun EmotionMark(label: String, modifier: Modifier) {
    val index = emotionNames.keys.indexOf(label).takeIf { it >= 0 } ?: 8
    val pencil = ink
    val wash = androidx.compose.ui.graphics.lerp(Color(faceColors[index]), pale, .20f)
    Canvas(modifier) {
        val w = size.minDimension
        fun point(x: Float, y: Float) = Offset(w*x, w*y)
        drawCircle(wash, w*.46f, point(.5f,.5f))
        val sleepy = index in listOf(2, 3, 9)
        for (x in listOf(.34f, .66f)) {
            if (sleepy) drawLine(pencil, point(x-.05f,.43f), point(x+.05f,.42f), w*.045f, StrokeCap.Round)
            else drawCircle(pencil, w*.04f, point(x,.42f))
        }
        when(index) {
            1, 15 -> drawOval(pencil, point(.44f,.56f), Size(w*.12f,w*.16f), style=Stroke(w*.04f))
            8, 9, 13, 16 -> drawLine(pencil, point(.38f,.64f), point(.62f,.62f),w*.04f,StrokeCap.Round)
            in 10..14 -> drawArc(pencil, 204f, 132f, false, point(.34f,.59f), Size(w*.32f,w*.21f), style=Stroke(w*.04f))
            else -> drawArc(pencil, 18f, 144f, false, point(.32f,.46f), Size(w*.36f,w*.23f), style=Stroke(w*.04f))
        }
    }
}

internal fun Page.hasVisibleAtmosphere() = !hideAtmosphere && (mood.isNotBlank() || weather.isNotBlank() || temperatureC != null)

@Composable internal fun Page.weatherCaption(): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val temp = temperatureC?.let { NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = 1
    }.format(it) + " °C" }
    return listOfNotNull(weather.takeIf(String::isNotBlank)?.let { weatherName(it) }, temp).joinToString(" ")
}

@Composable internal fun AtmosphereMark(page: Page, field: String, modifier: Modifier) {
    if (field == "Mood") EmotionMark(page.mood, modifier)
    else Image(painterResource(weatherFor(page.weather).icon), null, modifier)
}

@Composable internal fun AtmosphereLine(page: Page) {
    if (!page.hasVisibleAtmosphere()) return
    FlowRow(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        listOf("Mood", "Weather").forEach { field ->
            val label = if (field == "Mood") emotionName(page.mood) else page.weatherCaption()
            if (label.isNotBlank()) Row(verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                AtmosphereMark(page, field, Modifier.size(19.dp))
                Text(label, color=ink, fontSize=uiSp(13), maxLines=1,
                    overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable internal fun AtmosphereDialog(session: WritingSession, panel: String, auto: Boolean,
    setAuto: (Boolean) -> Unit, lookup: () -> Unit, close: () -> Unit) {
    val page = session.page
    val feelings = panel == "Mood"
    var custom by rememberSaveable { mutableStateOf("") }
    var primary by rememberSaveable { mutableStateOf(true) }
    var temp by rememberSaveable(page.temperatureC) { mutableStateOf(page.temperatureC?.let { java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() }.orEmpty()) }
    val number = temp.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it in -100.0..70.0 }
    val valid = temp.isBlank() || number != null
    var condition by rememberSaveable(page.weather, page.weatherObserved) { mutableStateOf(page.weather) }
    fun select(label: String) {
        val current = session.page.emotions()
        val rest = current - label
        val next = when {
            primary && current.firstOrNull() != label -> listOf(label) + current.drop(1).filterNot { it == label }
            label in current -> rest
            else -> current + label
        }
        session.update(session.page.withEmotions(next))
    }
    val chipColors = FilterChipDefaults.filterChipColors(containerColor=ivory, selectedContainerColor=ivory,
        selectedLabelColor=sage, labelColor=ink)
    AlertDialog(onDismissRequest=close, containerColor=ivory,
        title={ Title(if(feelings) wording("How did you feel?", "어떤 기분이었나요?") else wording("Weather", "날씨"), 22) },
        text={ Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            if (feelings) {
                Row {
                    FilterChip(primary, { primary=true }, { Text(wording("Primary", "대표 감정")) }, colors=chipColors,
                        border=androidx.compose.foundation.BorderStroke(if(primary) 1.5.dp else .6.dp, if(primary) sage else edge))
                    Spacer(Modifier.width(6.dp))
                    FilterChip(!primary, { primary=false }, { Text(wording("Additional", "추가 감정")) }, colors=chipColors,
                        border=androidx.compose.foundation.BorderStroke(if(!primary) 1.5.dp else .6.dp, if(!primary) sage else edge))
                }
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    (emotionNames.keys + page.emotions()).forEach { label ->
                        val selected = if(primary) label == page.mood else label in page.emotions().drop(1)
                        FilterChip(selected, { select(label) }, { Text(emotionName(label)) },
                            enabled = primary || label != page.mood, colors=chipColors,
                            border=androidx.compose.foundation.BorderStroke(if(selected) 1.5.dp else .6.dp, if(selected) sage else edge),
                            leadingIcon={ EmotionMark(label, Modifier.size(20.dp)) })
                    }
                }
                OutlinedTextField(custom, { custom=it.take(60) }, singleLine=true,
                    label={ Text(wording("Your own words", "나만의 감정")) })
                TextButton(enabled=custom.isNotBlank(), onClick={ select(custom.trim()); custom="" }) {
                    Text(wording("Use this feeling", "이 감정 선택"))
                }
            } else {
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    weatherIllustrations.forEach { option ->
                        FilterChip(condition == option.code, { session.beginWeatherEdit(); condition=option.code }, { Text(weatherName(option.code)) },
                            colors=chipColors, border=androidx.compose.foundation.BorderStroke(if(condition==option.code) 1.5.dp else .6.dp, if(condition==option.code) sage else edge),
                            leadingIcon={ Image(painterResource(option.icon), null, Modifier.size(20.dp)) })
                    }
                }
                OutlinedTextField(temp, { session.beginWeatherEdit(); temp=it.take(8) }, label={Text(wording("Temperature (°C)", "기온 (°C)"))},
                    singleLine=true, isError=!valid, keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Text))
                if (!valid) Text(wording("Enter −100 to 70 °C or leave blank.", "−100~70 °C를 입력하거나 비워 두세요."))
                page.weatherObserved?.let { Note(displayStamp(it, "yMMMdHm") + " · " + page.weatherStation.orEmpty()) }
                page.weatherSource?.takeUnless { it=="manual" }?.let { Note(it + " · CC BY 4.0") }
                HorizontalDivider()
                Note(wording("Bright Sky receives the approximate area and entry hour to find a German weather station observation.",
                    "Bright Sky에 대략적인 지역과 작성 시간을 보내 독일 기상 관측소의 기록을 찾습니다."))
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(wording("Look up new entries", "새 일기의 날씨 조회"), Modifier.weight(1f))
                    Switch(auto, setAuto)
                }
                TextButton(onClick=lookup) { Text(wording("Look up this entry’s weather", "이 일기의 날씨 조회")) }
                if (session.weatherStatus.isNotEmpty()) Note(when(session.weatherStatus) {
                    "pending" -> wording("Looking for an observation…", "관측 기록 조회 중…")
                    "permission" -> wording("Approximate location permission is needed for this lookup.", "조회하려면 대략적인 위치 권한이 필요합니다.")
                    "place" -> wording("Add the entry’s place to look up past weather.", "과거 날씨를 조회하려면 일기의 장소를 추가하세요.")
                    "found" -> wording("Observation saved to this entry.", "이 일기에 관측 기록을 추가했습니다.")
                    else -> wording("No observation available. You can enter the weather here.", "관측 기록이 없습니다. 날씨를 직접 입력할 수 있습니다.")
                })
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(wording("Show on page and in Moments", "일기와 모먼트에 표시"), Modifier.weight(1f))
                Switch(!page.hideAtmosphere, { session.update(session.page.copy(hideAtmosphere=!it)) })
            }
        } },
        dismissButton={TextButton(onClick={
            if (feelings) session.update(session.page.withEmotions(emptyList())) else session.manualWeather("", null)
            close()
        }) { Text(wording("Clear", "지우기")) }},
        confirmButton={TextButton(enabled=feelings || valid,onClick={
            if (!feelings && (condition != page.weather || number != page.temperatureC)) session.manualWeather(condition, number)
            close()
        }) { Text(wording("Done", "완료")) }})
}
