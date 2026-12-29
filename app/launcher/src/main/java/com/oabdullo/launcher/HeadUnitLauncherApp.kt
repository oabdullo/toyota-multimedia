package com.oabdullo.launcher

import android.app.Application
import com.oabdullo.launcher.core.car.CarConnectionManager
import com.oabdullo.launcher.core.connect.ConnectedServicesClient
import com.oabdullo.launcher.remote.RemoteCommandHandler
import com.oabdullo.launcher.location.MockLocationPublisher
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class HeadUnitLauncherApp : Application() {

    @Inject lateinit var carConnection: CarConnectionManager
    @Inject lateinit var mockLocation: MockLocationPublisher
    @Inject lateinit var connectedServices: ConnectedServicesClient
    @Inject lateinit var remoteCommands: RemoteCommandHandler

    override fun onCreate() {
        super.onCreate()
        // Eagerly connect to the car service. The launcher is a HOME activity
        // so this is effectively the user-session lifetime.
        carConnection.connect()
        // Demo unit has no GNSS: publish the car's position (Toyota HQ, Plano).
        mockLocation.start()
        // Mock Toyota connected services (backend/): position, route, weather, remote commands.
        connectedServices.start()
        remoteCommands.start()
    }
}
