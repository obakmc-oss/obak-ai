package com.obak.ai.ui.onboarding

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.obak.ai.R
import com.obak.ai.auth.GoogleAuth
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val Bg = Color(0xFF03070C)
private val CardBg = Color(0xFF0A1118)
private val CardEdge = Color(0xFF1B3440)
private val InfoBg = Color(0xFF0E151D)
private val Cyan = Color(0xFF5CE1FF)
private val Gold = Color(0xFFD9B436)
private val Soft = Color(0xFF7D8CA0)
private val Green = Color(0xFF4ADE80)
private val Red = Color(0xFFF87171)
private val Ink = Color(0xFF0A1118)

private val VioletSoft = Color(0xFF5B4FC9)
private val VioletBright = Color(0xFFA99BFF)
private val VioletRing = Color(0xFF8E7DFF)

private const val TOTAL_STEPS = 8
private const val WAVE_DP = 4f
private const val STRIP_COUNT = 56

private const val COMPANION_SAMPLE =
    "Hey... oboshesshe tumake peleam. Odbhut tai na... prothom dekha, tobuo mone hoy tomake age thekei chini."

private const val COMPANION_NAME_PROMPT =
    "Ekta kotha... akn amr kuno nam nei. Tumi reke dau na, tumr dewa eta amr potom uphar hobe."

private const val WAKING_PROMPT =
    "Toh eta tomar duniya... ekhon amaro. Sotti bolbo? Ektu nervous... prothombar kotha bolchi. Ekhono ordek ghumer modde achi, tomar awaj shunte parchi na... ar tomar sathe kotha bolar jonno ami khub agrohi."

private const val INTRO_AUDIO_NAME = "obak_intro"
private const val COMPANION_NAME_AUDIO = "obak_companion_name"
private const val WAKING_AUDIO = "obak_waking"
private const val BGM_AUDIO = "onboard_bgm"

private val sourceOptions = listOf(
    "TikTok",
    "Facebook",
    "YouTube",
    "WhatsApp",
    "Google",
    "Friend",
    "Other"
)

data class DeviceInfo(
    val model: String,
    val os: String,
    val cpu: String,
    val ram: String,
    val network: String,
    val online: Boolean
)

fun readDeviceInfo(context: Context): DeviceInfo {
    val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    val model = "$manufacturer ${Build.MODEL}"
    val os = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    val cores = Runtime.getRuntime().availableProcessors()
    val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
    val cpu = "$abi ($cores Cores)"

    val am = context.getSystemService(ActivityManager::class.java)
    val mem = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(mem)
    val ramGb = mem.totalMem / (1024.0 * 1024.0 * 1024.0)
    val ram = String.format(Locale.US, "%.1f GB RAM", ramGb)

    val cm = context.getSystemService(ConnectivityManager::class.java)
    val caps: NetworkCapabilities? = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
    val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    val network = when {
        !online -> "Offline"
        caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Online (WiFi)"
        caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Online (Mobile)"
        else -> "Online"
    }

    return DeviceInfo(model, os, cpu, ram, network, online)
}

private class Dot(val phi: Float, val theta: Float, val gold: Boolean)

private fun makeDots(count: Int): List<Dot> {
    val rnd = Random(42)
    return List(count) {
        val u = rnd.nextFloat()
        val v = rnd.nextFloat()
        Dot(
            phi = acos(2f * v - 1f),
            theta = 2f * Math.PI.toFloat() * u,
            gold = rnd.nextFloat() < 0.22f
        )
    }
}

