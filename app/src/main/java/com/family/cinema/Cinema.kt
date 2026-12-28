package com.family.cinema

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun Chip(
    text: String,
    on: Boolean = false,
    enabled: Boolean = true,
    icon: String? = null,
    danger: Boolean = false,
    onClick: () -> Unit = {}
) = Box(
    Modifier.height(38.dp).defaultMinSize(minWidth = 38.dp).alpha(if (enabled) 1f else .4f)
        .clip(RoundedCornerShape(12.dp))
        .background(when { on -> Amber; else -> Panel })
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = if (text.isEmpty()) 11.dp else 12.dp),
    Alignment.Center
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != null) Glyph(icon, Modifier.size(16.dp), if (on) Color(0xFF211500) else Ink)
        if (text.isNotEmpty()) Label(text, color = when { on -> Color(0xFF211500); danger -> Red; else -> Ink }, bold = true)
    }
}

private fun clock(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val seconds = ms / 1000
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val rest = seconds % 60
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:${rest.toString().padStart(2, '0')}"
    else "$minutes:${rest.toString().padStart(2, '0')}"
}

private fun target(p: Playback): Long {
    val passed = if (p.playing) (SystemClock.elapsedRealtime() - p.receivedAt) / 1000.0 * p.rate else 0.0
    return ((p.position + passed) * 1000).toLong()
}

