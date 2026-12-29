package uz.guruhoyin.arena

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import java.net.ServerSocket
import java.net.Socket
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.CopyOnWriteArrayList

class MainActivity : Activity() {
    private val executor = Executors.newCachedThreadPool()
    private val peers = CopyOnWriteArrayList<Socket>()
    private var server: ServerSocket? = null
    private var client: Socket? = null
    private var playerCount = 1
    private lateinit var info: TextView

    private fun status(message: String) = runOnUiThread { info.text = message }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        root.addView(label("Bir xil Wi-Fi tarmog‘iga ulang (ko‘pi bilan 4 o‘yinchi)", 15f, Color.LTGRAY))
        info = label("Xona oching yoki do‘stingiz xonasiga qo‘shiling.", 15f, Color.WHITE)
        info.setPadding(8, 16, 8, 16)
        root.addView(info)

        val hostButton = Button(this).apply {
            text = "XONA OCHISH"
            setOnClickListener { startHost() }
        }
        root.addView(hostButton)

        val ipInput = EditText(this).apply {
            hint = "Xona egasining IP manzili"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
        }
        root.addView(ipInput)
        val joinButton = Button(this).apply {
            text = "XONAGA QO‘SHILISH"
            setOnClickListener {
                val ip = ipInput.text.toString().trim()
                if (ip.isBlank()) status("Avval xona egasining IP manzilini kiriting.")
                else joinHost(ip)
            }
        }
        root.addView(joinButton)
        root.addView(label("IP manzilni xona egasi telefonining Wi-Fi tafsilotlaridan ko‘rish mumkin.", 12f, Color.LTGRAY))
        setContentView(root)
    }

    private fun startHost() {
        if (server != null) { status("Xona allaqachon ochilgan. O‘yinchilar: $playerCount/4"); return }
        executor.execute {
            try {
                val socketServer = ServerSocket(45454)
                server = socketServer
                val ip = try {
                    val address = (getSystemService(WIFI_SERVICE) as android.net.wifi.WifiManager).connectionInfo.ipAddress
                    String.format("%d.%d.%d.%d", address and 255, address shr 8 and 255, address shr 16 and 255, address shr 24 and 255)
                } catch (_: Exception) { "Wi-Fi sozlamalaridan IP manzilni tekshiring" }
                status("Xona ochildi! IP: $ip  |  O‘yinchilar: 1/4")
                while (!socketServer.isClosed) {
                    val peer = socketServer.accept()
                    if (playerCount >= 4) {
                        peer.close()
                    } else {
                        peers.add(peer)
                        playerCount++
                        peer.getOutputStream().write("WELCOME\n".toByteArray())
                        status("O‘yinchilar ulandi: $playerCount/4")
                        executor.execute {
                            try { peer.getInputStream().read() } catch (_: Exception) { }
                            finally {
                                peers.remove(peer)
                                playerCount = (playerCount - 1).coerceAtLeast(1)
                                try { peer.close() } catch (_: Exception) { }
                                status("O‘yinchilar: $playerCount/4")
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                status("Xona ochilmadi: ${e.message}")
                server = null
            }
        }
    }

    private fun joinHost(ip: String) {
        executor.execute {
            try {
                val socket = Socket(InetAddress.getByName(ip), 45454)
                client = socket
                val response = socket.getInputStream().bufferedReader().readLine()
                if (response == "WELCOME") status("Xonaga muvaffaqiyatli qo‘shildingiz!")
                else status("Xonaga kirish rad etildi.")
            } catch (e: Exception) {
                status("Ulanib bo‘lmadi. IP va Wi-Fi tarmog‘ini tekshiring.")
            }
        }
    }

    override fun onDestroy() {
        try { server?.close() } catch (_: Exception) { }
        try { client?.close() } catch (_: Exception) { }
        peers.forEach { try { it.close() } catch (_: Exception) { } }
        executor.shutdownNow()
        super.onDestroy()
    }
}