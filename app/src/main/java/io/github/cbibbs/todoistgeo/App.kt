package io.github.cbibbs.todoistgeo

import android.app.Application
import android.content.Context
import io.github.cbibbs.todoistgeo.data.PlaceStore
import io.github.cbibbs.todoistgeo.data.TokenStore
import io.github.cbibbs.todoistgeo.geofence.GeofenceRegistrar
import io.github.cbibbs.todoistgeo.todoist.TodoistClient

/** Holds the app's few shared objects; small enough not to need a DI framework. */
class App : Application() {
    val places by lazy { PlaceStore(this) }
    val token by lazy { TokenStore(this) }
    val geofences by lazy { GeofenceRegistrar(this, places) }
    val todoist by lazy { TodoistClient() }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannel(this)
    }
}

val Context.app: App get() = applicationContext as App
