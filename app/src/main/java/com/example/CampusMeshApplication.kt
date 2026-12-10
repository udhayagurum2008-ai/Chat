package com.example

import android.app.Application
import com.example.core.crypto.CryptoManager
import com.example.data.db.CampusMeshDatabase
import com.example.data.prefs.UserPreferencesRepository
import com.example.data.repository.ChatRepository
import com.example.mesh.MeshEngine
import com.example.mesh.RoomBlockedKeysStore
import com.example.mesh.RoomDedupeStore
import com.example.mesh.RoomOutboxStore
import com.example.mesh.RoomRelayStore
import com.example.mesh.TinkMeshSignerVerifier
import com.example.mesh.android.HardwareHealthChecker
import com.example.mesh.android.NearbyMeshTransport
import com.example.simulator.MeshSimulator

class AppContainer(application: Application) {
    val appContext = application.applicationContext

    val cryptoManager: CryptoManager = CryptoManager(appContext)
    val userPrefs: UserPreferencesRepository = UserPreferencesRepository(appContext)
    val database: CampusMeshDatabase = CampusMeshDatabase.getInstance(appContext)
    val chatRepository: ChatRepository = ChatRepository(database)
    val meshSimulator: MeshSimulator = MeshSimulator()
    val voiceNoteManager: com.example.media.VoiceNoteManager = com.example.media.VoiceNoteManager(appContext)

    @Volatile
    var cachedDisplayName: String = "Student"

    @Volatile
    var cachedFriendCode: String = ""

    val nearbyTransport: NearbyMeshTransport = NearbyMeshTransport(appContext)
    val dedupeStore: RoomDedupeStore = RoomDedupeStore(database.meshStorageDao())
    val relayStore: RoomRelayStore = RoomRelayStore(database.meshStorageDao())
    val outboxStore: RoomOutboxStore = RoomOutboxStore(database.meshStorageDao())
    val blockedKeysStore: RoomBlockedKeysStore = RoomBlockedKeysStore(database.meshStorageDao())

    val meshEngine: MeshEngine = MeshEngine(
        transport = nearbyTransport,
        crypto = TinkMeshSignerVerifier(cryptoManager),
        dedupeStore = dedupeStore,
        relayStore = relayStore,
        outboxStore = outboxStore,
        blockedKeysStore = blockedKeysStore,
        displayNameProvider = { cachedDisplayName },
        friendCodeProvider = { cachedFriendCode },
        isChargingProvider = { HardwareHealthChecker.isDeviceCharging(appContext) },
    )
}

class CampusMeshApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
