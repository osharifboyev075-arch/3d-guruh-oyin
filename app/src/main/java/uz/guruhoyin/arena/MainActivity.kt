package uz.guruhoyin.arena

import android.app.Activity
import android.os.Bundle
import android.graphics.*
import android.view.*
import android.widget.*
import java.net.ServerSocket
import java.net.Socket
import java.net.InetAddress
import java.io.PrintWriter
import java.util.concurrent.Executors
import java.util.concurrent.CopyOnWriteArrayList

class MainActivity : Activity() {
    private val executor = Executors.newCachedThreadPool()
    private val peers = CopyOnWriteArrayList<Peer>()
    private val lock = Any()
    private var server: ServerSocket? = null
    private var client: Socket? = null
    @Volatile private var localId = 0
    private var nextId = 1
    private val lanes = intArrayOf(1, 1, 1, 1)
    @Volatile private var activeIds: Set<Int> = setOf(0)
    private lateinit var info: TextView
    private var activeGame: TrackView? = null

    private data class Peer(val id: Int, val socket: Socket, val writer: PrintWriter)

    private fun status(message: String) = runOnUiThread {
        if (::info.isInitialized) info.text = message
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showLobby()
    }

    private fun showLobby() {
        window.statusBarColor = Color.rgb(13, 25, 48)
        window.navigationBarColor = Color.rgb(13, 25, 48)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 18, 24, 18)
            setBackgroundColor(Color.rgb(13, 25, 48))
        }
        fun label(value: String, size: Float, color: Int) = TextView(this).apply {
            text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        }
        root.addView(label("3D GURUH O‘YIN", 28f, Color.WHITE))
        root.addView(label("4 tagacha o‘yinchi • Bir xil Wi-Fi", 15f, Color.LTGRAY))
        info = label("Xona oching yoki do‘stingiz xonasiga qo‘shiling.", 15f, Color.WHITE)
        info.setPadding(8, 16, 8, 16)
        root.addView(info)
        root.addView(Button(this).apply { text = "XONA OCHISH"; setOnClickListener { startHost() } })
        val ipInput = EditText(this).apply {
            hint = "Xona egasining IP manzili"; setSingleLine(true)
            setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
        }
        root.addView(ipInput)
        root.addView(Button(this).apply {
            text = "XONAGA QO‘SHILISH"
            setOnClickListener {
                val ip = ipInput.text.toString().trim()
                if (ip.isBlank()) status("Xona egasining IP manzilini kiriting.") else joinHost(ip)
            }
        })
        root.addView(Button(this).apply {
            text = "O‘YINGA KIRISH"
            setOnClickListener {
                if (server == null && client == null) status("Avval xona oching yoki xonaga qo‘shiling.")
                else showGame()
            }
        })
        root.addView(label("Barcha telefonlar bir xil Wi-Fi tarmog‘ida bo‘lsin.", 12f, Color.LTGRAY))
        setContentView(root)
    }

    private fun wifiIp(): String {
        return try {
            val address = (getSystemService(WIFI_SERVICE) as android.net.wifi.WifiManager).connectionInfo.ipAddress
            String.format("%d.%d.%d.%d", address and 255, address shr 8 and 255, address shr 16 and 255, address shr 24 and 255)
        } catch (_: Exception) { "Wi-Fi sozlamalaridan IP ni ko‘ring" }
    }

    private fun startHost() {
        if (server != null) { status("Xona ochiq. IP: ${wifiIp()}"); return }
        executor.execute {
            try {
                val ss = ServerSocket(45454)
                server = ss
                localId = 0
                status("Xona ochildi! IP: ${wifiIp()} | O‘yinchilar: 1/4")
                while (!ss.isClosed) {
                    val socket = ss.accept()
                    val id = synchronized(lock) {
                        if (nextId > 3) -1 else nextId++
                    }
                    if (id < 0) { socket.close(); continue }
                    val writer = PrintWriter(socket.getOutputStream(), true)
                    val peer = Peer(id, socket, writer)
                    peers.add(peer)
                    writer.println("WELCOME|$id")
                    broadcastState()
                    status("O‘yinchilar ulandi: ${peers.size + 1}/4")
                    executor.execute { readPeer(peer) }
                }
            } catch (_: Exception) {
                server = null
                status("Xona yopildi yoki ulanishda xato yuz berdi.")
            }
        }
    }

    private fun readPeer(peer: Peer) {
        try {
            val reader = peer.socket.getInputStream().bufferedReader()
            while (true) {
                val line = reader.readLine() ?: break
                val parts = line.split("|")
                if (parts.size == 2 && parts[0] == "MOVE") {
                    val lane = parts[1].toIntOrNull()?.coerceIn(0, 2) ?: continue
                    synchronized(lock) { lanes[peer.id] = lane }
                    broadcastState()
                }
            }
        } catch (_: Exception) {
        } finally {
            peers.remove(peer)
            try { peer.socket.close() } catch (_: Exception) {}
            broadcastState()
            status("O‘yinchilar ulandi: ${peers.size + 1}/4")
        }
    }

    private fun broadcastState() {
        val snapshot = synchronized(lock) { lanes.joinToString(",") }
        val ids = (listOf(0) + peers.map { it.id }).toSet()
        activeIds = ids
        val message = "STATE|$snapshot|${ids.joinToString(",")}"
        peers.forEach { peer ->
            try { peer.writer.println(message) } catch (_: Exception) {}
        }
        activeGame?.postInvalidate()
    }

    private fun joinHost(ip: String) {
        executor.execute {
            try {
                val s = Socket(InetAddress.getByName(ip), 45454)
                client = s
                val reader = s.getInputStream().bufferedReader()
                val welcome = reader.readLine() ?: ""
                val parts = welcome.split("|")
                if (parts.size != 2 || parts[0] != "WELCOME") {
                    status("Xonaga kirish rad etildi."); s.close(); client = null; return@execute
                }
                localId = parts[1].toIntOrNull() ?: 1
                status("Xonaga ulandingiz! O‘yinchilar: ${localId + 1}/4. O‘yinga kiring.")
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("STATE|")) {
                        val parts = line.split("|")
                        val values = parts.getOrNull(1)?.split(",")?.mapNotNull { it.toIntOrNull() } ?: emptyList()
                        if (values.size == 4) synchronized(lock) {
                            for (i in 0..3) lanes[i] = values[i].coerceIn(0, 2)
                        }
                        activeIds = parts.getOrNull(2)?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet() ?: setOf(0, localId)
                        activeGame?.postInvalidate()
                    }
                }
                status("Xona bilan aloqa uzildi.")
            } catch (_: Exception) {
                status("Ulanmadi. IP va Wi-Fi tarmog‘ini tekshiring.")
                client = null
            }
        }
    }

    private fun updateLocalLane(lane: Int) {
        synchronized(lock) { lanes[localId] = lane.coerceIn(0, 2) }
        if (localId == 0) broadcastState()
        else try { client?.getOutputStream()?.let { out ->
            out.write("MOVE|${lane.coerceIn(0, 2)}\n".toByteArray()); out.flush()
        } } catch (_: Exception) { status("Aloqa uzildi. Qayta ulaning.") }
    }

    private fun laneSnapshot(): IntArray = synchronized(lock) { lanes.copyOf() }

    private fun showGame() {
        val game = TrackView()
        activeGame = game
        setContentView(game)
    }

    inner class TrackView : View(this) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var lane = 1
        private var score = 0
        private var tick = 0
        private var ended = false
        private val obstacles = mutableListOf<Pair<Float, Int>>()
        private val colors = intArrayOf(Color.rgb(255,190,60), Color.rgb(60,210,255), Color.rgb(255,100,130), Color.rgb(160,120,255))
        private val horizon = 0.25f

        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            val w = width.toFloat(); val h = height.toFloat()
            c.drawColor(Color.rgb(10,22,42))
            paint.color = Color.rgb(25,90,75); c.drawRect(0f,h*horizon,w,h,paint)
            val path = Path().apply { moveTo(w*.42f,h*horizon); lineTo(w*.58f,h*horizon); lineTo(w*.96f,h); lineTo(w*.04f,h); close() }
            paint.color = Color.rgb(55,65,82); c.drawPath(path,paint)
            paint.color = Color.LTGRAY; paint.strokeWidth = 4f
            c.drawLine(w*.42f,h*horizon,w*.04f,h,paint); c.drawLine(w*.58f,h*horizon,w*.96f,h,paint)
            for (i in 0..7) {
                val y = h*horizon + (h-h*horizon)*i/7f
                paint.color = Color.argb(90,255,255,255); paint.strokeWidth = 2f
                c.drawLine(w*.48f,y,w*.52f,y,paint)
            }

            if (!ended) {
                tick++
                if (tick % 42 == 0) obstacles.add(Pair(0f, (0..2).random()))
                val iterator = obstacles.listIterator()
                while (iterator.hasNext()) {
                    val o = iterator.next()
                    val depth = o.first + 0.012f
                    if (depth > 1.15f) { iterator.remove(); score++; continue }
                    iterator.set(Pair(depth,o.second))
                    val y = h*horizon + (h-h*horizon)*depth
                    val x = w/2 + (o.second-1)*w*.23f*depth
                    val size = 12f + depth*48f
                    paint.color = colors[o.second]
                    c.drawRoundRect(x-size,y-size,x+size,y+size,8f,8f,paint)
                    if (depth > .83f && o.second == lane) ended = true
                }
            }

            val current = laneSnapshot()
            for (id in 0..3) {
                if (!activeIds.contains(id)) continue
                val playerLane = if (id == localId) lane else current[id]
                val px = w/2 + (playerLane-1)*w*.23f
                val py = if (id == localId) h*.82f else h*(.59f + id*.045f)
                paint.color = colors[id]
                c.drawRoundRect(px-25,py-24,px+25,py+18,10f,10f,paint)
                paint.color = Color.WHITE; paint.textSize = 15f
                c.drawText(if (id == localId) "SIZ" else "P${id+1}",px-15,py-30,paint)
            }

            paint.color = Color.WHITE; paint.textSize = 24f
            c.drawText("Ball: $score",24f,36f,paint)
            paint.color = Color.argb(170,255,255,255)
            c.drawRoundRect(w*.04f,h*.84f,w*.28f,h*.97f,18f,18f,paint)
            c.drawRoundRect(w*.72f,h*.84f,w*.96f,h*.97f,18f,18f,paint)
            paint.color = Color.BLACK; paint.textSize = 38f
            c.drawText("‹",w*.13f,h*.94f,paint); c.drawText("›",w*.81f,h*.94f,paint)
            paint.color = Color.WHITE; paint.textSize = 17f
            c.drawText("O‘yinchi: ${localId+1}/4",w-180f,36f,paint)
            if (ended) {
                paint.textSize = 34f; c.drawText("O‘YIN TUGADI",w*.34f,h*.43f,paint)
                paint.textSize = 20f; c.drawText("Qayta boshlash uchun bosing",w*.27f,h*.49f,paint)
            } else postInvalidateDelayed(40)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.action == MotionEvent.ACTION_DOWN) {
                if (ended) {
                    obstacles.clear(); score = 0; tick = 0; ended = false; lane = 1
                    updateLocalLane(lane); invalidate(); return true
                }
                if (e.x < width*.35f) lane = (lane-1).coerceAtLeast(0)
                else if (e.x > width*.65f) lane = (lane+1).coerceAtMost(2)
                updateLocalLane(lane)
                invalidate(); return true
            }
            return true
        }
    }

    override fun onDestroy() {
        try { server?.close() } catch (_: Exception) {}
        try { client?.close() } catch (_: Exception) {}
        peers.forEach { try { it.socket.close() } catch (_: Exception) {} }
        executor.shutdownNow()
        super.onDestroy()
    }
}
