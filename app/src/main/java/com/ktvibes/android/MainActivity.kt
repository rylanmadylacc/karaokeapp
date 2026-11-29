package com.ktvibes.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ktvibes.android.model.*
import com.ktvibes.android.player.KtvPlayerEngine
import com.ktvibes.android.server.LanRemoteServer
import com.ktvibes.android.util.NetworkUtils
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private lateinit var playerEngine: KtvPlayerEngine
    private lateinit var remoteServer: LanRemoteServer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        playerEngine = KtvPlayerEngine(this)
        val songQueue = mutableStateListOf<KtvSong>()
        val currentSong = mutableStateOf<KtvSong?>(null)
        val backendUrl = mutableStateOf("http://192.168.1.100:8000")

        fun playNextInQueue() {
            if (songQueue.isNotEmpty()) {
                val next = songQueue.removeAt(0)
                currentSong.value = next
                playerEngine.loadAndPlay(next)
            } else {
                currentSong.value = null
            }
        }

        playerEngine.onSongEnded = { playNextInQueue() }

        val localIp = NetworkUtils.getLocalIpAddress()
        val remoteUrl = "http://$localIp:8080"
        val qrBitmap = NetworkUtils.generateQrBitmap(remoteUrl)

        remoteServer = LanRemoteServer(
            getState = {
                PlayerStateDto(
                    currentSongTitle = currentSong.value?.title ?: "Idle — Scan QR to Queue",
                    isPlaying = playerEngine.isPlaying.value,
                    vocalGuideOn = playerEngine.vocalGuideEnabled.value,
                    pitchSemitones = playerEngine.pitchSemitones.value,
                    queueSize = songQueue.size
                )
            },
            onQueueSong = { req ->
                val item = KtvSong(
                    id = System.currentTimeMillis().toString(),
                    title = "${req.query} (${req.requestedBy})",
                    artist = "YouTube KTV",
                    instrumentalUrl = "${backendUrl.value}/stream/instrumental?q=${req.query}",
                    vocalUrl = "${backendUrl.value}/stream/vocals?q=${req.query}"
                )
                if (currentSong.value == null) {
                    currentSong.value = item
                    playerEngine.loadAndPlay(item)
                } else {
                    songQueue.add(item)
                }
            },
            onTogglePlay = { playerEngine.togglePlayPause() },
            onToggleVocals = { playerEngine.toggleVocalGuide() },
            onSkip = { playNextInQueue() },
            onPitchDelta = { delta -> playerEngine.changePitch(delta) }
        )
        remoteServer.start(8080)

        setContent {
            KtvMainScreen(
                currentSong = currentSong.value,
                queueCount = songQueue.size,
                remoteUrl = remoteUrl,
                qrBitmap = qrBitmap,
                playerEngine = playerEngine,
                onSkip = { playNextInQueue() }
            )
        }
    }

    override fun onDestroy() {
        remoteServer.stop()
        playerEngine.release()
        super.onDestroy()
    }
}

@Composable
fun KtvMainScreen(
    currentSong: KtvSong?,
    queueCount: Int,
    remoteUrl: String,
    qrBitmap: android.graphics.Bitmap,
    playerEngine: KtvPlayerEngine,
    onSkip: () -> Unit
) {
    val vocalGuideOn by playerEngine.vocalGuideEnabled.collectAsState()
    val pitch by playerEngine.pitchSemitones.collectAsState()
    var positionMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(currentSong) {
        while (true) {
            positionMs = playerEngine.instrumentalPlayer.currentPosition
            delay(50L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090D16))
            .padding(24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("KTVibes Android", color = Color(0xFF38BDF8), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = currentSong?.title ?: "Ready — Scan QR code on your phone to add songs",
                    color = Color.White,
                    fontSize = 18.sp
                )
                Text("Queue: $queueCount songs | Key: ${if (pitch > 0) "+$pitch" else pitch}", color = Color(0xFF94A3B8), fontSize = 14.sp)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Color(0xFF161B26), RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = "Phone Remote QR",
                    modifier = Modifier.size(84.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Phone Remote", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(remoteUrl, color = Color.White, fontSize = 13.sp)
                }
            }
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (currentSong == null) {
                Text("Open $remoteUrl on any phone on Wi-Fi", color = Color(0xFF64748B), fontSize = 22.sp)
            } else {
                val activeLine = currentSong.lyrics.lastOrNull { positionMs >= it.startTimeMs }
                if (activeLine != null) {
                    Row(horizontalArrangement = Arrangement.Center) {
                        activeLine.tokens.forEach { token ->
                            val prog = when {
                                positionMs < token.startTimeMs -> 0f
                                positionMs >= token.endTimeMs -> 1f
                                else -> (positionMs - token.startTimeMs).toFloat() /
                                        (token.endTimeMs - token.startTimeMs).coerceAtLeast(1L)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 3.dp)) {
                                if (!token.phonetic.isNullOrBlank()) {
                                    Text(token.phonetic, color = Color(0xFF38BDF8), fontSize = 16.sp)
                                }
                                Box {
                                    Text(token.text, color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        token.text,
                                        color = Color(0xFF38BDF8),
                                        fontSize = 38.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.drawWithContent {
                                            clipRect(right = size.width * prog) { this@drawWithContent.drawContent() }
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text("♪ Instrumental Playing ♪", color = Color(0xFF38BDF8), fontSize = 32.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(onClick = { playerEngine.togglePlayPause() }) { Text("Play / Pause") }
            Button(onClick = { playerEngine.toggleVocalGuide() }) {
                Text(if (vocalGuideOn) "Vocal Guide: ON" else "Vocal Guide: OFF")
            }
            Button(onClick = { playerEngine.changePitch(-1) }) { Text("Key -1") }
            Button(onClick = { playerEngine.changePitch(1) }) { Text("Key +1") }
            Button(onClick = onSkip) { Text("Next Song") }
        }
    }
}