@Composable
fun Cinema(net: Net) {
    val context = LocalContext.current
    val activity = context as ComponentActivity
    val player = remember { ExoPlayer.Builder(context).build() }
    var tracks by remember { mutableStateOf(Tracks.EMPTY) }
    var full by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var volume by remember { mutableStateOf(1f) }
    var quality by remember { mutableStateOf(0) }
    var loaded by remember { mutableStateOf<String?>(null) }
    val playback = net.playback
    var voicesOn by remember { mutableStateOf(true) }
    var voicesVolume by remember { mutableStateOf(1f) }
    var sliderForVoices by remember { mutableStateOf(false) }
    var askMic by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        net.micOn = it
    }
    // Reconnect ya permission ke baad voice naye sire se judti hai
    val voice = remember(allowed, net.connected) { if (net.connected) Voice(context, net, allowed) else null }
    DisposableEffect(voice) { onDispose { voice?.close() } }
    LaunchedEffect(voice, net.micOn, net.connected) {
        voice?.setMic(net.micOn)
        if (net.connected) net.link?.emit("voice:mic", net.micOn)
    }
    LaunchedEffect(voice, voicesOn, voicesVolume, net.volumes.toMap()) {
        while (true) {
            voice?.apply(if (voicesOn) voicesVolume else 0f)
            if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) net.micOn = false
            voice?.poll()
            delay(500)
        }
    }

    var elapsedMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(player, playback?.url) {
        while (true) {
            elapsedMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
            delay(500)
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(value: Tracks) { tracks = value }
            override fun onPlayerError(error: PlaybackException) {
                net.toast = "Movie nahi chali. Seedha video link do."
            }
        }
        player.addListener(listener)
        onDispose { player.release() }
    }
    // Koi bole to movie ki awaz halki
    val duck = if (voicesOn && net.speaking.isNotEmpty()) .4f else 1f
    LaunchedEffect(muted, volume, duck) { player.volume = if (muted) 0f else volume * duck }
    LaunchedEffect(playback) {
        val p = playback ?: return@LaunchedEffect
        val url = p.url ?: return@LaunchedEffect
        if (url != loaded) {
            loaded = url
            quality = 0
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
            player.setMediaItem(MediaItem.fromUri(url), target(p))
            player.prepare()
        }
        player.setPlaybackSpeed(p.rate)
        var waited = 0
        while (true) {
            val visible = activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            player.playWhenReady = p.playing && visible
            // 0.5 sec se zyada farq ho to live jagah par jao
            if (player.playbackState == Player.STATE_READY && abs(player.currentPosition - target(p)) > 500)
                player.seekTo(target(p))
            if (player.playbackState == Player.STATE_IDLE && ++waited % 6 == 0) player.prepare()
            delay(500)
        }
    }

    // Sirf wahi quality jo video mein asal mein maujood hai
    val options = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }.flatMap { g ->
        (0 until g.length).filter { g.isTrackSupported(it) && g.getTrackFormat(it).height > 0 }
            .map { Triple(g.getTrackFormat(it).height, g, it) }
    }.distinctBy { it.first }.sortedByDescending { it.first }

    val screen: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.clip(RoundedCornerShape(if (full) 0.dp else 16.dp)).background(Color.Black), Alignment.Center) {
            if (playback?.url == null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("🍿", fontSize = 42.sp)
                    Label("Movie abhi shuru hogi", size = 19, bold = true)
                    Label("Sab apni seat pe aa rahe hain", color = Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        net.members.filter { it.seat > 0 }.sortedBy { it.seat }.forEach {
                            Avatar(it.name, it.dp, 22, it.id, it.micOn)
                        }
                    }
                }
            } else {
                AndroidView({ PlayerView(it).apply { useController = false; keepScreenOn = true } },
                    Modifier.fillMaxSize(), update = { it.player = player }, onRelease = { it.player = null })
                Label("● LIVE", Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFFF5A6E)).padding(horizontal = 8.dp, vertical = 3.dp), size = 10, bold = true)
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color(0xD9080910))) {
                    Label("Family movie ${clock(elapsedMs)} / ${if (durationMs > 0) clock(durationMs) else "--:--"}",
                        Modifier.padding(start = 12.dp, top = 6.dp, bottom = 5.dp), size = 11, bold = true)
                    Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF33333B))) {
                        Box(Modifier.fillMaxWidth(if (durationMs > 0) (elapsedMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f)
                            .fillMaxHeight().background(Color(0xFFFF5A6E)))
                    }
                }
            }
        }
    }

    var chatOpen by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }

    val controls: @Composable RowScope.() -> Unit = {
        Box {
            Chip("Mic", on = net.micOn, icon = "mic") {
                if (allowed) net.micOn = !net.micOn else askMic = true
            }
            if (askMic) MicPopup({ askMic = false }) {
                askMic = false
                permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        Chip("Voices", on = sliderForVoices, icon = if (voicesOn) "headphones" else "headphones-off") { voicesOn = !voicesOn; sliderForVoices = true }
        Chip("Movie", on = !sliderForVoices, icon = if (muted) "volume-muted" else "volume") { muted = !muted; sliderForVoices = false }
        Slider(
            if (sliderForVoices) voicesVolume else volume,
            {
                if (sliderForVoices) {
                    voicesVolume = it
                    voice?.apply(if (voicesOn) it else 0f)
                } else volume = it
            },
            Modifier.weight(1f).height(38.dp),
            colors = SliderDefaults.colors(
                thumbColor = Amber, activeTrackColor = Amber, inactiveTrackColor = Color(0xFF343747),
                activeTickColor = Amber, inactiveTickColor = Color(0xFF343747)
            )
        )
        if (options.size > 1) Chip(if (quality == 0) "Auto" else "${quality}p") {
            val index = options.indexOfFirst { it.first == quality } + 1
            val builder = player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            val next = options.getOrNull(index)
            if (next != null) builder.addOverride(TrackSelectionOverride(next.second.mediaTrackGroup, next.third))
            quality = next?.first ?: 0
            player.trackSelectionParameters = builder.build()
        }
        Chip("", icon = "fullscreen") { full = !full }
    }

    val fullControls: @Composable RowScope.() -> Unit = {
        Box {
            Chip("", on = net.micOn, icon = "mic") {
                if (allowed) net.micOn = !net.micOn else askMic = true
            }
            if (askMic) MicPopup({ askMic = false }) {
                askMic = false
                permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        Chip("", on = sliderForVoices, icon = if (voicesOn) "headphones" else "headphones-off") { voicesOn = !voicesOn; sliderForVoices = true }
        Chip("", on = !sliderForVoices, icon = if (muted) "volume-muted" else "volume") { muted = !muted; sliderForVoices = false }
        Slider(
            if (sliderForVoices) voicesVolume else volume,
            {
                if (sliderForVoices) {
                    voicesVolume = it
                    voice?.apply(if (voicesOn) it else 0f)
                } else volume = it
            },
            Modifier.weight(1f).height(38.dp),
            colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber, inactiveTrackColor = Color(0xFF343747))
        )
        Reactions(net, Modifier.width(176.dp), counts = false)
        Chip("", icon = "fullscreen") { full = false }
        Chip("", icon = "chat") { chatOpen = !chatOpen }
    }


    BackHandler(full) { if (chatOpen) chatOpen = false else full = false }
    if (full) {
        Box(Modifier.fillMaxSize()) {
            screen(Modifier.fillMaxSize())
            Burst(net, Modifier.align(Alignment.CenterEnd).padding(end = 30.dp))
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fullControls()
            }
            net.members.find { it.id in net.speaking }?.let {
                Label("${it.name} bol raha hai", Modifier.align(Alignment.TopStart).padding(12.dp)
                    .clip(CircleShape).background(Panel).padding(horizontal = 14.dp, vertical = 8.dp), bold = true)
            }
            if (chatOpen) Column(Modifier.align(Alignment.CenterEnd).width(250.dp).fillMaxHeight()
                .background(Color(0xF212141E)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row {
                    Label("Family chat", Modifier.weight(1f), bold = true)
                    Label("✕", Modifier.clickable { chatOpen = false }.padding(horizontal = 8.dp))
                }
                Chat(net, Modifier.weight(1f))
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Cinema", color = Amber, fontSize = 20.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Label("Private room", color = Muted)
            Label("${net.members.count { it.seat > 0 }} / 8", bold = true)
            Box {
                Chip("Leave", danger = true) { leaving = true }
                if (leaving) LeavePopup({ leaving = false }) { leaving = false; net.leaveSeat() }
            }
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.width(52.dp).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(Panel),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
                (1..8).forEach { n ->
                    val member = net.members.find { it.seat == n }
                    if (member != null) Box {
                        var open by remember { mutableStateOf(false) }
                        Box(Modifier.size(34.dp).border(2.dp, if (member.id in net.speaking) Amber else Panel, CircleShape)
                            .clickable { if (member.id != net.myId) open = true }, Alignment.Center) {
                            Avatar(member.name, member.dp, 28, member.id, member.micOn)
                        }
                        if (open) MemberPopup(net, member) { open = false }
                    }
                    else Box(Modifier.size(30.dp).border(1.dp, Color(0xFF555A70), CircleShape), Alignment.Center) {
                        Label("+", color = Muted)
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    screen(Modifier.fillMaxSize())
                    Burst(net, Modifier.align(Alignment.BottomEnd).padding(14.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    content = controls)
            }
            Column(Modifier.width(216.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Reactions(net, Modifier.fillMaxWidth())
                Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label("Family chat", bold = true)
                    Chat(net, Modifier.weight(1f))
                }
            }
        }
    }
}
