package com.family.cinema

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val emoji = listOf("😂", "❤️", "🍿", "👏")

@Composable
fun Reactions(net: Net, modifier: Modifier, counts: Boolean = true) =
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        emoji.forEachIndexed { i, e ->
            Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(12.dp)).background(Panel)
                .clickable { net.react(i) }, Alignment.Center) {
                Label(if (counts) "$e ${net.reactions.getOrElse(i) { 0 }}" else e, size = 14)
            }
        }
    }

// Aakhri reaction thori der ke liye movie par
@Composable
fun Burst(net: Net, modifier: Modifier) {
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(net.burst) {
        val (i, at) = net.burst
        if (at > 0 && android.os.SystemClock.elapsedRealtime() - at < 1500) {
            shown = emoji[i]
            delay(1500)
        }
        shown = null
    }
    shown?.let { Label(it, modifier, size = 30) }
}

@Composable
fun Chat(net: Net, modifier: Modifier) {
    var draft by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val clock = remember { SimpleDateFormat("h:mm", Locale.US) }
    LaunchedEffect(net.messages.lastOrNull()?.id) {
        if (net.messages.isNotEmpty()) list.scrollToItem(net.messages.lastIndex)
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(net.messages, key = { it.id }) { m ->
                val member = net.members.find { it.name == m.name }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Avatar(m.name, member?.dp, 24, member?.id)
                    Column {
                        Label("${m.name} · ${clock.format(Date(m.at))}", color = Muted, size = 10)
                        Label(m.text)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)) { Field(draft, "Message") { draft = it.take(300) } }
            Chip("", on = true, icon = "send") {
                val text = draft.trim()
                if (text.isNotEmpty()) net.sendChat(text) { if (draft.trim() == text) draft = "" }
            }
        }
    }
}

@Composable
fun LeavePopup(close: () -> Unit, leave: () -> Unit) {
    val scaled = LocalDensity.current
    val below = with(scaled) { 44.dp.roundToPx() }
    Popup(Alignment.TopEnd, IntOffset(0, below), onDismissRequest = close, properties = PopupProperties(focusable = true)) {
        CompositionLocalProvider(LocalDensity provides scaled) {
            Column(Modifier.width(240.dp).clip(RoundedCornerShape(16.dp)).background(Panel)
                .border(1.dp, PanelLine, RoundedCornerShape(16.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Label("Cinema se jana hai?", bold = true)
                Label("Movie baqi sab ke liye chalti rahegi.", color = Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Ruko", onClick = close)
                    Chip("Bahar jao", on = true, onClick = leave)
                }
            }
        }
    }
}

@Composable
fun MemberVolume(net: Net, id: Int) {
    val volume = net.volumes[id] ?: 1f
    Slider(volume, { net.volumes[id] = it }, colors = SliderDefaults.colors(
        thumbColor = Amber, activeTrackColor = Amber, inactiveTrackColor = Color(0xFF343747)
    ))
    Chip(if (volume == 0f) "Awaz wapas lao" else "Sirf mere liye mute") {
        net.volumes[id] = if (volume == 0f) 1f else 0f
    }
}

@Composable
private fun Card(close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val scaled = LocalDensity.current
    Popup(Alignment.Center, onDismissRequest = close, properties = PopupProperties(focusable = true)) {
        CompositionLocalProvider(LocalDensity provides scaled) {
            Column(Modifier.width(230.dp).clip(RoundedCornerShape(16.dp)).background(Panel)
                .border(1.dp, PanelLine, RoundedCornerShape(16.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
        }
    }
}

@Composable
fun MemberPopup(net: Net, member: Member, close: () -> Unit) = Card(close) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Avatar(member.name, member.dp, 28)
        Label(member.name, bold = true)
    }
    MemberVolume(net, member.id)
}

@Composable
fun MicPopup(close: () -> Unit, allow: () -> Unit) = Card(close) {
    Label("Baat karne ke liye mic chalu karo", bold = true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Baad mein", onClick = close)
        Chip("Allow", on = true, onClick = allow)
    }
}