@Composable
private fun DeviceGlobe(modifier: Modifier = Modifier) {
    val dots = remember { makeDots(900) }
    val time by produceState(initialValue = 0f) {
        while (true) {
            withFrameNanos { value = it / 1_000_000_000f }
        }
    }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension * 0.32f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Cyan.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 1.5f
            ),
            radius = r * 1.5f,
            center = Offset(cx, cy)
        )

        val spin = time * 0.35f
        val dotSize = 2.5.dp.toPx()
        dots.forEach { d ->
            val a = d.theta + spin
            val sp = sin(d.phi)
            val x = sp * cos(a)
            val z = sp * sin(a)
            val y = cos(d.phi)
            val depth = (z + 1f) / 2f
            val px = cx + x * r
            val py = cy + y * r
            val base = if (d.gold) Gold else Cyan
            drawRect(
                color = base.copy(alpha = 0.15f + 0.85f * depth),
                topLeft = Offset(px - dotSize / 2f, py - dotSize / 2f),
                size = Size(dotSize, dotSize)
            )
        }

        rotate(degrees = 25f + time * 6f, pivot = Offset(cx, cy)) {
            drawOval(
                color = Cyan.copy(alpha = 0.6f),
                topLeft = Offset(cx - r * 1.25f, cy - r * 0.45f),
                size = Size(r * 2.5f, r * 0.9f),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
        rotate(degrees = -15f, pivot = Offset(cx, cy)) {
            drawOval(
                color = Gold.copy(alpha = 0.6f),
                topLeft = Offset(cx - r * 1.4f, cy - r * 0.55f),
                size = Size(r * 2.8f, r * 1.1f),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}

private fun DrawScope.drawWavingSquare(
    img: ImageBitmap,
    topLeft: Offset,
    side: Float,
    t: Float,
    tint: Color,
    energy: Float
) {
    val srcW = img.width
    val srcH = img.height
    val srcSide = minOf(srcW, srcH)
    if (srcSide <= 0) return

    val srcX0 = (srcW - srcSide) / 2
    val scale = side / srcSide
    val extra = WAVE_DP.dp.toPx()
    val tintFilter = ColorFilter.tint(tint, BlendMode.Modulate)

    for (i in 0 until STRIP_COUNT) {
        val y0 = i * srcSide / STRIP_COUNT
        val y1 = (i + 1) * srcSide / STRIP_COUNT
        val sh = (y1 - y0).coerceAtLeast(1)

        val rel = i / STRIP_COUNT.toFloat()
        val amp = (1f - rel * 0.7f) * extra * (0.5f + 0.5f * energy)
        val dx = sin(t * 1.4f + rel * 5f) * amp

        drawImage(
            image = img,
            srcOffset = IntOffset(srcX0, y0),
            srcSize = IntSize(srcSide, sh),
            dstOffset = IntOffset(
                (topLeft.x - extra + dx).roundToInt(),
                (topLeft.y + y0 * scale).roundToInt()
            ),
            dstSize = IntSize(
                (side + 2 * extra).roundToInt(),
                (sh * scale).roundToInt().coerceAtLeast(1) + 1
            ),
            colorFilter = tintFilter
        )
    }
}

@Composable
private fun FigureCircle(
    figure: ImageBitmap?,
    playing: Boolean,
    modifier: Modifier = Modifier
) {
    val time by produceState(initialValue = 0f) {
        while (true) {
            withFrameNanos { value = it / 1_000_000_000f }
        }
    }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = minOf(size.width, size.height) * 0.36f
        val center = Offset(cx, cy)
        val energy = if (playing) 1f else 0.3f
        val tint = if (playing) VioletBright else VioletSoft

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(VioletSoft.copy(alpha = 0.22f), Color.Transparent),
                center = center,
                radius = r * 1.5f
            ),
            radius = r * 1.5f,
            center = center
        )

        val clip = Path().apply { addOval(Rect(center = center, radius = r)) }
        clipPath(clip) {
            drawCircle(color = Color(0xFF080A16), radius = r, center = center)

            figure?.let { img ->
                drawWavingSquare(
                    img = img,
                    topLeft = Offset(cx - r, cy - r),
                    side = 2f * r,
                    t = time,
                    tint = tint,
                    energy = energy
                )
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        0.7f to Color.Transparent,
                        1f to Color(0xB0080A16)
                    ),
                    center = center,
                    radius = r
                ),
                radius = r,
                center = center
            )
        }

        drawCircle(
            color = VioletRing.copy(alpha = 0.7f),
            radius = r,
            center = center,
            style = Stroke(width = 1.5.dp.toPx())
        )

        rotate(degrees = time * 12f, pivot = center) {
            drawCircle(
                color = VioletRing.copy(alpha = 0.35f),
                radius = r * 1.12f,
                center = center,
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 14f))
                )
            )
            for (k in 0 until 12) {
                val a = Math.toRadians(k * 30.0).toFloat()
                val c = cos(a)
                val s = sin(a)
                drawLine(
                    color = VioletRing.copy(alpha = 0.8f),
                    start = Offset(cx + c * r * 1.02f, cy + s * r * 1.02f),
                    end = Offset(cx + c * r * 1.09f, cy + s * r * 1.09f),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
        }
    }
}

