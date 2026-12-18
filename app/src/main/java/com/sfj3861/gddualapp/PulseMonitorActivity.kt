package com.sfj3861.gddualapp

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelUuid
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.util.UUID

private val HR_SERVICE_UUID: UUID = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb")
private val HR_MEASUREMENT_UUID: UUID = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb")
private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

class PulseMonitorActivity : ComponentActivity() {
    private var gatt: BluetoothGatt? = null
    private var scanCallback: ScanCallback? = null
    private val foundDevices = mutableStateListOf<BluetoothDevice>()
    private var bpm by mutableIntStateOf(0)
    private var beatCount by mutableIntStateOf(0)
    private var status by mutableStateOf("Desconectado")
    private var connectedName by mutableStateOf("")
    private var scanning by mutableStateOf(false)
    private val adapter: BluetoothAdapter? by lazy {
        (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppDisplayMode.apply(this)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF101216)) {
                    PulseMonitorScreen(
                        devices = foundDevices,
                        bpm = bpm,
                        beatCount = beatCount,
                        status = status,
                        connectedName = connectedName,
                        scanning = scanning,
                        onScan = { ensurePermissionsAndScan() },
                        onConnect = { connect(it) },
                        onDisconnect = { disconnect() }
                    )
                }
            }
        }
    }

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private fun hasPermissions() = requiredPermissions().all {
        checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) startScan()
        else status = "Permisos Bluetooth no concedidos"
    }

    private fun ensurePermissionsAndScan() {
        if (hasPermissions()) startScan()
        else permissionLauncher.launch(requiredPermissions())
    }

    @Suppress("MissingPermission")
    private fun startScan() {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            status = "Bluetooth no disponible o desactivado"
            return
        }
        foundDevices.clear()
        status = "Buscando pulsómetros BLE…"
        scanning = true
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device
                val advertisesHeartRate = result.scanRecord?.serviceUuids
                    ?.any { it.uuid == HR_SERVICE_UUID } == true
                if (advertisesHeartRate && foundDevices.none { it.address == device.address }) {
                    foundDevices.add(device)
                }
            }
            override fun onScanFailed(errorCode: Int) {
                scanning = false
                status = "Error al buscar dispositivos ($errorCode)"
            }
        }
        scanCallback = callback
        scanner.startScan(callback)
        window.decorView.postDelayed({
            if (scanning) {
                stopScan()
                status = if (foundDevices.isEmpty()) "No se encontraron pulsómetros compatibles"
                else "Selecciona tu pulsómetro"
            }
        }, 12000)
    }

    @Suppress("MissingPermission")
    private fun stopScan() {
        scanCallback?.let { adapter?.bluetoothLeScanner?.stopScan(it) }
        scanCallback = null
        scanning = false
    }

    @Suppress("MissingPermission")
    private fun connect(device: BluetoothDevice) {
        stopScan()
        disconnect()
        connectedName = device.name ?: "Pulsómetro Bluetooth"
        status = "Conectando…"
        gatt = device.connectGatt(this, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, statusCode: Int, newState: Int) {
                runOnUiThread {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        status = "Conectado · buscando servicio cardíaco"
                        g.discoverServices()
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        bpm = 0
                        status = if (statusCode == BluetoothGatt.GATT_SUCCESS) "Desconectado"
                        else "Conexión interrumpida ($statusCode)"
                        connectedName = ""
                        g.close()
                        if (gatt === g) gatt = null
                    }
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, statusCode: Int) {
                val characteristic = g.getService(HR_SERVICE_UUID)?.getCharacteristic(HR_MEASUREMENT_UUID)
                if (statusCode != BluetoothGatt.GATT_SUCCESS || characteristic == null) {
                    runOnUiThread { status = "El dispositivo no ofrece medición cardíaca estándar" }
                    return
                }
                @Suppress("DEPRECATION")
                g.setCharacteristicNotification(characteristic, true)
                val descriptor = characteristic.getDescriptor(CCCD_UUID)
                if (descriptor == null) {
                    runOnUiThread { status = "No se pudo activar la lectura de pulsaciones" }
                    return
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    g.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    g.writeDescriptor(descriptor)
                }
                runOnUiThread { status = "Conectado · esperando pulsaciones" }
            }

            override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                if (characteristic.uuid == HR_MEASUREMENT_UUID) updateBpm(characteristic.value)
            }

            override fun onCharacteristicChanged(
                g: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                if (characteristic.uuid == HR_MEASUREMENT_UUID) updateBpm(value)
            }
        }, BluetoothDevice.TRANSPORT_LE)
    }

    private fun updateBpm(data: ByteArray?) {
        if (data == null || data.size < 2) return
        val flags = data[0].toInt() and 0xFF
        val value = if ((flags and 0x01) != 0 && data.size >= 3) {
            (data[1].toInt() and 0xFF) or ((data[2].toInt() and 0xFF) shl 8)
        } else {
            data[1].toInt() and 0xFF
        }
        runOnUiThread { bpm = value; beatCount++ }
    }

    @Suppress("MissingPermission")
    private fun disconnect() {
        stopScan()
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        bpm = 0
        connectedName = ""
        status = "Desconectado"
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }


    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) AppDisplayMode.apply(this)
    }}

@Composable
private fun PulseMonitorScreen(
    devices: List<BluetoothDevice>,
    bpm: Int,
    beatCount: Int,
    status: String,
    connectedName: String,
    scanning: Boolean,
    onScan: () -> Unit,
    onConnect: (BluetoothDevice) -> Unit,
    onDisconnect: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Pulsómetro Bluetooth", color = Color.White, style = MaterialTheme.typography.headlineMedium)
        Text("Conecta una pulsera o sensor que transmita el perfil Bluetooth estándar de frecuencia cardíaca (BLE Heart Rate).", color = Color(0xFFADB4C0))
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2028))) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(status, color = Color(0xFFADB4C0))
                PulsoHeart(beatCount = beatCount, modifier = Modifier.fillMaxWidth().height(190.dp))
                Text(if (bpm > 0) "$bpm BPM" else "-- BPM", color = Color.White, style = MaterialTheme.typography.displayMedium)
                if (connectedName.isNotBlank()) Text(connectedName, color = Color(0xFF8AB4F8))
                OutlinedButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth()) { Text("Desconectar") }
            }
        }
        Button(onClick = onScan, enabled = !scanning, modifier = Modifier.fillMaxWidth()) {
            Text(if (scanning) "Buscando…" else "Buscar pulsómetros")
        }
        Text("Dispositivos compatibles", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            devices.forEach { device ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onConnect(device) },
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF202733))
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(device.name ?: "Dispositivo BLE", color = Color.White)
                        Text(device.address, color = Color(0xFFADB4C0), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text("La lectura se muestra mientras esta pantalla mantiene la conexión. La integración con la composición del vídeo se añadirá como siguiente paso.", color = Color(0xFF778292), style = MaterialTheme.typography.bodySmall)
    }
}
