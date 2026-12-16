package dev.wristbridge.pbap

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.util.Log
import dev.wristbridge.ble.Uuids
import java.io.File
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** iPhone contacts and recent calls, cached on the watch. Caller must hold BLUETOOTH_CONNECT. */
class ContactsRepository private constructor(private val context: Context) {
    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    val contacts: StateFlow<List<Contact>> = _contacts
    private val _recent = MutableStateFlow<List<CallEntry>>(emptyList())
    val recent: StateFlow<List<CallEntry>> = _recent
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing
    private val _lastRefreshFailed = MutableStateFlow(false)
    val lastRefreshFailed: StateFlow<Boolean> = _lastRefreshFailed

    private val cache = File(context.filesDir, "contacts.json")
    private val mutex = Mutex()

    init {
        runCatching { load() }.onFailure { Log.w(TAG, "cache unreadable", it) }
    }

    /** Pulls fresh data from the iPhone; keeps the cached copy on failure. Returns false on failure. */
    @SuppressLint("MissingPermission")
    suspend fun refresh(address: String): Boolean = mutex.withLock {
        _refreshing.value = true
        try {
            withContext(Dispatchers.IO) {
                val device = context.getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(address)
                suspend fun <T> session(block: suspend PbapClient.() -> T): T =
                    device.createRfcommSocketToServiceRecord(Uuids.PBAP_PSE).use { socket ->
                        socket.connect()
                        PbapClient { socket.inputStream to socket.outputStream }.block()
                    }
                val contacts = session { pullPhonebook() }.sortedBy { it.name.lowercase() }
                val recent = session { pullCallHistory() }.sortedByDescending { it.time }
                _contacts.value = contacts
                _recent.value = recent
                save(contacts, recent)
            }
            _lastRefreshFailed.value = false
            true
        } catch (e: Exception) {
            Log.w(TAG, "PBAP refresh failed", e)
            _lastRefreshFailed.value = true
            false
        } finally {
            _refreshing.value = false
        }
    }

    private fun save(contacts: List<Contact>, recent: List<CallEntry>) {
        val json = JSONObject()
            .put("contacts", JSONArray(contacts.map { c ->
                JSONObject().put("name", c.name).put("numbers", JSONArray(c.numbers.map { JSONObject().put("label", it.label).put("number", it.number) }))
            }))
            .put("recent", JSONArray(recent.map { r ->
                JSONObject().put("name", r.name).put("number", r.number).put("type", r.type).put("time", r.time?.toString())
            }))
        cache.writeText(json.toString())
    }

    private fun load() {
        if (!cache.exists()) return
        val json = JSONObject(cache.readText())
        _contacts.value = json.getJSONArray("contacts").objects().map { c ->
            Contact(c.getString("name"), c.getJSONArray("numbers").objects().map { Phone(it.getString("label"), it.getString("number")) })
        }
        _recent.value = json.getJSONArray("recent").objects().map { r ->
            CallEntry(
                r.optString("name").takeIf { it.isNotEmpty() && r.has("name") && !r.isNull("name") },
                r.getString("number"),
                r.getString("type"),
                r.optString("time").takeIf { it.isNotEmpty() && !r.isNull("time") }?.let { LocalDateTime.parse(it) },
            )
        }
    }

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    companion object {
        private const val TAG = "ContactsRepository"
        @Volatile private var instance: ContactsRepository? = null

        fun get(context: Context): ContactsRepository =
            instance ?: synchronized(this) { instance ?: ContactsRepository(context.applicationContext).also { instance = it } }
    }
}