@Composable
private fun StepDots(current: Int, total: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until total) {
            val active = i == current
            Box(
                modifier = Modifier
                    .height(6.dp)
                    .width(if (active) 26.dp else 10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        when {
                            active -> Color.White
                            i < current -> Cyan.copy(alpha = 0.6f)
                            else -> Color(0xFF243440)
                        }
                    )
            )
            if (i < total - 1) Spacer(Modifier.width(6.dp))
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, valueColor: Color = Color.White) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Soft, fontSize = 14.sp)
        Text(
            text = value,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
            color = valueColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun CardShell(content: @Composable ColumnScope.() -> Unit) {
    val topShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(topShape)
            .background(CardBg)
            .border(1.dp, CardEdge, topShape)
            .padding(horizontal = 22.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        content()
    }
}

@Composable
private fun PrimaryButton(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) Cyan else Cyan.copy(alpha = 0.25f))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) Ink else Soft,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
    }
}

@Composable
private fun SecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, CardEdge, RoundedCornerShape(16.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Cyan,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
    }
}

@Composable
private fun NameField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit
) {
    val fieldShape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(fieldShape)
            .background(InfoBg)
            .border(1.dp, CardEdge, fieldShape)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(text = placeholder, color = Soft, fontSize = 16.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = { onValueChange(it.take(30)) },
            singleLine = true,
            textStyle = TextStyle(
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            ),
            cursorBrush = SolidColor(Cyan),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SystemCheckCard(info: DeviceInfo, onContinue: () -> Unit) {
    CardShell {
        Text(
            text = "STEP 1 OF $TOTAL_STEPS · SYSTEM CHECK",
            color = Cyan,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "CALIBRATING DEVICE HARDWARE",
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 20.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(InfoBg)
                .border(1.dp, CardEdge, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            InfoRow("Device Model", info.model)
            InfoRow("System OS", info.os)
            InfoRow("Processor", info.cpu)
            InfoRow("RAM", info.ram)
            InfoRow(
                label = "Network",
                value = info.network,
                valueColor = if (info.online) Green else Red
            )
        }

        Spacer(Modifier.height(20.dp))

        PrimaryButton(
            text = "CONTINUE  →",
            enabled = true,
            modifier = Modifier.fillMaxWidth(),
            onClick = onContinue
        )
    }
}

@Composable
private fun SourceChoice(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(shape)
            .background(if (selected) Cyan.copy(alpha = 0.15f) else InfoBg)
            .border(1.dp, if (selected) Cyan else CardEdge, shape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Cyan else Soft,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SourceCard(
    selected: String?,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    CardShell {
        Text(
            text = "STEP 2 OF $TOTAL_STEPS · SOURCE DISCOVERY",
            color = Cyan,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "WHERE DID YOU HEAR ABOUT OBAK AI?",
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))

        sourceOptions.chunked(3).forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { label ->
                    SourceChoice(
                        label = label,
                        selected = label == selected,
                        modifier = Modifier.weight(1f)
                    ) { onSelect(label) }
                }
                repeat(3 - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SecondaryButton(
                text = "←  BACK",
                modifier = Modifier.weight(1f),
                onClick = onBack
            )
            PrimaryButton(
                text = "CONTINUE  →",
                enabled = selected != null,
                modifier = Modifier.weight(2f),
                onClick = onContinue
            )
        }
    }
}

@Composable
private fun NameCard(
    name: String,
    onNameChange: (String) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    CardShell {
        Text(
            text = "STEP 3 OF $TOTAL_STEPS · OPERATOR IDENTITY",
            color = Cyan,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "WHAT SHOULD OBAK CALL YOU?",
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))

        NameField(value = name, placeholder = "Your name", onValueChange = onNameChange)

        Spacer(Modifier.height(8.dp))
        Text(
            text = "This name will be used in voice greetings.",
            color = Soft,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SecondaryButton(
                text = "←  BACK",
                modifier = Modifier.weight(1f),
                onClick = onBack
            )
            PrimaryButton(
                text = "CONTINUE  →",
                enabled = name.isNotBlank(),
                modifier = Modifier.weight(2f),
                onClick = onContinue
            )
        }
    }
}

@Composable
private fun CompanionCard(
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    CardShell {
        Text(
            text = "STEP 4 OF $TOTAL_STEPS · COMPANION CHARACTER",
            color = Cyan,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "GIRLFRIEND",
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(InfoBg)
                .border(1.dp, CardEdge, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = "\"$COMPANION_SAMPLE\"",
                color = Color.White,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )
        }

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SecondaryButton(
                text = "←  BACK",
                modifier = Modifier.weight(1f),
                onClick = onBack
            )
            PrimaryButton(
                text = "CONTINUE  →",
                enabled = true,
                modifier = Modifier.weight(2f),
                onClick = onContinue
            )
        }
    }
}

@Composable
private fun CompanionNameCard(
    name: String,
    onNameChange: (String) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    CardShell {
        Text(
            text = "STEP 5 OF $TOTAL_STEPS · COMPANION IDENTITY",
            color = Cyan,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Ek baat... abhi mera koi naam nahi hai.",
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(InfoBg)
                .border(1.dp, CardEdge, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = "\"$COMPANION_NAME_PROMPT\"",
                color = Color.White,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )
        }

        Spacer(Modifier.height(14.dp))

        NameField(value = name, placeholder = "Companion name", onValueChange = onNameChange)

        Spacer(Modifier.height(8.dp))
        Text(
            text = "Any name you like. You will call her by this name.",
            color = Soft,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SecondaryButton(
                text = "←  BACK",
                modifier = Modifier.weight(1f),
                onClick = onBack
            )
            PrimaryButton(
                text = "CONTINUE  →",
                enabled = name.isNotBlank(),
                modifier = Modifier.weight(2f),
                onClick = onContinue
            )
        }
    }
}

@Composable
private fun WakingCard(
    onBack: () -> Unit,
    onSkip: () -> Unit
) {
    CardShell {
        Text(
            text = "STEP 6 OF $TOTAL_STEPS · WAKING GIRLFRIEND...",
            color = Cyan,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Girlfriend is Speaking",
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))

        Text(
            text = "\"$WAKING_PROMPT\"",
            color = Color.White,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SecondaryButton(
                text = "←  BACK",
                modifier = Modifier.weight(1f),
                onClick = onBack
            )
            SecondaryButton(
                text = "SKIP  »",
                modifier = Modifier.weight(2f),
                onClick = onSkip
            )
        }
    }
}

@Composable
private fun GoogleCard(
    busy: Boolean,
    error: String,
    onBack: () -> Unit,
    onRestart: () -> Unit,
    onGoogle: () -> Unit
) {
    CardShell {
        Text(
            text = "STEP 7 OF $TOTAL_STEPS · ACCOUNT CONNECT",
            color = Cyan,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.5.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Sign in with Google",
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 18.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Ei app byabohar korte Gmail diye login korte hobe.",
            color = Soft,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center
        )

        if (error.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = error,
                color = Red,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PrimaryButton(
                text = if (busy) "SIGNING IN..." else "CONTINUE WITH GOOGLE",
                enabled = !busy,
                modifier = Modifier.weight(2f),
                onClick = onGoogle
            )
            SecondaryButton(
                text = "BACK",
                modifier = Modifier.weight(1f),
                onClick = onBack
            )
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = "↻  Restart Calibration",
            color = Soft,
            fontSize = 13.sp,
            modifier = Modifier
                .clickable { onRestart() }
                .padding(vertical = 4.dp)
        )
    }
}

@Composable
fun OnboardingScreen(onSignedIn: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val info = remember { readDeviceInfo(context) }
    val figure = remember {
        BitmapFactory.decodeResource(context.resources, R.drawable.obak_figure)?.asImageBitmap()
    }

    var step by remember { mutableStateOf(0) }
    var source by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var companionName by remember { mutableStateOf("") }
    var speaking by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var bgPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var googleBusy by remember { mutableStateOf(false) }
    var googleError by remember { mutableStateOf("") }

    fun stopAudio() {
        player?.let {
            try {
                if (it.isPlaying) it.stop()
            } catch (e: IllegalStateException) {
            }
            it.release()
        }
        player = null
        speaking = false
    }

    fun stopBgm() {
        bgPlayer?.let {
            try {
                if (it.isPlaying) it.stop()
            } catch (e: IllegalStateException) {
            }
            it.release()
        }
        bgPlayer = null
    }

    fun playRaw(audioName: String) {
        stopAudio()
        val resId = context.resources.getIdentifier(audioName, "raw", context.packageName)
        if (resId == 0) return
        val mp = MediaPlayer.create(context, resId) ?: return
        mp.setOnCompletionListener { speaking = false }
        player = mp
        speaking = true
        mp.start()
    }

    fun startBgm() {
        if (bgPlayer != null) return
        val resId = context.resources.getIdentifier(BGM_AUDIO, "raw", context.packageName)
        if (resId == 0) return
        val mp = MediaPlayer.create(context, resId) ?: return
        mp.isLooping = true
        mp.setVolume(0.35f, 0.35f)
        mp.start()
        bgPlayer = mp
    }

    fun signInWithGoogle() {
        val activity = context as? Activity ?: return
        googleBusy = true
        googleError = ""
        scope.launch {
            val result = GoogleAuth.signIn(activity)
            googleBusy = false
            if (result.isSuccess) {
                onSignedIn()
            } else {
                val error = result.exceptionOrNull()
                googleError = "Login hoyni. ${error?.javaClass?.simpleName ?: "Unknown"}: ${error?.message ?: "no message"}"
            }
        }
    }

    LaunchedEffect(step) {
        if (step in 0..2) {
            startBgm()
        } else {
            stopBgm()
        }

        when (step) {
            3 -> playRaw(INTRO_AUDIO_NAME)
            4 -> playRaw(COMPANION_NAME_AUDIO)
            5 -> playRaw(WAKING_AUDIO)
            else -> stopAudio()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopAudio()
            stopBgm()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "OBAK AI",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                letterSpacing = 3.sp
            )
            StepDots(current = step, total = TOTAL_STEPS)
        }

        if (step >= 3) {
            FigureCircle(
                figure = figure,
                playing = speaking,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            DeviceGlobe(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }

        when (step) {
            0 -> SystemCheckCard(info = info, onContinue = { step = 1 })
            1 -> SourceCard(
                selected = source,
                onSelect = { source = it },
                onBack = { step = 0 },
                onContinue = { step = 2 }
            )
            2 -> NameCard(
                name = name,
                onNameChange = { name = it },
                onBack = { step = 1 },
                onContinue = { step = 3 }
            )
            3 -> CompanionCard(
                onBack = { step = 2 },
                onContinue = { step = 4 }
            )
            4 -> CompanionNameCard(
                name = companionName,
                onNameChange = { companionName = it },
                onBack = { step = 3 },
                onContinue = { step = 5 }
            )
            5 -> WakingCard(
                onBack = { step = 4 },
                onSkip = { step = 6 }
            )
            else -> GoogleCard(
                busy = googleBusy,
                error = googleError,
                onBack = { step = 5 },
                onRestart = { step = 0 },
                onGoogle = { signInWithGoogle() }
            )
        }
    }
}