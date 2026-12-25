package com.dreamledger.app.data.backup

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dreamledger.app.core.logging.DreamLogger
import com.dreamledger.app.core.security.KeystoreCrypto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WebDavBackupRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dataStore: DataStore<Preferences>,
    private val crypto: KeystoreCrypto,
    private val webDavClient: WebDavClient,
    private val backupManager: BackupManager
) {
    private object Keys {
        val SERVER_URL = stringPreferencesKey("webdav_server_url")
        val REMOTE_DIR = stringPreferencesKey("webdav_remote_dir")
        val USERNAME = stringPreferencesKey("webdav_username")
        val PASSWORD_ENC = stringPreferencesKey("webdav_password_enc")
        val LAST_SYNC_AT = longPreferencesKey("webdav_last_sync_at")
    }

    private val fileTimestampFormatter = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")

    val configFlow: Flow<WebDavConfig> = dataStore.data.map { prefs ->
        WebDavConfig(
            serverUrl = prefs[Keys.SERVER_URL].orEmpty(),
            remoteDir = prefs[Keys.REMOTE_DIR]?.ifBlank { "DreamLedger" } ?: "DreamLedger",
            username = prefs[Keys.USERNAME].orEmpty(),
            password = crypto.decrypt(prefs[Keys.PASSWORD_ENC].orEmpty()),
            lastSyncAt = prefs[Keys.LAST_SYNC_AT] ?: 0L
        )
    }

    suspend fun saveConfig(
        serverUrl: String,
        remoteDir: String,
        username: String,
        password: String
    ) {
        val encrypted = if (password.isNotEmpty()) crypto.encrypt(password) else ""
        dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = serverUrl.trim()
            prefs[Keys.REMOTE_DIR] = remoteDir.trim().ifEmpty { "DreamLedger" }
            prefs[Keys.USERNAME] = username.trim()
            prefs[Keys.PASSWORD_ENC] = encrypted
        }
        DreamLogger.i("WebDAV", "Saved WebDAV configuration (dir=${remoteDir.trim().ifEmpty { "DreamLedger" }})", alwaysRecord = true)
    }

    suspend fun testConnection(overrideConfig: WebDavConfig? = null) {
        val cfg = overrideConfig ?: configFlow.first()
        webDavClient.testConnection(cfg)
        DreamLogger.i("WebDAV", "Connection test succeeded", alwaysRecord = true)
    }

    suspend fun uploadBackupNow(): String {
        val cfg = configFlow.first()
        require(cfg.isConfigured) { "请先配置 WebDAV 账号信息" }
        val json = backupManager.exportToJson()
        val fileName = "DreamLedger_${LocalDateTime.now().format(fileTimestampFormatter)}.json"
        webDavClient.uploadJson(cfg, fileName, json)
        dataStore.edit { it[Keys.LAST_SYNC_AT] = System.currentTimeMillis() }
        DreamLogger.i("WebDAV", "Uploaded backup $fileName (${json.length} bytes)", alwaysRecord = true)
        return fileName
    }

    suspend fun listRemoteBackups(): List<WebDavBackupFile> {
        val cfg = configFlow.first()
        require(cfg.isConfigured) { "请先配置 WebDAV 账号信息" }
        val list = webDavClient.listBackups(cfg)
        DreamLogger.i("WebDAV", "Listed ${list.size} remote backup(s)")
        return list
    }

    /**
     * Downloads and validates a remote backup JSON, saves a local pre-restore safety snapshot,
     * and then atomically restores the Room database.
     */
    suspend fun restoreFromRemote(file: WebDavBackupFile): Int {
        val cfg = configFlow.first()
        require(cfg.isConfigured) { "请先配置 WebDAV 账号信息" }
        val remoteJson = webDavClient.downloadJson(cfg, file.remoteUrl)
        // Validate schema before modifying local database
        BackupSerializer.decode(remoteJson)
        saveSafetySnapshot()
        val count = backupManager.importFromJson(remoteJson)
        dataStore.edit { it[Keys.LAST_SYNC_AT] = System.currentTimeMillis() }
        DreamLogger.i("WebDAV", "Restored ${file.fileName} ($count transactions)", alwaysRecord = true)
        return count
    }

    private suspend fun saveSafetySnapshot() = withContext(Dispatchers.IO) {
        runCatching {
            val currentJson = backupManager.exportToJson()
            val dir = File(context.filesDir, "backups").apply { mkdirs() }
            File(dir, "pre_restore_safety.json").writeText(currentJson, Charsets.UTF_8)
        }.onFailure { err ->
            DreamLogger.w("WebDAV", "Could not write pre-restore safety snapshot", err)
        }
    }
}
