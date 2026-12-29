package com.oabdullo.companion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompanionTheme {
                val vm: CompanionViewModel = viewModel()
                val guest by vm.guest.collectAsStateWithLifecycle()
                if (guest) MainScreen(vm) else WelcomeScreen(vm)
            }
        }
    }
}

object Brand {
    val Red = Color(0xFFEB0A1E)
    val Background = Color(0xFF000000)
    val Card = Color(0xFF1C1C1E)
    val CardHigh = Color(0xFF2A2A2D)
    val OnCard = Color(0xFFF2F2F2)
    val Muted = Color(0xFF9A9AA0)
    val Ok = Color(0xFF34C759)
    val Warn = Color(0xFFFF9F0A)
}

@Composable
fun CompanionTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Brand.Red,
            onPrimary = Color.White,
            background = Brand.Background,
            surface = Brand.Background,
            surfaceVariant = Brand.Card,
            onSurface = Brand.OnCard,
            onSurfaceVariant = Brand.Muted,
            surfaceContainer = Brand.Card,
            outline = Color(0xFF48484A),
        ),
        content = content,
    )
}

// ------------------------------------------------------------------ welcome

/** Sign-in screen. Real Toyota account sign-in is out of scope; Guest mode uses the dev backend. */
@Composable
private fun WelcomeScreen(vm: CompanionViewModel) {
    val savedUrl by vm.backendUrl.collectAsStateWithLifecycle()
    var url by rememberSaveable(savedUrl) { mutableStateOf(savedUrl) }
    var showSignInNote by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brand.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Text("TOYOTA", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp)
        Text("Connected Services · Developer build", color = Brand.Muted, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(28.dp))
        Image(
            painterResource(R.drawable.vehicle_render),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(170.dp),
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = { vm.continueAsGuest(url) },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(26.dp),
        ) { Text("Continue as Guest", fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = { showSignInNote = true },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(26.dp),
        ) { Text("Sign in", color = Color.White) }
        Spacer(Modifier.height(28.dp))
        Text(
            "Guest mode connects to the prototype's connected-services backend. " +
                "No Toyota account is needed; the car is the AAOS head unit on your network.",
            color = Brand.Muted,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Backend URL") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (showSignInNote) {
        AlertDialog(
            onDismissRequest = { showSignInNote = false },
            confirmButton = {
                TextButton(onClick = { showSignInNote = false; vm.continueAsGuest(url) }) { Text("Use Guest mode") }
            },
            dismissButton = { TextButton(onClick = { showSignInNote = false }) { Text("Cancel") } },
            title = { Text("Sign in unavailable") },
            text = { Text("Toyota account sign-in isn't part of this developer build. Guest mode gives you remote and navigation features against the local backend.") },
        )
    }
}

// ------------------------------------------------------------------ main

private enum class Tab(val label: String) { VEHICLE("Vehicle"), REMOTE("Remote"), NAVIGATE("Navigate") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(vm: CompanionViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.VEHICLE) }
    var showSettings by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val snapshot by vm.vehicle.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        containerColor = Brand.Background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Brand.Background),
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("RAV4", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(10.dp))
                            GuestChip()
                        }
                        ConnectionLine(snapshot)
                    }
                },
                actions = {
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Outlined.Settings, "Settings") }
                },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Brand.Card) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = {
                            Icon(
                                when (t) {
                                    Tab.VEHICLE -> Icons.Filled.DirectionsCar
                                    Tab.REMOTE -> Icons.Filled.SettingsRemote
                                    Tab.NAVIGATE -> Icons.Filled.Navigation
                                },
                                null,
                            )
                        },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            selectedTextColor = Color.White,
                            indicatorColor = Brand.Red,
                            unselectedIconColor = Brand.Muted,
                            unselectedTextColor = Brand.Muted,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                Tab.VEHICLE -> VehicleTab(vm, snapshot)
                Tab.REMOTE -> RemoteTab(vm, snapshot)
                Tab.NAVIGATE -> NavigateTab(vm, snapshot)
            }
        }
    }

    if (showSettings) SettingsDialog(vm) { showSettings = false }
}

@Composable
private fun GuestChip() {
    Text(
        "GUEST",
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Brand.Red)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun ConnectionLine(s: VehicleSnapshot) {
    val (color, text) = when {
        !s.backendOnline -> Brand.Red to "Service unreachable"
        s.vehicle?.headUnitOnline == true -> Brand.Ok to "Car connected"
        s.vehicle != null -> Brand.Warn to "Car offline · commands will wait"
        else -> Brand.Muted to "Connecting…"
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Brand.Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SettingsDialog(vm: CompanionViewModel, onDismiss: () -> Unit) {
    val saved by vm.backendUrl.collectAsStateWithLifecycle()
    var url by remember { mutableStateOf(saved) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Guest mode") },
        text = {
            Column {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Backend URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = { vm.exitGuest(); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Logout, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Exit guest mode")
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.setBackendUrl(url); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ------------------------------------------------------------------ shared bits

@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brand.Card)
            .padding(18.dp),
    ) {
        Text(title, color = Brand.OnCard, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
fun PrimaryAction(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Brand.Red),
    ) { Text(text, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun SecondaryAction(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(24.dp),
    ) { Text(text, color = if (enabled) Color.White else Brand.Muted) }
}

fun formatMiles(meters: Int): String {
    val mi = meters / 1609.344
    return if (mi < 0.1) "${(meters * 3.28084).toInt()} ft" else "%.1f mi".format(mi)
}

fun formatMinutes(seconds: Int): String {
    val m = (seconds + 59) / 60
    return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}

val TabPadding = Arrangement.spacedBy(14.dp)
