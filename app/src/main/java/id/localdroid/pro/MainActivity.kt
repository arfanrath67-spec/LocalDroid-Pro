package id.localdroid.pro

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import id.localdroid.pro.security.OpaqueBridge

class MainActivity : Activity() {
    private val io = ThreadPoolExecutor(2, 4, 60L, TimeUnit.SECONDS, ArrayBlockingQueue(16), ThreadPoolExecutor.CallerRunsPolicy())
    private val failedPins = mutableMapOf<String, Pair<Long, Int>>()
    private var pinCreatedAt = 0L
    private val pinLifetimeMs = 5 * 60 * 1000L
    private val maxUploadBytes = 100L * 1024 * 1024
    private var server: ServerSocket? = null
    private var pin = ""
    private var pinUsed = false
    private lateinit var status: TextView
    private lateinit var pinView: TextView
    private lateinit var addressView: TextView
    private lateinit var ipInput: EditText
    private lateinit var logView: TextView
    private var selectedUri: Uri? = null
    private var selectedName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 24, 28, 28)
            setBackgroundColor(0xFFF5F7FA.toInt())
        }
        fun heading(text: String, size: Float = 20f) = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(0xFF172033.toInt())
            setPadding(0, 14, 0, 8)
        }
        fun button(text: String, action: () -> Unit) = Button(this).apply {
            this.text = text
            isAllCaps = false
            setOnClickListener { action() }
        }
        root.addView(heading("LocalDroid Pro", 28f))
        root.addView(TextView(this).apply {
            text = "Transfer file antar-HP melalui Wi-Fi atau hotspot yang sama."
            textSize = 15f
            setTextColor(0xFF526078.toInt())
        })
        root.addView(heading("Keamanan kanal (uji native lokal)"))
        root.addView(button("Uji library OPAQUE di APK") {
            log("Menjalankan self-test OPAQUE native…")
            io.execute {
                OpaqueBridge.runSelfTest().fold(
                    onSuccess = { passed ->
                        if (passed) log("OPAQUE JNI: self-test berhasil. Ini hanya tes lokal, bukan pairing atau kanal jaringan.")
                        else log("OPAQUE JNI: self-test gagal.")
                    },
                    onFailure = { error ->
                        log("OPAQUE JNI tidak tersedia: ${error.message ?: error.javaClass.simpleName}")
                    }
                )
            }
        })
        root.addView(TextView(this).apply {
            text = "Tes ini hanya memeriksa library native di APK. Belum melakukan pairing atau mengirim data ke HP lain."
            textSize = 13f
            setTextColor(0xFF526078.toInt())
        })
        root.addView(heading("Kamera & layar (uji lokal)"))
        root.addView(button("Uji pratinjau kamera") { startActivity(Intent(this, CameraPreviewActivity::class.java)) })
        root.addView(button("Uji berbagi layar") { startActivity(Intent(this, ScreenCaptureActivity::class.java)) })
        root.addView(TextView(this).apply {
            text = "Uji ini belum mengirim video ke HP lain. Izin Android dan persetujuan pemilik perangkat selalu diperlukan."
            textSize = 13f
            setTextColor(0xFF526078.toInt())
        })
        root.addView(heading("1. Terima file"))
        status = heading("Status: penerima belum aktif", 15f)
        root.addView(status)
        pinView = heading("Kode pairing: —", 22f)
        root.addView(pinView)
        addressView = TextView(this).apply {
            text = "Alamat lokal: —"
            textSize = 14f
            setTextColor(0xFF34445E.toInt())
        }
        root.addView(addressView)
        root.addView(button("Mulai menerima file") { startReceiver() })
        root.addView(button("Hentikan penerima") { stopReceiver() })
        root.addView(heading("2. Kirim file"))
        ipInput = EditText(this).apply {
            hint = "IP penerima, contoh 192.168.1.10"
            isSingleLine = true
            setText("")
        }
        root.addView(ipInput, ViewGroup.LayoutParams(-1, -2))
        root.addView(button("Pilih file dari HP ini") { chooseFile() })
        root.addView(button("Kirim file ke HP penerima") { sendSelectedFile() })
        root.addView(heading("Aktivitas"))
        logView = TextView(this).apply {
            text = "Pastikan kedua HP terhubung ke Wi-Fi/hotspot yang sama.\n"
            textSize = 13f
            setTextColor(0xFF34445E.toInt())
        }
        root.addView(logView)
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
    }

    private fun log(message: String) {
        runOnUiThread {
            logView.text = (message + "\n" + logView.text).take(5000)
        }
    }

    private fun startReceiver() {
        if (server != null) {
            toast("Penerima sudah aktif")
            return
        }
        io.execute {
            try {
                val socketServer = ServerSocket(8765)
                server = socketServer
                pin = (100000 + SecureRandom().nextInt(900000)).toString()
                pinCreatedAt = System.currentTimeMillis()
                pinUsed = false
                synchronized(failedPins) { failedPins.clear() }
                val port = socketServer.localPort
                val ips = localIpv4Addresses()
                runOnUiThread {
                    status.text = "Status: penerima aktif pada port $port"
                    pinView.text = "Kode pairing: $pin"
                    addressView.text = "Alamat lokal: " + if (ips.isEmpty()) "IP tidak terdeteksi" else ips.joinToString(", ") { "$it:$port" }
                }
                log("Penerima aktif. Berikan IP dan kode pairing kepada perangkat pengirim.")
                while (!socketServer.isClosed) {
                    val client = socketServer.accept()
                    io.execute { handleClient(client, pin, pinCreatedAt, port) }
                }
            } catch (e: Exception) {
                if (server != null) log("Penerima berhenti: ${e.message}")
            }
        }
    }

    private fun handleClient(socket: Socket, expectedPin: String, createdAt: Long, port: Int) {
        socket.use { s ->
            try {
                s.soTimeout = 30000
                val input = BufferedInputStream(s.getInputStream())
                val headerBytes = ArrayList<Byte>()
                var matched = 0
                val delimiter = byteArrayOf(13, 10, 13, 10)
                while (headerBytes.size < 16384 && matched < 4) {
                    val b = input.read()
                    if (b < 0) return
                    headerBytes.add(b.toByte())
                    matched = if (b == delimiter[matched].toInt()) matched + 1 else if (b == 13) 1 else 0
                }
                if (matched != 4) {
                    respond(s, 400, "Invalid or oversized request headers")
                    return
                }
                val headerText = headerBytes.toByteArray().toString(Charsets.ISO_8859_1)
                val lines = headerText.split("\r\n")
                val request = lines.firstOrNull().orEmpty()
                val parsedHeaders = lines.drop(1).mapNotNull {
                    val i = it.indexOf(':')
                    if (i > 0) it.substring(0, i).trim().lowercase() to it.substring(i + 1).trim() else null
                }
                if (parsedHeaders.size != lines.drop(1).count { it.isNotBlank() } ||
                    parsedHeaders.map { it.first }.toSet().size != parsedHeaders.size) {
                    respond(s, 400, "Malformed or duplicate headers")
                    return
                }
                val headers = parsedHeaders.toMap()
                if (headers.containsKey("transfer-encoding")) {
                    respond(s, 400, "Transfer-Encoding is not supported")
                    return
                }
                val peerAddress = s.inetAddress
                if (!isPeerOnLocalSubnet(peerAddress)) {
                    respond(s, 403, "Peer is not on the local private subnet")
                    return
                }
                if (request == "GET /health HTTP/1.1" || request == "GET /health HTTP/1.0") {
                    respond(s, 200, "LocalDroid receiver ready")
                    return
                }
                if (!(request.startsWith("POST /upload?name=") && (request.endsWith(" HTTP/1.1") || request.endsWith(" HTTP/1.0")))) {
                    respond(s, 404, "Not found")
                    return
                }
                val peer = s.inetAddress.hostAddress ?: "unknown"
                val now = System.currentTimeMillis()
                val attempts = synchronized(failedPins) {
                    val old = failedPins[peer]
                    if (old == null || now - old.first > 60_000L) 0 else old.second
                }
                if (attempts >= 5) {
                    respond(s, 429, "Too many pairing attempts; wait 60 seconds")
                    return
                }
                if (now - createdAt > pinLifetimeMs || expectedPin != pin || pinUsed) {
                    respond(s, 403, "Pairing code expired or already used; restart receiver")
                    return
                }
                val suppliedPin = headers["x-localdroid-pin"] ?: ""
                val pinMatches = java.security.MessageDigest.isEqual(suppliedPin.toByteArray(Charsets.UTF_8), expectedPin.toByteArray(Charsets.UTF_8))
                if (!pinMatches) {
                    synchronized(failedPins) {
                        val old = failedPins[peer]
                        failedPins[peer] = if (old == null || now - old.first > 60_000L) now to 1 else old.first to (old.second + 1)
                    }
                    respond(s, 403, "Pairing code invalid")
                    log("Percobaan koneksi ditolak dari $peer: kode pairing salah.")
                    return
                }
                synchronized(failedPins) { failedPins.remove(peer) }
                synchronized(this) {
                    if (pinUsed || pin != expectedPin || System.currentTimeMillis() - pinCreatedAt > pinLifetimeMs) {
                        respond(s, 403, "Pairing code already used or expired")
                        return
                    }
                    pinUsed = true
                }
                val rawLength = headers["content-length"]
                val length = rawLength?.toLongOrNull() ?: 0L
                if (rawLength == null || length <= 0 || length > maxUploadBytes) {
                    respond(s, 413, "File size must be between 1 byte and 100 MB")
                    return
                }
                val rawName = request.substringAfter("name=", "received_file")
                    .substringBefore(' ').let { URLDecoder.decode(it, "UTF-8") }
                val safeName = File(rawName).name.replace(Regex("[^A-Za-z0-9._ -]"), "_").take(120)
                    .ifBlank { "received_file" }
                val folder = File(getExternalFilesDir(null), "Received").apply { mkdirs() }
                val target = File(folder, "${System.currentTimeMillis()}_$safeName")
                val temp = File(folder, ".${target.name}.part")
                try {
                BufferedOutputStream(temp.outputStream()).use { out ->
                    val buffer = ByteArray(8192)
                    var remaining = length
                    while (remaining > 0) {
                        val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                        if (count < 0) throw IllegalStateException("Transfer terputus")
                        out.write(buffer, 0, count)
                        remaining -= count
                    }
                }
                if (!temp.renameTo(target)) throw IllegalStateException("Tidak dapat menyimpan file hasil transfer")
                respond(s, 200, "Saved")
                log("File diterima: ${target.name} (${length} byte). Folder aplikasi/Received.")
                } finally {
                    if (temp.exists()) temp.delete()
                }
            } catch (e: Exception) {
                log("Transfer gagal: ${e.message}")
                try { respond(s, 500, "Transfer failed") } catch (_: Exception) {}
            }
        }
    }

    private fun respond(socket: Socket, code: Int, message: String) {
        val body = message.toByteArray(Charsets.UTF_8)
        val reason = when (code) { 200 -> "OK"; 403 -> "Forbidden"; 404 -> "Not Found"; 413 -> "Payload Too Large"; 429 -> "Too Many Requests"; else -> "Error" }
        val header = "HTTP/1.1 $code $reason\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        val out = socket.getOutputStream()
        out.write(header.toByteArray(Charsets.ISO_8859_1))
        out.write(body)
        out.flush()
    }

    private fun chooseFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, 41)
    }

    @Deprecated("Use Activity Result API in a later UI milestone")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41 && resultCode == RESULT_OK) {
            selectedUri = data?.data
            selectedName = selectedUri?.let { queryName(it) } ?: "file"
            log("File dipilih: $selectedName")
            toast("Dipilih: $selectedName")
        }
    }

    private fun queryName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val index = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && index >= 0) return c.getString(index)
        }
        return "file"
    }

    private fun sendSelectedFile() {
        val uri = selectedUri
        if (uri == null) {
            toast("Pilih file terlebih dahulu")
            return
        }
        val host = ipInput.text.toString().trim().substringBefore(':')
        if (host.isBlank()) {
            toast("Masukkan IP penerima")
            return
        }
        val receiverPin = promptPin() ?: return
        io.execute {
            try {
                val connection = (URL("http://$host:").openConnection() as? HttpURLConnection)
                connection?.disconnect()
                val port = receiverPortProbe(host)
                val encoded = java.net.URLEncoder.encode(selectedName, "UTF-8")
                val conn = (URL("http://$host:$port/upload?name=$encoded").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 10000
                    readTimeout = 120000
                    setRequestProperty("X-LocalDroid-Pin", receiverPin)
                    setRequestProperty("Content-Type", "application/octet-stream")
                }
                val size = contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
                if (size <= 0 || size > maxUploadBytes) throw IllegalStateException("Ukuran file harus 1 byte sampai 100 MB")
                conn.setFixedLengthStreamingMode(size)
                contentResolver.openInputStream(uri).use { input ->
                    conn.outputStream.use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input?.read(buffer) ?: -1
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                    }
                }
                val code = conn.responseCode
                if (code == 200) log("Berhasil mengirim $selectedName ke $host")
                else throw IllegalStateException("Penerima menolak transfer (HTTP $code)")
                conn.disconnect()
            } catch (e: Exception) {
                log("Gagal mengirim: ${e.message}")
            }
        }
    }

    private fun promptPin(): String? {
        val field = EditText(this).apply { hint = "Kode 6 digit dari HP penerima" }
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("Kode pairing penerima")
            .setView(field)
            .setNegativeButton("Batal", null)
            .setPositiveButton("Kirim", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(-1).setOnClickListener {
                val value = field.text.toString().trim()
                if (value.length == 6 && value.all(Char::isDigit)) {
                    dialog.dismiss()
                    io.execute { uploadWithPin(value) }
                } else field.error = "Masukkan 6 digit"
            }
        }
        dialog.show()
        return null
    }

    private fun uploadWithPin(value: String) {
        // Pairing prompt starts a dedicated upload operation; sendSelectedFile validates the file and host.
        val uri = selectedUri ?: run { toast("Pilih file terlebih dahulu"); return }
        val host = ipInput.text.toString().trim().substringBefore(':')
        if (host.isBlank()) { toast("Masukkan IP penerima"); return }
        try {
            val port = 8765
            val encoded = java.net.URLEncoder.encode(selectedName, "UTF-8")
            val conn = (URL("http://$host:$port/upload?name=$encoded").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; doOutput = true; connectTimeout = 10000; readTimeout = 120000
                setRequestProperty("X-LocalDroid-Pin", value); setRequestProperty("Content-Type", "application/octet-stream")
            }
            val size = contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            if (size <= 0 || size > maxUploadBytes) throw IllegalStateException("Ukuran file harus 1 byte sampai 100 MB")
            conn.setFixedLengthStreamingMode(size)
            contentResolver.openInputStream(uri).use { input ->
                conn.outputStream.use { output ->
                    val buffer = ByteArray(8192)
                    while (true) { val count = input?.read(buffer) ?: -1; if (count < 0) break; output.write(buffer, 0, count) }
                }
            }
            if (conn.responseCode == 200) log("Berhasil mengirim $selectedName ke $host") else throw IllegalStateException("HTTP ${conn.responseCode}")
            conn.disconnect()
        } catch (e: Exception) { log("Gagal mengirim: ${e.message}") }
    }

    private fun receiverPortProbe(host: String): Int = 8765

    private fun isPeerOnLocalSubnet(peer: java.net.InetAddress): Boolean {
        val peer4 = peer as? java.net.Inet4Address ?: return false
        if (!peer4.isSiteLocalAddress && !peer4.isLinkLocalAddress) return false
        val peerBytes = peer4.address
        return try {
            NetworkInterface.getNetworkInterfaces().toList().any { network ->
                network.interfaceAddresses.any { iface ->
                    val local = iface.address as? java.net.Inet4Address
                    val prefix = iface.networkPrefixLength.toInt()
                    if (local == null || prefix !in 1..32 ||
                        local.isLoopbackAddress || (!local.isSiteLocalAddress && !local.isLinkLocalAddress)) {
                        false
                    } else {
                        val localBytes = local.address
                        val fullBytes = prefix / 8
                        val remainingBits = prefix % 8
                        (0 until fullBytes).all { localBytes[it] == peerBytes[it] } &&
                            (remainingBits == 0 ||
                                ((localBytes[fullBytes].toInt() and 0xff) shr (8 - remainingBits)) ==
                                ((peerBytes[fullBytes].toInt() and 0xff) shr (8 - remainingBits)))
                    }
                }
            }
        } catch (_: Exception) { false }
    }

    private fun localIpv4Addresses(): List<String> {
        return try {
            NetworkInterface.getNetworkInterfaces().toList().flatMap { network ->
                network.inetAddresses.toList().filter { !it.isLoopbackAddress && it is java.net.Inet4Address }.map { it.hostAddress ?: "" }
            }.filter { it.isNotBlank() }.distinct()
        } catch (_: Exception) { emptyList() }
    }

    private fun stopReceiver() {
        try { server?.close() } catch (_: Exception) {}
        server = null
        pin = ""
        pinUsed = false
        pinCreatedAt = 0L
        synchronized(failedPins) { failedPins.clear() }
        runOnUiThread {
            status.text = "Status: penerima tidak aktif"
            pinView.text = "Kode pairing: —"
            addressView.text = "Alamat lokal: —"
        }
        log("Penerima dihentikan.")
    }

    private fun toast(message: String) = runOnUiThread {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        stopReceiver()
        io.shutdownNow()
        super.onDestroy()
    }
}
