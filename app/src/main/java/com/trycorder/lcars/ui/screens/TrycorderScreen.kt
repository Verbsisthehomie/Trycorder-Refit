package com.trycorder.lcars.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.trycorder.lcars.R
import com.trycorder.lcars.model.AlertLevel
import com.trycorder.lcars.model.LcarsColorVariant
import com.trycorder.lcars.model.ModuleCategory
import com.trycorder.lcars.model.TrycorderModule
import com.trycorder.lcars.model.TrycorderUiState
import com.trycorder.lcars.ui.components.BlinkingIndicatorDot
import com.trycorder.lcars.ui.components.BlinkingText
import com.trycorder.lcars.ui.components.LcarsButton
import com.trycorder.lcars.ui.components.LcarsCard
import com.trycorder.lcars.ui.components.LcarsDividerBar
import com.trycorder.lcars.ui.components.LcarsElbowPosition
import com.trycorder.lcars.ui.components.LcarsRailButton
import com.trycorder.lcars.ui.components.LcarsStatusChip
import com.trycorder.lcars.ui.components.LcarsSweptElbow
import com.trycorder.lcars.ui.screens.modules.AudioModuleScreen
import com.trycorder.lcars.ui.screens.modules.CommModuleScreen
import com.trycorder.lcars.ui.screens.modules.FireModuleScreen
import com.trycorder.lcars.ui.screens.modules.FreqGenModuleScreen
import com.trycorder.lcars.ui.screens.modules.LogsModuleScreen
import com.trycorder.lcars.ui.screens.modules.MapsModuleScreen
import com.trycorder.lcars.ui.screens.modules.MotorModuleScreen
import com.trycorder.lcars.ui.screens.modules.NetMonModuleScreen
import com.trycorder.lcars.ui.screens.modules.RfScanModuleScreen
import com.trycorder.lcars.ui.screens.modules.SensorModuleScreen
import com.trycorder.lcars.ui.screens.modules.ServerModuleScreen
import com.trycorder.lcars.ui.screens.modules.ShieldModuleScreen
import com.trycorder.lcars.ui.screens.modules.SpectrumModuleScreen
import com.trycorder.lcars.ui.screens.modules.TerminalModuleScreen
import com.trycorder.lcars.ui.screens.modules.TractorModuleScreen
import com.trycorder.lcars.ui.screens.modules.TransporterModuleScreen
import com.trycorder.lcars.ui.screens.modules.ViewerModuleScreen
import com.trycorder.lcars.ui.screens.modules.WardriveModuleScreen
import com.trycorder.lcars.ui.theme.LcarsBlack
import com.trycorder.lcars.ui.theme.LcarsButterscotch
import com.trycorder.lcars.ui.theme.LcarsCyan
import com.trycorder.lcars.ui.theme.LcarsGold
import com.trycorder.lcars.ui.theme.LcarsMars
import com.trycorder.lcars.ui.theme.LcarsMutedText
import com.trycorder.lcars.ui.theme.LcarsPanelBg
import com.trycorder.lcars.ui.theme.LcarsSpaceWhite
import com.trycorder.lcars.ui.theme.LcarsStatusGreen
import com.trycorder.lcars.ui.theme.LcarsViolet
import com.trycorder.lcars.ui.theme.LcarsVoid
import com.trycorder.lcars.viewmodel.TrycorderViewModel

