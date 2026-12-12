package com.rk.ssh

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.rk.utils.application
import com.rk.utils.logError
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Persists the user's SSH connections as a JSON file inside the app's private storage.
 *
 * Connections are keyed by [SshConnection.id] because [SshFileObject] instances only keep the id and are restored from
 * disk (drawer persistence) before anything else has a chance to reconnect.
 */
object SshConnectionStore {

    private const val FILE_NAME = "connections.json"
    private const val DIR_NAME = "ssh"

    private val gson = Gson()
    private val connectionListType = object : TypeToken<List<SshConnection>>() {}.type

    private val _connections = MutableStateFlow<List<SshConnection>>(emptyList())
    val connections: StateFlow<List<SshConnection>> = _connections.asStateFlow()

    private var loaded = false

    private fun storeFile(): File? {
        val context = application ?: return null
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, FILE_NAME)
    }

    @Synchronized
    fun load() {
        if (loaded) return
        loaded = true

        val file = storeFile() ?: return
        if (!file.exists()) return

        runCatching {
                val json = file.readText()
                if (json.isBlank()) {
                    emptyList()
                } else {
                    gson.fromJson<List<SshConnection>>(json, connectionListType) ?: emptyList()
                }
            }
            .onSuccess { list -> _connections.value = list }
            .onFailure { logError(it) }
    }

    fun get(id: String): SshConnection? = _connections.value.firstOrNull { it.id == id }

    fun save(connection: SshConnection) {
        _connections.update { current ->
            val index = current.indexOfFirst { it.id == connection.id }
            if (index == -1) {
                current + connection
            } else {
                current.toMutableList().apply { set(index, connection) }
            }
        }
        persist()
    }

    fun delete(id: String) {
        _connections.update { current -> current.filterNot { it.id == id } }
        persist()
    }

    @Synchronized
    private fun persist() {
        val file = storeFile() ?: return

        runCatching { file.writeText(gson.toJson(_connections.value, connectionListType)) }
            .onFailure { logError(it) }
    }
}
