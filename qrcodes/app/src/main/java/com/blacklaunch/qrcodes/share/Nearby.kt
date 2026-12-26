package com.blacklaunch.qrcodes.share

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.annotation.RequiresApi
import com.blacklaunch.qrcodes.data.Exchange
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.Closeable
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Що зараз відбувається з передаванням поруч. */
sealed interface NearbyState {
    data object Preparing : NearbyState
    /** Отримувач готовий: показуємо QR [text]. */
    data class Waiting(val text: String) : NearbyState
    data object Searching : NearbyState
    data class Moving(val part: Float) : NearbyState
    data class Received(val file: File) : NearbyState
    data object Sent : NearbyState
    data class Failed(val why: Trouble) : NearbyState
}

enum class Trouble { Unsupported, LocationOff, NotFound, Lost, NoFile }

object Nearby {
    /** Прямий канал Bluetooth є з Android 10; старішим лишається файл. */
    fun supported(context: Context): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) && adapter(context) != null

    fun adapter(context: Context) = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun isOn(context: Context): Boolean = adapter(context)?.isEnabled == true

    /** Дозволи, про які треба спитати. Геолокацію Android 10–11 вимагає лише для пошуку (отримувачу не треба). */
    fun permissions(sending: Boolean): List<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (sending) listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            else listOf(Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
        sending -> listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        else -> emptyList()
    }

    internal const val TAG = "GlyphNearby"
}

/** Отримувач: чекає одного відправника, який відсканував його QR. */
@RequiresApi(Build.VERSION_CODES.Q)
@SuppressLint("MissingPermission")
class NearbyReceiver(private val context: Context) : Closeable {
    private val flow = MutableStateFlow<NearbyState>(NearbyState.Preparing)
    val state: StateFlow<NearbyState> = flow

    private val adapter = Nearby.adapter(context)
    @Volatile private var closed = false
    @Volatile private var server: BluetoothServerSocket? = null
    @Volatile private var socket: BluetoothSocket? = null
    private val advertising = object : AdvertiseCallback() {
        override fun onStartFailure(errorCode: Int) {
            Log.w(Nearby.TAG, "advertise failed: $errorCode")
            if (errorCode != ADVERTISE_FAILED_ALREADY_STARTED) fail(Trouble.Unsupported)
        }
    }

    fun start() = Thread(::run, "glyph-receive").start()

    private fun run() {
        try {
            val advertiser = adapter?.bluetoothLeAdvertiser ?: return fail(Trouble.Unsupported)
            val door = adapter.listenUsingInsecureL2capChannel()
            server = door
            if (closed) return close()
            val invite = Invite.create(door.psm)
            advertiser.startAdvertising(
                AdvertiseSettings.Builder().setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH).setConnectable(true).build(),
                AdvertiseData.Builder().addServiceUuid(ParcelUuid(invite.id)).build(),
                advertising,
            )
            flow.value = NearbyState.Waiting(invite.text)
            while (!closed) {
                val guest = door.accept()
                socket = guest
                val channel = SealedChannel(guest.inputStream, guest.outputStream, invite.key, sender = false)
                // Під'єднався хтось без ключа (чи зв'язок одразу впав) — чекаємо далі, QR той самий.
                val size = runCatching { Protocol.greet(channel, Exchange.MAX_BYTES) }.getOrElse {
                    Log.w(Nearby.TAG, "greeting failed", it)
                    runCatching { guest.close() }
                    null
                } ?: continue
                stopAdvertising()
                flow.value = NearbyState.Moving(0f)
                val file = Exchange.tempFile(context, "received.glyph")
                file.outputStream().buffered().use { out -> Protocol.receive(channel, size, out) { flow.value = NearbyState.Moving(it) } }
                // Відправник закриє сам, щойно прочитає «отримано»; закрити першим — відповідь могла б не дійти.
                runCatching { guest.inputStream.read() }
                flow.value = NearbyState.Received(file)
                close()
            }
        } catch (e: Exception) {
            Log.w(Nearby.TAG, "receive failed", e)
            if (!closed) fail(Trouble.Lost)
        }
    }

    private fun fail(why: Trouble) {
        if (closed) return
        flow.value = NearbyState.Failed(why)
        close()
    }

    private fun stopAdvertising() {
        runCatching { adapter?.bluetoothLeAdvertiser?.stopAdvertising(advertising) }
    }

    override fun close() {
        closed = true
        stopAdvertising()
        runCatching { server?.close() }
        runCatching { socket?.close() }
    }
}

