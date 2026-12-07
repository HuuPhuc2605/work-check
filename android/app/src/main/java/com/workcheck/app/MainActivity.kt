package com.workcheck.app

import android.Manifest
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import android.widget.Toast
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val sessionStore = remember { SessionStore(this@MainActivity) }
                    var token by remember { mutableStateOf(sessionStore.token) }
                    var backgroundUri by remember { mutableStateOf(sessionStore.backgroundUri) }
                    val imagePicker = rememberLauncherForActivityResult(
                        ActivityResultContracts.PickVisualMedia(),
                    ) { uri ->
                        if (uri != null) {
                            runCatching {
                                contentResolver.takePersistableUriPermission(
                                    uri,
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                                )
                            }
                            sessionStore.backgroundUri = uri.toString()
                            backgroundUri = uri.toString()
                        }
                    }
                    val pickBackground: () -> Unit = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    }
                    val clearBackground: () -> Unit = {
                        sessionStore.backgroundUri = null
                        backgroundUri = null
                    }

                    AppBackground(imageUri = backgroundUri) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                        ) {
                            if (token == null) {
                                AuthScreen(
                                    onAuthenticated = {
                                        sessionStore.token = it
                                        token = it
                                    },
                                    onPickBackground = pickBackground,
                                    onClearBackground = clearBackground,
                                    hasBackground = backgroundUri != null,
                                )
                            } else {
                                HomeScreen(
                                    token = token!!,
                                    onLogout = {
                                        GeofenceController(this@MainActivity).unregister()
                                        sessionStore.clear()
                                        token = null
                                    },
                                    onPickBackground = pickBackground,
                                    onClearBackground = clearBackground,
                                    hasBackground = backgroundUri != null,
                                    onCreateHomeIcon = {
                                        requestCustomHomeIcon(backgroundUri)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthScreen(
    onAuthenticated: (String) -> Unit,
    onPickBackground: () -> Unit,
    onClearBackground: () -> Unit,
    hasBackground: Boolean,
) {
    val scope = rememberCoroutineScope()
    val api = remember { AuthApi() }
    var isRegisterMode by remember { mutableStateOf(false) }
    var isOtpStep by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Work Check", style = MaterialTheme.typography.headlineMedium)
        Text(
            if (isRegisterMode) "Create account with Gmail" else "Sign in",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
        )
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Gmail") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            singleLine = true,
            visualTransformation = if (passwordVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (passwordVisible) "Hide password" else "Show password",
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
        if (isRegisterMode && isOtpStep) {
            OutlinedTextField(
                value = otp,
                onValueChange = { otp = it },
                label = { Text("OTP") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
        Button(
            onClick = {
                scope.launch {
                    loading = true
                    message = ""
                    try {
                        if (isRegisterMode && !isOtpStep) {
                            val result = api.requestOtp(email, "register")
                            isOtpStep = true
                            message = result.devOtp?.let { "Local OTP: $it" } ?: result.message
                        } else if (isRegisterMode) {
                            onAuthenticated(api.register(email, otp, password).accessToken)
                        } else {
                            onAuthenticated(api.login(email, password).accessToken)
                        }
                    } catch (error: Exception) {
                        message = error.message ?: "Cannot connect to server"
                    } finally {
                        loading = false
                    }
                }
            },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
        ) {
            Text(
                when {
                    loading -> "Working..."
                    isRegisterMode && !isOtpStep -> "Send OTP"
                    isRegisterMode -> "Create account"
                    else -> "Sign in"
                },
            )
        }
        TextButton(
            onClick = {
                isRegisterMode = !isRegisterMode
                isOtpStep = false
                message = ""
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (isRegisterMode) "Already have an account? Sign in" else "Create a new account")
        }
        TextButton(onClick = onPickBackground, modifier = Modifier.fillMaxWidth()) {
            Text("Choose app background")
        }
        if (hasBackground) {
            TextButton(onClick = onClearBackground, modifier = Modifier.fillMaxWidth()) {
                Text("Reset background")
            }
        }
        if (message.isNotEmpty()) {
            Text(message, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun HomeScreen(
    token: String,
    onLogout: () -> Unit,
    onPickBackground: () -> Unit,
    onClearBackground: () -> Unit,
    hasBackground: Boolean,
    onCreateHomeIcon: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = remember { ProfileApi() }
    val attendanceApi = remember { AttendanceApi() }
    val geofenceController = remember { GeofenceController(context) }
    val sessionStore = remember { SessionStore(context) }
    var profile by remember { mutableStateOf<ProfileData?>(null) }
    var rates by remember { mutableStateOf<List<RateData>>(emptyList()) }
    var store by remember { mutableStateOf<StoreData?>(null) }
    var hourlyRate by remember { mutableStateOf("") }
    var effectiveFrom by remember { mutableStateOf(LocalDate.now().toString()) }
    var storeName by remember { mutableStateOf("") }
    var latitude by remember { mutableStateOf("") }
    var longitude by remember { mutableStateOf("") }
    var radius by remember { mutableStateOf("50") }
    var message by remember { mutableStateOf("Loading...") }
    var locationMessage by remember { mutableStateOf(sessionStore.lastError().orEmpty()) }

    fun reportLocationError(code: String, detail: String) {
        locationMessage = "$code: $detail"
        scope.launch {
            try {
                attendanceApi.reportError(
                    token = token,
                    code = code,
                    message = detail,
                    networkAvailable = true,
                    locationPermission = hasFineLocation(context),
                )
            } catch (error: Exception) {
                sessionStore.queueError(
                    code,
                    error.message ?: detail,
                    networkAvailable = true,
                    locationPermission = hasFineLocation(context),
                )
                AttendanceSyncScheduler.enqueue(context)
            }
        }
    }

    fun registerGeofence() {
        val configuredStore = store ?: run {
            locationMessage = "Store is not configured yet"
            return
        }
        geofenceController.register(configuredStore) { success, detail ->
            locationMessage = detail
            if (!success) {
                sessionStore.recordLocalError("GEOFENCE_REGISTER_FAILED", detail)
            }
        }
    }

    val backgroundPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            registerGeofence()
        } else {
            reportLocationError("BACKGROUND_LOCATION_DENIED", "Background location permission was denied")
        }
    }
    val foregroundPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            locationMessage = "Foreground location granted. Tap enable again for background permission."
        } else {
            reportLocationError("FOREGROUND_LOCATION_DENIED", "Precise location permission was denied")
        }
    }

    fun reload() {
        scope.launch {
            try {
                profile = api.getProfile(token)
                rates = api.getRates(token)
                runCatching { api.getStore(token) }.onSuccess {
                    store = it
                    sessionStore.saveStore(it)
                    storeName = it.name
                    latitude = it.latitude
                    longitude = it.longitude
                    radius = it.radiusM.toString()
                }
                message = ""
            } catch (error: Exception) {
                message = error.message ?: "Cannot load profile"
            }
        }
    }

    LaunchedEffect(token) { reload() }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("My work", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onLogout) { Text("Sign out") }
        }
        Text("App appearance", style = MaterialTheme.typography.titleMedium)
        Text("Choose a personal background image. It is saved only on this device.")
        Button(onClick = onPickBackground, modifier = Modifier.fillMaxWidth()) {
            Text("Choose background image")
        }
        if (hasBackground) {
            TextButton(onClick = onClearBackground, modifier = Modifier.fillMaxWidth()) {
                Text("Reset background")
            }
            Button(onClick = onCreateHomeIcon, modifier = Modifier.fillMaxWidth()) {
                Text("Add this image as home icon")
            }
        }
        profile?.let {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(it.email)
                    Text("Role: " + it.role)
                    Text("Current hourly rate: " + (it.hourlyRate ?: "Not set"))
                }
            }
        }
        Text("Automatic attendance", style = MaterialTheme.typography.titleMedium)
        Text(
            "The app listens for entering and leaving the store geofence. "
                + "Android may restrict background location on some devices.",
        )
        Button(
            onClick = {
                when {
                    !hasFineLocation(context) -> {
                        foregroundPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                            ),
                        )
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                        && ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
                        ) != PackageManager.PERMISSION_GRANTED -> {
                        backgroundPermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    }
                    else -> registerGeofence()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Enable automatic attendance") }
        if (locationMessage.isNotEmpty()) {
            Text(locationMessage, color = MaterialTheme.colorScheme.primary)
        }
        Text("Hourly rate", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = hourlyRate,
            onValueChange = { hourlyRate = it },
            label = { Text("Amount / hour") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = effectiveFrom,
            onValueChange = { effectiveFrom = it },
            label = { Text("Effective from (YYYY-MM-DD)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                scope.launch {
                    try {
                        api.setMyRate(token, hourlyRate, effectiveFrom)
                        rates = api.getRates(token)
                        profile = api.getProfile(token)
                        message = "Hourly rate saved"
                    } catch (error: Exception) {
                        message = error.message ?: "Cannot save hourly rate"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save hourly rate") }
        rates.forEach { rate ->
            Text(rate.effectiveFrom + " - " + (rate.effectiveTo ?: "now") + ": " + rate.hourlyRate + "/hour")
        }
        if (profile?.role == "admin") {
            Text("Store setup", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(storeName, { storeName = it }, label = { Text("Store name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(latitude, { latitude = it }, label = { Text("Latitude") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(longitude, { longitude = it }, label = { Text("Longitude") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(radius, { radius = it }, label = { Text("Radius (m)") }, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    scope.launch {
                        try {
                            store = api.updateStore(token, storeName, latitude, longitude, radius.toInt())
                            store?.let(sessionStore::saveStore)
                            message = "Store saved"
                        } catch (error: Exception) {
                            message = error.message ?: "Cannot save store"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save store") }
        }
        if (message.isNotEmpty()) {
            Text(message, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun ComponentActivity.requestCustomHomeIcon(imageUri: String?) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
        Toast.makeText(this, "This Android version does not support custom shortcuts", Toast.LENGTH_SHORT).show()
        return
    }
    if (imageUri.isNullOrBlank()) {
        Toast.makeText(this, "Choose a background image first", Toast.LENGTH_SHORT).show()
        return
    }

    val bitmap = runCatching {
        contentResolver.openInputStream(android.net.Uri.parse(imageUri))?.use(BitmapFactory::decodeStream)
    }.getOrNull()
    if (bitmap == null) {
        Toast.makeText(this, "Cannot read the selected image", Toast.LENGTH_SHORT).show()
        return
    }

    val iconBitmap = Bitmap.createScaledBitmap(bitmap, 192, 192, true)
    if (iconBitmap !== bitmap) bitmap.recycle()
    val shortcutManager = getSystemService(ShortcutManager::class.java)
    if (!shortcutManager.isRequestPinShortcutSupported) {
        Toast.makeText(this, "This launcher does not support custom shortcuts", Toast.LENGTH_SHORT).show()
        iconBitmap.recycle()
        return
    }

    val shortcut = ShortcutInfo.Builder(this, "work_check_custom_icon")
        .setShortLabel("Work Check")
        .setLongLabel("Work Check attendance")
        .setIcon(Icon.createWithBitmap(iconBitmap))
        .setIntent(Intent(this, MainActivity::class.java).apply { action = Intent.ACTION_MAIN })
        .build()
    shortcutManager.requestPinShortcut(shortcut, null)
    Toast.makeText(this, "Confirm the shortcut on your home screen", Toast.LENGTH_LONG).show()
}

private fun hasFineLocation(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
