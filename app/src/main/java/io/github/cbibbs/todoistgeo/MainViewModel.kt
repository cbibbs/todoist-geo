package io.github.cbibbs.todoistgeo

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import io.github.cbibbs.todoistgeo.data.Place
import io.github.cbibbs.todoistgeo.todoist.TodoistHttpException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** What still has to be set up before arrivals can work, in the order to ask for it. */
enum class SetupStep { NOTIFICATIONS, PRECISE_LOCATION, BACKGROUND_LOCATION, LOCATION_SERVICES }

data class UiState(
    val setupStep: SetupStep? = null,
    val hasToken: Boolean = false,
    val labels: List<String> = emptyList(),
    val busy: Boolean = false,
    val message: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.app
    val places = app.places.places

    private val _state = MutableStateFlow(UiState(hasToken = app.token.load() != null))
    val state = _state.asStateFlow()

    /** Called whenever the screen comes back, since permissions can change in Settings. */
    fun refresh() {
        val step = nextSetupStep()
        _state.update { it.copy(setupStep = step) }
        if (!app.geofences.hasPermission() || step == SetupStep.LOCATION_SERVICES) {
            // Android drops our geofences in this state; rebuild them once it's fixed.
            app.places.needsSync = true
        } else if (app.places.needsSync) {
            launchWithMessage("Couldn't start watching your places") { app.geofences.syncAll() }
        }
        if (_state.value.hasToken && _state.value.labels.isEmpty()) loadLabels()
    }

    fun savePlace(place: Place) {
        app.places.save(place)
        if (app.geofences.hasPermission()) {
            launchWithMessage("Saved, but couldn't start watching ${place.name}") { app.geofences.add(place) }
        } else {
            app.places.needsSync = true
        }
    }

    fun deletePlace(place: Place) {
        app.places.delete(place.id)
        launchWithMessage("Deleted, but couldn't stop watching ${place.name}") { app.geofences.remove(place.id) }
    }

    /** Saves the token only after Todoist accepts it. */
    fun saveToken(token: String, onSaved: () -> Unit) {
        _state.update { it.copy(busy = true) }
        launchWithMessage("Couldn't check the token") {
            val labels = app.todoist.labels(token)
            app.token.save(token)
            _state.update { it.copy(hasToken = true, labels = labels) }
            onSaved()
        }
    }

    fun removeToken() {
        app.token.clear()
        _state.update { it.copy(hasToken = false, labels = emptyList()) }
    }

    @SuppressLint("MissingPermission")
    fun useCurrentLocation(onLocation: (Double, Double) -> Unit) {
        if (!isGranted(Manifest.permission.ACCESS_FINE_LOCATION)) {
            showMessage("Allow precise location first")
            return
        }
        _state.update { it.copy(busy = true) }
        launchWithMessage("Couldn't get your location") {
            val location = LocationServices.getFusedLocationProviderClient(app)
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await()
            if (location == null) showMessage("No location yet. Try again near a window or outside.")
            else onLocation(location.latitude, location.longitude)
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    private fun loadLabels() = launchWithMessage("Couldn't load your labels") {
        val token = app.token.load() ?: return@launchWithMessage
        val labels = app.todoist.labels(token)
        _state.update { it.copy(labels = labels) }
    }

    private fun showMessage(text: String) = _state.update { it.copy(message = text) }

    private fun launchWithMessage(problem: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val rejected = (e as? TodoistHttpException)?.isAuthError == true
                showMessage(if (rejected) "Todoist rejected the token" else "$problem. Try again.")
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun nextSetupStep(): SetupStep? = when {
        Build.VERSION.SDK_INT >= 33 && !isGranted(Manifest.permission.POST_NOTIFICATIONS) ->
            SetupStep.NOTIFICATIONS
        !isGranted(Manifest.permission.ACCESS_FINE_LOCATION) -> SetupStep.PRECISE_LOCATION
        !isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION) -> SetupStep.BACKGROUND_LOCATION
        !app.getSystemService(LocationManager::class.java).isLocationEnabled -> SetupStep.LOCATION_SERVICES
        else -> null
    }

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED
}
