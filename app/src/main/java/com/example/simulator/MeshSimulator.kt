package com.example.simulator

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class VirtualNode(
    val id: String,
    val name: String,
    val friendCode: String,
    val zone: String,
    val avatarColorIndex: Int,
    /** Normalized coordinates in [-1f, 1f] relative to "You" at (0, 0). */
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val hopCount: Int, // 0 = unreachable, 1 = direct, 2..4 = multi-hop
    val signalQuality: Float, // 0..1
)

data class MeshLink(
    val fromId: String, // "SELF" or node id
    val toId: String,
)

data class PacketPulse(
    val id: Long,
    val fromId: String,
    val toId: String,
    val progress: Float, // 0f..1f
    val label: String,
)

data class SimulatorState(
    val isRunning: Boolean = true,
    val virtualPhoneCount: Int = 28,
    val speedMultiplier: Float = 1.0f,
    val nodes: List<VirtualNode> = emptyList(),
    val links: List<MeshLink> = emptyList(),
    val pulses: List<PacketPulse> = emptyList(),
    val directNearbyCount: Int = 0,
    val reachableEstimate: Int = 0,
    val averageHops: Float = 0f,
    val packetsRelayed: Int = 142,
    val lastEventBanner: String = "Simulator mesh active",
)

class MeshSimulator {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val rng = Random(42)
    private var tickJob: Job? = null
    private var nextPulseId = 1L

    private val _state = MutableStateFlow(SimulatorState())
    val state: StateFlow<SimulatorState> = _state.asStateFlow()

    init {
        rebuildPopulation(28)
        start()
    }

