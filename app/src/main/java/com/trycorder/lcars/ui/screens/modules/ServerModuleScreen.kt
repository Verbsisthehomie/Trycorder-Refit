package com.trycorder.lcars.ui.screens.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trycorder.lcars.R
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.ServerNode
import com.trycorder.lcars.model.ServerStatus
import com.trycorder.lcars.ui.components.BlinkingIndicatorDot
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsDividerBar
import com.trycorder.lcars.ui.components.LcarsSegmentedMeter
import com.trycorder.lcars.ui.theme.LcarsBorderSubtle
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsGold
import com.trycorder.lcars.ui.theme.LcarsGray
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsMutedText
import com.trycorder.lcars.ui.theme.LcarsPanelBg
import com.trycorder.lcars.ui.theme.LcarsPanelElevated
import com.trycorder.lcars.ui.theme.LcarsSpaceWhite
import com.trycorder.lcars.ui.theme.LcarsStatusGreen
import com.trycorder.lcars.ui.theme.LcarsViolet

@Composable
fun ServerModuleScreen(
    servers: List<ServerNode>,
    selectedServerId: String?,
    onSelectServer: (String) -> Unit,
    onAddServer: (name: String, host: String, port: Int, username: String) -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: (String) -> Unit,
    onServerAction: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddForm by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }
    var hostInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf("22") }
    var userInput by remember { mutableStateOf("") }

    val selectedServer = servers.find { it.id == selectedServerId }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.server_title),
                style = MaterialTheme.typography.titleLarge,
                color = LcarsButterscotch
            )
            Text(
                text = stringResource(R.string.server_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = LcarsCyan
            )
        }

        // Available Servers Card
        LcarsCard(
            title = stringResource(R.string.server_available),
            accentColor = LcarsCyan,
            trailingBadge = {
                LcarsButton(
                    text = stringResource(if (showAddForm) R.string.server_btn_cancel else R.string.server_btn_add),
                    onClick = { showAddForm = !showAddForm },
                    colorVariant = if (showAddForm) LcarsColorVariant.MARS else LcarsColorVariant.BLUEY,
                    compact = true,
                    testTag = "server_toggle_add_button"
                )
            }
        ) {
            if (showAddForm) {
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LcarsCyan,
                    unfocusedBorderColor = LcarsBorderSubtle,
                    focusedTextColor = LcarsButterscotch,
                    unfocusedTextColor = LcarsSpaceWhite,
                    cursorColor = LcarsButterscotch,
                    focusedPlaceholderColor = LcarsMutedText,
                    unfocusedPlaceholderColor = LcarsMutedText
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        placeholder = { Text(stringResource(R.string.server_placeholder_name)) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("server_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            placeholder = { Text(stringResource(R.string.server_placeholder_host)) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(2f)
                                .testTag("server_host_input")
                        )
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it.filter { ch -> ch.isDigit() } },
                            placeholder = { Text(stringResource(R.string.server_placeholder_port)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("server_port_input")
                        )
                    }
                    OutlinedTextField(
                        value = userInput,
                        onValueChange = { userInput = it },
                        placeholder = { Text(stringResource(R.string.server_placeholder_user)) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("server_username_input")
                    )
                    LcarsButton(
                        text = stringResource(R.string.server_btn_confirm),
                        onClick = {
                            onAddServer(
                                nameInput,
                                hostInput,
                                portInput.toIntOrNull() ?: 22,
                                userInput
                            )
                            nameInput = ""
                            hostInput = ""
                            portInput = "22"
                            userInput = ""
                            showAddForm = false
                        },
                        colorVariant = LcarsColorVariant.GOLD,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "server_confirm_add_button"
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                servers.forEach { node ->
                    val isSelected = node.id == selectedServerId
                    val statusColor = when (node.status) {
                        ServerStatus.CONNECTED -> LcarsStatusGreen
                        ServerStatus.CONNECTING -> LcarsGold
                        ServerStatus.ERROR -> LcarsMars
                        ServerStatus.DISCONNECTED -> LcarsGray
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) LcarsPanelElevated else LcarsPanelBg)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) LcarsGold else LcarsBorderSubtle,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .testTag("server_item_${node.id}")
                            .clickable { onSelectServer(node.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BlinkingIndicatorDot(
                                color = statusColor,
                                active = node.status == ServerStatus.CONNECTING,
                                fast = true
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = node.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                    color = LcarsButterscotch
                                )
                                Text(
                                    text = "${node.username}@${node.host}:${node.port}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LcarsCyan
                                )
                            }
                        }
                        Text(
                            text = node.status.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                    }
                }
            }
        }

        // Selected Server Details Card
        if (selectedServer != null) {
            LcarsCard(
                title = selectedServer.name,
                accentColor = LcarsButterscotch,
                trailingBadge = {
                    when (selectedServer.status) {
                        ServerStatus.CONNECTED -> LcarsButton(
                            text = stringResource(R.string.server_btn_disconnect),
                            onClick = { onDisconnect(selectedServer.id) },
                            colorVariant = LcarsColorVariant.MARS,
                            compact = true,
                            testTag = "server_disconnect_button"
                        )
                        ServerStatus.CONNECTING -> LcarsButton(
                            text = stringResource(R.string.server_btn_connecting),
                            onClick = {},
                            enabled = false,
                            colorVariant = LcarsColorVariant.GOLD,
                            compact = true,
                            testTag = "server_connecting_button"
                        )
                        else -> LcarsButton(
                            text = stringResource(R.string.server_btn_connect),
                            onClick = { onConnect(selectedServer.id) },
                            colorVariant = LcarsColorVariant.BLUEY,
                            compact = true,
                            testTag = "server_connect_button"
                        )
                    }
                }
            ) {
                if (selectedServer.status == ServerStatus.CONNECTED) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ServerMetricRow(
                            label = stringResource(R.string.server_cpu),
                            percent = selectedServer.cpu,
                            color = LcarsButterscotch
                        )
                        ServerMetricRow(
                            label = stringResource(R.string.server_memory),
                            percent = selectedServer.memory,
                            color = LcarsCyan
                        )
                        ServerMetricRow(
                            label = stringResource(R.string.server_disk),
                            percent = selectedServer.disk,
                            color = LcarsViolet
                        )

                        LcarsDividerBar(primaryColor = LcarsButterscotch, secondaryColor = LcarsCyan)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.server_uptime),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LcarsMutedText
                                )
                                Text(
                                    text = selectedServer.uptime ?: "--",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LcarsButterscotch
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = stringResource(R.string.server_last_connection),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LcarsMutedText
                                )
                                Text(
                                    text = selectedServer.lastConnected ?: "--",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LcarsCyan
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.server_controls),
                            style = MaterialTheme.typography.labelSmall,
                            color = LcarsMutedText
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LcarsButton(
                                text = stringResource(R.string.server_btn_restart),
                                onClick = { onServerAction(selectedServer.id, "RESTART") },
                                colorVariant = LcarsColorVariant.BLUEY,
                                compact = true,
                                modifier = Modifier.weight(1f),
                                testTag = "server_restart_button"
                            )
                            LcarsButton(
                                text = stringResource(R.string.server_btn_reboot),
                                onClick = { onServerAction(selectedServer.id, "REBOOT") },
                                colorVariant = LcarsColorVariant.GOLD,
                                compact = true,
                                modifier = Modifier.weight(1f),
                                testTag = "server_reboot_button"
                            )
                            LcarsButton(
                                text = stringResource(R.string.server_btn_shutdown),
                                onClick = { onServerAction(selectedServer.id, "SHUTDOWN") },
                                colorVariant = LcarsColorVariant.MARS,
                                compact = true,
                                modifier = Modifier.weight(1f),
                                testTag = "server_shutdown_button"
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(
                            if (selectedServer.status == ServerStatus.CONNECTING) {
                                R.string.server_establishing
                            } else {
                                R.string.server_awaiting
                            }
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = LcarsCyan,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(vertical = 18.dp)
                    )
                }
            }
        } else {
            LcarsCard(accentColor = LcarsGray) {
                Text(
                    text = stringResource(R.string.server_select_prompt),
                    style = MaterialTheme.typography.labelMedium,
                    color = LcarsMutedText,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = 18.dp)
                )
            }
        }
    }
}

@Composable
private fun ServerMetricRow(
    label: String,
    percent: Int,
    color: androidx.compose.ui.graphics.Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = LcarsMutedText
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelMedium,
                color = color
            )
        }
        LcarsSegmentedMeter(
            fraction = percent / 100f,
            activeColor = color,
            peakColor = LcarsMars,
            segments = 16,
            height = 8.dp
        )
    }
}
