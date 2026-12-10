package com.example.mesh

import com.example.core.backup.BackupConversationSnapshot
import com.example.core.backup.BackupMessageSnapshot
import com.example.core.backup.BackupProfileSnapshot
import com.example.core.backup.BackupStudyNoteSnapshot
import com.example.core.backup.CampusBackupPayload
import com.example.core.backup.EncryptedBackupManager
import com.example.core.crypto.GroupCrypto
import com.google.crypto.tink.HybridDecrypt
import com.google.crypto.tink.HybridEncrypt
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.PublicKeySign
import com.google.crypto.tink.PublicKeyVerify
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.hybrid.HybridConfig
import com.google.crypto.tink.signature.SignatureConfig
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

/**
 * Pure-JVM Tink Ed25519 signer/verifier so unit tests exercise real cryptographic signatures
 * without requiring Android Keystore or an emulator.
 */
private class JvmTinkSigner(val shortId: String) : MeshSignerVerifier {
    private val privateHandle = KeysetHandle.generateNew(KeyTemplates.get("ED25519"))
    private val publicBytes = TinkProtoKeysetFormat.serializeKeysetWithoutSecret(privateHandle.publicKeysetHandle)
    private val publicB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(publicBytes)

    private val hybridPrivateHandle = KeysetHandle.generateNew(
        KeyTemplates.get("DHKEM_X25519_HKDF_SHA256_HKDF_SHA256_AES_256_GCM"),
    )
    private val hybridPublicBytes = TinkProtoKeysetFormat.serializeKeysetWithoutSecret(
        hybridPrivateHandle.publicKeysetHandle,
    )
    private val hybridPublicB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(hybridPublicBytes)

    override suspend fun getPublicKeyBase64(): String = publicB64
    override suspend fun getShortDeviceId(): String = shortId
    override suspend fun getEncryptionPublicKeyBase64(): String = hybridPublicB64

    override suspend fun signBase64(data: ByteArray): String {
        val sig = privateHandle.getPrimitive(PublicKeySign::class.java).sign(data)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(sig)
    }

    override suspend fun verifyBase64(
        publicKeyBase64: String,
        signatureBase64: String,
        data: ByteArray,
    ): Boolean {
        if (publicKeyBase64.isBlank() || signatureBase64.isBlank()) return false
        return runCatching {
            val pub = Base64.getUrlDecoder().decode(publicKeyBase64)
            val sig = Base64.getUrlDecoder().decode(signatureBase64)
            val handle = TinkProtoKeysetFormat.parseKeysetWithoutSecret(pub)
            handle.getPrimitive(PublicKeyVerify::class.java).verify(sig, data)
            true
        }.getOrDefault(false)
    }

    override suspend fun encryptForPeerBase64(
        recipientEncPubKeyBase64: String,
        plaintext: ByteArray,
        contextInfo: ByteArray,
    ): String? {
        if (recipientEncPubKeyBase64.isBlank()) return null
        return runCatching {
            val pub = Base64.getUrlDecoder().decode(recipientEncPubKeyBase64)
            val handle = TinkProtoKeysetFormat.parseKeysetWithoutSecret(pub)
            val ct = handle.getPrimitive(HybridEncrypt::class.java).encrypt(plaintext, contextInfo)
            Base64.getUrlEncoder().withoutPadding().encodeToString(ct)
        }.getOrNull()
    }

    override suspend fun decryptFromPeerBase64(
        ciphertextBase64: String,
        contextInfo: ByteArray,
    ): ByteArray? = runCatching {
        val ct = Base64.getUrlDecoder().decode(ciphertextBase64)
        hybridPrivateHandle.getPrimitive(HybridDecrypt::class.java).decrypt(ct, contextInfo)
    }.getOrNull()
}

/**
 * In-memory virtual phone network connecting multiple MeshEngine instances with arbitrary
 * graph links (e.g. A <-> B <-> C multi-hop chains).
 */
private class InMemoryMeshNetwork {
    private val transports = ConcurrentHashMap<String, VirtualTransport>()

    fun createTransport(phoneId: String): VirtualTransport {
        val t = VirtualTransport(phoneId, this)
        transports[phoneId] = t
        return t
    }

    fun connect(phoneA: String, phoneB: String) {
        val ta = transports[phoneA] ?: return
        val tb = transports[phoneB] ?: return
        ta.registerPeer(phoneB, tb.endpointName)
        tb.registerPeer(phoneA, ta.endpointName)
    }

    fun disconnect(phoneA: String, phoneB: String) {
        transports[phoneA]?.dropPeer(phoneB)
        transports[phoneB]?.dropPeer(phoneA)
    }

    internal fun deliver(fromPhone: String, toPhone: String, bytes: ByteArray): Boolean {
        val target = transports[toPhone] ?: return false
        return target.receiveFrom(fromPhone, bytes)
    }

