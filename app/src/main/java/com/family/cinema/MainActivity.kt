package com.family.cinema

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream

val Bg = Color(0xFF0A0B10)
val Panel = Color(0xFF1D2030)
val Amber = Color(0xFFFFB84D)
val Ink = Color(0xFFF4F1EA)
val Muted = Color(0xFF9A9DAE)
val Red = Color(0xFFFF8090)
val PanelLine = Color(0xFF363949)
private val AvatarPalette = listOf(
    Color(0xFFD18A16), Color(0xFF2F6BEA), Color(0xFFD72F86), Color(0xFF7A45E8),
    Color(0xFF079B78), Color(0xFFE34C3D), Color(0xFF4B9DD8), Color(0xFF9A6A3B)
)

fun avatarColor(memberId: Int?): Color = memberId?.let { AvatarPalette[(it - 1).mod(AvatarPalette.size)] }
    ?: Color(0xFF2F6BEA)

class MainActivity : ComponentActivity() {
    private lateinit var net: Net

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        net = Net(applicationContext)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        net.connect()
        setContent {
            // Design 390 unit oonchai par bana hai; har phone par usi hisaab se scale hota hai.
            val height = LocalConfiguration.current.screenHeightDp
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density * height / 390f, 1f)) {
                Box(Modifier.fillMaxSize().background(Bg)) {
                    when {
                        net.token == null -> Login(net)
                        net.members.any { it.id == net.myId && it.seat > 0 } -> Cinema(net)
                        else -> SeatRoom(net)
                    }
                    val note = if (net.token != null && !net.connected) "Dobara jur rahe hain…" else net.toast
                    if (note != null) Label(note, Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
                        .clip(CircleShape).background(Panel).padding(horizontal = 16.dp, vertical = 8.dp), bold = true)
                    LaunchedEffect(net.toast) { if (net.toast != null) { delay(2500); net.toast = null } }
                }
            }
        }
    }

}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = Ink, size: Int = 12, bold: Boolean = false) =
    Text(text, modifier, color = color, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

@Composable
fun Action(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Box(modifier.height(40.dp).clip(RoundedCornerShape(12.dp)).background(Amber)
        .clickable(onClick = onClick), Alignment.Center) {
        Label(text, color = Color(0xFF211500), bold = true)
    }

@Composable
fun Glyph(name: String, modifier: Modifier = Modifier.size(16.dp), color: Color = Ink) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = (minOf(w, h) * .085f).coerceAtLeast(1.2f)
        val line = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (name) {
            "mic" -> {
                drawRoundRect(color, Offset(w * .39f, h * .10f), Size(w * .22f, h * .48f),
                    CornerRadius(w * .12f), style = line)
                drawArc(color, 0f, 180f, false, Offset(w * .23f, h * .24f), Size(w * .54f, h * .55f), style = line)
                drawLine(color, Offset(w * .50f, h * .78f), Offset(w * .50f, h * .92f), sw, StrokeCap.Round)
                drawLine(color, Offset(w * .34f, h * .92f), Offset(w * .66f, h * .92f), sw, StrokeCap.Round)
            }
            "headphones", "headphones-off" -> {
                drawArc(color, 180f, 180f, false, Offset(w * .15f, h * .10f), Size(w * .70f, h * .78f), style = line)
                drawRoundRect(color, Offset(w * .12f, h * .51f), Size(w * .20f, h * .33f), CornerRadius(w * .06f))
                drawRoundRect(color, Offset(w * .68f, h * .51f), Size(w * .20f, h * .33f), CornerRadius(w * .06f))
                if (name == "headphones-off") drawLine(Red, Offset(w * .16f, h * .14f), Offset(w * .84f, h * .86f), sw, StrokeCap.Round)
            }
            "volume", "volume-muted" -> {
                val path = Path().apply {
                    moveTo(w * .12f, h * .39f); lineTo(w * .31f, h * .39f)
                    lineTo(w * .52f, h * .20f); lineTo(w * .52f, h * .80f)
                    lineTo(w * .31f, h * .61f); lineTo(w * .12f, h * .61f); close()
                }
                drawPath(path, color)
                if (name == "volume") {
                    drawArc(color, -48f, 96f, false, Offset(w * .40f, h * .25f), Size(w * .53f, h * .50f), style = line)
                    drawArc(color, -48f, 96f, false, Offset(w * .31f, h * .10f), Size(w * .78f, h * .80f), style = line)
                } else drawLine(Red, Offset(w * .18f, h * .16f), Offset(w * .84f, h * .84f), sw * 1.2f, StrokeCap.Round)
            }
            "fullscreen" -> {
                val p = Path().apply {
                    moveTo(w * .36f, h * .12f); lineTo(w * .12f, h * .12f); lineTo(w * .12f, h * .36f)
                    moveTo(w * .64f, h * .12f); lineTo(w * .88f, h * .12f); lineTo(w * .88f, h * .36f)
                    moveTo(w * .12f, h * .64f); lineTo(w * .12f, h * .88f); lineTo(w * .36f, h * .88f)
                    moveTo(w * .88f, h * .64f); lineTo(w * .88f, h * .88f); lineTo(w * .64f, h * .88f)
                }
                drawPath(p, color, style = line)
            }
            "camera" -> {
                drawRoundRect(color, Offset(w * .13f, h * .28f), Size(w * .74f, h * .52f), CornerRadius(w * .07f), style = line)
                drawRoundRect(color, Offset(w * .27f, h * .17f), Size(w * .20f, h * .13f), CornerRadius(w * .04f))
                drawCircle(color, w * .14f, Offset(w * .52f, h * .54f), style = line)
            }
            "chat" -> {
                val p = Path().apply {
                    moveTo(w * .12f, h * .16f); lineTo(w * .88f, h * .16f); lineTo(w * .88f, h * .72f)
                    lineTo(w * .52f, h * .72f); lineTo(w * .30f, h * .91f); lineTo(w * .30f, h * .72f)
                    lineTo(w * .12f, h * .72f); close()
                }
                drawPath(p, color, style = line)
            }
            "send" -> {
                val p = Path().apply {
                    moveTo(w * .10f, h * .45f); lineTo(w * .90f, h * .10f); lineTo(w * .64f, h * .91f)
                    lineTo(w * .48f, h * .58f); close()
                    moveTo(w * .48f, h * .58f); lineTo(w * .90f, h * .10f)
                }
                drawPath(p, color, style = line)
            }
            "play" -> {
                val p = Path().apply { moveTo(w * .25f, h * .12f); lineTo(w * .82f, h * .50f); lineTo(w * .25f, h * .88f); close() }
                drawPath(p, color)
            }
        }
    }
}