    fun start() {
        if (tickJob?.isActive == true) return
        _state.update { it.copy(isRunning = true) }
        tickJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                delay(120L)
                if (_state.value.isRunning) {
                    stepSimulation(tickCount)
                    tickCount++
                }
            }
        }
    }

    fun toggleRunning() {
        _state.update { it.copy(isRunning = !it.isRunning) }
    }

    fun setNodeCount(count: Int) {
        val clamped = count.coerceIn(20, 50)
        if (clamped == _state.value.virtualPhoneCount) return
        rebuildPopulation(clamped)
    }

    fun setSpeedMultiplier(multiplier: Float) {
        _state.update { it.copy(speedMultiplier = multiplier.coerceIn(0.25f, 2.5f)) }
    }

    fun triggerPacketWave(label: String = "DM") {
        val current = _state.value
        val directLinks = current.links.filter { it.fromId == SELF_ID || it.toId == SELF_ID }
        val secondLinks = current.links.filter { it.fromId != SELF_ID && it.toId != SELF_ID }.shuffled(rng).take(6)
        val newPulses = (directLinks + secondLinks).map { link ->
            PacketPulse(
                id = nextPulseId++,
                fromId = link.fromId,
                toId = link.toId,
                progress = 0f,
                label = label,
            )
        }
        _state.update {
            it.copy(
                pulses = (it.pulses + newPulses).takeLast(24),
                packetsRelayed = it.packetsRelayed + newPulses.size,
                lastEventBanner = "Relaying $label across ${newPulses.size} mesh links",
            )
        }
    }

    fun buildSimulatedRelayPath(targetName: String): Pair<String, Int> {
        val reachable = _state.value.nodes.filter { it.hopCount in 1..3 }
        val direct = reachable.firstOrNull { it.hopCount == 1 }
        return if (direct != null && rng.nextBoolean()) {
            "You → ${direct.name.substringBefore(" ")} → $targetName (2 hops)" to 2
        } else {
            "You → $targetName (Direct BLE)" to 1
        }
    }

    private fun rebuildPopulation(count: Int) {
        val nodes = List(count) { idx ->
            val name = CAMPUS_NAMES[idx % CAMPUS_NAMES.size]
            val zone = CAMPUS_ZONES[idx % CAMPUS_ZONES.size]
            val angle = (idx.toFloat() / count) * (Math.PI * 2.0) + rng.nextDouble(-0.2, 0.2)
            // Keep first 4 students close so 1-hop discovery works immediately
            val radius = when {
                idx < 4 -> 0.22f + rng.nextFloat() * 0.14f
                idx < 14 -> 0.42f + rng.nextFloat() * 0.26f
                else -> 0.68f + rng.nextFloat() * 0.26f
            }
            val speed = 0.003f + rng.nextFloat() * 0.0045f
            val dir = rng.nextDouble(0.0, Math.PI * 2.0)
            val prefix = name.substringBefore(" ").uppercase().filter { it in 'A'..'Z' }.take(4).ifEmpty { "PEER" }
            val codeSuffix = "%02X%02X".format((idx * 17 + 41) % 255, (idx * 29 + 13) % 255)
            VirtualNode(
                id = "vnode_$idx",
                name = name,
                friendCode = "$prefix-$codeSuffix",
                zone = zone,
                avatarColorIndex = idx % 8,
                x = (cos(angle) * radius).toFloat(),
                y = (sin(angle) * radius).toFloat(),
                vx = (cos(dir) * speed).toFloat(),
                vy = (sin(dir) * speed).toFloat(),
                hopCount = 0,
                signalQuality = 0.8f,
            )
        }
        val computed = computeTopology(nodes)
        _state.update {
            it.copy(
                virtualPhoneCount = count,
                nodes = computed.nodes,
                links = computed.links,
                directNearbyCount = computed.directCount,
                reachableEstimate = computed.reachableCount,
                averageHops = computed.avgHops,
            )
        }
    }

    private fun stepSimulation(tickCount: Int) {
        val current = _state.value
        val speed = current.speedMultiplier

        val movedNodes = current.nodes.mapIndexed { idx, node ->
            var nx = node.x + node.vx * speed
            var ny = node.y + node.vy * speed
            var nvx = node.vx
            var nvy = node.vy

            val dist = hypot(nx.toDouble(), ny.toDouble()).toFloat()
            val maxRadius = if (idx < 3) 0.36f else 0.94f
            val minRadius = 0.14f
            if (dist > maxRadius) {
                nx *= (maxRadius / dist)
                ny *= (maxRadius / dist)
                nvx = -nvx
                nvy = -nvy
            } else if (dist < minRadius) {
                nvx = -nvx
                nvy = -nvy
            }
            node.copy(x = nx, y = ny, vx = nvx, vy = nvy)
        }

        val topology = computeTopology(movedNodes)

        // Advance active pulses and periodically spawn background gossip pulse
        val advancedPulses = current.pulses
            .map { it.copy(progress = it.progress + 0.085f) }
            .filter { it.progress <= 1f }
            .toMutableList()

        var relayedDelta = 0
        if (tickCount % 14 == 0 && topology.links.isNotEmpty() && advancedPulses.size < 10) {
            val pick = topology.links[rng.nextInt(topology.links.size)]
            advancedPulses += PacketPulse(
                id = nextPulseId++,
                fromId = pick.fromId,
                toId = pick.toId,
                progress = 0f,
                label = "SYNC",
            )
            relayedDelta = 1
        }

        _state.update {
            it.copy(
                nodes = topology.nodes,
                links = topology.links,
                pulses = advancedPulses,
                directNearbyCount = topology.directCount,
                reachableEstimate = topology.reachableCount,
                averageHops = topology.avgHops,
                packetsRelayed = it.packetsRelayed + relayedDelta,
            )
        }
    }

    private data class TopologyResult(
        val nodes: List<VirtualNode>,
        val links: List<MeshLink>,
        val directCount: Int,
        val reachableCount: Int,
        val avgHops: Float,
    )

    private fun computeTopology(rawNodes: List<VirtualNode>): TopologyResult {
        val radioRange = 0.42f
        val adjacency = mutableMapOf<String, MutableList<String>>()
        val links = mutableListOf<MeshLink>()

        fun addEdge(a: String, b: String) {
            adjacency.getOrPut(a) { mutableListOf() }.add(b)
            adjacency.getOrPut(b) { mutableListOf() }.add(a)
            links.add(MeshLink(a, b))
        }

        // Direct links from SELF (0,0)
        val selfCandidates = rawNodes
            .map { it to hypot(it.x.toDouble(), it.y.toDouble()).toFloat() }
            .filter { it.second <= radioRange }
            .sortedBy { it.second }
            .take(5) // Keep 3–5 active direct links per spec

        selfCandidates.forEach { (node, _) ->
            addEdge(SELF_ID, node.id)
        }

        // Peer-to-peer links
        for (i in rawNodes.indices) {
            var degree = 0
            for (j in i + 1 until rawNodes.size) {
                if (degree >= 4) break
                val d = hypot(
                    (rawNodes[i].x - rawNodes[j].x).toDouble(),
                    (rawNodes[i].y - rawNodes[j].y).toDouble(),
                ).toFloat()
                if (d <= radioRange * 0.92f) {
                    addEdge(rawNodes[i].id, rawNodes[j].id)
                    degree++
                }
            }
        }

        // BFS from SELF to calculate hop counts (up to 4 visual rings)
        val hops = mutableMapOf<String, Int>()
        val queue = ArrayDeque<String>()
        hops[SELF_ID] = 0
        queue.add(SELF_ID)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val curHop = hops[current] ?: continue
            if (curHop >= 5) continue
            for (neighbor in adjacency[current].orEmpty()) {
                if (neighbor !in hops) {
                    hops[neighbor] = curHop + 1
                    queue.add(neighbor)
                }
            }
        }

        val updatedNodes = rawNodes.map { node ->
            val h = hops[node.id] ?: 0
            val dist = hypot(node.x.toDouble(), node.y.toDouble()).toFloat()
            val quality = when (h) {
                1 -> (1f - (dist / radioRange) * 0.45f).coerceIn(0.45f, 1f)
                2 -> 0.65f
                3 -> 0.45f
                4, 5 -> 0.3f
                else -> 0.1f
            }
            node.copy(hopCount = h, signalQuality = quality)
        }

        val directCount = updatedNodes.count { it.hopCount == 1 }
        val reachableNodes = updatedNodes.filter { it.hopCount > 0 }
        val avgHops = if (reachableNodes.isEmpty()) {
            0f
        } else {
            reachableNodes.map { it.hopCount }.average().toFloat()
        }

        return TopologyResult(
            nodes = updatedNodes,
            links = links,
            directCount = directCount,
            reachableCount = reachableNodes.size,
            avgHops = avgHops,
        )
    }

    companion object {
        const val SELF_ID = "SELF"

        private val CAMPUS_NAMES = listOf(
            "Aarav Menon", "Priya Sharma", "Meera Krishnan", "Rohan Kulkarni",
            "Ananya Iyer", "Karthik Nair", "Divya Patel", "Siddharth Rao",
            "Neha Verma", "Vikram Joshi", "Kavya Sundaram", "Arjun Reddy",
            "Tanvi Deshmukh", "Nikhil Gupta", "Shreya Bose", "Rahul Chatterjee",
            "Aditi Malhotra", "Varun Subramanian", "Sneha Pillai", "Devansh Jain",
            "Pooja Bansal", "Harshvardhan S.", "Ishita Roy", "Pranav Shetty",
            "Riya Kapoor", "Akash Tiwari", "Nandini Das", "Surya Prakash",
            "Lakshmi Narayanan", "Kunal Mehta", "Swati Mishra", "Abhishek V.",
            "Deepika Rao", "Gaurav Singh", "Bhavna Kulkarni", "Manish Yadav",
            "Charu Aggarwal", "Tarun Kumar", "Aishwarya M.", "Ritesh Nair",
            "Keerthi Balan", "Yashwant Joshi", "Madhuri S.", "Sandeep K.",
            "Pallavi Ghosh", "Hemant Verma", "Sonal Pandey", "Vivek Hegde",
            "Anjali Menon", "Nitin Saxena",
        )

        private val CAMPUS_ZONES = listOf(
            "Central Library", "CS Block 2F", "Main Quad", "Cafeteria",
            "Hostel B", "ECE Lab 3", "Lecture Hall C", "Sports Pavilion",
        )
    }
}
