package io.github.cbibbs.todoistgeo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.cbibbs.todoistgeo.MainViewModel
import io.github.cbibbs.todoistgeo.UiState
import io.github.cbibbs.todoistgeo.data.Place
import io.github.cbibbs.todoistgeo.data.parseCoordinates
import java.util.UUID
import kotlin.math.roundToInt

private const val NEW_PLACE = "new"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoistGeoApp(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val places by viewModel.places.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var showToken by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }
    BackHandler(enabled = editing != null) { editing = null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (editing) {
                            null -> "Todoist Geo"
                            NEW_PLACE -> "Add place"
                            else -> "Edit place"
                        }
                    )
                },
                actions = {
                    if (editing == null) TextButton(onClick = { showToken = true }) { Text("Todoist token") }
                    else TextButton(onClick = { editing = null }) { Text("Cancel") }
                },
            )
        },
        floatingActionButton = {
            if (editing == null && places.size < Place.MAX_PLACES) {
                ExtendedFloatingActionButton(onClick = { editing = NEW_PLACE }) { Text("Add place") }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val id = editing
        if (id == null) {
            PlaceList(state, places, padding, viewModel::refresh, { showToken = true }) { editing = it.id }
        } else {
            val existing = places.find { it.id == id }
            PlaceEditor(
                existing = existing,
                state = state,
                padding = padding,
                onLocate = viewModel::useCurrentLocation,
                onSave = { viewModel.savePlace(it); editing = null },
                onDelete = { viewModel.deletePlace(it); editing = null },
            )
        }
    }

    if (showToken) {
        TokenDialog(
            state = state,
            onSave = { token -> viewModel.saveToken(token) { showToken = false } },
            onRemove = { viewModel.removeToken(); showToken = false },
            onDismiss = { showToken = false },
        )
    }
}

@Composable
private fun PlaceList(
    state: UiState,
    places: List<Place>,
    padding: PaddingValues,
    onSetupChanged: () -> Unit,
    onAddToken: () -> Unit,
    onEdit: (Place) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        // Room at the bottom so the add button never covers the last place.
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        state.setupStep?.let { step -> item { SetupCard(step, onSetupChanged) } }
        if (!state.hasToken) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Connect Todoist", style = MaterialTheme.typography.titleMedium)
                        Text("Add your API token so the app can read your tasks.")
                        Button(onClick = onAddToken) { Text("Add token") }
                    }
                }
            }
        }
        if (places.isEmpty()) {
            item { Text("No places yet. Add one and pick the Todoist label to show when you arrive.") }
        }
        items(places, key = { it.id }) { place ->
            Card(onClick = { onEdit(place) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(place.name, style = MaterialTheme.typography.titleMedium)
                    Text("@${place.label} · within ${place.radiusMeters} m")
                }
            }
        }
    }
}

@Composable
private fun PlaceEditor(
    existing: Place?,
    state: UiState,
    padding: PaddingValues,
    onLocate: ((Double, Double) -> Unit) -> Unit,
    onSave: (Place) -> Unit,
    onDelete: (Place) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var label by rememberSaveable { mutableStateOf(existing?.label.orEmpty()) }
    var coordinates by rememberSaveable {
        mutableStateOf(existing?.let { "${it.latitude}, ${it.longitude}" }.orEmpty())
    }
    var radius by rememberSaveable { mutableIntStateOf(existing?.radiusMeters ?: Place.DEFAULT_RADIUS) }
    val parsed = parseCoordinates(coordinates)
    val cleanLabel = label.trim().removePrefix("@")

    Column(
        Modifier
            .fillMaxSize()
            .padding(padding)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = name, onValueChange = { name = it }, singleLine = true,
            label = { Text("Name") }, modifier = Modifier.fillMaxWidth(),
        )
        LabelField(label, state.labels) { label = it }
        OutlinedTextField(
            value = coordinates, onValueChange = { coordinates = it }, singleLine = true,
            label = { Text("Latitude, longitude") },
            isError = coordinates.isNotBlank() && parsed == null,
            supportingText = { Text("In Google Maps, press and hold a spot to copy these.") },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            enabled = !state.busy,
            onClick = { onLocate { lat, lng -> coordinates = "$lat, $lng" } },
        ) { Text(if (state.busy) "Finding you…" else "I'm here now") }

        Text("Arrival distance: $radius m")
        Slider(
            value = radius.toFloat(),
            onValueChange = { radius = it.roundToInt() },
            valueRange = Place.RADIUS_RANGE.first.toFloat()..Place.RADIUS_RANGE.last.toFloat(),
            steps = 17, // 50 m stops
        )
        Button(
            enabled = name.isNotBlank() && cleanLabel.isNotEmpty() && parsed != null,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val (lat, lng) = parsed ?: return@Button
                onSave(
                    Place(existing?.id ?: UUID.randomUUID().toString(), name.trim(), lat, lng, radius, cleanLabel)
                )
            },
        ) { Text("Save") }
        if (existing != null) {
            TextButton(onClick = { onDelete(existing) }) { Text("Delete place") }
        }
    }
}

/** Suggests the user's labels but accepts any text, so it also works offline. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabelField(value: String, labels: List<String>, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val matches = labels.filter { it.contains(value.trim(), ignoreCase = true) && it != value }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it); expanded = true },
            singleLine = true,
            label = { Text("Todoist label") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )
        if (matches.isNotEmpty()) {
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                matches.forEach {
                    DropdownMenuItem(text = { Text(it) }, onClick = { onChange(it); expanded = false })
                }
            }
        }
    }
}

@Composable
private fun TokenDialog(
    state: UiState,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Deliberately not rememberSaveable, which would write the token to saved state unencrypted.
    var token by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Todoist token") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("In Todoist, open Settings > Integrations > Developer and copy your API token.")
                OutlinedTextField(
                    value = token, onValueChange = { token = it }, singleLine = true,
                    label = { Text(if (state.hasToken) "New token" else "API token") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (state.hasToken) TextButton(onClick = onRemove) { Text("Remove saved token") }
            }
        },
        confirmButton = {
            Button(enabled = token.isNotBlank() && !state.busy, onClick = { onSave(token.trim()) }) {
                Text(if (state.busy) "Checking…" else "Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
