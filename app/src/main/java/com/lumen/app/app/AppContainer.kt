package com.lumen.app.app

import android.content.Context
import com.lumen.app.BuildConfig
import com.lumen.app.connectivity.BluetoothControlService
import com.lumen.app.connectivity.EmbeddedSenderServer
import com.lumen.app.connectivity.LocalNetworkInspector
import com.lumen.app.connectivity.UsbDiagnosticsService
import com.lumen.app.data.ExperimentRepository
import com.lumen.app.data.db.LumenDatabase
import com.lumen.app.hardware.FlashlightLabService
import com.lumen.app.hardware.HardwareDiagnosticsService
import com.lumen.app.update.AppUpdateService

/**
 * Lightweight manual dependency container for the single-module LUMEN app.
 * Avoids heavy DI frameworks while keeping services decoupled from UI screens.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: LumenDatabase = LumenDatabase.getInstance(appContext)
    val experimentRepository: ExperimentRepository = ExperimentRepository(database.experimentDao())
    val networkInspector: LocalNetworkInspector = LocalNetworkInspector(appContext)
    val diagnosticsService: HardwareDiagnosticsService = HardwareDiagnosticsService(appContext, networkInspector)
    val flashlightService: FlashlightLabService = FlashlightLabService(appContext)
    val bluetoothService: BluetoothControlService = BluetoothControlService(appContext)
    val usbService: UsbDiagnosticsService = UsbDiagnosticsService(appContext)
    val senderServer: EmbeddedSenderServer = EmbeddedSenderServer(
        senderHtmlProvider = {
            appContext.assets.open("sender.html").bufferedReader().use { it.readText() }
        },
        localIpProvider = {
            LocalNetworkInspector.findLocalIpv4Address()
        }
    )
    val updateService: AppUpdateService = AppUpdateService(currentVersion = BuildConfig.VERSION_NAME)
}