/** Відправник: знаходить телефон із запрошення й передає файл. */
@RequiresApi(Build.VERSION_CODES.Q)
@SuppressLint("MissingPermission")
class NearbySender(private val context: Context, private val invite: Invite, private val file: File) : Closeable {
    private val flow = MutableStateFlow<NearbyState>(NearbyState.Searching)
    val state: StateFlow<NearbyState> = flow

    private val adapter = Nearby.adapter(context)
    @Volatile private var closed = false
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var gatt: BluetoothGatt? = null

    fun start() = Thread(::run, "glyph-send").start()

    private fun run() {
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
                (context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager)?.isLocationEnabled == false
            ) return fail(Trouble.LocationOff)
            val device = find() ?: return fail(Trouble.NotFound)
            val line = connect(device) ?: return fail(Trouble.Lost)
            flow.value = NearbyState.Moving(0f)
            val channel = SealedChannel(line.inputStream, line.outputStream, invite.key, sender = true)
            file.inputStream().use { Protocol.send(channel, it, file.length()) { part -> flow.value = NearbyState.Moving(part) } }
            flow.value = NearbyState.Sent
            close()
        } catch (e: Exception) {
            Log.w(Nearby.TAG, "send failed", e)
            fail(Trouble.Lost)
        }
    }

    private fun find(): BluetoothDevice? {
        val scanner = adapter?.bluetoothLeScanner ?: return null
        val found = AtomicReference<BluetoothDevice?>()
        val done = CountDownLatch(1)
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                if (found.compareAndSet(null, result.device)) done.countDown()
            }

            override fun onScanFailed(errorCode: Int) {
                Log.w(Nearby.TAG, "scan failed: $errorCode")
                done.countDown()
            }
        }
        scanner.startScan(
            listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(invite.id)).build()),
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),
            callback,
        )
        try {
            val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(FIND_SECONDS)
            while (!closed && System.nanoTime() < end && !done.await(200, TimeUnit.MILLISECONDS)) Unit
        } finally {
            runCatching { scanner.stopScan(callback) }
        }
        return found.get()
    }

    private fun connect(device: BluetoothDevice): BluetoothSocket? {
        // Звичайне з'єднання поруч — лише щоб попросити швидкий режим (2M, короткі паузи). Не вийшло — підемо без нього.
        val ready = CountDownLatch(1)
        gatt = device.connectGatt(context, false, object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                    g.setPreferredPhy(BluetoothDevice.PHY_LE_2M_MASK, BluetoothDevice.PHY_LE_2M_MASK, BluetoothDevice.PHY_OPTION_NO_PREFERRED)
                }
                ready.countDown()
            }
        }, BluetoothDevice.TRANSPORT_LE)
        ready.await(FAST_SECONDS, TimeUnit.SECONDS)
        repeat(TRIES) { n ->
            if (closed) return null
            val line = device.createInsecureL2capChannel(invite.psm)
            socket = line
            runCatching { line.connect() }.onSuccess { return line }.onFailure {
                Log.w(Nearby.TAG, "connect ${n + 1} failed", it)
                runCatching { line.close() }
                Thread.sleep(400)
            }
        }
        return null
    }

    private fun fail(why: Trouble) {
        if (closed) return
        flow.value = NearbyState.Failed(why)
        close()
    }

    override fun close() {
        closed = true
        runCatching { socket?.close() }
        runCatching { gatt?.disconnect() }
        runCatching { gatt?.close() }
    }

    private companion object {
        const val FIND_SECONDS = 25L
        const val FAST_SECONDS = 6L
        const val TRIES = 3
    }
}