@Composable
fun Field(value: String, hint: String, secret: Boolean = false, onChange: (String) -> Unit) =
    BasicTextField(value, onChange, singleLine = true,
        textStyle = TextStyle(color = Ink, fontSize = 13.sp), cursorBrush = SolidColor(Amber),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        decorationBox = { input ->
            Box(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0E1018)).border(1.dp, PanelLine, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp), Alignment.CenterStart) {
                if (value.isEmpty()) Label(hint, color = Muted)
                input()
            }
        })

@Composable
fun Movie(modifier: Modifier, sun: Boolean = true) = Canvas(modifier) {
    val w = size.width
    val h = size.height
    val sky = if (sun) listOf(Color(0xFF29263F), Color(0xFF60405D), Color(0xFF9A6075))
        else listOf(Color(0xFF1B2034), Color(0xFF2A263C), Color(0xFF503449))
    drawRect(Brush.verticalGradient(sky))
    if (sun) drawCircle(Color(0xFFFFE2A8), h * .18f, Offset(w * .68f, h * .42f))
    fun hill(color: Color, points: List<Pair<Float, Float>>) {
        val path = Path().apply {
            moveTo(0f, h * points.first().second)
            points.drop(1).forEach { lineTo(w * it.first, h * it.second) }
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(path, color)
    }
    hill(Color(0xFF2A2747), listOf(
        0f to .72f, .22f to .36f, .40f to .66f, .60f to .45f, 1f to .79f
    ))
    hill(Color(0xFF11101F), listOf(
        0f to .88f, .30f to .70f, .59f to .90f, .83f to .77f, 1f to .90f
    ))
}

fun decode(dp: String): Bitmap? = runCatching {
    val bytes = Base64.decode(dp.substringAfter(","), Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}.getOrNull()

// Chhoti murabba JPG, taake server ki had mein rahe
fun encode(context: android.content.Context, uri: Uri): String? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
    val options = BitmapFactory.Options().apply { inSampleSize = maxOf(1, minOf(bounds.outWidth, bounds.outHeight) / 320) }
    val source = context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, options)!! }
    val side = minOf(source.width, source.height)
    val square = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
    val out = ByteArrayOutputStream()
    Bitmap.createScaledBitmap(square, 160, 160, true).compress(Bitmap.CompressFormat.JPEG, 80, out)
    "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrNull()

