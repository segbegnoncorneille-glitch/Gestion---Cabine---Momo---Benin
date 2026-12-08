package com.kscor.cabinesuivi

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val label = TextView(this).apply {
            text = "Gestion Cabine Momo Bénin"
            textSize = 20f
            setPadding(48, 48, 48, 48)
        }
        setContentView(label)
    }
}
