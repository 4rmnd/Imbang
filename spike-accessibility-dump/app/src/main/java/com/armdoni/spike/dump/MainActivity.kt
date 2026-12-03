package com.armdoni.spike.dump

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Throwaway spike UI. One button: open Accessibility settings so the user
// can enable "Spike Dump". See README-SPIKE.md for the full procedure.
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        layout.addView(TextView(this).apply {
            text = "Spike Dump (throwaway) — langkah:\n" +
                "1. Tekan tombol di bawah, aktifkan 'Spike Dump' di layar Aksesibilitas.\n" +
                "2. Jalankan: adb logcat -s SPIKE_DUMP\n" +
                "3. Buka Instagram/TikTok/YouTube, pindah-pindah tab (Reels/For You/Shorts vs tab lain).\n" +
                "4. Simpan logcat-nya, kirim balik ke Claude buat dianalisis."
            textSize = 14f
        })

        layout.addView(Button(this).apply {
            text = "Buka Pengaturan Aksesibilitas"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        })

        setContentView(layout)
    }
}
