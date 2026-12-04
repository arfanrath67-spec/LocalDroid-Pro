package id.localdroid.pro

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat

class ScreenCaptureActivity : ComponentActivity() {
    private val requestCode = 502
    private lateinit var status: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 32, 28, 28) }
        root.addView(TextView(this).apply { text = "Uji berbagi layar"; textSize = 24f })
        root.addView(TextView(this).apply {
            text = "Android akan menampilkan dialog sistem. Layar hanya ditangkap setelah kamu menyetujui. Sesi uji ini belum mengirim gambar ke perangkat lain."
            textSize = 16f; setPadding(0, 20, 0, 20)
        })
        status = TextView(this).apply { text = "Status: belum dimulai"; textSize = 15f }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "Minta izin berbagi layar"
            setOnClickListener {
                val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(manager.createScreenCaptureIntent(), requestCode)
            }
        })
        root.addView(Button(this).apply { text = "Kembali"; setOnClickListener { finish() } })
        setContentView(root)
    }
    @Deprecated("Uses MediaProjection consent result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != this.requestCode) return
        if (resultCode == Activity.RESULT_OK && data != null) {
            val service = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            ContextCompat.startForegroundService(this, service)
            status.text = "Status: sesi aktif — hentikan dari notifikasi LocalDroid"
        } else status.text = "Status: izin ditolak; tidak ada tangkapan layar"
    }
}