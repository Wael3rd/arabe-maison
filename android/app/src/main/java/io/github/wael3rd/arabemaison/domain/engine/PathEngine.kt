package io.github.wael3rd.arabemaison.domain.engine

import io.github.wael3rd.arabemaison.content.Content
import io.github.wael3rd.arabemaison.content.CourseUnit
import io.github.wael3rd.arabemaison.domain.model.Profile
import kotlin.math.ceil
import kotlin.math.max

/** Le parcours : portage de js/engine.js (unitNodes, allNodes, nodeState, nodeXp). */
object PathEngine {

    /** Étapes d'une unité. Les identifiants sont ceux de la PWA, à l'identique. */
    fun unitNodes(unit: CourseUnit): List<PathNode> {
        val nodes = mutableListOf<PathNode>()
        val v = unit.vocab
        if (v.isNotEmpty()) {
            val n = max(1, ceil(v.size / 5.0).toInt())
            val size = ceil(v.size.toDouble() / n).toInt()
            for (i in 0 until n) {
                val from = minOf(i * size, v.size)
                val to = minOf((i + 1) * size, v.size)
                nodes += PathNode(
                    id = "${unit.id}-learn${i + 1}", type = NodeType.LEARN, unit = unit, day = SessionDay.MARDI,
                    part = i + 1, of = n, words = v.subList(from, to), before = v.subList(0, from),
                    label = NodeType.LEARN.label + if (n > 1) " ${i + 1}/$n" else "",
                )
            }
            if (unit.dialogue.isNotEmpty()) nodes += PathNode(
                "${unit.id}-dialogue", NodeType.DIALOGUE, unit, SessionDay.JEUDI, lines = unit.dialogue, label = NodeType.DIALOGUE.label,
            )
            if (v.any { it.tnLat.isNotEmpty() }) nodes += PathNode("${unit.id}-tn", NodeType.TN, unit, SessionDay.SAMEDI, label = NodeType.TN.label)
            nodes += PathNode("${unit.id}-review", NodeType.REVIEW, unit, SessionDay.SAMEDI, label = NodeType.REVIEW.label)
            if (unit.defi.isNotEmpty()) nodes += PathNode("${unit.id}-defi", NodeType.DEFI, unit, SessionDay.SAMEDI, label = NodeType.DEFI.label)
        } else {
            val d = unit.dialogue
            val half = ceil(d.size / 2.0).toInt()
            if (d.isNotEmpty()) nodes += PathNode(
                "${unit.id}-conv1", NodeType.DIALOGUE, unit, SessionDay.MARDI, part = 1, lines = d.subList(0, half),
                label = NodeType.DIALOGUE.label + " 1",
            )
            if (d.size > half) nodes += PathNode(
                "${unit.id}-conv2", NodeType.DIALOGUE, unit, SessionDay.JEUDI, part = 2, lines = d.subList(half, d.size),
                label = NodeType.DIALOGUE.label + " 2",
            )
            nodes += PathNode("${unit.id}-global", NodeType.REVIEW, unit, SessionDay.SAMEDI, global = true, label = NodeType.REVIEW.label)
            if (unit.checklist.isNotEmpty()) nodes += PathNode("${unit.id}-checklist", NodeType.CHECKLIST, unit, SessionDay.SAMEDI, label = NodeType.CHECKLIST.label)
            if (unit.defi.isNotEmpty()) nodes += PathNode("${unit.id}-defi", NodeType.DEFI, unit, SessionDay.SAMEDI, label = NodeType.DEFI.label)
        }
        return nodes
    }

    fun allNodes(content: Content): List<PathNode> = content.units.flatMap(::unitNodes)

    /**
     * État de chaque étape pour un profil (js/engine.js nodeState).
     * Le défi dure une semaine : il s'ouvre dès qu'on l'atteint mais ne bloque jamais la suite.
     * Faille 8 : une étape non faite placée avant la dernière étape réussie devient BONUS
     * (contenu ajouté après coup) : l'enfant n'est jamais ramené en arrière.
     */
    fun state(content: Content, profile: Profile, unlockAll: Boolean): PathState {
        val list = allNodes(content)
        val lastDone = list.indexOfLast { it.type != NodeType.DEFI && profile.done.containsKey(it.id) }
        var current: String? = null
        val states = LinkedHashMap<String, NodeState>()
        val pending = mutableListOf<PathNode>()
        list.forEachIndexed { i, nd ->
            when {
                profile.done.containsKey(nd.id) -> states[nd.id] = NodeState.DONE
                nd.type == NodeType.DEFI -> {
                    val reached = current == null || unlockAll
                    states[nd.id] = if (reached) NodeState.PENDING else NodeState.LOCKED
                    if (reached) pending += nd
                }
                i < lastDone -> states[nd.id] = NodeState.BONUS
                current == null -> { current = nd.id; states[nd.id] = NodeState.CURRENT }
                else -> states[nd.id] = if (unlockAll) NodeState.OPEN else NodeState.LOCKED
            }
        }
        return PathState(list, states, current, pending)
    }

    fun nodeXp(node: PathNode): Int = node.type.xp

    /** Où en est un joueur (« Unité 3 · ⭐ Nouveaux mots 2/3 »). */
    fun whereIs(content: Content, profile: Profile): String {
        val st = state(content, profile, unlockAll = false)
        val nd = st.current ?: return "Parcours terminé 🏆"
        return "Unité ${nd.unit.num} · ${nd.icon} ${nd.label}"
    }
}
