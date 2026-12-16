package dev.wristbridge.link

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Encrypted L2CAP channel for bulk data (files, camera preview). The iPhone reads the PSM from GATT. */
@SuppressLint("MissingPermission")
class L2capServer(private val context: Context, private val scope: CoroutineScope) {
    private val _frames = MutableSharedFlow<Frame>(extraBufferCapacity = 64)
    val frames: SharedFlow<Frame> = _frames
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private var serverSocket: BluetoothServerSocket? = null
    @Volatile private var socket: BluetoothSocket? = null
    private val writeLock = Mutex()

    /** Opens the listening socket and returns its PSM, or 0 if L2CAP isn't available. */
    fun start(): Int {
        val server = runCatching { context.getSystemService(BluetoothManager::class.java).adapter.listenUsingL2capChannel() }
            .onFailure { Log.w(TAG, "listen failed", it) }.getOrNull() ?: return 0
        serverSocket = server
        scope.launch(Dispatchers.IO) {
            while (true) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                socket?.close()
                socket = client
                _connected.value = true
                launch(Dispatchers.IO) { readLoop(client) }
            }
        }
        return server.psm
    }

    private suspend fun readLoop(client: BluetoothSocket) {
        try {
            val input = client.inputStream
            while (true) _frames.emit(readFrame(input))
        } catch (e: Exception) {
            Log.i(TAG, "bulk channel closed: ${e.message}")
        } finally {
            if (socket === client) {
                socket = null
                _connected.value = false
            }
            runCatching { client.close() }
        }
    }

    /** False when no iPhone is connected on the bulk channel or the write failed. */
    suspend fun send(frame: Frame): Boolean = writeLock.withLock {
        val s = socket ?: return false
        withContext(Dispatchers.IO) { runCatching { writeFrame(s.outputStream, frame) }.isSuccess }
    }

    fun stop() {
        runCatching { socket?.close() }
        runCatching { serverSocket?.close() }
    }

    private companion object {
        const val TAG = "L2capServer"
    }
}