    class VirtualTransport(
        private val phoneId: String,
        private val network: InMemoryMeshNetwork,
    ) : MeshTransport {
        private val _events = MutableSharedFlow<TransportEvent>(extraBufferCapacity = 256)
        override val events: Flow<TransportEvent> = _events.asSharedFlow()

        @Volatile
        var endpointName: String = "$phoneId|1|BLE"
            private set

        private val connected = ConcurrentHashMap.newKeySet<String>()
        val sentFramesCount = java.util.concurrent.atomic.AtomicInteger(0)

        override fun start(endpointName: String, maxActiveLinks: Int) {
            this.endpointName = endpointName
        }

        override fun stop() {
            connected.clear()
        }

        override fun updateMaxLinks(maxActiveLinks: Int) {}

        override fun sendBytes(endpointId: String, bytes: ByteArray): Boolean {
            if (endpointId !in connected) return false
            sentFramesCount.incrementAndGet()
            return network.deliver(phoneId, endpointId, bytes)
        }

        override fun disconnect(endpointId: String) {
            dropPeer(endpointId)
        }

        override fun rotateNeighbors() {}

        fun registerPeer(peerPhoneId: String, peerEndpointName: String) {
            if (connected.add(peerPhoneId)) {
                _events.tryEmit(TransportEvent.PeerConnected(peerPhoneId, peerEndpointName))
            }
        }

        fun dropPeer(peerPhoneId: String) {
            if (connected.remove(peerPhoneId)) {
                _events.tryEmit(TransportEvent.PeerDisconnected(peerPhoneId))
            }
        }

        fun receiveFrom(fromPhoneId: String, bytes: ByteArray): Boolean {
            if (fromPhoneId !in connected) return false
            return _events.tryEmit(TransportEvent.BytesReceived(fromPhoneId, bytes))
        }
    }
}

class MeshEngineTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun registerTink() {
            SignatureConfig.register()
            HybridConfig.register()
        }
    }

    private fun makePhone(
        network: InMemoryMeshNetwork,
        id: String,
        dedupeCap: Int = MeshConstants.DEDUPE_MAX_IDS,
        relayPolicy: RelayPolicy = RelayPolicy.ALWAYS,
        isCharging: () -> Boolean = { true },
        clock: () -> Long = { System.currentTimeMillis() },
        syncBudget: Int = MeshConstants.DEFAULT_SYNC_BYTE_BUDGET,
        relayCapBytes: Long = 200L * 1024L * 1024L,
    ): VirtualPhoneHarness {
        val signer = JvmTinkSigner(id)
        val transport = network.createTransport(id)
        val dedupe = InMemoryDedupeStore(dedupeCap)
        val relay = InMemoryRelayStore()
        val outbox = InMemoryOutboxStore()
        val blocked = InMemoryBlockedKeysStore()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val engine = MeshEngine(
            transport = transport,
            crypto = signer,
            dedupeStore = dedupe,
            relayStore = relay,
            outboxStore = outbox,
            blockedKeysStore = blocked,
            displayNameProvider = { "User-$id" },
            friendCodeProvider = { "$id-1234" },
            isChargingProvider = isCharging,
            clock = clock,
            scope = scope,
        )
        engine.updateConfig(
            MeshConfig(
                relayPolicy = relayPolicy,
                relayStorageCapBytes = relayCapBytes,
                maxActiveLinks = 4,
                syncByteBudget = syncBudget,
            ),
        )
        return VirtualPhoneHarness(id, signer, transport, dedupe, relay, outbox, blocked, engine)
    }

    private data class VirtualPhoneHarness(
        val id: String,
        val signer: JvmTinkSigner,
        val transport: InMemoryMeshNetwork.VirtualTransport,
        val dedupe: InMemoryDedupeStore,
        val relay: InMemoryRelayStore,
        val outbox: InMemoryOutboxStore,
        val blocked: InMemoryBlockedKeysStore,
        val engine: MeshEngine,
    )

    @Test
    fun testDedupeSuppressesDuplicatesAndEnforcesCap() = runBlocking {
        val store = InMemoryDedupeStore(maxCapacity = 5)
        for (i in 1..7) {
            store.record("env_$i", i.toLong())
        }
        assertEquals(5, store.size())
        assertFalse(store.contains("env_1"))
        assertFalse(store.contains("env_2"))
        assertTrue(store.contains("env_3"))
        assertTrue(store.contains("env_7"))

        // Verify engine rejects duplicate envelope on second arrival
        val net = InMemoryMeshNetwork()
        val sender = JvmTinkSigner("SEND")
        val receiver = makePhone(net, "RECV")
        val now = 1_700_000_000_000L
        val env = signEnvelope(
            signer = sender,
            id = "dup-1",
            recipientId = receiver.signer.getPublicKeyBase64(),
            createdAt = now,
            expiresAt = now + 60_000L,
            payload = "hello",
        )
        val phoneWithFixedClock = makePhone(net, "RECV2", clock = { now })
        assertTrue(phoneWithFixedClock.engine.processIncomingEnvelope(env, "ep1"))
        assertFalse(phoneWithFixedClock.engine.processIncomingEnvelope(env, "ep2"))
    }

    @Test
    fun testSignatureVerificationRejectsTamperedUnsignedFutureSkewOversizedAndBlocked() = runBlocking {
        val now = 1_700_000_000_000L
        val net = InMemoryMeshNetwork()
        val alice = JvmTinkSigner("ALIC")
        val bob = makePhone(net, "BOB", clock = { now })
        val bobPub = bob.signer.getPublicKeyBase64()

        // 1. Valid signed envelope -> accepted
        val valid = signEnvelope(alice, "ok-1", bobPub, now, now + 60_000L, "authentic")
        assertTrue(bob.engine.processIncomingEnvelope(valid, "epA"))

        // 2. Tampered payload -> rejected
        val tampered = valid.copy(id = "ok-2", payload = "tampered")
        assertFalse(bob.engine.processIncomingEnvelope(tampered, "epA"))

        // 3. Unsigned -> rejected
        val unsigned = valid.copy(id = "ok-3", signature = "")
        assertFalse(bob.engine.processIncomingEnvelope(unsigned, "epA"))

        // 4. Expired -> rejected
        val expired = signEnvelope(alice, "exp-1", bobPub, now - 10_000L, now - 1L, "old")
        assertFalse(bob.engine.processIncomingEnvelope(expired, "epA"))

        // 5. Timestamp > 5 minutes in the future -> rejected
        val futureSkew = signEnvelope(
            alice,
            "fut-1",
            bobPub,
            now + MeshConstants.MAX_FUTURE_SKEW_MS + 10_000L,
            now + 600_000L,
            "from-future",
        )
        assertFalse(bob.engine.processIncomingEnvelope(futureSkew, "epA"))

        // 6. Oversized > MAX_ENVELOPE_BYTES -> rejected
        val huge = signEnvelope(
            alice,
            "big-1",
            bobPub,
            now,
            now + 60_000L,
            "A".repeat(MeshConstants.MAX_ENVELOPE_BYTES + 1_024),
        )
        assertFalse(bob.engine.processIncomingEnvelope(huge, "epA"))

        // 7. Blocked sender key -> rejected
        bob.blocked.block(alice.getPublicKeyBase64())
        val fromBlocked = signEnvelope(alice, "blk-1", bobPub, now, now + 60_000L, "blocked")
        assertFalse(bob.engine.processIncomingEnvelope(fromBlocked, "epA"))
    }

    @Test
    fun testTtlDecrementsAndDropsAtZero() = runBlocking {
        val now = 1_700_000_000_000L
        val net = InMemoryMeshNetwork()
        val sender = JvmTinkSigner("SND1")
        val relay = makePhone(net, "RLY1", clock = { now })

        // TTL = 3 -> stored in relay with TTL = 2
        val envTtl3 = signEnvelope(sender, "ttl-3", "SOME_OTHER_KEY", now, now + 60_000L, "hop", ttl = 3)
        assertTrue(relay.engine.processIncomingEnvelope(envTtl3, "epS"))
        val stored = relay.relay.get("ttl-3")
        assertNotNull(stored)
        assertEquals(2, stored!!.ttl)

        // TTL = 1 -> accepted into dedupe, NOT stored/forwarded further because TTL exhausted
        val envTtl1 = signEnvelope(sender, "ttl-1", "SOME_OTHER_KEY", now, now + 60_000L, "last-hop", ttl = 1)
        assertTrue(relay.engine.processIncomingEnvelope(envTtl1, "epS"))
        assertNull(relay.relay.get("ttl-1"))
    }

    @Test
    fun testPerSenderRateLimitBlocksAboveTenPerMinute() = runBlocking {
        var fakeClock = 1_700_000_000_000L
        val net = InMemoryMeshNetwork()
        val spammer = JvmTinkSigner("SPAM")
        val relay = makePhone(net, "RLY2", clock = { fakeClock })

        for (i in 1..10) {
            val env = signEnvelope(spammer, "rate-$i", "DEST", fakeClock, fakeClock + 120_000L, "m$i")
            assertTrue("Message $i should pass rate limit", relay.engine.processIncomingEnvelope(env, "ep"))
        }

        // 11th within same minute -> rate-limited!
        val eleventh = signEnvelope(spammer, "rate-11", "DEST", fakeClock, fakeClock + 120_000L, "m11")
        assertFalse("11th message within 1 min must be dropped", relay.engine.processIncomingEnvelope(eleventh, "ep"))

        // Advance clock by 61 seconds -> bucket resets and 12th succeeds!
        fakeClock += 61_000L
        val twelfth = signEnvelope(spammer, "rate-12", "DEST", fakeClock, fakeClock + 120_000L, "m12")
        assertTrue("Message after window reset should pass", relay.engine.processIncomingEnvelope(twelfth, "ep"))
    }

    @Test
    fun testMultiHopRelayAndReceiptFloodPrunesRelayCopies() = runBlocking {
        val net = InMemoryMeshNetwork()
        val phoneA = makePhone(net, "PHNA")
        val phoneB = makePhone(net, "PHNB") // Relay in the middle
        val phoneC = makePhone(net, "PHNC")

        val deliveredToC = mutableListOf<MeshEnvelope>()
        val receiptsAtA = mutableListOf<DeliveryReceiptEvent>()

        val collectJob1 = launch { phoneC.engine.deliveredToMe.collect { deliveredToC.add(it) } }
        val collectJob2 = launch { phoneA.engine.deliveryReceipts.collect { receiptsAtA.add(it) } }

        phoneA.engine.start()
        phoneB.engine.start()
        phoneC.engine.start()

        // Connect A <-> B first (C is out of range)
        net.connect("PHNA", "PHNB")
        repeat(20) {
            if (phoneA.engine.snapshot.value.directNearbyCount >= 1 &&
                phoneB.engine.snapshot.value.directNearbyCount >= 1
            ) return@repeat
            delay(50L)
        }

        // A sends a DM addressed to C; it travels A -> B and waits in B's store-and-forward relay store
        val sentEnv = phoneA.engine.enqueueOutgoing(
            type = EnvelopeType.DM,
            recipientId = phoneC.signer.getPublicKeyBase64(),
            payload = """{"text":"Meet at Library","senderName":"A","friendCode":"PHNA-1234"}""",
            conversationId = "conv_c",
            messageId = "msg_1",
        )
        repeat(20) {
            if (phoneB.relay.get(sentEnv.id) != null) return@repeat
            delay(50L)
        }

        assertNotNull("Relay B should hold message for C in store-and-forward", phoneB.relay.get(sentEnv.id))
        assertEquals("C has not met B yet", 0, deliveredToC.size)

        // Now B walks near C (connect B <-> C while A <-> B stays linked) -> gossip delta sync delivers to C!
        net.connect("PHNB", "PHNC")
        repeat(30) {
            if (deliveredToC.any { it.id == sentEnv.id } &&
                receiptsAtA.any { it.originalEnvelopeId == sentEnv.id } &&
                phoneB.relay.get(sentEnv.id) == null
            ) return@repeat
            delay(50L)
        }

        assertTrue("C must receive A's message via relay B", deliveredToC.any { it.id == sentEnv.id })
        assertTrue("A must receive signed RECEIPT flooded back from C via B", receiptsAtA.any { it.originalEnvelopeId == sentEnv.id })
        assertNull("Relay B must drop its stored copy once signed RECEIPT arrives", phoneB.relay.get(sentEnv.id))

        collectJob1.cancel()
        collectJob2.cancel()
        phoneA.engine.stop()
        phoneB.engine.stop()
        phoneC.engine.stop()
    }

    @Test
    fun testDeltaSyncTransfersMissingInPriorityOrderWithinByteBudget() = runBlocking {
        val net = InMemoryMeshNetwork()
        // Tight budget so only SOS (priority 100) fits, not STATUS (priority 30)
        val phoneA = makePhone(net, "SYNA", syncBudget = 1_200)
        val phoneB = makePhone(net, "SYNB", syncBudget = 1_200)

        val deliveredAtB = mutableListOf<MeshEnvelope>()
        val job = launch { phoneB.engine.deliveredToMe.collect { deliveredAtB.add(it) } }

        phoneA.engine.start()
        phoneB.engine.start()

        val statusEnv = phoneA.engine.enqueueOutgoing(
            type = EnvelopeType.STATUS,
            recipientId = "*",
            payload = "S".repeat(500),
            priority = EnvelopeType.STATUS.defaultPriority,
        )
        val sosEnv = phoneA.engine.enqueueOutgoing(
            type = EnvelopeType.SOS,
            recipientId = "*",
            payload = "EMERGENCY_TEST",
            priority = EnvelopeType.SOS.defaultPriority,
        )

        // Now A and B meet -> delta sync must prioritize SOS over lower-priority STATUS within byte budget
        net.connect("SYNA", "SYNB")
        delay(400L)

        assertTrue("SOS (priority 100) must sync first within tight byte budget", deliveredAtB.any { it.id == sosEnv.id })
        assertFalse("Large low-priority STATUS should wait when budget is exhausted", deliveredAtB.any { it.id == statusEnv.id })

        job.cancel()
        phoneA.engine.stop()
        phoneB.engine.stop()
    }

    @Test
    fun testHelpTheMeshPolicyRespectsChargingAndStorageCap() = runBlocking {
        val now = 1_700_000_000_000L
        val net = InMemoryMeshNetwork()
        val sender = JvmTinkSigner("PWR1")
        var charging = false
        val relay = makePhone(
            net,
            "PWR2",
            relayPolicy = RelayPolicy.ONLY_WHILE_CHARGING,
            isCharging = { charging },
            clock = { now },
            relayCapBytes = 1_000L,
        )

        // Unplugged -> ONLY_WHILE_CHARGING must NOT store relayed envelopes for others
        val env1 = signEnvelope(sender, "pwr-1", "OTHER", now, now + 60_000L, "X".repeat(400))
        relay.engine.processIncomingEnvelope(env1, "ep1")
        assertNull("Unplugged phone should not store relay items under ONLY_WHILE_CHARGING", relay.relay.get("pwr-1"))

        // Plugged in -> relays & enforces 1,000-byte storage cap by evicting lowest priority
        charging = true
        val envLow = signEnvelope(sender, "pwr-low", "OTHER", now, now + 60_000L, "L".repeat(450), priority = 20)
        val envHigh = signEnvelope(sender, "pwr-high", "OTHER", now, now + 60_000L, "H".repeat(450), priority = 90)
        relay.engine.processIncomingEnvelope(envLow, "ep1")
        relay.engine.processIncomingEnvelope(envHigh, "ep1")
        assertTrue(relay.relay.totalBytes() <= 1_000L)
        assertNotNull("High priority item must survive storage cap pruning", relay.relay.get("pwr-high"))
    }

    @Test
    fun testChunkReassemblerVerifiesSha256AndHandlesOutOfOrderAndResume() {
        val original = ByteArray(100_000) { idx -> (idx * 31 % 251).toByte() }
        val chunks = FileChunker.split(fileId = "pdf_notes_1", bytes = original, chunkSize = 32 * 1024)
        assertEquals(4, chunks.size) // 32K + 32K + 32K + 4K

        val reassembler = ChunkReassembler(
            fileId = "pdf_notes_1",
            totalChunks = chunks.size,
            expectedFileSha256Hex = chunks.first().fileSha256Hex,
        )

        // Deliver out of order: chunk 2, then corrupted chunk 1 (rejected), then missing list check (resume!)
        assertEquals(ChunkAcceptResult.ACCEPTED_IN_PROGRESS, reassembler.addChunk(chunks[2]))
        val corrupted = chunks[1].copy(chunkSha256Hex = "0000badhash")
        assertEquals(ChunkAcceptResult.REJECTED_BAD_CHUNK_HASH, reassembler.addChunk(corrupted))
        assertEquals(listOf(0, 1, 3), reassembler.missingChunkIndices())

        // Duplicate chunk 2 ignored cleanly
        assertEquals(ChunkAcceptResult.DUPLICATE_IGNORED, reassembler.addChunk(chunks[2]))

        // Deliver remaining chunks
        assertEquals(ChunkAcceptResult.ACCEPTED_IN_PROGRESS, reassembler.addChunk(chunks[0]))
        assertEquals(ChunkAcceptResult.ACCEPTED_IN_PROGRESS, reassembler.addChunk(chunks[3]))
        assertEquals(ChunkAcceptResult.COMPLETED_VERIFIED, reassembler.addChunk(chunks[1]))

        assertEquals(emptyList<Int>(), reassembler.missingChunkIndices())
        assertArrayEquals(original, reassembler.assembledBytes)
    }

    @Test
    fun testPrivateChatHpkeE2eeCannotBeReadByRelayPhone() = runBlocking {
        val net = InMemoryMeshNetwork()
        val phoneA = makePhone(net, "E2EA")
        val relayB = makePhone(net, "E2EB")
        val phoneC = makePhone(net, "E2EC")

        val deliveredAtC = mutableListOf<MeshEnvelope>()
        val job = launch { phoneC.engine.deliveredToMe.collect { deliveredAtC.add(it) } }

        phoneA.engine.start()
        relayB.engine.start()
        phoneC.engine.start()

        net.connect("E2EA", "E2EB")
        repeat(20) {
            if (phoneA.engine.snapshot.value.directNearbyCount >= 1 &&
                relayB.engine.snapshot.value.directNearbyCount >= 1
            ) return@repeat
            delay(50L)
        }

        val secretText = "Exam room changed to Hall 402 — do not leak!"
        val env = phoneA.engine.enqueueEncryptedDm(
            recipientSignPubKey = phoneC.signer.getPublicKeyBase64(),
            recipientEncPubKey = phoneC.signer.getEncryptionPublicKeyBase64(),
            dmPayload = DmPayload(
                text = secretText,
                senderName = "Aarav",
                friendCode = "AARA-1234",
                messageId = "msg_secret_1",
                isViewOnce = true,
            ),
            conversationId = "conv_c",
            messageId = "msg_secret_1",
        )
        repeat(20) {
            if (relayB.relay.get(env.id) != null) return@repeat
            delay(50L)
        }

        // Relay phone B carries the envelope in its store, but it is HPKE ciphertext and B CANNOT read it!
        val carriedByRelay = relayB.relay.get(env.id)
        assertNotNull(carriedByRelay)
        assertTrue("Payload must be HPKE encrypted", carriedByRelay!!.payload.startsWith(MeshConstants.HPKE_PAYLOAD_PREFIX))
        assertFalse("Plaintext must never appear in relayed ciphertext", carriedByRelay.payload.contains(secretText))
        assertNull("Relay phone B must fail to decrypt A->C private chat", relayB.engine.decodeIncomingDmPayload(carriedByRelay))

        // Relay B meets Phone C -> C decrypts cleanly!
        net.connect("E2EB", "E2EC")
        repeat(30) {
            if (deliveredAtC.any { it.id == env.id }) return@repeat
            delay(50L)
        }

        val arrived = deliveredAtC.firstOrNull { it.id == env.id }
        assertNotNull("Phone C must receive encrypted DM via relay B", arrived)
        val decrypted = phoneC.engine.decodeIncomingDmPayload(arrived!!)
        assertNotNull("Phone C must decrypt HPKE DM with its own X25519 key", decrypted)
        assertEquals(secretText, decrypted!!.text)
        assertEquals("msg_secret_1", decrypted.messageId)
        assertTrue(decrypted.isViewOnce)

        job.cancel()
        phoneA.engine.stop()
        relayB.engine.stop()
        phoneC.engine.stop()
    }

    @Test
    fun testMultiHopEncryptedChunkedFileRelayReassemblesVerifiedFileAndProtectsFromRelay() = runBlocking {
        val net = InMemoryMeshNetwork()
        val phoneA = makePhone(net, "PDFA")
        val relayB = makePhone(net, "PDFB")
        val phoneC = makePhone(net, "PDFC")

        val receivedEventsAtC = mutableListOf<FileTransferEvent>()
        val job = launch { phoneC.engine.fileTransferEvents.collect { receivedEventsAtC.add(it) } }

        phoneA.engine.start()
        relayB.engine.start()
        phoneC.engine.start()

        // Connect A <-> B first, then B <-> C (no direct A <-> C link)
        net.connect("PDFA", "PDFB")
        net.connect("PDFB", "PDFC")
        delay(300L)

        // 110 KB synthetic PDF payload (4 chunks of 32 KB)
        val pdfBytes = ByteArray(110_000) { i -> ((i * 17 + 13) % 251).toByte() }
        val offer = FileOfferPayload(
            fileId = "pdf_relay_test_1",
            fileName = "CS301_Algorithms_Notes.pdf",
            mimeType = "application/pdf",
            subjectFolder = "DSA",
            sizeBytes = pdfBytes.size.toLong(),
            pageCount = 5,
            totalChunks = 4,
            fileSha256Hex = FileChunker.sha256Hex(pdfBytes),
            senderName = "Priya",
            friendCode = "PRIY-8K2M",
            messageId = "msg_pdf_1",
        )

        val enqueued = phoneA.engine.sendChunkedFileRelay(
            recipientSignPubKey = phoneC.signer.getPublicKeyBase64(),
            recipientEncPubKey = phoneC.signer.getEncryptionPublicKeyBase64(),
            offer = offer,
            fileBytes = pdfBytes,
            conversationId = "conv_c",
            messageId = "msg_pdf_1",
        )
        assertTrue(enqueued)
        delay(600L)

        // Verify relay phone B stored encrypted chunks that cannot be read in plaintext
        val relayedEnvelopes = relayB.relay.getAllValid(System.currentTimeMillis())
        val chunkEnvelopesOnRelay = relayedEnvelopes.filter { it.type == EnvelopeType.FILE_CHUNK }
        assertTrue("Relay phone B must have carried encrypted FILE_CHUNK envelopes", chunkEnvelopesOnRelay.isNotEmpty())
        assertTrue(
            "Every relayed file chunk must be HPKE-encrypted",
            chunkEnvelopesOnRelay.all { it.payload.startsWith(MeshConstants.HPKE_PAYLOAD_PREFIX) },
        )

        // Verify recipient C reassembled all chunks, verified SHA-256, and recovered exact bytes across 2 hops
        val completed = receivedEventsAtC.firstOrNull { it.fileId == "pdf_relay_test_1" && it.completedBytes != null }
        assertNotNull("Phone C must complete verified multi-hop PDF reassembly", completed)
        assertEquals(1f, completed!!.progress)
        assertEquals(2, completed.hopCount)
        assertEquals("CS301_Algorithms_Notes.pdf", completed.fileName)
        assertArrayEquals(pdfBytes, completed.completedBytes)

        job.cancel()
        phoneA.engine.stop()
        relayB.engine.stop()
        phoneC.engine.stop()
    }

    @Test
    fun testEncryptedGroupMessagingAcrossRelayProtectsContentFromNonMemberRelay() = runBlocking {
        val net = InMemoryMeshNetwork()
        val phoneA = makePhone(net, "GRPA")
        val relayB = makePhone(net, "GRPB")
        val phoneC = makePhone(net, "GRPC")

        val groupId = "grp_cs301_exam"
        val groupKey = GroupCrypto.generateGroupKeyBase64()
        val wrongKey = GroupCrypto.generateGroupKeyBase64()

        phoneA.engine.subscribeToGroup(groupId)
        phoneC.engine.subscribeToGroup(groupId)
        // relayB is NOT subscribed and does NOT have groupKey

        val deliveredAtB = mutableListOf<MeshEnvelope>()
        val deliveredAtC = mutableListOf<MeshEnvelope>()
        val jobB = launch { relayB.engine.deliveredToMe.collect { deliveredAtB.add(it) } }
        val jobC = launch { phoneC.engine.deliveredToMe.collect { deliveredAtC.add(it) } }

        phoneA.engine.start()
        relayB.engine.start()
        phoneC.engine.start()

        net.connect("GRPA", "GRPB")
        net.connect("GRPB", "GRPC")
        repeat(20) {
            if (phoneA.engine.snapshot.value.directNearbyCount >= 1 &&
                relayB.engine.snapshot.value.directNearbyCount >= 2 &&
                phoneC.engine.snapshot.value.directNearbyCount >= 1
            ) return@repeat
            delay(50L)
        }

        val secretGroupMsg = "Meet at Lab 204 at 6 PM for mock viva!"
        val env = phoneA.engine.enqueueEncryptedGroupMessage(
            groupId = groupId,
            groupKeyBase64 = groupKey,
            payload = GroupMessagePayload(
                action = GroupAction.MESSAGE,
                groupId = groupId,
                groupName = "CS-301 Study",
                messageId = "grp_msg_1",
                senderName = "Priya",
                friendCode = "PRIYA-9F3K",
                text = secretGroupMsg,
            ),
            conversationId = groupId,
            messageId = "grp_msg_1",
        )
        assertNotNull(env)

        val groupEnv = env!!
        repeat(30) {
            if (deliveredAtC.any { it.id == groupEnv.id } && relayB.relay.get(groupEnv.id) != null) return@repeat
            delay(50L)
        }

        // Relay B carried the AES-GCM packet but did NOT receive it locally and CANNOT decrypt it
        val carriedByB = relayB.relay.get(env!!.id)
        assertNotNull("Non-member relay B must carry encrypted group packet", carriedByB)
        assertTrue("Group payload must use AESGCM1 prefix", carriedByB!!.payload.startsWith(GroupCrypto.AES_GCM_PREFIX))
        assertFalse("Group plaintext must never appear in wire payload", carriedByB.payload.contains(secretGroupMsg))
        assertTrue("Non-member relay B must not deliver unsubscribed group locally", deliveredAtB.none { it.id == env.id })
        assertNull("Wrong AES key must fail GCM tag verification", relayB.engine.decodeIncomingGroupPayload(carriedByB, wrongKey))

        // Member C received via 2 hops and decrypts cleanly
        val arrivedAtC = deliveredAtC.firstOrNull { it.id == env.id }
        assertNotNull("Member C must receive encrypted group message via relay B", arrivedAtC)
        val decoded = phoneC.engine.decodeIncomingGroupPayload(arrivedAtC!!, groupKey)
        assertNotNull("Member C must decrypt AES-256-GCM group payload", decoded)
        assertEquals(secretGroupMsg, decoded!!.text)
        assertEquals("Priya", decoded.senderName)

        jobB.cancel()
        jobC.cancel()
        phoneA.engine.stop()
        relayB.engine.stop()
        phoneC.engine.stop()
    }

    @Test
    fun testVerifiedChannelSignatureAndHighPrioritySosBroadcast() = runBlocking {
        val net = InMemoryMeshNetwork()
        val creatorA = makePhone(net, "CHNA")
        val relayB = makePhone(net, "CHNB")
        val followerC = makePhone(net, "CHNC")

        val channelId = "chan_campus_exams"
        followerC.engine.registerChannelCreator(channelId, creatorA.signer.getPublicKeyBase64())

        val deliveredAtC = mutableListOf<MeshEnvelope>()
        val droppedAtC = mutableListOf<EnvelopeDropEvent>()
        val job1 = launch { followerC.engine.deliveredToMe.collect { deliveredAtC.add(it) } }
        val job2 = launch { followerC.engine.droppedEvents.collect { droppedAtC.add(it) } }

        creatorA.engine.start()
        relayB.engine.start()
        followerC.engine.start()

        net.connect("CHNA", "CHNB")
        net.connect("CHNB", "CHNC")
        repeat(20) {
            if (creatorA.engine.snapshot.value.directNearbyCount >= 1 &&
                relayB.engine.snapshot.value.directNearbyCount >= 2 &&
                followerC.engine.snapshot.value.directNearbyCount >= 1
            ) return@repeat
            delay(50L)
        }

        // 1. Legitimate creator broadcasts verified Ed25519 channel post -> reaches C over 2 hops
        val legitPost = creatorA.engine.enqueueChannelPost(
            channelId = channelId,
            payload = ChannelPostPayload(
                channelId = channelId,
                channelName = "Exam Cell Official",
                postId = "post_1",
                senderName = "Exam Office",
                text = "Mid-sem timetable released for Block A.",
            ),
            conversationId = channelId,
            messageId = "post_1",
        )
        repeat(30) {
            if (deliveredAtC.any { it.id == legitPost.id }) return@repeat
            delay(50L)
        }
        assertTrue("Follower C must accept legitimate creator channel post", deliveredAtC.any { it.id == legitPost.id })

        // 2. Spoofer (relayB) tries to forge a channel post for chan_campus_exams -> C must drop it!
        val spoofedPost = relayB.engine.enqueueChannelPost(
            channelId = channelId,
            payload = ChannelPostPayload(
                channelId = channelId,
                channelName = "Exam Cell Official",
                postId = "spoof_1",
                senderName = "Fake Admin",
                text = "Exams cancelled! (fake)",
            ),
            conversationId = channelId,
            messageId = "spoof_1",
        )
        repeat(30) {
            if (droppedAtC.any { it.envelopeId == spoofedPost.id }) return@repeat
            delay(50L)
        }
        assertFalse("Follower C must reject spoofed channel post from non-creator key", deliveredAtC.any { it.id == spoofedPost.id })
        assertTrue(
            "Spoofed channel post must be dropped as invalid signature/creator",
            droppedAtC.any { it.envelopeId == spoofedPost.id && it.reason == DropReason.UNSIGNED_OR_INVALID_SIGNATURE },
        )

        // 3. Priority-100 Campus SOS floods across 2 hops to follower C
        val sosEnv = creatorA.engine.enqueueSosAlert(
            SosAlertPayload(
                alertId = "sos_test_1",
                category = "Medical",
                message = "Need first aid at Block B stairs",
                manualLocation = "Block B Ground Stairs",
                senderName = "Aarav",
                friendCode = "AARAV-2P8D",
                createdAtMillis = System.currentTimeMillis(),
            ),
        )
        assertEquals(100, sosEnv.priority)
        repeat(30) {
            if (deliveredAtC.any { it.id == sosEnv.id }) return@repeat
            delay(50L)
        }
        assertTrue("Priority-100 SOS must flood across 2 hops to C", deliveredAtC.any { it.id == sosEnv.id })

        job1.cancel()
        job2.cancel()
        creatorA.engine.stop()
        relayB.engine.stop()
        followerC.engine.stop()
    }

    @Test
    fun testEncryptedBackupRoundTripAndWrongPassphraseRejection() {
        val payload = CampusBackupPayload(
            version = 1,
            exportedAtMillis = 1_760_000_000_000L,
            ed25519KeysetBase64 = "TEST_ED25519_PROTO_SECRET_B64",
            x25519KeysetBase64 = "TEST_X25519_PROTO_SECRET_B64",
            profile = BackupProfileSnapshot(
                displayName = "Uday Sharma",
                aboutText = "CS 3rd Year • Hostel B",
                avatarColorIndex = 3,
                friendCode = "UDAY-4K2M",
            ),
            conversations = listOf(
                BackupConversationSnapshot(
                    id = "peer_priya",
                    title = "Priya S.",
                    subtitle = "Friend Code PRIYA-9F3K",
                    friendCode = "PRIYA-9F3K",
                    peerPubKeyBase64 = "PUBKEY_PRIYA",
                    isVerified = true,
                ),
            ),
            messages = listOf(
                BackupMessageSnapshot(
                    id = "msg_101",
                    conversationId = "peer_priya",
                    senderName = "You",
                    isOutgoing = true,
                    body = "Secret campus exam note passphrase check!",
                    timestampMillis = 1_760_000_001_000L,
                ),
            ),
            studyNotes = listOf(
                BackupStudyNoteSnapshot(
                    id = "note_1",
                    title = "CS-301 Graphs",
                    fileName = "Graphs.pdf",
                    subjectFolder = "DSA",
                    pageCount = 4,
                    sizeBytes = 12_345L,
                    bookmarkedPagesCsv = "0,2",
                    isStarred = true,
                ),
            ),
            blockedKeys = listOf("BLOCKED_KEY_SPAM"),
        )

        val passphrase = "CampusMesh!2026#Safe"
        val encrypted = EncryptedBackupManager.encryptBackup(payload, passphrase)
        val rawAsText = encrypted.toString(Charsets.UTF_8)

        // Plaintext must NEVER appear inside the encrypted container
        assertFalse("Secret keyset must be encrypted", rawAsText.contains("TEST_ED25519_PROTO_SECRET_B64"))
        assertFalse("Message body must be encrypted", rawAsText.contains("Secret campus exam note"))
        assertTrue("Container must carry magic header", rawAsText.contains("CMESH_BAK_V1"))

        // Correct passphrase restores exact payload
        val restored = EncryptedBackupManager.decryptBackup(encrypted, passphrase)
        assertNotNull("Correct passphrase must decrypt backup", restored)
        assertEquals("UDAY-4K2M", restored!!.profile.friendCode)
        assertEquals("TEST_ED25519_PROTO_SECRET_B64", restored.ed25519KeysetBase64)
        assertEquals(1, restored.conversations.size)
        assertEquals("Secret campus exam note passphrase check!", restored.messages.first().body)
        assertEquals("0,2", restored.studyNotes.first().bookmarkedPagesCsv)
        assertEquals(listOf("BLOCKED_KEY_SPAM"), restored.blockedKeys)

        // Wrong passphrase must fail GCM authentication
        assertNull(
            "Wrong passphrase must be rejected",
            EncryptedBackupManager.decryptBackup(encrypted, "WrongPassphrase99"),
        )

        // Flipping bytes in ciphertext must fail GCM authentication tag
        val tampered = rawAsText.replace("\"ciphertextBase64\":\"", "\"ciphertextBase64\":\"A").toByteArray(Charsets.UTF_8)
        assertNull(
            "Tampered ciphertext must be rejected by AES-GCM tag",
            EncryptedBackupManager.decryptBackup(tampered, passphrase),
        )
    }

    @Test
    fun testPeerDisconnectReconnectResumesDeltaSyncAndReceiptFlood() = runBlocking {
        val net = InMemoryMeshNetwork()
        val phoneA = makePhone(net, "RECA")
        val phoneB = makePhone(net, "RECB")

        val deliveredAtB = mutableListOf<MeshEnvelope>()
        val receiptsAtA = mutableListOf<DeliveryReceiptEvent>()
        val jobB = launch { phoneB.engine.deliveredToMe.collect { deliveredAtB.add(it) } }
        val jobA = launch { phoneA.engine.deliveryReceipts.collect { receiptsAtA.add(it) } }

        phoneA.engine.start()
        phoneB.engine.start()

        // Connect initially, then simulate Bluetooth/Wi-Fi toggle disconnect
        net.connect("RECA", "RECB")
        repeat(20) {
            if (phoneA.engine.snapshot.value.directNearbyCount >= 1) return@repeat
            delay(50L)
        }
        assertEquals(1, phoneA.engine.snapshot.value.directNearbyCount)

        net.disconnect("RECA", "RECB")
        repeat(20) {
            if (phoneA.engine.snapshot.value.directNearbyCount == 0) return@repeat
            delay(50L)
        }
        assertEquals(0, phoneA.engine.snapshot.value.directNearbyCount)

        // Queue encrypted DM while completely disconnected (0 nearby links)
        val env = phoneA.engine.enqueueEncryptedDm(
            recipientSignPubKey = phoneB.signer.getPublicKeyBase64(),
            recipientEncPubKey = phoneB.signer.getEncryptionPublicKeyBase64(),
            dmPayload = DmPayload(
                messageId = "rec_msg_1",
                senderName = "Uday",
                friendCode = "UDAY-4K2M",
                senderEncPubKey = phoneA.signer.getEncryptionPublicKeyBase64(),
                text = "Sent while Bluetooth was toggled off!",
            ),
            conversationId = "chat_b",
            messageId = "rec_msg_1",
        )
        delay(120L)
        assertTrue("Message must remain queued while disconnected", deliveredAtB.none { it.id == env.id })
        assertEquals(1, phoneA.outbox.count())

        // Reconnect -> automatic Hello + inventory delta-sync delivers DM & floods receipt back!
        net.connect("RECA", "RECB")
        repeat(40) {
            if (deliveredAtB.any { it.id == env.id } && receiptsAtA.any { it.originalEnvelopeId == env.id }) return@repeat
            delay(50L)
        }

        val arrived = deliveredAtB.firstOrNull { it.id == env.id }
        assertNotNull("Reconnected peer B must receive queued DM via delta sync", arrived)
        val decrypted = phoneB.engine.decodeIncomingDmPayload(arrived!!)
        assertEquals("Sent while Bluetooth was toggled off!", decrypted?.text)
        assertTrue("Sender A must receive signed delivery receipt after reconnect", receiptsAtA.any { it.originalEnvelopeId == env.id })

        jobA.cancel()
        jobB.cancel()
        phoneA.engine.stop()
        phoneB.engine.stop()
    }

    private suspend fun signEnvelope(
        signer: JvmTinkSigner,
        id: String,
        recipientId: String,
        createdAt: Long,
        expiresAt: Long,
        payload: String,
        ttl: Int = MeshConstants.DEFAULT_TTL,
        priority: Int = EnvelopeType.DM.defaultPriority,
    ): MeshEnvelope {
        val unsigned = MeshEnvelope(
            id = id,
            type = EnvelopeType.DM,
            senderPubKey = signer.getPublicKeyBase64(),
            recipientId = recipientId,
            createdAt = createdAt,
            expiresAt = expiresAt,
            ttl = ttl,
            priority = priority,
            payload = payload,
        )
        return unsigned.copy(signature = signer.signBase64(unsigned.canonicalSignableBytes()))
    }
}
