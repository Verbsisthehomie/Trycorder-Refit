package com.trycorder.lcars.ui.screens.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.LoraConnectionMode
import com.trycorder.lcars.model.LoraConsoleState
import com.trycorder.lcars.model.RfScanState
import com.trycorder.lcars.ui.components.BlinkingIndicatorDot
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsDividerBar
import com.trycorder.lcars.ui.components.LcarsSegmentedMeter
import com.trycorder.lcars.ui.components.LcarsStatusChip
import com.trycorder.lcars.ui.theme.LcarsBlack
import com.trycorder.lcars.ui.theme.LcarsBorderSubtle
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsGold
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsMutedText
import com.trycorder.lcars.ui.theme.LcarsPanelBg
import com.trycorder.lcars.ui.theme.LcarsSpaceWhite
import com.trycorder.lcars.ui.theme.LcarsStatusGreen
import com.trycorder.lcars.ui.theme.LcarsViolet

@Composable
fun RfScanModuleScreen(
    rfState: RfScanState,
    loraConsole: LoraConsoleState,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onRefreshUsbLora: () -> Unit,
    onSelectLoraBand: (String) -> Unit,
    onClearDevices: () -> Unit,
    onConnectBleNode: (address: String, name: String) -> Unit,
    onConnectUsbDevice: (deviceName: String) -> Unit,
    onDisconnectConsole: () -> Unit,
    onSendLoraPayload: (String) -> Unit,
    onClearLoraConsole: () -> Unit,
    modifier: Modifier = Modifier
) {
    var txInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.rf_header),
                style = MaterialTheme.typography.labelMedium,
                color = LcarsViolet
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                BlinkingIndicatorDot(color = LcarsStatusGreen, active = rfState.isBtScanning, fast = true)
                Spacer(modifier = Modifier.width(6.dp))
                LcarsStatusChip(
                    label = if (rfState.isBtScanning) "SCANNING" else "STANDBY",
                    color = if (rfState.isBtScanning) LcarsStatusGreen else LcarsMutedText
                )
            }
        }

        // Control Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LcarsButton(
                text = if (rfState.isBtScanning) "STOP RF SCAN" else "START BT + LORA SCAN",
                onClick = if (rfState.isBtScanning) onStopScan else onStartScan,
                colorVariant = if (rfState.isBtScanning) LcarsColorVariant.MARS else LcarsColorVariant.BLUEY,
                modifier = Modifier.weight(2f),
                testTag = "rf_scan_toggle_button"
            )
            LcarsButton(
                text = "CLEAR",
                onClick = onClearDevices,
                colorVariant = LcarsColorVariant.GRAY,
                modifier = Modifier.weight(1f),
                testTag = "rf_clear_button"
            )
        }

        Text(
            text = rfState.btStatusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = LcarsCyan
        )

        // LIVE MESHTASTIC / BLE UART & USB-OTG SERIAL CONSOLE
        val isLinked = loraConsole.mode != LoraConnectionMode.NONE
        LcarsCard(
            title = "LIVE MESHTASTIC / USB-OTG SERIAL CONSOLE",
            accentColor = if (isLinked) LcarsStatusGreen else LcarsGold,
            trailingBadge = {
                LcarsStatusChip(
                    label = if (loraConsole.isConnecting) "LINKING..." else loraConsole.mode.label,
                    color = if (isLinked) LcarsStatusGreen else LcarsMutedText
                )
            }
        ) {
            Text(
                text = "${loraConsole.statusText}  |  RX:${loraConsole.rxPackets} TX:${loraConsole.txPackets}",
                style = MaterialTheme.typography.bodySmall,
                color = if (isLinked) LcarsCyan else LcarsMutedText
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 100.dp, max = 170.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(LcarsBlack)
                    .border(1.dp, LcarsBorderSubtle, RoundedCornerShape(8.dp))
                    .padding(8.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (loraConsole.lines.isEmpty()) {
                    Text(
                        text = "Tap CONNECT on any detected BLE LoRa/Meshtastic bridge or USB-OTG transceiver below to open a live telemetry console.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = LcarsMutedText
                    )
                } else {
                    loraConsole.lines.forEach { line ->
                        val col = when (line.direction) {
                            "RX" -> LcarsCyan
                            "TX" -> LcarsButterscotch
                            "ERR" -> LcarsMars
                            else -> LcarsGold
                        }
                        Text(
                            text = "[${line.timestamp}] ${line.direction}> ${line.text}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = col
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick AT / Telemetry Probes
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("AT", "AT+VER?", "INFO", "PING").forEach { preset ->
                    LcarsButton(
                        text = preset,
                        onClick = { onSendLoraPayload(preset) },
                        enabled = isLinked,
                        colorVariant = LcarsColorVariant.VIOLET,
                        compact = true,
                        testTag = "lora_quick_${preset.lowercase().replace("+", "_").replace("?", "")}"
                    )
                }
                if (isLinked) {
                    LcarsButton(
                        text = "DISCONNECT",
                        onClick = onDisconnectConsole,
                        colorVariant = LcarsColorVariant.MARS,
                        compact = true,
                        testTag = "lora_disconnect_button"
                    )
                }
                LcarsButton(
                    text = "CLR LOG",
                    onClick = onClearLoraConsole,
                    colorVariant = LcarsColorVariant.GRAY,
                    compact = true,
                    testTag = "lora_clear_console_button"
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = txInput,
                    onValueChange = { txInput = it },
                    placeholder = { Text("Send serial / LoRa message or AT command…") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LcarsCyan,
                        unfocusedBorderColor = LcarsBorderSubtle,
                        focusedTextColor = LcarsButterscotch,
                        unfocusedTextColor = LcarsSpaceWhite,
                        cursorColor = LcarsButterscotch
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (txInput.isNotBlank()) {
                                onSendLoraPayload(txInput)
                                txInput = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lora_console_input")
                )
                LcarsButton(
                    text = "SEND",
                    onClick = {
                        if (txInput.isNotBlank()) {
                            onSendLoraPayload(txInput)
                            txInput = ""
                        }
                    },
                    enabled = isLinked && txInput.isNotBlank(),
                    colorVariant = LcarsColorVariant.BLUEY,
                    compact = true,
                    testTag = "lora_console_send_button"
                )
            }
        }

        // LoRa Scanner (BLE Meshtastic / LoRa Nodes + USB-OTG Transceivers)
        LcarsCard(
            title = "LORA TRANSCEIVER & MESH SCANNER (${rfState.loraBandRegion})",
            accentColor = LcarsGold,
            trailingBadge = {
                LcarsButton(
                    text = "CHECK USB",
                    onClick = onRefreshUsbLora,
                    colorVariant = LcarsColorVariant.GOLD,
                    compact = true,
                    testTag = "rf_check_usb_button"
                )
            }
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("US 915 MHz", "EU 868 MHz", "433 MHz").forEach { band ->
                    LcarsButton(
                        text = band,
                        onClick = { onSelectLoraBand(band) },
                        colorVariant = LcarsColorVariant.VIOLET,
                        compact = true,
                        selected = rfState.loraBandRegion == band,
                        modifier = Modifier.weight(1f),
                        testTag = "rf_lora_band_${band.take(2).lowercase()}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "USB-OTG LORA HARDWARE (${rfState.usbLoraDevices.size})",
                style = MaterialTheme.typography.labelSmall,
                color = LcarsButterscotch
            )
            if (rfState.usbLoraDevices.isEmpty()) {
                Text(
                    text = "No USB-OTG LoRa transceiver attached (supports CP210x, CH340, FTDI, ESP32-S3, RAK).",
                    style = MaterialTheme.typography.bodySmall,
                    color = LcarsMutedText
                )
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rfState.usbLoraDevices.forEach { usb ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LcarsPanelBg)
                                .border(1.dp, LcarsGold.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${usb.productName} (${usb.vendorIdHex}:${usb.productIdHex})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LcarsGold
                                )
                                Text(
                                    text = "${usb.chipset} • ${usb.deviceName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LcarsSpaceWhite
                                )
                            }
                            LcarsButton(
                                text = "CONNECT",
                                onClick = { onConnectUsbDevice(usb.deviceName) },
                                colorVariant = LcarsColorVariant.GOLD,
                                compact = true,
                                testTag = "usb_connect_${usb.vendorIdHex}"
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "BLE LORA / MESHTASTIC BRIDGES (${rfState.loraBleNodes.size})",
                style = MaterialTheme.typography.labelSmall,
                color = LcarsCyan
            )
            if (rfState.loraBleNodes.isEmpty()) {
                Text(
                    text = "No Meshtastic / LoRa BLE nodes detected yet. Phones require a BLE or USB LoRa bridge for Sub-GHz scanning.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LcarsMutedText
                )
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rfState.loraBleNodes.forEach { node ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LcarsPanelBg)
                                .border(1.dp, LcarsStatusGreen.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = node.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LcarsStatusGreen
                                )
                                Text(
                                    text = "${node.address} • ${node.rssi} dBm",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LcarsMutedText
                                )
                            }
                            LcarsButton(
                                text = "CONNECT",
                                onClick = { onConnectBleNode(node.address, node.name) },
                                colorVariant = LcarsColorVariant.BLUEY,
                                compact = true,
                                testTag = "ble_lora_connect_${node.address}"
                            )
                        }
                    }
                }
            }
        }

        LcarsDividerBar(primaryColor = LcarsViolet, secondaryColor = LcarsCyan)

        // All Discovered Bluetooth Classic + BLE Devices
        LcarsCard(
            title = "BLUETOOTH DISCOVERY (${rfState.bluetoothDevices.size})",
            accentColor = LcarsCyan
        ) {
            if (rfState.bluetoothDevices.isEmpty()) {
                Text(
                    text = "No Bluetooth devices discovered yet. Tap START BT + LORA SCAN and grant Bluetooth permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LcarsMutedText
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rfState.bluetoothDevices.take(40).forEach { dev ->
                        val signalFrac = ((dev.rssi + 100f) / 65f).coerceIn(0.05f, 1f)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LcarsPanelBg)
                                .border(
                                    width = 1.dp,
                                    color = if (dev.isLoraCandidate) LcarsGold else LcarsBorderSubtle,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = dev.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (dev.isLoraCandidate) LcarsGold else LcarsButterscotch,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LcarsStatusChip(
                                        label = "${dev.type} • ${dev.rssi} dBm",
                                        color = if (dev.rssi > -65) LcarsStatusGreen else LcarsCyan
                                    )
                                    if (dev.type == "BLE") {
                                        LcarsButton(
                                            text = "GATT",
                                            onClick = { onConnectBleNode(dev.address, dev.name) },
                                            colorVariant = LcarsColorVariant.VIOLET,
                                            compact = true,
                                            testTag = "ble_gatt_${dev.address}"
                                        )
                                    }
                                }
                            }
                            Text(
                                text = dev.address,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = LcarsMutedText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            LcarsSegmentedMeter(
                                fraction = signalFrac,
                                activeColor = LcarsCyan,
                                peakColor = LcarsStatusGreen,
                                segments = 14,
                                height = 6.dp
                            )
                        }
                    }
                }
            }
        }
    }
}
