package com.trycorder.lcars.rf

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Build
import com.trycorder.lcars.model.BluetoothDeviceEntry
import com.trycorder.lcars.model.UsbLoraDevice
import java.util.Locale

/**
 * Real Android Bluetooth Classic + BLE Discovery & External LoRa Hardware Detector.
 * Detects nearby BLE advertisements, Classic Bluetooth devices, Meshtastic/LoRa BLE bridges
 * (UUID 6ba1b218-15a8-461f-9fa8-5dcae273eafd & Nordic UART), and USB-OTG LoRa serial chips.
 */
class RfScannerRepository(
    private val context: Context,
    private val onDevicesUpdated: (List<BluetoothDeviceEntry>) -> Unit,
    private val onUsbLoraUpdated: (List<UsbLoraDevice>) -> Unit,
    private val onStatusChanged: (scanning: Boolean, adapterEnabled: Boolean, message: String) -> Unit
) {
    companion object {
        // Meshtastic LoRa BLE service UUID & Nordic UART Service UUID used by LoRa bridges
        private const val MESHTASTIC_UUID = "6ba1b218-15a8-461f-9fa8-5dcae273eafd"
        private const val NORDIC_UART_UUID = "6e400001-b5a3-f393-e0a9-e50e24dcca9e"

        private val LORA_KEYWORDS = listOf(
            "meshtastic", "lora", "t-beam", "tbeam", "heltec", "rak", "t-echo", "wisblock", "mesh"
        )

        // Common USB-to-Serial vendor IDs used by LoRa transceivers (CP210x, CH340, FTDI, ESP32, RAK)
        private val LORA_USB_VENDORS = mapOf(
            0x10C4 to "Silicon Labs CP210x (Heltec/T-Beam)",
            0x1A86 to "WCH CH340/CH9102 (LoRa Serial)",
            0x0403 to "FTDI USB-UART Bridge",
            0x303A to "Espressif ESP32-S3 LoRa Native USB",
            0x239A to "Adafruit/RAK nRF52 LoRa Node",
            0x1915 to "Nordic Semi nRF52 LoRa/BLE"
        )
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val discoveredMap = LinkedHashMap<String, BluetoothDeviceEntry>()
    private var isScanning = false
    private var classicReceiverRegistered = false

    private val bleScanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val record = result.scanRecord
            val name = record?.deviceName
                ?.takeIf { it.isNotBlank() }
                ?: try { device.name } catch (_: SecurityException) { null }
                ?: "UNNAMED BLE"
            val uuids = record?.serviceUuids?.map { it.uuid.toString().lowercase(Locale.US) }.orEmpty()
            val isLora = isLoraSignature(name, uuids)

            upsertDevice(
                BluetoothDeviceEntry(
                    address = address,
                    name = name,
                    rssi = result.rssi,
                    type = "BLE",
                    serviceUuids = uuids,
                    isLoraCandidate = isLora,
                    lastSeenMs = System.currentTimeMillis()
                )
            )
        }

        override fun onScanFailed(errorCode: Int) {
            onStatusChanged(false, bluetoothAdapter?.isEnabled == true, "BLE SCAN ERROR CODE: $errorCode")
        }
    }

    private val classicReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != BluetoothDevice.ACTION_FOUND) return
            val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }
            val addr = device?.address ?: return
            val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, (-70).toShort()).toInt()
            val name = try { device.name } catch (_: SecurityException) { null } ?: "CLASSIC BT DEVICE"
            upsertDevice(
                BluetoothDeviceEntry(
                    address = addr,
                    name = name,
                    rssi = rssi,
                    type = "CLASSIC",
                    isLoraCandidate = isLoraSignature(name, emptyList()),
                    lastSeenMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun scanUsbLoraHardware() {
        val list = mutableListOf<UsbLoraDevice>()
        try {
            usbManager?.deviceList?.values?.forEach { dev ->
                val chipset = LORA_USB_VENDORS[dev.vendorId] ?: "USB Serial/Host Device"
                list.add(
                    UsbLoraDevice(
                        deviceName = dev.deviceName,
                        productName = dev.productName ?: "USB Peripheral",
                        vendorIdHex = String.format(Locale.US, "0x%04X", dev.vendorId),
                        productIdHex = String.format(Locale.US, "0x%04X", dev.productId),
                        chipset = chipset
                    )
                )
            }
        } catch (_: Throwable) {
        }
        onUsbLoraUpdated(list)
    }

    @SuppressLint("MissingPermission")
    fun startBluetoothAndLoraScan() {
        scanUsbLoraHardware()
        val adapter = bluetoothAdapter
        if (adapter == null) {
            onStatusChanged(false, false, "NO BLUETOOTH HARDWARE ON THIS DEVICE")
            return
        }
        if (!adapter.isEnabled) {
            onStatusChanged(false, false, "BLUETOOTH ADAPTER DISABLED — ENABLE BT IN ANDROID SETTINGS")
            return
        }

        // Load bonded/paired devices immediately
        try {
            adapter.bondedDevices?.forEach { bonded ->
                val name = bonded.name ?: "PAIRED DEVICE"
                upsertDevice(
                    BluetoothDeviceEntry(
                        address = bonded.address,
                        name = name,
                        rssi = -50,
                        type = "BONDED",
                        isLoraCandidate = isLoraSignature(name, emptyList()),
                        lastSeenMs = System.currentTimeMillis()
                    )
                )
            }
        } catch (_: SecurityException) {
        }

        // Start BLE Scan
        try {
            val scanner = adapter.bluetoothLeScanner
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner?.startScan(null, settings, bleScanCallback)
        } catch (e: SecurityException) {
            onStatusChanged(false, true, "BLUETOOTH PERMISSION REQUIRED")
            return
        } catch (_: Throwable) {
        }

        // Start Classic Bluetooth Discovery
        try {
            if (!classicReceiverRegistered) {
                val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(classicReceiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    context.registerReceiver(classicReceiver, filter)
                }
                classicReceiverRegistered = true
            }
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            adapter.startDiscovery()
        } catch (_: Throwable) {
        }

        isScanning = true
        onStatusChanged(true, true, "SCANNING BLE + CLASSIC BT + MESHTASTIC/LORA BRIDGES")
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        isScanning = false
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(bleScanCallback)
        } catch (_: Throwable) {
        }
        try {
            if (bluetoothAdapter?.isDiscovering == true) {
                bluetoothAdapter?.cancelDiscovery()
            }
        } catch (_: Throwable) {
        }
        if (classicReceiverRegistered) {
            try {
                context.unregisterReceiver(classicReceiver)
            } catch (_: Throwable) {
            }
            classicReceiverRegistered = false
        }
        onStatusChanged(false, bluetoothAdapter?.isEnabled == true, "RF SCAN STANDBY")
    }

    fun clearResults() {
        synchronized(discoveredMap) {
            discoveredMap.clear()
        }
        onDevicesUpdated(emptyList())
    }

    private fun upsertDevice(entry: BluetoothDeviceEntry) {
        val sorted = synchronized(discoveredMap) {
            val existing = discoveredMap[entry.address]
            val merged = if (existing != null) {
                entry.copy(
                    name = if (entry.name.startsWith("UNNAMED") && !existing.name.startsWith("UNNAMED")) existing.name else entry.name,
                    serviceUuids = (existing.serviceUuids + entry.serviceUuids).distinct(),
                    isLoraCandidate = existing.isLoraCandidate || entry.isLoraCandidate
                )
            } else {
                entry
            }
            discoveredMap[entry.address] = merged
            discoveredMap.values.sortedByDescending { it.rssi }
        }
        onDevicesUpdated(sorted)
    }

    private fun isLoraSignature(name: String, uuids: List<String>): Boolean {
        if (uuids.any { it.contains(MESHTASTIC_UUID) || it.contains(NORDIC_UART_UUID) }) return true
        val lower = name.lowercase(Locale.US)
        return LORA_KEYWORDS.any { lower.contains(it) }
    }
}
