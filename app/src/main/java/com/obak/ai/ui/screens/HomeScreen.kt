package com.obak.ai.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.obak.ai.R
import com.obak.ai.brain.GeminiKeyStore
import com.obak.ai.brain.LiveSessionListener
import com.obak.ai.brain.ObakLiveService
import com.obak.ai.device.CameraPermissionActivity
import com.obak.ai.device.LiveCamera
import com.obak.ai.persona.PersonaStyle
import com.obak.ai.presentation.chat.ChatViewModel
import com.obak.ai.presentation.home.HomeViewModel
import com.obak.ai.ui.navigation.VoiceToggle
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val Cyan = Color(0xFF22D3EE)
private val Blue = Color(0xFF60A5FA)
private val Green = Color(0xFF4ADE80)
private val Red = Color(0xFFF87171)
private val Gray = Color(0xFF94A3B8)
private val Violet = Color(0xFFA78BFA)
private val Bg = Color(0xFF05090F)
private val BgBottom = Color(0xFF0A1620)
private val CardBg = Color(0xFF0B1620)
private val BarBg = Color(0xCC0B1520)
private val TextSoft = Color(0xFF94A3B8)

private const val LIVE_MODEL = "gemini-3.1-flash-live-preview"
private const val COMPANION_NAME = "OBAK"
private const val WAVE_DP = 4f
private const val STRIP_COUNT = 56