@Composable
fun Avatar(name: String, dp: String?, size: Int, memberId: Int? = null, micOn: Boolean? = null, speaking: Boolean = false) {
    val image = remember(dp) { dp?.let { decode(it) } }
    Box(Modifier.size(size.dp).border(if (speaking) 2.dp else 0.dp, if (speaking) Amber else Color.Transparent, CircleShape)
        .padding(if (speaking) 2.dp else 0.dp).clip(CircleShape).background(avatarColor(memberId)), Alignment.Center) {
        if (image != null) Image(image.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Label(name.take(1).uppercase(), size = size * 2 / 5, bold = true)
        if (micOn == false && memberId != null) {
            Box(Modifier.align(Alignment.BottomEnd).size((size * .34f).dp).clip(CircleShape)
                .background(Red).border(1.dp, Bg, CircleShape), Alignment.Center) {
                Label("×", size = (size * .23f).coerceAtLeast(7f).toInt(), color = Color.White, bold = true)
            }
        }
    }
}

@Composable
fun Login(net: Net) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var dp by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) dp = encode(context, uri)
    }
    Box(Modifier.fillMaxSize()) {
        Movie(Modifier.fillMaxSize(), sun = false)
        Box(Modifier.fillMaxSize().background(Bg.copy(alpha = .12f)))
        Column(Modifier.align(Alignment.CenterStart).padding(start = 56.dp)) {
            Text("Cinema", color = Amber, fontSize = 52.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            Label("Apni family, apna theater", size = 15)
        }
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 56.dp).width(300.dp).clip(RoundedCornerShape(16.dp))
            .background(Panel).border(1.dp, PanelLine, RoundedCornerShape(16.dp)).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(58.dp).clip(CircleShape).clickable {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(Amber, style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(7.dp.toPx(), 4.dp.toPx()))))
                    }
                    if (dp == null) Glyph("camera", Modifier.size(22.dp), Ink) else Avatar(name, dp, 54)
                }
                Column {
                    Label("Sirf registered family login", size = 17, bold = true)
                    Label("Naam aur password server se hona chahiye", color = Muted)
                }
            }
            Field(name, "Aapka naam") { name = it }
            Field(password, "Password", secret = true) { password = it }
            net.error?.let { Label(it, color = Red) }
            Action(if (net.busy) "Ruko…" else "Andar chalo", Modifier.fillMaxWidth()) {
                if (name.isNotBlank() && password.isNotEmpty()) net.login(name.trim(), password, dp)
            }
        }
    }
}

@Composable
fun SeatRoom(net: Net) {
    var picked by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Cinema", color = Amber, fontSize = 20.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Label("Apni seat chuno", bold = true)
            Label("  · ${net.members.count { it.seat > 0 }} andar hain", color = Muted)
        }
        Movie(Modifier.size(440.dp, 96.dp))
        listOf(1..4, 5..8).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                row.forEach { n ->
                    val member = net.members.find { it.seat == n }
                    Box {
                        Seat(n, member, picked == n) { picked = n }
                        if (picked == n) SeatPopup(net, n, member) { picked = 0 }
                    }
                }
            }
        }
    }
}

@Composable
fun Seat(n: Int, member: Member?, selected: Boolean, onClick: () -> Unit) {
    val color = if (member != null) Color(0xFF8F2446) else Color(0xFF2C3048)
    Column(Modifier.width(92.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(92.dp, 68.dp)) {
            Box(Modifier.align(Alignment.TopCenter).size(68.dp, 54.dp).clip(RoundedCornerShape(18.dp, 18.dp, 6.dp, 6.dp))
                .background(color).border(if (selected) 2.dp else 0.dp, if (selected) Amber else color,
                    RoundedCornerShape(18.dp, 18.dp, 6.dp, 6.dp)), Alignment.Center) {
                if (member != null) Avatar(member.name, member.dp, 34, member.id) else Label("+", color = Amber, size = 20, bold = true)
            }
            Box(Modifier.align(Alignment.BottomCenter).size(92.dp, 22.dp).clip(RoundedCornerShape(10.dp)).background(color))
        }
        Label(member?.name ?: "Seat $n", color = if (member != null) Ink else Muted)
    }
}

@Composable
fun SeatPopup(net: Net, n: Int, member: Member?, close: () -> Unit) {
    val scaled = LocalDensity.current
    val below = with(scaled) { 90.dp.roundToPx() }
    androidx.compose.ui.window.Popup(Alignment.TopCenter, androidx.compose.ui.unit.IntOffset(0, below), onDismissRequest = close,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        CompositionLocalProvider(LocalDensity provides scaled) {
        Column(Modifier.width(190.dp).clip(RoundedCornerShape(16.dp)).background(Panel)
            .border(1.dp, PanelLine, RoundedCornerShape(16.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            if (member == null) {
                Label("Seat $n khali hai", bold = true)
                Action("Baitho, cinema chalo", Modifier.fillMaxWidth()) { net.takeSeat(n); close() }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Avatar(member.name, member.dp, 28, member.id, member.micOn)
                    Label(member.name, bold = true)
                }
                if (member.id != net.myId) MemberVolume(net, member.id)
            }
        }
        }
    }
}
