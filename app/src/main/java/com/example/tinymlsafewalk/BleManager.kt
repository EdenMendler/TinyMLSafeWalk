package com.example.tinymlsafewalk

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.*

class BleManager private constructor(private val context: Context) {

    private var bluetoothAdapter: BluetoothAdapter? = null
    private var bluetoothGatt: BluetoothGatt? = null
    private var isScanning = false
    private var isConnected = false

    companion object {
        // UUIDs זהים לאפליקציה הראשית
        val SERVICE_UUID: UUID = UUID.fromString("4fb949d0-08c3-4c91-a185-1d0e5135118f")
        val DATA_CHARACTERISTIC_UUID: UUID = UUID.fromString("4fb949d1-08c3-4c91-a1c5-1d0e5135118f")

        private const val DEVICE_NAME = "XIAO nRF52840 Sense"
        private const val TAG = "BleManager"

        @Volatile
        private var INSTANCE: BleManager? = null

        fun getInstance(context: Context): BleManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BleManager(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }

    interface BleCallback {
        fun onRawDataReceived(data: String)
        fun onConnectionStateChanged(connected: Boolean)
        fun onScanResult(deviceName: String, address: String)
        fun onError(error: String)
    }

    private var callback: BleCallback? = null

    fun setCallback(callback: BleCallback) {
        this.callback = callback
    }

    fun initialize(): Boolean {
        Log.d(TAG, "🔧 Initializing Bluetooth...")

        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        if (bluetoothManager == null) {
            Log.e(TAG, "❌ BluetoothManager is null")
            callback?.onError("Bluetooth Manager לא זמין")
            return false
        }

        bluetoothAdapter = bluetoothManager.adapter
        if (bluetoothAdapter == null) {
            Log.e(TAG, "❌ BluetoothAdapter is null")
            callback?.onError("Bluetooth לא נתמך במכשיר")
            return false
        }

        if (!bluetoothAdapter!!.isEnabled) {
            Log.e(TAG, "❌ Bluetooth is OFF")
            callback?.onError("Bluetooth כבוי - אנא הפעל")
            return false
        }

        Log.d(TAG, "✅ Bluetooth initialized successfully")
        return true
    }

    @SuppressLint("MissingPermission")
    fun startScanning() {
        Log.d(TAG, "🔍 startScanning() called")

        if (isScanning) {
            Log.w(TAG, "⚠️ Already scanning, ignoring")
            return
        }

        val scanner = bluetoothAdapter?.bluetoothLeScanner
        if (scanner == null) {
            Log.e(TAG, "❌ BLE Scanner is null")
            callback?.onError("לא ניתן לקבל BLE Scanner")
            return
        }

        // הגדרות סריקה - זהה לאפליקציה הראשית
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        // פילטר לפי שם המכשיר
        val filter = ScanFilter.Builder()
            .setDeviceName(DEVICE_NAME)
            .build()

        Log.d(TAG, "📡 Starting scan for: $DEVICE_NAME")
        Log.d(TAG, "   Scan mode: LOW_LATENCY")
        Log.d(TAG, "   Filter: Device name = $DEVICE_NAME")

        isScanning = true

        try {
            scanner.startScan(listOf(filter), settings, scanCallback)
            Log.d(TAG, "✅ Scan started successfully")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to start scan: ${e.message}")
            callback?.onError("Failed to start scan: ${e.message}")
            isScanning = false
            return
        }

        // הפסקת סריקה אחרי 15 שניות
        Handler(Looper.getMainLooper()).postDelayed({
            if (isScanning) {
                Log.w(TAG, "⏰ Scan timeout (15s)")
                stopScanning()
                callback?.onError("לא נמצא צמיד אחרי 15 שניות")
            }
        }, 15000)
    }

    @SuppressLint("MissingPermission")
    fun stopScanning() {
        if (!isScanning) return

        Log.d(TAG, "🛑 Stopping scan...")
        bluetoothAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
        isScanning = false
        Log.d(TAG, "✅ Scan stopped")
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val deviceName = device.name ?: "Unknown"
            val deviceAddress = device.address

            Log.d(TAG, "📱 DEVICE FOUND!")
            Log.d(TAG, "   Name: $deviceName")
            Log.d(TAG, "   Address: $deviceAddress")
            Log.d(TAG, "   RSSI: ${result.rssi}")

            callback?.onScanResult(deviceName, deviceAddress)

            // חיבור למכשיר
            connectToDevice(device)
            stopScanning()
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "❌ Scan FAILED with error code: $errorCode")
            when (errorCode) {
                SCAN_FAILED_ALREADY_STARTED -> Log.e(TAG, "   Reason: Scan already started")
                SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> Log.e(TAG, "   Reason: App registration failed")
                SCAN_FAILED_INTERNAL_ERROR -> Log.e(TAG, "   Reason: Internal error")
                SCAN_FAILED_FEATURE_UNSUPPORTED -> Log.e(TAG, "   Reason: Feature unsupported")
            }
            callback?.onError("סריקה נכשלה (קוד: $errorCode)")
            isScanning = false
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>?) {
            Log.d(TAG, "📦 Batch scan results: ${results?.size ?: 0} devices")
            results?.forEach { result ->

            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectToDevice(device: BluetoothDevice) {
        Log.d(TAG, "🔗 Connecting to: ${device.address}")
        bluetoothGatt = device.connectGatt(context, false, gattCallback)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            Log.d(TAG, "🔄 Connection state changed: status=$status, newState=$newState")

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    isConnected = true
                    Log.d(TAG, "✅ CONNECTED to bracelet!")
                    callback?.onConnectionStateChanged(true)
                    gatt.requestMtu(512)

                    Handler(Looper.getMainLooper()).postDelayed({
                        Log.d(TAG, "🔍 Discovering services...")
                        gatt.discoverServices()
                    }, 1000)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    isConnected = false
                    Log.d(TAG, "🔌 DISCONNECTED from bracelet")
                    callback?.onConnectionStateChanged(false)
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            Log.d(TAG, "🔍 Services discovered with status: $status")

            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "✅ Services discovered successfully!")

                // רשימת כל השירותים
                gatt.services.forEach { service ->
                    Log.d(TAG, "   Service: ${service.uuid}")
                }

                val service = gatt.getService(SERVICE_UUID)
                if (service != null) {
                    Log.d(TAG, "✅ WalkSense service found!")

                    val dataChar = service.getCharacteristic(DATA_CHARACTERISTIC_UUID)
                    if (dataChar != null) {
                        Log.d(TAG, "✅ Data characteristic found!")
                        enableNotifications(gatt, dataChar)
                    } else {
                        Log.e(TAG, "❌ Data characteristic NOT found!")
                        callback?.onError("Data characteristic לא נמצא")
                    }
                } else {
                    Log.e(TAG, "❌ WalkSense service NOT found!")
                    callback?.onError("שירות WalkSense לא נמצא בצמיד")
                }
            } else {
                Log.e(TAG, "❌ Service discovery FAILED: $status")
                callback?.onError("גילוי שירותים נכשל")
            }
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (characteristic.uuid == DATA_CHARACTERISTIC_UUID) {
                handleRawData(characteristic.value)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun enableNotifications(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
        Log.d(TAG, "🔔 Enabling notifications...")

        gatt.setCharacteristicNotification(characteristic, true)

        val descriptor = characteristic.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
        if (descriptor != null) {
            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            val result = gatt.writeDescriptor(descriptor)
            Log.d(TAG, if (result) "✅ Notification enabled" else "❌ Failed to enable notification")
        } else {
            Log.e(TAG, "❌ Descriptor not found!")
        }
    }

    private fun handleRawData(data: ByteArray?) {
        if (data == null || data.isEmpty()) {
            Log.w(TAG, "⚠️ Received empty data")
            return
        }

        try {
            // המרת הנתונים למחרוזת
            val dataString = String(data, Charsets.UTF_8)
            Log.d(TAG, "📊 Data received: $dataString")
            callback?.onRawDataReceived(dataString)
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error parsing data: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        Log.d(TAG, "🔌 Disconnecting...")
        bluetoothGatt?.close()
        bluetoothGatt = null
        isConnected = false
    }

    fun isConnected(): Boolean = isConnected
    fun isScanning(): Boolean = isScanning
}