private fun smoothStep(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun DrawScope.drawWavingFigure(img: ImageBitmap, t: Float, tint: Color, energy: Float) {
    val panelW = size.width
    val panelH = size.height
    val srcW = img.width
    val srcH = img.height
    if (srcW == 0 || srcH == 0) return

    val sy = panelH / srcH
    val visibleSrcW = (panelW / sy).coerceAtMost(srcW.toFloat())
    val srcWi = visibleSrcW.roundToInt().coerceAtLeast(1)
    val srcX0 = ((srcW - srcWi) / 2).coerceAtLeast(0)

    val tintFilter = ColorFilter.tint(tint, BlendMode.Modulate)
    val amp = 6f * WAVE_DP.dp.toPx() / 4f * (0.6f + 0.4f * energy)

    // ছবিকে ৩ সারিতে ভাগ: উপরের চুল, মাঝের মুখ, নিচের চাদর
    val rows = 60
    for (i in 0 until rows) {
        val y0 = i * srcH / rows
        val y1 = (i + 1) * srcH / rows
        val sh = (y1 - y0).coerceAtLeast(1)
        val ry = i / rows.toFloat()

        // চুল ও চাদরের প্রভাব সারির উচ্চতা অনুযায়ী আলাদা
        val hairFactor = (1f - smoothStep(0.05f, 0.40f, ry)).coerceAtLeast(0f)
        val clothFactor = smoothStep(0.50f, 0.85f, ry)

        val hairMove = sin(t * 1.3f + ry * 4f) * amp * hairFactor * 1.2f
        val clothMove = sin(t * 0.9f + ry * 3f + 1.2f) * amp * clothFactor

        val dx = hairMove + clothMove

        drawImage(
            image = img,
            srcOffset = IntOffset(srcX0, y0),
            srcSize = IntSize(srcWi, sh),
            dstOffset = IntOffset((dx).roundToInt(), (y0 * sy).roundToInt()),
            dstSize = IntSize(
                (srcWi * (panelW / srcWi)).roundToInt(),
                (sh * sy).roundToInt().coerceAtLeast(1) + 1
            ),
            colorFilter = tintFilter
        )
    }
}

@Composable
private fun StageCard(title: String, sub: String, color: Color, onClick: (() -> Unit)? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(CardBg)
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(text = title, color = color, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text(text = sub, color = Gray, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun Connectors(flow: Float, colors: List<Color>, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val startX = 130f.dp.toPx()
        val endX = size.width * 0.5f
        val step = size.height / (colors.size + 1)
        val elbowX = startX + (endX - startX) * 0.45f
        val shift = 0.5f * step
        colors.forEachIndexed { i, c ->
            val y0 = step * (i + 1)
            val y1 = y0 + shift
            val x2 = startX + (endX - startX) * 0.45f
            val x3 = endX
            val path = Path().apply {
                moveTo(startX, y0)
                lineTo(elbowX, y0)
                lineTo(x2 + 20f.dp.toPx(), y1)
                lineTo(x3, y1)
            }
            drawPath(path, c.copy(alpha = 0.25f), style = Stroke(width = 6f.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path, c, style = Stroke(width = 2f.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(color = c, radius = 3f.dp.toPx(), center = Offset(startX, y0))
            drawCircle(color = c, radius = 3f.dp.toPx(), center = Offset(elbowX, y0))
            drawCircle(color = c, radius = 3f.dp.toPx(), center = Offset(x3, y1))

            val t = (flow + i * 0.25f) % 1f
            val pos = if (t < 0.5f) {
                Offset(startX + (elbowX - startX) * (t * 2f), y0)
            } else {
                Offset(elbowX + (endX - elbowX) * ((t - 0.5f) * 2f), y1)
            }
            drawCircle(color = c, radius = 3f.dp.toPx(), center = pos)
        }
    }
}

@Composable
fun HomeScreen(
    viewModel: HomeViewModel = viewModel(),
    chatViewModel: ChatViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val logLines = remember { mutableStateListOf<String>() }

    var listening by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var latestReply by remember { mutableStateOf("") }
    val replyScroll = rememberScrollState()
    var status by remember {
        mutableStateOf(if (ObakLiveService.running) "কথা বলুন।" else "মাইক বোতাম চাপুন")
    }

    val camOn by LiveCamera.running.collectAsState()

    val figureImage = remember(context) {
        BitmapFactory.decodeResource(context.resources, R.drawable.obak_figure)?.asImageBitmap()
    }

    val figureTime = produceState(initialValue = 0f) {
        while (true) {
            withFrameNanos { frameNanos ->
                value = frameNanos / 1_000_000_000f
            }
        }
    }

    fun onCameraTap() {
        if (!LiveCamera.hasPermission(context)) {
            context.startActivity(
                Intent(context, CameraPermissionActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            status = "ক্যামেরার অনুমতি দিন, তারপর আবার চাপুন।"
        } else if (ObakLiveService.running) {
            status = if (camOn) {
                "ক্যামেরা চালু আছে। বন্ধ করতে বলুন: ক্যামেরা বন্ধ করো"
            } else {
                "কথা চলছে। বলুন: ক্যামেরা on করো"
            }
        } else {
            LiveCamera.requestAutoStart(context)
            VoiceToggle.request()
        }
    }

    fun openPhoneSettings() {
        context.startActivity(
            Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    val listener = remember {
        object : LiveSessionListener {
            override fun onLog(line: String) {
                mainHandler.post {
                    if (line.startsWith("[উত্তর-লেখা] ")) {
                        val cleaned = line.removePrefix("[উত্তর-লেখা] ").replace("*", "").trim()
                        if (cleaned.isNotBlank()) latestReply = cleaned
                        return@post
                    }
                    logLines.add(line)
                    if (logLines.size > 12) logLines.removeAt(0)
                }
            }

            override fun onReady() {
                mainHandler.post { status = "প্রস্তুত, কথা বলুন।" }
            }

            override fun onSpeaking(speakingNow: Boolean) {
                mainHandler.post {
                    speaking = speakingNow
                    status = if (speakingNow) "বলছি..." else "শুনছি..."
                }
            }

            override fun onListening(listeningNow: Boolean) {
                mainHandler.post {
                    listening = listeningNow
                    if (listeningNow && !speaking) status = "শুনছি... কথা বলুন।"
                }
            }

            override fun onClosed() {
                mainHandler.post {
                    listening = false
                    speaking = false
                    status = "মাইক বোতাম চাপুন"
                }
            }
        }
    }

    DisposableEffect(listener) {
        ObakLiveService.uiListener = listener
        onDispose {
            if (ObakLiveService.uiListener === listener) {
                ObakLiveService.uiListener = null
            }
        }
    }

    LaunchedEffect(latestReply) {
        if (latestReply.isNotEmpty()) replyScroll.animateScrollTo(replyScroll.maxValue)
    }

    LaunchedEffect(VoiceToggle.counter) {
        if (VoiceToggle.counter == 0) return@LaunchedEffect

        if (ObakLiveService.running) {
            context.startService(
                Intent(context, ObakLiveService::class.java)
                    .setAction(ObakLiveService.ACTION_STOP)
            )
            listening = false
            speaking = false
            status = "কথোপকথন বন্ধ হয়েছে।"
            return@LaunchedEffect
        }

        val key = GeminiKeyStore(context).getApiKey()
        if (key.isNullOrBlank()) {
            status = "আগে Settings-এ API key বসান।"
            return@LaunchedEffect
        }

        if (!Settings.canDrawOverlays(context)) {
            status = "গোলক দেখাতে অনুমতি দিন, তারপর আবার মাইক চাপুন।"
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + context.packageName)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return@LaunchedEffect
        }

        logLines.clear()
        latestReply = ""
        status = "সংযোগ হচ্ছে..."

        ContextCompat.startForegroundService(
            context,
            Intent(context, ObakLiveService::class.java)
                .putExtra(ObakLiveService.EXTRA_KEY, key)
                .putExtra(ObakLiveService.EXTRA_MODEL, LIVE_MODEL)
                .putExtra(ObakLiveService.EXTRA_PERSONA, chatViewModel.persona.name)
        )
    }

    val infinite = rememberInfiniteTransition(label = "home")
    val flow by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "flow"
    )

    val accent = when {
        speaking -> Blue
        listening -> Green
        else -> Cyan
    }
    val energy = if (speaking) 1f else if (listening) 0.6f else 0.3f

    val personaLabel = when (chatViewModel.persona) {
        PersonaStyle.GIRLFRIEND -> "প্রেমিক সুর"
        PersonaStyle.FRIENDLY -> "বন্ধুসুলভ"
        PersonaStyle.NEUTRAL -> "নিরপেক্ষ"
    }

    val cardColors = listOf(Green, Cyan, Green, Red, Gray)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Bg, BgBottom)))
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "OBAK AI",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = Cyan
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = state.timeText,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(16.dp))

        Box(modifier = Modifier.fillMaxWidth().height(348.dp)) {
            Connectors(
                flow = flow,
                colors = cardColors,
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .width(130.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StageCard(
                    title = "CAMERA",
                    sub = if (camOn) "চালু আছে" else "ছবি দেখা ও পড়া",
                    color = Green,
                    onClick = { onCameraTap() }
                )
                StageCard("MEMORY", "কথোপকথন মনে রাখা", Cyan)
                StageCard("SKILLS", "ডিভাইস কাজ ও গান", Green)
                StageCard("CHARACTER", personaLabel, Red)
                StageCard(
                    title = "SETTING",
                    sub = "API ও ভাষা",
                    color = Gray,
                    onClick = { openPhoneSettings() }
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxWidth(0.5f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF071219))
                    .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    figureImage?.let { img ->
                        drawWavingFigure(
                            img = img,
                            t = figureTime.value,
                            tint = lerp(Color.White, accent, 0.85f),
                            energy = energy
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp, start = 12.dp, end = 12.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0x990B1520))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "🎤",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))

                        val barT by produceState(initialValue = 0f) {
                            while (true) {
                                withFrameNanos { frameNanos ->
                                    value = frameNanos / 1_000_000_000f
                                }
                            }
                        }
                        Canvas(modifier = Modifier.size(width = 22.dp, height = 16.dp)) {
                            val bars = 3
                            val gap = size.width / (bars * 2f)
                            for (b in 0 until bars) {
                                val phase = barT * 6f + b * 1.3f
                                val h = if (speaking) {
                                    size.height * (0.35f + 0.65f * ((sin(phase.toDouble()) + 1.0) / 2.0).toFloat())
                                } else {
                                    size.height * 0.35f
                                }
                                val x = gap + b * gap * 2f
                                drawLine(
                                    color = Blue,
                                    start = Offset(x, (size.height - h) / 2f),
                                    end = Offset(x, (size.height + h) / 2f),
                                    strokeWidth = 2.5f.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = "OBAK",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1
                        )
                        if (speaking) {
                            Text(
                                text = " is speaking",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        } else if (listening) {
                            Text(
                                text = " is listening",
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))

                        val pulse by rememberInfiniteTransition(label = "dot").animateFloat(
                            initialValue = 0.3f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(700, easing = LinearEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "dotAlpha"
                        )
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Blue.copy(alpha = if (speaking) pulse else 0.2f))
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(40.dp))
                .background(BarBg)
                .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(40.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.25f))
                    .border(1.dp, accent, CircleShape)
                    .clickable { VoiceToggle.request() },
                contentAlignment = Alignment.Center
            ) {
                Text(text = "🎤", fontSize = 16.sp)
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0x33F87171))
                    .border(1.dp, Red, CircleShape)
                    .clickable {
                        context.startService(
                            Intent(context, ObakLiveService::class.java)
                                .setAction(ObakLiveService.ACTION_STOP)
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(text = "⏻", fontSize = 14.sp, color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 90.dp, max = 220.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(BarBg)
                .border(
                    1.dp,
                    Brush.horizontalGradient(listOf(Cyan, Violet, Red)),
                    RoundedCornerShape(20.dp)
                )
                .verticalScroll(replyScroll)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (latestReply.isBlank()) "সহকারী এখানে কথা বলবে।" else latestReply,
                color = if (latestReply.isBlank()) TextSoft else Color.White,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = status,
            color = TextSoft,
            fontSize = 13.sp
        )
    }
}