@Composable
fun TrycorderScreen(
    state: TrycorderUiState,
    viewModel: TrycorderViewModel,
    hasLocationPermission: Boolean,
    onVoiceTrigger: () -> Unit,
    onPickAudioFiles: () -> Unit,
    onRequestBluetoothScan: () -> Unit,
    onConnectBleLora: (address: String, name: String) -> Unit,
    onRequestWardriveToggle: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onExportWigleCsv: () -> Unit,
    onToggleSpectrumAnalyzer: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = state.currentModule != TrycorderModule.SENSORS) {
        viewModel.selectModule(TrycorderModule.SENSORS)
    }

    val frameAccent by animateColorAsState(
        targetValue = when (state.alertLevel) {
            AlertLevel.NORMAL -> LcarsButterscotch
            AlertLevel.YELLOW -> LcarsGold
            AlertLevel.RED -> LcarsMars
        },
        animationSpec = tween(250),
        label = "frame_accent"
    )
    val secondaryAccent by animateColorAsState(
        targetValue = when (state.alertLevel) {
            AlertLevel.NORMAL -> LcarsCyan
            AlertLevel.YELLOW -> LcarsButterscotch
            AlertLevel.RED -> LcarsMars
        },
        animationSpec = tween(250),
        label = "secondary_accent"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(LcarsVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val isExpanded = maxWidth >= 600.dp
        val railWidth = if (isExpanded) 136.dp else 94.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            // =====================================================================
            // MODERN LCARS TOP SWEPT ELBOW & COMMAND HEADER
            // =====================================================================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            ) {
                LcarsSweptElbow(
                    color = frameAccent,
                    position = LcarsElbowPosition.TOP_LEFT,
                    pillarWidth = railWidth,
                    barHeight = 22.dp,
                    modifier = Modifier.fillMaxSize()
                )

                Text(
                    text = "LCARS 47",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = LcarsBlack,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .width(railWidth)
                        .padding(start = 10.dp, bottom = 6.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .padding(start = railWidth + 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${stringResource(R.string.header_title)} // 2401",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        color = LcarsBlack,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "SD ${state.stardate}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = LcarsBlack
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .fillMaxWidth()
                        .padding(start = railWidth + 10.dp, top = 26.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LcarsButton(
                        text = stringResource(if (state.soundEnabled) R.string.btn_sound else R.string.btn_sound_muted),
                        onClick = { viewModel.toggleSound() },
                        colorVariant = if (state.soundEnabled) LcarsColorVariant.BLUEY else LcarsColorVariant.GRAY,
                        compact = true,
                        modifier = Modifier.weight(1f),
                        testTag = "top_sound_button"
                    )
                    LcarsButton(
                        text = stringResource(if (state.isScanning) R.string.btn_stop else R.string.btn_start),
                        onClick = {
                            if (state.isScanning) viewModel.stopScan() else viewModel.startScan()
                        },
                        colorVariant = if (state.isScanning) LcarsColorVariant.MARS else LcarsColorVariant.GOLD,
                        compact = true,
                        modifier = Modifier.weight(1f),
                        testTag = "top_scan_toggle_button"
                    )
                    LcarsButton(
                        text = stringResource(R.string.btn_setup),
                        onClick = { viewModel.toggleSetupDialog(true) },
                        colorVariant = LcarsColorVariant.VIOLET,
                        compact = true,
                        modifier = Modifier.weight(1f),
                        testTag = "top_setup_button"
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            AnimatedVisibility(visible = state.statusBanner != null) {
                state.statusBanner?.let { banner ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp)
                            .clip(CircleShape)
                            .background(secondaryAccent.copy(alpha = 0.2f))
                            .border(1.dp, secondaryAccent, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BlinkingIndicatorDot(color = secondaryAccent, active = true, fast = true, size = 8.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.labelSmall,
                            color = LcarsSpaceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // =====================================================================
            // LCARS RAIL CATEGORY FILTER STRIP (ALL / ★ FAV / RF/NET / SONIC / TAC)
            // =====================================================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 5.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ModuleCategory.entries.forEach { cat ->
                    val isSelected = state.selectedCategory == cat
                    val pillColor = when (cat) {
                        ModuleCategory.ALL -> LcarsButterscotch
                        ModuleCategory.FAV -> LcarsGold
                        ModuleCategory.RF_NET -> LcarsCyan
                        ModuleCategory.AUDIO -> LcarsViolet
                        ModuleCategory.TACTICAL -> LcarsMars
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isSelected) pillColor else LcarsPanelBg)
                            .border(1.dp, pillColor.copy(alpha = 0.8f), CircleShape)
                            .clickable { viewModel.selectModuleCategory(cat) }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                            .testTag("category_tab_${cat.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (isSelected) LcarsBlack else pillColor
                        )
                    }
                }
            }

            // =====================================================================
            // MIDDLE SECTION: LEFT LCARS RAIL + MAIN TACTICAL VIEWPORT
            // =====================================================================
            val visibleModules = when (state.selectedCategory) {
                ModuleCategory.ALL -> TrycorderModule.entries
                ModuleCategory.FAV -> TrycorderModule.entries.filter { it.id in state.favoriteModuleIds }
                    .ifEmpty { listOf(TrycorderModule.SENSORS) }
                else -> TrycorderModule.entries.filter { it.category == state.selectedCategory }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(railWidth)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    visibleModules.forEachIndexed { idx, module ->
                        val isFav = module.id in state.favoriteModuleIds
                        LcarsRailButton(
                            indexLabel = if (isFav) "★${String.format("%02d", idx + 1)}" else String.format("%02d", idx + 1),
                            label = module.label,
                            colorVariant = module.colorVariant,
                            selected = state.currentModule == module,
                            onClick = { viewModel.selectModule(module) },
                            testTag = "nav_module_${module.id}"
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(LcarsPanelBg, LcarsVoid)
                            )
                        )
                        .border(1.dp, secondaryAccent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.active_module_prefix,
                                state.currentModule.label
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            color = frameAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val isPinned = state.currentModule.id in state.favoriteModuleIds
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isPinned) LcarsGold.copy(alpha = 0.25f) else LcarsPanelBg)
                                    .border(1.dp, if (isPinned) LcarsGold else LcarsMutedText, CircleShape)
                                    .clickable { viewModel.toggleFavoriteModule(state.currentModule) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("favorite_pin_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isPinned) "★ FAV" else "☆ PIN",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = if (isPinned) LcarsGold else LcarsMutedText
                                )
                            }
                            LcarsStatusChip(
                                label = if (state.lanEnabled && state.lanPeers.isNotEmpty()) {
                                    "WIFI:${state.lanPeers.size}"
                                } else {
                                    state.alertLevel.label
                                },
                                color = when {
                                    state.alertLevel == AlertLevel.RED -> LcarsMars
                                    state.alertLevel == AlertLevel.YELLOW -> LcarsGold
                                    else -> LcarsStatusGreen
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    LcarsDividerBar(primaryColor = frameAccent, secondaryColor = secondaryAccent)
                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                                .align(Alignment.TopCenter)
                        ) {
                            AnimatedContent(
                                targetState = state.currentModule,
                                transitionSpec = {
                                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                                },
                                label = "module_transition"
                            ) { module ->
                                when (module) {
                                    TrycorderModule.SENSORS -> SensorModuleScreen(
                                        sensors = state.sensors,
                                        isScanning = state.isScanning
                                    )
                                    TrycorderModule.SPECTRUM -> SpectrumModuleScreen(
                                        spectrum = state.spectrum,
                                        onToggleAnalyzer = onToggleSpectrumAnalyzer,
                                        onToggleFreeze = viewModel::toggleSpectrumFreeze,
                                        onResetPeak = viewModel::resetSpectrumPeak,
                                        onSetGainBoostDb = viewModel::setSpectrumGainBoostDb,
                                        onOpenFreqGen = { viewModel.selectModule(TrycorderModule.FREQGEN) }
                                    )
                                    TrycorderModule.NETMON -> NetMonModuleScreen(
                                        netMon = state.netMon,
                                        onProbeTargetChange = viewModel::updateNetMonProbeTarget,
                                        onRunProbe = viewModel::runNetworkProbe,
                                        onSweepLan = viewModel::sweepLanSubnet
                                    )
                                    TrycorderModule.TERM -> TerminalModuleScreen(
                                        terminal = state.terminal,
                                        onExecuteCommand = viewModel::executeTerminalCommand,
                                        onCancelCommand = viewModel::cancelTerminalCommand,
                                        onClearTerminal = viewModel::clearTerminal
                                    )
                                    TrycorderModule.RFSCAN -> RfScanModuleScreen(
                                        rfState = state.rfScan,
                                        loraConsole = state.loraConsole,
                                        onStartScan = onRequestBluetoothScan,
                                        onStopScan = viewModel::stopRfScan,
                                        onRefreshUsbLora = viewModel::refreshUsbLora,
                                        onSelectLoraBand = viewModel::selectLoraBand,
                                        onClearDevices = viewModel::clearRfDevices,
                                        onConnectBleNode = onConnectBleLora,
                                        onConnectUsbDevice = viewModel::connectUsbLoraDevice,
                                        onDisconnectConsole = viewModel::disconnectLoraConsole,
                                        onSendLoraPayload = viewModel::sendLoraPayload,
                                        onClearLoraConsole = viewModel::clearLoraConsole
                                    )
                                    TrycorderModule.WARDRIVE -> WardriveModuleScreen(
                                        wardrive = state.wardrive,
                                        btCount = state.rfScan.bluetoothDevices.size,
                                        onToggleWardrive = onRequestWardriveToggle,
                                        onSaveSession = viewModel::saveCurrentWardriveSession,
                                        onLoadSessionToMap = viewModel::loadWardriveSessionToMap,
                                        onDeleteSession = viewModel::deleteWardriveSession,
                                        onExportWigleCsv = onExportWigleCsv,
                                        onOpenOnMap = { viewModel.selectModule(TrycorderModule.MAPS) },
                                        onClearSession = viewModel::clearWardriveSession,
                                        onSelectBand = viewModel::setWardriveBand,
                                        onSelectFilter = viewModel::setWardriveFilter,
                                        onSearchChange = viewModel::setWardriveSearch
                                    )
                                    TrycorderModule.MAPS -> MapsModuleScreen(
                                        mapsState = state.maps,
                                        gps = state.wardrive.gps,
                                        wardriveAps = state.wardrive.accessPoints,
                                        hasLocationPermission = hasLocationPermission,
                                        onRequestLocation = onRequestLocationPermission,
                                        onSelectMapMode = viewModel::selectMapMode,
                                        onToggleWardrivePins = viewModel::toggleMapWardrivePins
                                    )
                                    TrycorderModule.FREQGEN -> FreqGenModuleScreen(
                                        freqGen = state.freqGen,
                                        onToggleOutput = viewModel::toggleFreqGenOutput,
                                        onSetFrequency = viewModel::setFreqGenFrequency,
                                        onSetWaveform = viewModel::setFreqGenWaveform,
                                        onSetAmplitude = viewModel::setFreqGenAmplitude,
                                        onStartSweep = viewModel::startFreqGenSweep,
                                        onSetSweepStart = viewModel::setFreqGenSweepStart,
                                        onSetSweepEnd = viewModel::setFreqGenSweepEnd
                                    )
                                    TrycorderModule.COMM -> CommModuleScreen(
                                        frequency = state.commFrequency,
                                        isTransmitting = state.isTransmitting,
                                        lanEnabled = state.lanEnabled,
                                        callsign = state.lanCallsign,
                                        localIpAddress = state.localIpAddress,
                                        matchFrequencyOnly = state.lanMatchFrequencyOnly,
                                        lanPeers = state.lanPeers,
                                        messages = state.commMessages,
                                        onFrequencyChange = viewModel::updateCommFrequency,
                                        onCallsignChange = viewModel::updateLanCallsign,
                                        onToggleLan = viewModel::toggleLanComm,
                                        onToggleSquelch = viewModel::toggleLanMatchFrequency,
                                        onTransmitMessage = viewModel::transmitCommMessage,
                                        onSendHail = viewModel::sendLanHail
                                    )
                                    TrycorderModule.AUDIO -> AudioModuleScreen(
                                        audioState = state.audioState,
                                        onPickAudioFiles = onPickAudioFiles,
                                        onTogglePlayPause = viewModel::toggleAudioPlayPause,
                                        onNext = viewModel::nextAudioTrack,
                                        onPrevious = viewModel::previousAudioTrack,
                                        onSeek = viewModel::seekAudioTo,
                                        onToggleShuffle = viewModel::toggleAudioShuffle,
                                        onCycleRepeat = viewModel::cycleAudioRepeat,
                                        onPlayTrackAt = viewModel::playAudioTrackAt,
                                        onRemoveTrack = viewModel::removeAudioTrack,
                                        onClearQueue = viewModel::clearAudioQueue,
                                        onToggleEq = viewModel::toggleAudioEq,
                                        onApplyPreset = viewModel::applyAudioPreset,
                                        onSetEqBand = viewModel::setAudioEqBand,
                                        onSetBassBoost = viewModel::setAudioBassBoost,
                                        onSetVirtualizer = viewModel::setAudioVirtualizer,
                                        onSetPreampDb = viewModel::setAudioPreampDb,
                                        onSetSpeed = viewModel::setAudioPlaybackSpeed
                                    )
                                    TrycorderModule.SHIELD -> ShieldModuleScreen(
                                        shieldStrength = state.shieldStrength,
                                        shieldsActive = state.shieldsActive,
                                        shieldFrequency = state.shieldFrequency,
                                        powerDraw = state.shieldPowerDraw,
                                        sectors = state.shieldSectors,
                                        onToggleShields = viewModel::toggleShields,
                                        onModulate = viewModel::modulateShields
                                    )
                                    TrycorderModule.FIRE -> FireModuleScreen(
                                        phaserCharge = state.phaserCharge,
                                        torpedoCount = state.torpedoCount,
                                        targetLocked = state.targetLocked,
                                        targetRangeKm = state.targetRangeKm,
                                        targetBearing = state.targetBearing,
                                        onToggleLock = viewModel::toggleTargetLock,
                                        onFirePhasers = viewModel::firePhasers,
                                        onLaunchTorpedo = viewModel::launchTorpedo,
                                        onRecharge = viewModel::rechargeWeapons
                                    )
                                    TrycorderModule.TRANSP -> TransporterModuleScreen(
                                        locked = state.transporterLocked,
                                        active = state.transporterActive,
                                        progress = state.transporterProgress,
                                        bufferIntegrity = state.patternBufferIntegrity,
                                        onToggleLock = viewModel::toggleTransporterLock,
                                        onEnergize = viewModel::energizeTransporter
                                    )
                                    TrycorderModule.TRACTOR -> TractorModuleScreen(
                                        engaged = state.tractorEngaged,
                                        output = state.tractorOutput,
                                        onToggleEngage = viewModel::toggleTractorBeam,
                                        onOutputChange = viewModel::setTractorOutput
                                    )
                                    TrycorderModule.MOTOR -> MotorModuleScreen(
                                        warpFactor = state.warpFactor,
                                        warpEngaged = state.warpEngaged,
                                        onSelectWarp = viewModel::setWarpFactor,
                                        onEngage = viewModel::engageWarp,
                                        onAllStop = viewModel::allStop
                                    )
                                    TrycorderModule.VIEWER -> ViewerModuleScreen(
                                        contacts = state.radarContacts,
                                        onSweepSector = viewModel::sweepViewscreen
                                    )
                                    TrycorderModule.LOGS -> LogsModuleScreen(
                                        logs = state.systemLogs,
                                        onClearLogs = viewModel::clearLogs
                                    )
                                    TrycorderModule.MODE -> ServerModuleScreen(
                                        servers = state.servers,
                                        selectedServerId = state.selectedServerId,
                                        onSelectServer = viewModel::selectServer,
                                        onAddServer = viewModel::addServer,
                                        onConnect = viewModel::connectServer,
                                        onDisconnect = viewModel::disconnectServer,
                                        onServerAction = viewModel::executeServerAction
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // =====================================================================
            // MODERN LCARS BOTTOM SWEPT ELBOW & TACTICAL ACTION DOCK
            // =====================================================================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
            ) {
                LcarsSweptElbow(
                    color = secondaryAccent,
                    position = LcarsElbowPosition.BOTTOM_LEFT,
                    pillarWidth = railWidth,
                    barHeight = 18.dp,
                    modifier = Modifier.fillMaxSize()
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .fillMaxWidth()
                        .padding(start = railWidth + 8.dp, bottom = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LcarsButton(
                        text = stringResource(R.string.btn_wardrive_shortcut),
                        onClick = {
                            viewModel.selectModule(TrycorderModule.WARDRIVE)
                            if (!state.wardrive.isActive) {
                                onRequestWardriveToggle()
                            }
                        },
                        colorVariant = if (state.wardrive.isActive) LcarsColorVariant.MARS else LcarsColorVariant.GOLD,
                        compact = true,
                        selected = state.wardrive.isActive || state.currentModule == TrycorderModule.WARDRIVE,
                        modifier = Modifier.weight(1f),
                        testTag = "bottom_wardrive_button"
                    )
                    LcarsButton(
                        text = stringResource(if (state.isRecording) R.string.btn_recording else R.string.btn_record),
                        onClick = { viewModel.toggleRecording() },
                        colorVariant = if (state.isRecording) LcarsColorVariant.MARS else LcarsColorVariant.BLUEY,
                        compact = true,
                        selected = state.isRecording,
                        modifier = Modifier.weight(1f),
                        testTag = "bottom_record_button"
                    )
                    LcarsButton(
                        text = stringResource(R.string.btn_audio_shortcut),
                        onClick = { viewModel.selectModule(TrycorderModule.AUDIO) },
                        colorVariant = if (state.audioState.isPlaying) LcarsColorVariant.GOLD else LcarsColorVariant.BUTTERSCOTCH,
                        compact = true,
                        selected = state.currentModule == TrycorderModule.AUDIO,
                        modifier = Modifier.weight(1f),
                        testTag = "bottom_audio_button"
                    )
                    LcarsButton(
                        text = stringResource(if (state.isVoiceListening) R.string.btn_listening else R.string.btn_voice),
                        onClick = onVoiceTrigger,
                        colorVariant = if (state.isVoiceListening) LcarsColorVariant.GOLD else LcarsColorVariant.VIOLET,
                        compact = true,
                        selected = state.isVoiceListening,
                        modifier = Modifier.weight(1f),
                        testTag = "bottom_voice_button"
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(18.dp)
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.cloaked) "CLOAKED" else "LAN:${state.lanPeers.size} • ${stringResource(R.string.status_sector_default)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = LcarsBlack
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BlinkingText(
                            text = stringResource(
                                if (state.isScanning) R.string.status_system_online else R.string.status_system_standby
                            ),
                            color = LcarsBlack,
                            durationMs = 1000
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "LOG:${state.systemLogs.size}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = LcarsBlack
                        )
                    }
                }
            }
        }
    }

    if (state.showSetupDialog) {
        LcarsSetupDialog(
            state = state,
            onSelectAlert = viewModel::setAlertLevel,
            onToggleSound = viewModel::toggleSound,
            onDismiss = { viewModel.toggleSetupDialog(false) }
        )
    }
}

@Composable
private fun LcarsSetupDialog(
    state: TrycorderUiState,
    onSelectAlert: (AlertLevel) -> Unit,
    onToggleSound: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = LcarsPanelBg,
            border = androidx.compose.foundation.BorderStroke(1.5.dp, LcarsCyan)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.setup_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = LcarsButterscotch
                )
                LcarsDividerBar(primaryColor = LcarsButterscotch, secondaryColor = LcarsCyan)

                Text(
                    text = stringResource(R.string.setup_alert_level),
                    style = MaterialTheme.typography.labelMedium,
                    color = LcarsCyan
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LcarsButton(
                        text = "GREEN",
                        onClick = { onSelectAlert(AlertLevel.NORMAL) },
                        colorVariant = LcarsColorVariant.BLUEY,
                        compact = true,
                        selected = state.alertLevel == AlertLevel.NORMAL,
                        modifier = Modifier.weight(1f),
                        testTag = "setup_alert_green"
                    )
                    LcarsButton(
                        text = "YELLOW",
                        onClick = { onSelectAlert(AlertLevel.YELLOW) },
                        colorVariant = LcarsColorVariant.GOLD,
                        compact = true,
                        selected = state.alertLevel == AlertLevel.YELLOW,
                        modifier = Modifier.weight(1f),
                        testTag = "setup_alert_yellow"
                    )
                    LcarsButton(
                        text = "RED",
                        onClick = { onSelectAlert(AlertLevel.RED) },
                        colorVariant = LcarsColorVariant.MARS,
                        compact = true,
                        selected = state.alertLevel == AlertLevel.RED,
                        modifier = Modifier.weight(1f),
                        testTag = "setup_alert_red"
                    )
                }

                LcarsCard(
                    title = stringResource(R.string.setup_voice_commands),
                    accentColor = LcarsViolet
                ) {
                    Text(
                        text = stringResource(R.string.setup_voice_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = LcarsMutedText
                    )
                    state.lastVoiceTranscript?.let { transcript ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "LAST HEARD: \"${transcript.uppercase()}\"",
                            style = MaterialTheme.typography.labelSmall,
                            color = LcarsButterscotch
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LcarsButton(
                        text = if (state.soundEnabled) "AUDIO: ON" else "AUDIO: OFF",
                        onClick = onToggleSound,
                        colorVariant = LcarsColorVariant.BLUE,
                        compact = true,
                        modifier = Modifier.weight(1f),
                        testTag = "setup_audio_toggle"
                    )
                    LcarsButton(
                        text = stringResource(R.string.setup_close),
                        onClick = onDismiss,
                        colorVariant = LcarsColorVariant.BUTTERSCOTCH,
                        compact = true,
                        modifier = Modifier.weight(1f),
                        testTag = "setup_close_button"
                    )
                }
            }
        }
    }
}
