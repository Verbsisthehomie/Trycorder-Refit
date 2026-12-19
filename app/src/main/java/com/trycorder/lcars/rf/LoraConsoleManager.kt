package com.trycorder.lcars.rf

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import com.trycorder.lcars.model.LoraConnectionMode
import com.trycorder.lcars.model.LoraConsoleLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

/**
 * Live BLE GATT (Meshtastic + Nordic UART) & USB-OTG Bulk/CDC Serial Console Manager.
 * Connects directly to external LoRa / Meshtastic transceivers for real RX/TX telemetry.
 */
class LoraConsoleManager(
    private val context: Context,
    private val onConnectionChanged: (mode: LoraConnectionMode, connecting: Boolean, name: String, id: String, status: String) -> Unit,
    private val onLineLogged: (LoraConsoleLine, isRx: Boolean, isTx: Boolean) -> Unit
) {
    companion object {
        private const val ACTION_USB_PERMISSION = "com.trycorder.lcars.USB_LORA_PERMISSION"

        // Nordic UART Service (NUS) used by LoRa BLE serial bridges
        private val NUS_SERVICE = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        private val NUS_RX_WRITE = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
        private val NUS_TX_NOTIFY = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")

        // Official Meshtastic BLE Service & Characteristics
        private val MESH_SERVICE = UUID.fromString("6ba1b218-15a8-461f-9fa8-5dcae273eafd")
        private val MESH_TORADIO = UUID.fromString("f75c76d2-129e-4dad-a1dd-7866124401e7")
        private val MESH_FROMRADIO = UUID.fromString("2c55e69e-4993-11ed-b878-0242ac120002")
        private val MESH_FROMNUM = UUID.fromString("ed9da18c-a800-4f66-a670-aa7547e34453")

        private val CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private val bluetoothAdapter: BluetoothAdapter?
        get() = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var activeGatt: BluetoothGatt? = null
    private var bleWriteChar: BluetoothGattCharacteristic? = null
    private var bleFromRadioChar: BluetoothGattCharacteristic? = null
    private var activeMode: LoraConnectionMode = LoraConnectionMode.NONE

    private var usbConnection: UsbDeviceConnection? = null
    private var usbInterface: UsbInterface? = null
    private var usbInEndpoint: UsbEndpoint? = null
    private var usbOutEndpoint: UsbEndpoint? = null
    private var usbReadJob: Job? = null
    private var usbPermissionRegistered = false
    private var pendingUsbDeviceName: String? = null

    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != ACTION_USB_PERMISSION) return
            val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            }
            val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
            if (granted && device != null) {
                openUsbSerialDevice(device)
            } else {
                log("ERR", "USB-OTG PERMISSION DENIED FOR ${pendingUsbDeviceName ?: "DEVICE"}")
                onConnectionChanged(LoraConnectionMode.NONE, false, "", "", "USB-OTG PERMISSION DENIED")
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectBleDevice(address: String, displayName: String) {
        disconnect()
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            log("ERR", "BLUETOOTH ADAPTER OFF")
            return
        }
        val device: BluetoothDevice = try {
            adapter.getRemoteDevice(address)
        } catch (e: Throwable) {
            log("ERR", "INVALID BLE ADDRESS: $address")
            return
        }

        onConnectionChanged(
            LoraConnectionMode.BLE_GATT,
            true,
            displayName,
            address,
            "CONNECTING GATT TO $displayName ($address)..."
        )
        log("SYS", "CONNECTING BLE GATT -> $displayName [$address]")

        try {
            activeGatt = device.connectGatt(
                context,
                false,
                object : BluetoothGattCallback() {
                    override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                        if (newState == BluetoothProfile.STATE_CONNECTED) {
                            activeMode = LoraConnectionMode.BLE_GATT
                            log("SYS", "GATT LINK ESTABLISHED — DISCOVERING LORA/UART SERVICES...")
                            onConnectionChanged(
                                LoraConnectionMode.BLE_GATT,
                                false,
                                displayName,
                                address,
                                "CONNECTED: $displayName — DISCOVERING SERVICES"
                            )
                            try {
                                gatt.discoverServices()
                            } catch (_: SecurityException) {
                            }
                        } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                            log("SYS", "BLE GATT DISCONNECTED (STATUS $status)")
                            cleanupBle()
                            onConnectionChanged(
                                LoraConnectionMode.NONE,
                                false,
                                "",
                                "",
                                "DISCONNECTED FROM $displayName"
                            )
                        }
                    }

                    override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                        if (status != BluetoothGatt.GATT_SUCCESS) {
                            log("ERR", "GATT SERVICE DISCOVERY FAILED ($status)")
                            return
                        }
                        val meshSvc = gatt.getService(MESH_SERVICE)
                        val nusSvc = gatt.getService(NUS_SERVICE)

                        when {
                            meshSvc != null -> {
                                bleWriteChar = meshSvc.getCharacteristic(MESH_TORADIO)
                                bleFromRadioChar = meshSvc.getCharacteristic(MESH_FROMRADIO)
                                val fromNum = meshSvc.getCharacteristic(MESH_FROMNUM)
                                if (fromNum != null) enableNotify(gatt, fromNum)
                                log("SYS", "MESHTASTIC BLE SERVICE BOUND (TORADIO / FROMRADIO / FROMNUM)")
                                onConnectionChanged(
                                    LoraConnectionMode.BLE_GATT,
                                    false,
                                    displayName,
                                    address,
                                    "MESHTASTIC LINK ONLINE: $displayName"
                                )
                                // Trigger initial FromRadio read
                                bleFromRadioChar?.let {
                                    try { gatt.readCharacteristic(it) } catch (_: Throwable) {}
                                }
                            }
                            nusSvc != null -> {
                                bleWriteChar = nusSvc.getCharacteristic(NUS_RX_WRITE)
                                val txNotify = nusSvc.getCharacteristic(NUS_TX_NOTIFY)
                                if (txNotify != null) enableNotify(gatt, txNotify)
                                log("SYS", "NORDIC UART LORA BRIDGE BOUND (115200 SERIAL OVER BLE)")
                                onConnectionChanged(
                                    LoraConnectionMode.BLE_GATT,
                                    false,
                                    displayName,
                                    address,
                                    "NORDIC UART BRIDGE ONLINE: $displayName"
                                )
                            }
                            else -> {
                                // Generic fallback: attach first writable & notifiable characteristic if any
                                var foundNotify: BluetoothGattCharacteristic? = null
                                var foundWrite: BluetoothGattCharacteristic? = null
                                gatt.services.forEach { svc ->
                                    svc.characteristics.forEach { ch ->
                                        val props = ch.properties
                                        if (foundNotify == null && (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
                                            foundNotify = ch
                                        }
                                        if (foundWrite == null &&
                                            ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                                                (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0)
                                        ) {
                                            foundWrite = ch
                                        }
                                    }
                                }
                                bleWriteChar = foundWrite
                                foundNotify?.let { enableNotify(gatt, it) }
                                log("SYS", "GENERIC GATT BOUND (${gatt.services.size} SERVICES) — NOTIFY=${foundNotify != null}, TX=${foundWrite != null}")
                                onConnectionChanged(
                                    LoraConnectionMode.BLE_GATT,
                                    false,
                                    displayName,
                                    address,
                                    "GENERIC BLE GATT CONNECTED: $displayName"
                                )
                            }
                        }
                    }

                    @Deprecated("Deprecated in API 33")
                    override fun onCharacteristicChanged(
                        gatt: BluetoothGatt,
                        characteristic: BluetoothGattCharacteristic
                    ) {
                        @Suppress("DEPRECATION")
                        val bytes = characteristic.value ?: return
                        handleBleIncomingBytes(gatt, characteristic.uuid, bytes)
                    }

                    override fun onCharacteristicChanged(
                        gatt: BluetoothGatt,
                        characteristic: BluetoothGattCharacteristic,
                        value: ByteArray
                    ) {
                        handleBleIncomingBytes(gatt, characteristic.uuid, value)
                    }

                    @Deprecated("Deprecated in API 33")
                    override fun onCharacteristicRead(
                        gatt: BluetoothGatt,
                        characteristic: BluetoothGattCharacteristic,
                        status: Int
                    ) {
                        if (status == BluetoothGatt.GATT_SUCCESS) {
                            @Suppress("DEPRECATION")
                            val bytes = characteristic.value ?: return
                            if (bytes.isNotEmpty()) {
                                log("RX", formatPayload(bytes), isRx = true)
                            }
                        }
                    }

                    override fun onCharacteristicRead(
                        gatt: BluetoothGatt,
                        characteristic: BluetoothGattCharacteristic,
                        value: ByteArray,
                        status: Int
                    ) {
                        if (status == BluetoothGatt.GATT_SUCCESS && value.isNotEmpty()) {
                            log("RX", formatPayload(value), isRx = true)
                        }
                    }
                },
                BluetoothDevice.TRANSPORT_LE
            )
        } catch (e: SecurityException) {
            log("ERR", "BLUETOOTH_CONNECT PERMISSION REQUIRED")
            onConnectionChanged(LoraConnectionMode.NONE, false, "", "", "BLUETOOTH_CONNECT PERMISSION REQUIRED")
        } catch (e: Throwable) {
            log("ERR", "BLE CONNECT FAILED: ${e.message}")
            onConnectionChanged(LoraConnectionMode.NONE, false, "", "", "BLE CONNECT FAILED")
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleBleIncomingBytes(gatt: BluetoothGatt, uuid: UUID, bytes: ByteArray) {
        if (uuid == MESH_FROMNUM) {
            // Meshtastic signals new packet availability via FromNum; pull FromRadio
            bleFromRadioChar?.let {
                try { gatt.readCharacteristic(it) } catch (_: Throwable) {}
            }
            return
        }
        if (bytes.isNotEmpty()) {
            log("RX", formatPayload(bytes), isRx = true)
        }
    }

    @SuppressLint("MissingPermission")
    private fun enableNotify(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
        try {
            gatt.setCharacteristicNotification(characteristic, true)
            val cccd = characteristic.getDescriptor(CCCD_UUID) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(cccd)
            }
        } catch (_: Throwable) {
        }
    }

    fun connectUsbDevice(deviceName: String) {
        disconnect()
        val mgr = usbManager
        if (mgr == null) {
            log("ERR", "USB HOST SERVICE UNAVAILABLE")
            return
        }
        val dev = mgr.deviceList.values.firstOrNull { it.deviceName == deviceName }
        if (dev == null) {
            log("ERR", "USB DEVICE NOT FOUND: $deviceName")
            return
        }
        pendingUsbDeviceName = dev.productName ?: dev.deviceName

        if (!usbPermissionRegistered) {
            val filter = IntentFilter(ACTION_USB_PERMISSION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(usbPermissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(usbPermissionReceiver, filter)
            }
            usbPermissionRegistered = true
        }

        if (mgr.hasPermission(dev)) {
            openUsbSerialDevice(dev)
        } else {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
            val pi = PendingIntent.getBroadcast(context, 0, Intent(ACTION_USB_PERMISSION), flags)
            onConnectionChanged(
                LoraConnectionMode.USB_SERIAL,
                true,
                pendingUsbDeviceName ?: deviceName,
                deviceName,
                "REQUESTING ANDROID USB-OTG PERMISSION..."
            )
            log("SYS", "REQUESTING USB-OTG PERMISSION FOR $pendingUsbDeviceName")
            mgr.requestPermission(dev, pi)
        }
    }

    private fun openUsbSerialDevice(dev: UsbDevice) {
        val mgr = usbManager ?: return
        val conn = mgr.openDevice(dev)
        if (conn == null) {
            log("ERR", "UNABLE TO OPEN USB-OTG HANDLE")
            onConnectionChanged(LoraConnectionMode.NONE, false, "", "", "FAILED TO OPEN USB DEVICE")
            return
        }

        var chosenIface: UsbInterface? = null
        var epIn: UsbEndpoint? = null
        var epOut: UsbEndpoint? = null

        for (i in 0 until dev.interfaceCount) {
            val iface = dev.getInterface(i)
            var candidateIn: UsbEndpoint? = null
            var candidateOut: UsbEndpoint? = null
            for (e in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(e)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN) candidateIn = ep
                    if (ep.direction == UsbConstants.USB_DIR_OUT) candidateOut = ep
                }
            }
            if (candidateIn != null && candidateOut != null) {
                chosenIface = iface
                epIn = candidateIn
                epOut = candidateOut
                break
            }
        }

        if (chosenIface == null || epIn == null || epOut == null) {
            conn.close()
            log("ERR", "NO BULK SERIAL ENDPOINTS FOUND ON ${dev.productName ?: dev.deviceName}")
            onConnectionChanged(LoraConnectionMode.NONE, false, "", "", "USB DEVICE HAS NO SERIAL ENDPOINTS")
            return
        }

        if (!conn.claimInterface(chosenIface, true)) {
            conn.close()
            log("ERR", "FAILED TO CLAIM USB SERIAL INTERFACE")
            return
        }

        // Standard CDC-ACM / CP210x 115200-8N1 initialization control transfers (safe best-effort)
        configureUsbSerial115200(conn, dev.vendorId)

        usbConnection = conn
        usbInterface = chosenIface
        usbInEndpoint = epIn
        usbOutEndpoint = epOut
        activeMode = LoraConnectionMode.USB_SERIAL

        val label = dev.productName ?: "USB LORA"
        onConnectionChanged(
            LoraConnectionMode.USB_SERIAL,
            false,
            label,
            dev.deviceName,
            "USB-OTG SERIAL ONLINE (115200 8N1): $label"
        )
        log("SYS", "USB-OTG SERIAL LINK OPENED @ 115200 BPS — LISTENING FOR TELEMETRY")

        usbReadJob?.cancel()
        usbReadJob = scope.launch {
            val buf = ByteArray(512)
            while (isActive && activeMode == LoraConnectionMode.USB_SERIAL) {
                val len = conn.bulkTransfer(epIn, buf, buf.size, 350)
                if (len > 0) {
                    val payload = buf.copyOfRange(0, len)
                    log("RX", formatPayload(payload), isRx = true)
                }
            }
        }
    }

    private fun configureUsbSerial115200(conn: UsbDeviceConnection, vendorId: Int) {
        try {
            when (vendorId) {
                0x10C4 -> { // Silicon Labs CP210x
                    conn.controlTransfer(0x41, 0x00, 0x0001, 0, null, 0, 200) // IFC_ENABLE
                    val baud = byteArrayOf(0x00, 0xC2.toByte(), 0x01, 0x00) // 115200 LE
                    conn.controlTransfer(0x41, 0x1E, 0, 0, baud, 4, 200) // SET_BAUDRATE
                }
                else -> { // Generic USB CDC-ACM (ESP32-S3, RAK nRF52, Meshtastic Native USB)
                    val lineCoding = byteArrayOf(
                        0x00, 0xC2.toByte(), 0x01, 0x00, // 115200 bps LE
                        0x00, // 1 stop bit
                        0x00, // No parity
                        0x08  // 8 data bits
                    )
                    conn.controlTransfer(0x21, 0x20, 0, 0, lineCoding, lineCoding.size, 200) // SET_LINE_CODING
                    conn.controlTransfer(0x21, 0x22, 0x03, 0, null, 0, 200) // DTR + RTS ON
                }
            }
        } catch (_: Throwable) {
        }
    }

    @SuppressLint("MissingPermission")
    fun sendPayload(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val bytes = "$clean\r\n".toByteArray(Charsets.UTF_8)

        when (activeMode) {
            LoraConnectionMode.BLE_GATT -> {
                val gatt = activeGatt
                val ch = bleWriteChar
                if (gatt == null || ch == null) {
                    log("ERR", "NO WRITABLE BLE CHARACTERISTIC BOUND")
                    return
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeCharacteristic(ch, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                    } else {
                        @Suppress("DEPRECATION")
                        ch.value = bytes
                        @Suppress("DEPRECATION")
                        gatt.writeCharacteristic(ch)
                    }
                    log("TX", clean, isTx = true)
                } catch (e: Throwable) {
                    log("ERR", "BLE TX FAILED: ${e.message}")
                }
            }
            LoraConnectionMode.USB_SERIAL -> {
                val conn = usbConnection
                val outEp = usbOutEndpoint
                if (conn == null || outEp == null) {
                    log("ERR", "USB SERIAL NOT CONNECTED")
                    return
                }
                scope.launch {
                    val written = conn.bulkTransfer(outEp, bytes, bytes.size, 500)
                    if (written >= 0) {
                        log("TX", clean, isTx = true)
                    } else {
                        log("ERR", "USB TX TIMEOUT")
                    }
                }
            }
            LoraConnectionMode.NONE -> {
                log("ERR", "CONNECT TO A BLE LORA NODE OR USB-OTG DEVICE FIRST")
            }
        }
    }

    fun disconnect() {
        cleanupBle()
        cleanupUsb()
        activeMode = LoraConnectionMode.NONE
        onConnectionChanged(
            LoraConnectionMode.NONE,
            false,
            "",
            "",
            "DISCONNECTED — SELECT A BLE LORA NODE OR USB-OTG DEVICE"
        )
    }

    @SuppressLint("MissingPermission")
    private fun cleanupBle() {
        try {
            activeGatt?.disconnect()
            activeGatt?.close()
        } catch (_: Throwable) {
        }
        activeGatt = null
        bleWriteChar = null
        bleFromRadioChar = null
    }

    private fun cleanupUsb() {
        usbReadJob?.cancel()
        usbReadJob = null
        try {
            usbInterface?.let { usbConnection?.releaseInterface(it) }
            usbConnection?.close()
        } catch (_: Throwable) {
        }
        usbConnection = null
        usbInterface = null
        usbInEndpoint = null
        usbOutEndpoint = null
    }

    fun release() {
        disconnect()
        if (usbPermissionRegistered) {
            try {
                context.unregisterReceiver(usbPermissionReceiver)
            } catch (_: Throwable) {
            }
            usbPermissionRegistered = false
        }
        scope.cancel()
    }

    private fun formatPayload(bytes: ByteArray): String {
        val printableCount = bytes.count { b ->
            val c = b.toInt() and 0xFF
            c in 32..126 || c == 10 || c == 13 || c == 9
        }
        return if (bytes.isNotEmpty() && printableCount >= (bytes.size * 0.75)) {
            String(bytes, Charsets.UTF_8).trim().replace("\r", "")
        } else {
            val hex = bytes.take(48).joinToString(" ") { String.format(Locale.US, "%02X", it) }
            "[HEX ${bytes.size}B] $hex${if (bytes.size > 48) " …" else ""}"
        }
    }

    private fun log(dir: String, text: String, isRx: Boolean = false, isTx: Boolean = false) {
        onLineLogged(
            LoraConsoleLine(
                id = "${System.currentTimeMillis()}-${Random.nextInt(100, 999)}",
                timestamp = timeFmt.format(Date()),
                direction = dir,
                text = text
            ),
            isRx,
            isTx
        )
    }
}
