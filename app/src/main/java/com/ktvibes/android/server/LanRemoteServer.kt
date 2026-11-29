package com.ktvibes.android.server

import com.ktvibes.android.model.PlayerStateDto
import com.ktvibes.android.model.QueueRequest
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

class LanRemoteServer(
    private val getState: () -> PlayerStateDto,
    private val onQueueSong: suspend (QueueRequest) -> Unit,
    private val onTogglePlay: () -> Unit,
    private val onToggleVocals: () -> Unit,
    private val onSkip: () -> Unit,
    private val onPitchDelta: (Int) -> Unit
) {
    private var engine: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>? = null

    fun start(port: Int = 8080) {
        engine = embeddedServer(Netty, port = port) {
            install(ContentNegotiation) { json() }
            routing {
                get("/") {
                    call.respondText(MOBILE_REMOTE_HTML, ContentType.Text.Html)
                }
                get("/api/state") {
                    call.respond(getState())
                }
                post("/api/queue") {
                    val req = call.receive<QueueRequest>()
                    onQueueSong(req)
                    call.respond(HttpStatusCode.OK, mapOf("status" to "queued"))
                }
                post("/api/playpause") {
                    onTogglePlay()
                    call.respond(HttpStatusCode.OK)
                }
                post("/api/vocals") {
                    onToggleVocals()
                    call.respond(HttpStatusCode.OK)
                }
                post("/api/skip") {
                    onSkip()
                    call.respond(HttpStatusCode.OK)
                }
                post("/api/pitch/{delta}") {
                    val delta = call.parameters["delta"]?.toIntOrNull() ?: 0
                    onPitchDelta(delta)
                    call.respond(HttpStatusCode.OK)
                }
            }
        }.start(wait = false)
    }

    fun stop() {
        engine?.stop(300, 800)
    }

    companion object {
        private val MOBILE_REMOTE_HTML = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0" />
  <title>KTVibes Remote</title>
  <style>
    * { box-sizing: border-box; font-family: -apple-system, BlinkMacSystemFont, sans-serif; }
    body { margin: 0; padding: 18px; background: #0c0f16; color: #f8fafc; }
    h1 { font-size: 22px; margin: 0 0 4px; color: #38bdf8; }
    .sub { font-size: 13px; color: #94a3b8; margin-bottom: 16px; }
    .card { background: #161b26; border-radius: 14px; padding: 14px; margin-bottom: 14px; border: 1px solid #263042; }
    input { width: 100%; padding: 13px; border-radius: 10px; border: 1px solid #334155; background: #0f172a; color: #fff; font-size: 16px; margin-bottom: 10px; }
    button { width: 100%; padding: 14px; border-radius: 10px; border: none; font-size: 15px; font-weight: 700; cursor: pointer; }
    .primary { background: #38bdf8; color: #090d16; }
    .secondary { background: #1e293b; color: #f8fafc; border: 1px solid #334155; }
    .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
    .grid3 { display: grid; grid-template-columns: 1fr 1fr 1fr; gap: 8px; align-items: center; text-align: center; }
    .status { font-size: 14px; color: #e2e8f0; }
  </style>
</head>
<body>
  <h1>KTVibes Remote</h1>
  <div class="sub" id="nowPlaying">Connecting to KTV screen...</div>

  <div class="card">
    <input id="singer" placeholder="Your Name (optional)" />
    <input id="query" placeholder="Song title, artist, or YouTube URL..." />
    <button class="primary" onclick="addSong()">+ Add to KTV Queue</button>
  </div>

  <div class="card">
    <div class="grid">
      <button class="secondary" onclick="cmd('/api/playpause')">Play / Pause</button>
      <button class="secondary" onclick="cmd('/api/skip')">Next Song</button>
      <button class="secondary" id="vocalBtn" onclick="cmd('/api/vocals')">Vocal Guide: OFF</button>
      <button class="secondary" onclick="refreshState()">Sync Status</button>
    </div>
  </div>

  <div class="card">
    <div class="sub" style="margin-bottom:8px;">Key / Pitch Control</div>
    <div class="grid3">
      <button class="secondary" onclick="cmd('/api/pitch/-1')">-1 Key</button>
      <div class="status" id="pitchVal">0</div>
      <button class="secondary" onclick="cmd('/api/pitch/1')">+1 Key</button>
    </div>
  </div>

  <script>
    async function cmd(url) {
      await fetch(url, { method: 'POST' });
      setTimeout(refreshState, 150);
    }
    async function addSong() {
      const q = document.getElementById('query').value.trim();
      const s = document.getElementById('singer').value.trim() || 'Guest';
      if (!q) return;
      await fetch('/api/queue', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ query: q, requestedBy: s })
      });
      document.getElementById('query').value = '';
      refreshState();
    }
    async function refreshState() {
      try {
        const res = await fetch('/api/state');
        const st = await res.json();
        document.getElementById('nowPlaying').innerText =
          'Now Playing: ' + st.currentSongTitle + ' (' + st.queueSize + ' in queue)';
        document.getElementById('vocalBtn').innerText =
          'Vocal Guide: ' + (st.vocalGuideOn ? 'ON' : 'OFF');
        document.getElementById('pitchVal').innerText =
          (st.pitchSemitones > 0 ? '+' : '') + st.pitchSemitones;
      } catch (e) {}
    }
    setInterval(refreshState, 2500);
    refreshState();
  </script>
</body>
</html>
        """.trimIndent()
    }
}
