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
import androidx.compose.runtime.LaunchedEffect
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
import com.trycorder.lcars.model.TerminalState
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.theme.LcarsBlack
import com.trycorder.lcars.ui.theme.LcarsBorderSubtle
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsMutedText
import com.trycorder.lcars.ui.theme.LcarsSpaceWhite
import com.trycorder.lcars.ui.theme.LcarsStatusGreen

@Composable
fun TerminalModuleScreen(
    terminal: TerminalState,
    onExecuteCommand: (String) -> Unit,
    onCancelCommand: () -> Unit,
    onClearTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    var input by remember { mutableStateOf("") }
    val outputScroll = rememberScrollState()

    LaunchedEffect(terminal.lines.size) {
        outputScroll.animateScrollTo(outputScroll.maxValue)
    }

    val quickCommands = listOf(
        "help",
        "uname -a",
        "ip addr",
        "ping -c 3 8.8.8.8",
        "df -h",
        "getprop ro.product.model",
        "dns google.com",
        "portscan 127.0.0.1"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.term_header),
                style = MaterialTheme.typography.labelMedium,
                color = LcarsStatusGreen
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (terminal.isRunning) {
                    LcarsButton(
                        text = "CTRL+C",
                        onClick = onCancelCommand,
                        colorVariant = LcarsColorVariant.MARS,
                        compact = true,
                        testTag = "term_cancel_button"
                    )
                }
                LcarsButton(
                    text = "CLEAR",
                    onClick = onClearTerminal,
                    colorVariant = LcarsColorVariant.GRAY,
                    compact = true,
                    testTag = "term_clear_button"
                )
            }
        }

        // Quick-Command LCARS Ribbon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickCommands.forEach { cmd ->
                LcarsButton(
                    text = cmd,
                    onClick = { onExecuteCommand(cmd) },
                    colorVariant = LcarsColorVariant.BLUEY,
                    compact = true,
                    testTag = "term_quick_${cmd.substringBefore(' ')}"
                )
            }
        }

        // Terminal Console Buffer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 340.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(LcarsBlack)
                .border(1.dp, LcarsStatusGreen.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                .verticalScroll(outputScroll)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            terminal.lines.forEach { line ->
                val color = when {
                    line.isError -> LcarsMars
                    line.isCommand -> LcarsButterscotch
                    else -> LcarsStatusGreen
                }
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = color
                )
            }
        }

        // Working Directory + Command Prompt Input
        LcarsCard(
            title = "PWD: ${terminal.workingDir}",
            accentColor = LcarsStatusGreen
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Enter shell command (e.g. ls -la, ip route, dns)…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (input.isNotBlank()) {
                            onExecuteCommand(input)
                            input = ""
                        }
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LcarsStatusGreen,
                    unfocusedBorderColor = LcarsBorderSubtle,
                    focusedTextColor = LcarsStatusGreen,
                    unfocusedTextColor = LcarsSpaceWhite,
                    cursorColor = LcarsButterscotch,
                    focusedPlaceholderColor = LcarsMutedText,
                    unfocusedPlaceholderColor = LcarsMutedText
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("term_command_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            LcarsButton(
                text = if (terminal.isRunning) "EXECUTING..." else "EXECUTE COMMAND",
                onClick = {
                    if (input.isNotBlank()) {
                        onExecuteCommand(input)
                        input = ""
                    }
                },
                enabled = !terminal.isRunning,
                colorVariant = LcarsColorVariant.GOLD,
                compact = true,
                modifier = Modifier.fillMaxWidth(),
                testTag = "term_execute_button"
            )
        }

        Text(
            text = stringResource(R.string.term_sandbox_note),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = LcarsMutedText
        )
    }
}
