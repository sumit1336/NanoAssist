package com.nanoassist.app

import android.app.Application
import com.nanoassist.app.hardware.DeviceSearchController
import com.nanoassist.app.hardware.DeviceStatusProvider
import com.nanoassist.app.hardware.FlashlightController
import com.nanoassist.app.llm.ModelManager

/**
 * Holds lightweight app-scoped hardware & model managers so they can be shared cleanly
 * across configuration changes without leaking Activity contexts.
 */
class NanoAssistApp : Application() {
    lateinit var flashlightController: FlashlightController
        private set
    lateinit var searchController: DeviceSearchController
        private set
    lateinit var statusProvider: DeviceStatusProvider
        private set
    lateinit var modelManager: ModelManager
        private set

    override fun onCreate() {
        super.onCreate()
        flashlightController = FlashlightController(this)
        searchController = DeviceSearchController(this)
        statusProvider = DeviceStatusProvider(this)
        modelManager = ModelManager(this, statusProvider)
    }

    override fun onTerminate() {
        flashlightController.release()
        super.onTerminate()
    }
}
