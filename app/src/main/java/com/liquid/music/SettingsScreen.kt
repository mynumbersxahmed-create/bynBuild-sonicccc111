package com.liquid.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val accents = listOf(
    0xFF7C5CFF, 0xFF0A84FF, 0xFFFF375F, 0xFFFF9F0A, 0xFF30D158, 0xFF64D2FF, 0xFFBF5AF2, 0xFFD4AF37,
)

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Glass(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            content()
        }
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, change)
    }
}

@Composable
private fun Level(label: String, value: Float, range: ClosedFloatingPointRange<Float>, change: (Float) -> Unit) {
    Text(label)
    Slider(value, change, valueRange = range)
}

@Composable
private fun Choices(options: List<String>, selected: Int, pick: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, label -> FilterChip(selected == i, { pick(i) }, { Text(label) }) }
    }
}

@Composable
fun SettingsTab(vm: PlayerViewModel) {
    val s = LocalSettings.current
    val store = vm.store
    LazyColumn(contentPadding = listPadding) {
        item {
            Section("ثيمات جاهزة") {
                Choices(listOf("كريستال", "ضباب كثيف", "AMOLED هادئ", "نهاري"), -1) { i ->
                    store.update {
                        when (i) {
                            0 -> it.copy(dark = true, blur = 18f, glassAlpha = 0.08f, corner = 30f, animatedBackground = true)
                            1 -> it.copy(dark = true, blur = 55f, glassAlpha = 0.2f, corner = 26f, animatedBackground = true)
                            2 -> it.copy(dark = true, blur = 30f, glassAlpha = 0.05f, corner = 14f, animatedBackground = false)
                            else -> it.copy(dark = false, blur = 35f, glassAlpha = 0.2f, corner = 24f)
                        }
                    }
                }
            }
        }
        item {
            Section("المظهر") {
                Toggle("الوضع الداكن", s.dark) { v -> store.update { it.copy(dark = v) } }
                Toggle("اللون يتغير حسب غلاف الأغنية", s.dynamicColor) { v -> store.update { it.copy(dynamicColor = v) } }
                Text("اللون الأساسي")
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    accents.forEach { c ->
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(Color(c))
                                .border(if (s.accent == c) 3.dp else 0.dp, Color.White, CircleShape)
                                .clickable { store.update { it.copy(accent = c, dynamicColor = false) } }
                        )
                    }
                }
                Toggle("خلفية سائلة متحركة", s.animatedBackground) { v -> store.update { it.copy(animatedBackground = v) } }
            }
        }
        item {
            Section("الزجاج السائل") {
                Level("قوة الضبابية", s.blur, 0f..60f) { v -> store.update { it.copy(blur = v) } }
                Level("كثافة الزجاج", s.glassAlpha, 0.02f..0.4f) { v -> store.update { it.copy(glassAlpha = v) } }
                Level("استدارة الحواف", s.corner, 0f..40f) { v -> store.update { it.copy(corner = v) } }
            }
        }
        item {
            Section("التخطيط") {
                Text("شكل الغلاف")
                Choices(listOf("مربع", "دائري", "أسطوانة دوارة"), s.artStyle) { i -> store.update { it.copy(artStyle = i) } }
                Level("حجم الخط", s.fontScale, 0.85f..1.3f) { v -> store.update { it.copy(fontScale = v) } }
                Text("أعمدة الألبومات")
                Choices(listOf("2", "3", "4"), s.albumColumns - 2) { i -> store.update { it.copy(albumColumns = i + 2) } }
            }
        }
        item {
            Section("التشغيل") {
                Toggle("تخطي الصمت", s.skipSilence) { v -> store.update { it.copy(skipSilence = v) } }
                Toggle("إيماءات الغلاف", s.gestures) { v -> store.update { it.copy(gestures = v) } }
                Text("إخفاء المقاطع الأقصر من")
                val options = listOf(0, 15, 30, 60)
                Choices(options.map { "$it ث" }, options.indexOf(s.minSeconds)) { i ->
                    store.update { it.copy(minSeconds = options[i]) }
                    vm.load()
                }
            }
        }
        item {
            Section("معادل الصوت") {
                Toggle("تفعيل", s.eqEnabled) { v -> store.update { it.copy(eqEnabled = v) } }
                listOf("جهير عميق", "منخفض متوسط", "متوسط", "حاد متوسط", "حاد").forEachIndexed { i, label ->
                    Level(label, s.eqBands.getOrElse(i) { 0f }, -1f..1f) { v ->
                        store.update { old ->
                            old.copy(eqBands = List(5) { if (it == i) v else old.eqBands.getOrElse(it) { 0f } })
                        }
                    }
                }
                Level("تعزيز الباص", s.bass, 0f..1f) { v -> store.update { it.copy(bass = v) } }
                Level("الصوت المحيطي", s.surround, 0f..1f) { v -> store.update { it.copy(surround = v) } }
                TextButton({ store.update { it.copy(eqBands = emptyList(), bass = 0f, surround = 0f) } }) { Text("إعادة ضبط") }
            }
        }
    }
}
