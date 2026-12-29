package uz.guruhoyin.arena

import android.app.Activity
import android.os.Bundle
import android.graphics.*
import android.view.*
import android.widget.*
import java.net.ServerSocket
import java.net.Socket
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.min

class MainActivity : Activity() {
    private val executor = Executors.newCachedThreadPool()
    private val peers = CopyOnWriteArrayList<Socket>()
    private var server: ServerSocket? = null
    private var client: Socket? = null
    private var playerCount = 1
    private lateinit var info: TextView

    private fun status(message: String) = runOnUiThread { if (::info.isInitialized) info.text = message }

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
        root.addView(label("Do‘stlar bilan bir Wi-Fi tarmog‘ida", 15f, Color.LTGRAY))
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
            text = "MASHQ MAYDONI"
            setOnClickListener { showGame() }
        })
        root.addView(label("Barcha telefonlar bir xil Wi-Fi tarmog‘ida bo‘lsin.", 12f, Color.LTGRAY))
        setContentView(root)
    }

    private fun startHost() {
        if (server != null) { status("Xona ochiq. O‘yinchilar: $playerCount/4"); return }
        executor.execute {
            try {
                val ss = ServerSocket(45454); server = ss
                val ip = try {
                    val address = (getSystemService(WIFI_SERVICE) as android.net.wifi.WifiManager).connectionInfo.ipAddress
                    String.format("%d.%d.%d.%d", address and 255, address shr 8 and 255, address shr 16 and 255, address shr 24 and 255)
                } catch (_: Exception) { "Wi-Fi sozlamalaridan IP ni ko‘ring" }
                status("Xona ochildi! IP: $ip | O‘yinchilar: 1/4")
                while (!ss.isClosed) {
                    val peer = ss.accept()
                    synchronized(this) {
                        if (playerCount >= 4) peer.close()
                        else {
                            peers.add(peer); playerCount++
                            peer.getOutputStream().write("WELCOME\n".toByteArray())
                            status("O‘yinchilar ulandi: $playerCount/4")
                        }
                    }
                }
            } catch (e: Exception) { status("Xona yopildi yoki xato yuz berdi."); server = null }
        }
    }

    private fun joinHost(ip: String) {
        executor.execute {
            try {
                val s = Socket(InetAddress.getByName(ip), 45454); client = s
                val answer = s.getInputStream().bufferedReader().readLine()
                status(if (answer == "WELCOME") "Xonaga ulandingiz! Mashq maydonini oching." else "Xonaga kirish rad etildi.")
            } catch (_: Exception) { status("Ulanmadi. IP va Wi-Fi tarmog‘ini tekshiring.") }
        }
    }

    private fun showGame() {
        val game = TrackView()
        setContentView(game)
    }

    inner class TrackView : View(this) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var lane = 0
        private var score = 0
        private var tick = 0
        private var ended = false
        private val obstacles = mutableListOf<Pair<Float, Int>>()
        private val colors = intArrayOf(Color.rgb(255,190,60), Color.rgb(60,210,255), Color.rgb(255,100,130))
        private val back = RectF()
        private val leftBtn = RectF()
        private val rightBtn = RectF()

        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            val w=width.toFloat(); val h=height.toFloat()
            c.drawColor(Color.rgb(10,22,42))
            paint.color=Color.rgb(25,90,75); c.drawRect(0f,h*.25f,w,h,paint)
            val horizon=h*.25f
            val path=Path().apply { moveTo(w*.42f,horizon); lineTo(w*.58f,horizon); lineTo(w*.96f,h); lineTo(w*.04f,h); close() }
            paint.color=Color.rgb(55,65,82); c.drawPath(path,paint)
            paint.color=Color.rgb(230,230,230); paint.strokeWidth=4f
            c.drawLine(w*.42f,horizon,w*.04f,h,paint); c.drawLine(w*.58f,horizon,w*.96f,h,paint)
            for(i in 0..7) {
                val y=horizon+(h-horizon)*i/7f
                val half= w*.08f+(w*.42f)*(i/7f)
                paint.color=Color.argb(90,255,255,255); paint.strokeWidth=2f
                c.drawLine(w/2-half*.12f,y,w/2+half*.12f,y,paint)
            }
            if (!ended) {
                tick++
                if(tick%42==0) obstacles.add(Pair(0f, (0..2).random()))
                val iterator=obstacles.listIterator()
                while(iterator.hasNext()) {
                    val o=iterator.next()
                    val depth=o.first+0.012f
                    if(depth>1.15f) { iterator.remove(); score+=1; continue }
                    iterator.set(Pair(depth,o.second))
                    val y=horizon+(h-horizon)*depth
                    val laneX=w/2+(o.second-1)*w*.23f*depth
                    val size=12f+depth*48f
                    paint.color=colors[o.second]
                    c.drawRoundRect(laneX-size,y-size,laneX+size,y+size,8f,8f,paint)
                    if(depth>.83f && o.second==lane) ended=true
                }
            }
            val px=w/2+(lane-1)*w*.23f
            paint.color=Color.WHITE
            c.drawRoundRect(px-26,h*.78f,px+26,h*.86f,12f,12f,paint)
            paint.color=Color.rgb(30,160,255); c.drawRoundRect(px-18,h*.79f,px+18,h*.83f,7f,7f,paint)
            paint.color=Color.WHITE; paint.textSize=24f
            c.drawText("Ball: $score",24f,36f,paint)
            leftBtn.set(w*.04f,h*.82f,w*.28f,h*.97f)
            rightBtn.set(w*.72f,h*.82f,w*.96f,h*.97f)
            paint.color=Color.argb(170,255,255,255)
            c.drawRoundRect(leftBtn,18f,18f,paint); c.drawRoundRect(rightBtn,18f,18f,paint)
            paint.color=Color.BLACK; paint.textSize=38f
            c.drawText("‹",w*.13f,h*.93f,paint); c.drawText("›",w*.81f,h*.93f,paint)
            if(ended) {
                paint.color=Color.WHITE; paint.textSize=34f
                c.drawText("O‘YIN TUGADI",w*.34f,h*.43f,paint)
                paint.textSize=20f; c.drawText("Qayta boshlash uchun bosing",w*.27f,h*.49f,paint)
            } else postInvalidateDelayed(40)
        }
        override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
            if(e.action==MotionEvent.ACTION_DOWN) {
                if(ended) { obstacles.clear(); score=0; tick=0; ended=false; lane=0; invalidate(); return true }
                if(e.x<width*.35f) lane=(lane-1).coerceAtLeast(0)
                else if(e.x>width*.65f) lane=(lane+1).coerceAtMost(2)
                invalidate(); return true
            }
            return true
        }
    }

    override fun onDestroy() {
        try { server?.close() } catch (_: Exception) {}
        try { client?.close() } catch (_: Exception) {}
        peers.forEach { try { it.close() } catch (_: Exception) {} }
        executor.shutdownNow()
        super.onDestroy()
    }
}
