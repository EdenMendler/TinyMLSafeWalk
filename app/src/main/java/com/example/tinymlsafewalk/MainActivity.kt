package com.example.tinymlsafewalk

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity(), BleManager.BleCallback {

    private lateinit var bleManager: BleManager
    private lateinit var statusText: TextView
    private lateinit var liveDataText: TextView
    private lateinit var logText: TextView
    private val sessionData = StringBuilder()

    // שני משתנים בלבד לניהול הזמן
    private var currentTimestamp = 0L
    private val SAMPLE_INTERVAL = 60 // מתאים ל-16.6Hz

    private val PERMISSION_REQUEST_CODE = 101

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        liveDataText = findViewById(R.id.liveDataText)
        logText = findViewById(R.id.logText)

        bleManager = BleManager.getInstance(this)
        bleManager.setCallback(this)

        findViewById<Button>(R.id.connectButton).setOnClickListener {
            if (!bleManager.isConnected()) checkPermissionsAndConnect()
            else bleManager.disconnect()
        }

        findViewById<Button>(R.id.saveButton).setOnClickListener {
            saveToCSV()
        }
    }

    private fun checkPermissionsAndConnect() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        val listToRequest = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (listToRequest.isEmpty()) startBle()
        else ActivityCompat.requestPermissions(this, listToRequest.toTypedArray(), PERMISSION_REQUEST_CODE)
    }

    private fun startBle() {
        if (bleManager.initialize()) {
            logText.text = "--- Scan Started ---"
            bleManager.startScanning()
            statusText.text = "Scanning..."
        }
    }

    // התיקון המדויק כאן - שומר על ה-Append המקורי שלך אבל מוסיף זמן בחוכמה
    override fun onRawDataReceived(data: String) {
        runOnUiThread {
            liveDataText.text = "DATA: $data"

            // 1. הוספת כותרת וזמן התחלתי אם הקובץ ריק
            if (sessionData.isEmpty()) {
                sessionData.append("timestamp,ax,ay,az,gx,gy,gz,alt\n")
                currentTimestamp = 0L
                sessionData.append("0,")
            }

            // 2. מעבר על התווים כדי לזהות מתי שורה מסתיימת
            for (char in data) {
                sessionData.append(char)

                // 3. אם זיהינו סוף שורה, נוסיף את הזמן הבא מיד אחריו
                if (char == '\n') {
                    currentTimestamp += SAMPLE_INTERVAL
                    sessionData.append("$currentTimestamp,")
                }
            }
        }
    }

    override fun onConnectionStateChanged(connected: Boolean) {
        runOnUiThread { statusText.text = if (connected) "Connected ✓" else "Disconnected" }
    }

    override fun onScanResult(deviceName: String, address: String) {
        runOnUiThread { logText.append("\n📡 Found: $deviceName") }
    }

    override fun onError(error: String) {
        runOnUiThread { logText.append("\nℹ️ Info: $error") }
    }

    private fun saveToCSV() {
        if (sessionData.isEmpty()) {
            Toast.makeText(this, "אין נתונים לשמירה", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            var finalContent = sessionData.toString()

            // ניקוי סופי: בגלל הלוגיקה, השורה האחרונה תמיד מסתיימת ב "זמן," מיותר
            // אנחנו חותכים את הכל אחרי ה-n\ האחרון
            val lastNewline = finalContent.lastIndexOf('\n')
            if (lastNewline != -1) {
                finalContent = finalContent.substring(0, lastNewline + 1)
            }

            val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
            val fileName = "SafeWalk_Ready_$ts.csv"
            val file = File(getExternalFilesDir(null), fileName)
            file.writeText(finalContent)

            Toast.makeText(this, "נשמר: ${file.name}", Toast.LENGTH_SHORT).show()
            shareFile(file)

            // איפוס סשן
            sessionData.setLength(0)
            currentTimestamp = 0L
        } catch (e: Exception) {
            Toast.makeText(this, "שגיאה בשמירה", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareFile(file: File) {
        val uri: Uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "Share CSV via:"))
    }
}