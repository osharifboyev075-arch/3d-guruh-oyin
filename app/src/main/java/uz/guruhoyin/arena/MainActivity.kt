package uz.guruhoyin.arena

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Button

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(13, 25, 48)
        window.navigationBarColor = Color.rgb(13, 25, 48)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 24, 28, 24)
            setBackgroundColor(Color.rgb(13, 25, 48))
        }
        fun label(text: String, size: Float, color: Int) = TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        }
        root.addView(label("3D GURUH O‘YIN", 30f, Color.WHITE))
        root.addView(label("Do‘stlar bilan bir Wi-Fi tarmog‘ida o‘ynang", 17f, Color.LTGRAY))
        root.addView(label("1-bosqich: Android ilova qobig‘i", 14f, Color.rgb(120, 190, 255)))
        val info = label("Hozircha xona ulanishi tayyorlanmoqda. Keyingi bosqichda Wi-Fi orqali xona ochish va qo‘shilish qo‘shiladi.", 16f, Color.WHITE)
        info.setPadding(12, 28, 12, 28)
        root.addView(info)
        val button = Button(this).apply {
            text = "Davom etish"
            setOnClickListener { info.text = "Ilova ishga tushdi! Wi-Fi multiplayer funksiyasi keyingi yangilanishda qo‘shiladi." }
        }
        root.addView(button)
        setContentView(root)
    }
}
