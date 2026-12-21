package dev.glyphlife.monsterquest.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import dev.glyphlife.monsterquest.model.EnemySourceInfo
import dev.glyphlife.monsterquest.model.EnemySourceRules
import dev.glyphlife.monsterquest.model.QuestState
import java.time.LocalDate
import kotlin.math.floor

/**
 * Phase 2 enemy-source reader (UI layer only).
 *
 * Reads the connected WiFi identity, hashes it immediately
 * with [EnemySourceRules.hashIdentity], and hands only the
 * hash to the model. Raw SSID/BSSID/location values never
 * leave this file, are never persisted, and are never sent
 * anywhere. Android requires location permission to read
 * SSID/BSSID; denial or unavailability falls back to a
 * coarse location cell (when permitted) and then to random
 * generation — the game stays playable either way.
 */
class EnemySourceUiState(
    val info: EnemySourceInfo,
    val lordProgress: Int,
    val permissionGranted: Boolean,
    val requestPermission: () -> Unit
)

/** Phase 3 place reading for the map: last-known coordinates
 *  (local use only) plus the hashed WiFi identity. Raw
 *  SSID/BSSID never leave this file. */
class PlaceReading(
    val hasLocation: Boolean,
    val lat: Double,
    val lon: Double,
    /** Hash of the connected WiFi, "" when unavailable. */
    val wifiHash: String
)

fun readPlace(context: Context, permissionGranted: Boolean)
    : PlaceReading {
    if (!permissionGranted)
        return PlaceReading(false, 0.0, 0.0, "")
    val wifiHash = EnemySourceRules.hashIdentity(
        readWifiIdentity(context))
    return try {
        val manager = context
            .getSystemService(Context.LOCATION_SERVICE)
            as? LocationManager
            ?: return PlaceReading(false, 0.0, 0.0, wifiHash)
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER)
        for (provider in providers) {
            @Suppress("MissingPermission")
            val location = try {
                manager.getLastKnownLocation(provider)
            } catch (e: Exception) {
                null
            } ?: continue
            return PlaceReading(true, location.latitude,
                location.longitude, wifiHash)
        }
        PlaceReading(false, 0.0, 0.0, wifiHash)
    } catch (e: SecurityException) {
        PlaceReading(false, 0.0, 0.0, wifiHash)
    } catch (e: Exception) {
        PlaceReading(false, 0.0, 0.0, wifiHash)
    }
}

private fun readWifiIdentity(context: Context): String {
    return try {
        val wifi = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return ""
        @Suppress("DEPRECATION")
        val info = wifi.connectionInfo ?: return ""
        val ssid = info.ssid?.trim('"')?.trim().orEmpty()
        val bssid = info.bssid?.trim().orEmpty()
        val ssidOk = ssid.isNotBlank() &&
            ssid != "<unknown ssid>" && ssid != "0x"
        val bssidOk = bssid.isNotBlank() &&
            bssid != "02:00:00:00:00:00"
        when {
            ssidOk && bssidOk -> "wifi:$ssid|$bssid"
            bssidOk -> "wifi-bssid:$bssid"
            ssidOk -> "wifi-ssid:$ssid"
            else -> ""
        }
    } catch (e: SecurityException) {
        ""
    } catch (e: Exception) {
        ""
    }
}

private fun readCoarseCell(context: Context): String {
    return try {
        val manager = context
            .getSystemService(Context.LOCATION_SERVICE)
            as? LocationManager ?: return ""
        val providers = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER)
        for (provider in providers) {
            @Suppress("MissingPermission")
            val location = try {
                manager.getLastKnownLocation(provider)
            } catch (e: Exception) {
                null
            } ?: continue
            // ~1km cell: coarse enough to name a neighbourhood,
            // never a precise position.
            val latCell = floor(location.latitude * 100) / 100
            val lonCell = floor(location.longitude * 100) / 100
            return "cell:$latCell,$lonCell"
        }
        ""
    } catch (e: SecurityException) {
        ""
    } catch (e: Exception) {
        ""
    }
}

@Composable
fun rememberEnemySource(
    state: QuestState,
    onState: (QuestState) -> Unit
): EnemySourceUiState {
    val context = LocalContext.current
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED)
    }
    var refreshTick by remember { mutableStateOf(0) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        permissionGranted =
            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] ==
                    true
        refreshTick++
    }
    LaunchedEffect(refreshTick) {
        val today = LocalDate.now().toEpochDay()
        val wifiRaw = if (permissionGranted)
            readWifiIdentity(context) else ""
        val (raw, kind) = when {
            wifiRaw.isNotBlank() -> wifiRaw to "WIFI"
            permissionGranted -> {
                val cell = readCoarseCell(context)
                if (cell.isNotBlank()) cell to "LOCATION"
                else "" to "RANDOM"
            }
            else -> "" to "RANDOM"
        }
        val observed = EnemySourceRules.observe(
            state, EnemySourceRules.hashIdentity(raw), kind, today)
        if (observed != state) onState(observed)
    }
    val today = LocalDate.now().toEpochDay()
    return EnemySourceUiState(
        info = EnemySourceRules.info(state, today),
        lordProgress = EnemySourceRules.lordProgress(state, today),
        permissionGranted = permissionGranted,
        requestPermission = {
            launcher.launch(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    )
}
