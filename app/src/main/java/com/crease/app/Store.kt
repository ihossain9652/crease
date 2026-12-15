package com.crease.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.crease.app.engine.Ev
import com.crease.app.engine.MatchSetup
import com.crease.app.engine.MatchState
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.IdentityHashMap
import java.util.UUID
import java.util.concurrent.Executors

sealed interface Screen {
    data object Home : Screen
    data object NewMatch : Screen
    data class Score(val id: String) : Screen
    data class Card(val id: String) : Screen
    data class TeamEdit(val id: String?) : Screen
    data class PlayerView(val id: String) : Screen
}

class AppVm(app: Application) : AndroidViewModel(app) {
    private val dir = app.filesDir
    private val matchDir = File(dir, "matches").apply { mkdirs() }
    private val io = Executors.newSingleThreadExecutor()

    var players by mutableStateOf<Map<String, Player>>(emptyMap()); private set
    var teams by mutableStateOf<List<Team>>(emptyList()); private set
    var matches by mutableStateOf<List<StoredMatch>>(emptyList()); private set

    var stack by mutableStateOf<List<Screen>>(listOf(Screen.Home)); private set
    var homeTab by mutableStateOf(0)

    private val cache = IdentityHashMap<StoredMatch, MatchState>()

    var draft: NewMatchDraft? = null
    fun draft() = draft ?: NewMatchDraft().also { draft = it }

    init { load() }

    // ------------------------------------------------------------ navigation
    val screen get() = stack.last()
    fun go(s: Screen) { stack = stack + s }
    fun back(): Boolean { if (stack.size <= 1) return false; stack = stack.dropLast(1); return true }
    fun replace(s: Screen) { stack = stack.dropLast(1) + s }

    // ------------------------------------------------------------ lookups
    fun name(id: String?): String = if (id == null) "?" else players[id]?.name ?: "Unknown"
    fun short(id: String?): String {
        val n = name(id).trim()
        val parts = n.split(" ").filter { it.isNotBlank() }
        return if (parts.size < 2) n else parts.first().first() + " " + parts.drop(1).joinToString(" ")
    }
    fun match(id: String) = matches.firstOrNull { it.setup.id == id }
    fun team(id: String) = teams.firstOrNull { it.id == id }

    fun state(m: StoredMatch): MatchState = synchronized(cache) {
        cache.getOrPut(m) { MatchState(m.setup, m.events) }
    }

    fun allStates() = matches.map { state(it) }

    // ------------------------------------------------------------ players
    fun addPlayer(name: String, role: String = "", bat: String = "RHB", bowl: String = ""): Player {
        val p = Player(newId(), name.trim(), role, bat, bowl)
        players = players + (p.id to p)
        savePlayers()
        return p
    }

    fun updatePlayer(p: Player) { players = players + (p.id to p); savePlayers() }

    fun playerInMatches(id: String) = matches.any { m -> m.setup.teams.any { id in it.squad } }

    fun deletePlayer(id: String) {
        teams = teams.map { it.copy(players = it.players - id) }
        saveTeams()
        if (!playerInMatches(id)) { players = players - id; savePlayers() }
    }

    // ------------------------------------------------------------ teams
    fun saveTeam(t: Team) {
        teams = if (teams.any { it.id == t.id }) teams.map { if (it.id == t.id) t else it } else teams + t
        saveTeams()
    }

    fun deleteTeam(id: String) { teams = teams.filterNot { it.id == id }; saveTeams() }

    // ------------------------------------------------------------ matches
    fun createMatch(setup: MatchSetup): String {
        val m = StoredMatch(setup, emptyList())
        matches = listOf(m) + matches
        saveMatch(m)
        return setup.id
    }

    fun addEvent(id: String, e: Ev) = mutate(id) { it + e.copy(at = System.currentTimeMillis()) }
    fun undo(id: String) = mutate(id) { MatchState.undo(it) }

    private fun mutate(id: String, f: (List<Ev>) -> List<Ev>) {
        val m = match(id) ?: return
        val n = m.copy(events = f(m.events))
        matches = matches.map { if (it.setup.id == id) n else it }
        synchronized(cache) { cache.remove(m) }
        saveMatch(n)
    }

    fun deleteMatch(id: String) {
        matches.firstOrNull { it.setup.id == id }?.let { synchronized(cache) { cache.remove(it) } }
        matches = matches.filterNot { it.setup.id == id }
        io.execute { File(matchDir, "$id.json").delete() }
    }

    // ------------------------------------------------------------ persistence
    private fun load() {
        runCatching {
            val f = File(dir, "players.json")
            if (f.exists()) {
                val a = JSONArray(f.readText())
                players = (0 until a.length()).map { Json.player(a.getJSONObject(it)) }.associateBy { it.id }
            }
        }
        runCatching {
            val f = File(dir, "teams.json")
            if (f.exists()) {
                val a = JSONArray(f.readText())
                teams = (0 until a.length()).map { Json.team(a.getJSONObject(it)) }
            }
        }
        matches = (matchDir.listFiles() ?: emptyArray())
            .filter { it.name.endsWith(".json") }
            .mapNotNull { f -> runCatching { Json.match(JSONObject(f.readText())) }.getOrNull() }
            .sortedByDescending { it.setup.createdAt }
    }

    private fun savePlayers() {
        val snapshot = players.values.toList()
        io.execute { atomicWrite(File(dir, "players.json"), JSONArray(snapshot.map { Json.player(it) }).toString()) }
    }

    private fun saveTeams() {
        val snapshot = teams
        io.execute { atomicWrite(File(dir, "teams.json"), JSONArray(snapshot.map { Json.team(it) }).toString()) }
    }

    private fun saveMatch(m: StoredMatch) {
        io.execute { atomicWrite(File(matchDir, "${m.setup.id}.json"), Json.match(m).toString()) }
    }

    private fun atomicWrite(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    companion object {
        fun newId() = UUID.randomUUID().toString().take(12)
    }
}
