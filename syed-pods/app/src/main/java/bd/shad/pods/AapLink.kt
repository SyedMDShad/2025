package bd.shad.pods

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.os.Build
import android.os.ParcelUuid
import kotlinx.coroutines.*
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * The control channel to the AirPods. Android has no public way to open an L2CAP channel on
 * a fixed number (PSM 0x1001) over classic Bluetooth, so the hidden BluetoothSocket constructor is used.
 * On phones whose Bluetooth stack has Google's 2026 fix (Android 17 / One UI 9) this works without root.
 */
class AapLink(
    private val adapter: BluetoothAdapter,
    private val device: BluetoothDevice,
    private val scope: CoroutineScope,
    private val onPacket: (ByteArray) -> Unit,
    private val onState: (State, String) -> Unit
) {
    enum class State { CONNECTING, READY, CLOSED, FAILED }

    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var out: OutputStream? = null
    private var job: Job? = null
    @Volatile var ready = false; private set
    @Volatile private var timedOut = false

    fun start() {
        job = scope.launch(Dispatchers.IO) {
            onState(State.CONNECTING, "Opening control channel")
            val s = try { makeSocket() } catch (t: Throwable) {
                onState(State.FAILED, "This phone's Bluetooth does not allow the control channel (${t.javaClass.simpleName})"); return@launch
            }
            socket = s
            val timer = launch { delay(7000); timedOut = true; runCatching { s.close() } }
            val ok = try {
                s.connect(); true
            } catch (t: Throwable) {
                runCatching { s.close() }
                onState(State.FAILED, if (timedOut) "The AirPods did not answer in time" else reason(t)); false
            } finally { timer.cancel() }
            if (!ok) return@launch
            val input: InputStream; val output: OutputStream
            try { input = s.inputStream; output = s.outputStream } catch (t: Throwable) {
                onState(State.FAILED, reason(t)); return@launch
            }
            out = output
            ready = true
            onState(State.READY, "Connected")
            launch {
                // The AirPods want these in order, with short gaps.
                for (p in listOf(Aap.HANDSHAKE, Aap.FEATURES, Aap.NOTIFY, Aap.KEYS)) { send(p); delay(200) }
                delay(800)
                send(Aap.NOTIFY)
            }
            val buf = ByteArray(1024)
            try {
                while (isActive) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n > 0) runCatching { onPacket(buf.copyOf(n)) }
                }
            } catch (_: Throwable) { }
            ready = false
            runCatching { s.close() }
            onState(State.CLOSED, "Control channel closed")
        }
    }

    private fun reason(t: Throwable): String {
        val m = t.message.orEmpty()
        return when {
            t is TimeoutCancellationException -> "The AirPods did not answer in time"
            m.contains("refused", true) || m.contains("read failed", true) || m.contains("socket might closed", true) ->
                "The phone's Bluetooth stack blocked the control channel"
            else -> "Control channel failed: ${t.javaClass.simpleName}${if (m.isNotBlank()) " ($m)" else ""}"
        }
    }

    fun send(p: ByteArray): Boolean {
        val o = out ?: return false
        return try { synchronized(this) { o.write(p); o.flush() }; true } catch (_: Throwable) { false }
    }

    fun close() {
        ready = false
        runCatching { socket?.close() }
        job?.cancel()
    }

    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun makeSocket(): BluetoothSocket {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { HiddenApiBypass.addHiddenApiExemptions("Landroid/bluetooth/BluetoothSocket;") }
        }
        val uuid = ParcelUuid(UUID.fromString(Aap.SERVICE_UUID))
        val L2CAP = 3
        val psm = Aap.PSM
        val B = Boolean::class.javaPrimitiveType!!
        val I = Int::class.javaPrimitiveType!!
        val tries: List<Pair<Array<Class<*>>, Array<Any>>> = listOf(
            arrayOf<Class<*>>(BluetoothAdapter::class.java, BluetoothDevice::class.java, I, B, B, I, ParcelUuid::class.java) to
                arrayOf<Any>(adapter, device, L2CAP, true, true, psm, uuid),
            arrayOf<Class<*>>(BluetoothDevice::class.java, I, B, B, I, ParcelUuid::class.java) to
                arrayOf<Any>(device, L2CAP, true, true, psm, uuid),
            arrayOf<Class<*>>(BluetoothDevice::class.java, I, I, B, B, I, ParcelUuid::class.java) to
                arrayOf<Any>(device, L2CAP, 1, true, true, psm, uuid),
            arrayOf<Class<*>>(I, I, B, B, BluetoothDevice::class.java, I, ParcelUuid::class.java) to
                arrayOf<Any>(L2CAP, 1, true, true, device, psm, uuid),
            arrayOf<Class<*>>(I, B, B, BluetoothDevice::class.java, I, ParcelUuid::class.java) to
                arrayOf<Any>(L2CAP, true, true, device, psm, uuid)
        )
        var last: Throwable? = null
        for ((types, args) in tries) {
            try {
                val c = BluetoothSocket::class.java.getDeclaredConstructor(*types)
                c.isAccessible = true
                return c.newInstance(*args) as BluetoothSocket
            } catch (t: Throwable) { last = t }
        }
        throw last ?: IllegalStateException("no constructor")
    }
}
