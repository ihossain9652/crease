package com.crease.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.crease.app.engine.Ev
import com.crease.app.engine.League
import com.crease.app.engine.MatchSetup
import com.crease.app.engine.MatchState
import com.crease.app.engine.Phase
import com.crease.app.engine.PointsRule
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.IdentityHashMap
import java.util.UUID

sealed interface Screen {
    data object Home : Screen
    data object Account : Screen
    data class LeagueView(val id: String) : Screen
    data object LeagueSettings : Screen
    data object Fixtures : Screen
    data class NewMatch(val fixtureId: String? = null) : Screen
    data class Score(val id: String) : Screen
    data class Card(val id: String) : Screen
    data class TeamEdit(val id: String?) : Screen
    data class PlayerView(val id: String) : Screen
}

/** A match as seen from outside its league (home "live now", followed matches). */
data class LiveCard(val lid: String, val mid: String, val sum: Summary)

/**
 * App state. Everything lives in Firestore under crease_leagues/{lid}; the "current league"
 * (players, teams, matches) is what the league screens and the scorer work with.
 * With [online] false (screenshot tests) nothing touches Firebase and changes stay in memory.
 */
class AppVm @JvmOverloads constructor(app: Application, private val online: Boolean = true) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("crease", 0)
    private val db: FirebaseFirestore? = if (online) runCatching { FirebaseFirestore.getInstance() }.getOrNull() else null
    private val auth: FirebaseAuth? = if (online) runCatching { FirebaseAuth.getInstance() }.getOrNull() else null
    val cloud get() = db != null

    // ------------------------------------------------------------ account
    var uid by mutableStateOf(if (online) null else "local"); private set
    var userName by mutableStateOf(if (online) "" else "You"); private set
    var userEmail by mutableStateOf(""); private set
    var myLeagueIds by mutableStateOf<List<String>>(emptyList()); private set
    var claims by mutableStateOf<List<String>>(emptyList()); private set   // "lid/pid" I've asked to claim
    var inbox by mutableStateOf<List<Handover>>(emptyList()); private set

    // ------------------------------------------------------------ dashboard
    var follows by mutableStateOf(loadFollows()); private set
    var leagueDocs by mutableStateOf<Map<String, LeagueDoc>>(emptyMap()); private set
    var liveByLeague by mutableStateOf<Map<String, List<LiveCard>>>(emptyMap()); private set
    var followedMatches by mutableStateOf<Map<String, LiveCard>>(emptyMap()); private set
    var message by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false); private set

    // ------------------------------------------------------------ current league
    var league by mutableStateOf<LeagueDoc?>(null); private set
    var leagueLoaded by mutableStateOf(false); private set
    var players by mutableStateOf<Map<String, Player>>(emptyMap()); private set
    var teams by mutableStateOf<List<Team>>(emptyList()); private set
    var matches by mutableStateOf<List<StoredMatch>>(emptyList()); private set
    var scorers by mutableStateOf<List<Scorer>>(emptyList()); private set
    var inviteCode by mutableStateOf<String?>(null); private set
    var leagueTab by mutableIntStateOf(0)

    var stack by mutableStateOf<List<Screen>>(listOf(Screen.Home)); private set

    private val cache = IdentityHashMap<StoredMatch, MatchState>()
    var draft: NewMatchDraft? = null
    fun draft() = draft ?: NewMatchDraft().also { draft = it }

    private val leagueRegs = mutableListOf<ListenerRegistration>()
    private val dashRegs = HashMap<String, ListenerRegistration>()
    private val userRegs = mutableListOf<ListenerRegistration>()

    init {
        auth?.addAuthStateListener { a -> onUser(a.currentUser) }
        syncDashboard()
    }

    // ------------------------------------------------------------ navigation
    val screen get() = stack.last()
    fun go(s: Screen) { stack = stack + s }
    fun back(): Boolean { if (stack.size <= 1) return false; stack = stack.dropLast(1); return true }
    fun replace(s: Screen) { stack = stack.dropLast(1) + s }
    fun home() { stack = listOf(Screen.Home) }

    // ------------------------------------------------------------ roles
    val signedIn get() = uid != null
    val isAdmin get() = !cloud || (uid != null && league?.admins?.contains(uid) == true)
    val isScorer get() = isAdmin || (uid != null && scorers.any { it.uid == uid })
    fun canScore(m: StoredMatch) = uid != null && (m.meta.scorer == uid || (!cloud && m.meta.scorer == null))
    fun role(l: LeagueDoc): String? = when {
        l.personal && uid != null && uid in l.admins -> "Mine"
        uid != null && uid in l.admins -> "Admin"
        uid != null && l.id in myLeagueIds -> "Scorer"
        else -> null
    }
    val personalId get() = uid?.let { "p_$it" }

    // ------------------------------------------------------------ lookups
    fun name(id: String?): String = if (id == null) "?" else players[id]?.name ?: "Unknown"
    fun short(id: String?): String {
        val parts = name(id).trim().split(" ").filter { it.isNotBlank() }
        return if (parts.size < 2) parts.firstOrNull() ?: "?" else parts.first().first() + " " + parts.drop(1).joinToString(" ")
    }
    fun match(id: String) = matches.firstOrNull { it.id == id }
    fun team(id: String?) = teams.firstOrNull { it.id == id }
    fun state(m: StoredMatch): MatchState? {
        val setup = m.setup ?: return null
        return synchronized(cache) { cache.getOrPut(m) { MatchState(setup, m.events) } }
    }
    fun allStates() = matches.mapNotNull { state(it) }
    /** Matches that count for the points table. */
    fun tableStates() = matches.filter { it.meta.stage == "League" || it.meta.stage.startsWith("Group") }.mapNotNull { state(it) }

    // ============================================================ auth & user doc

    private fun onUser(u: com.google.firebase.auth.FirebaseUser?) {
        userRegs.forEach { it.remove() }; userRegs.clear()
        uid = u?.uid
        userName = u?.displayName ?: u?.email?.substringBefore('@') ?: ""
        userEmail = u?.email ?: ""
        if (u == null) { myLeagueIds = emptyList(); claims = emptyList(); inbox = emptyList(); syncDashboard(); return }
        val d = db ?: return
        val me = d.collection("crease_users").document(u.uid)
        me.set(mapOf("name" to userName, "email" to userEmail, "seen" to System.currentTimeMillis()), SetOptions.merge())
        ensurePersonal()
        userRegs += me.addSnapshotListener { s, _ ->
            if (s == null) return@addSnapshotListener
            @Suppress("UNCHECKED_CAST")
            myLeagueIds = (s.get("leagues") as? List<String>) ?: emptyList()
            @Suppress("UNCHECKED_CAST")
            claims = (s.get("requests") as? List<String>) ?: emptyList()
            syncDashboard()
        }
        userRegs += me.collection("inbox").addSnapshotListener { s, _ ->
            inbox = s?.documents?.map {
                Handover(it.id, it.getString("lid") ?: "", it.getString("mid") ?: "", it.getString("from") ?: "", it.getString("fromName") ?: "",
                    it.getString("title") ?: "", it.getLong("at") ?: 0)
            }?.sortedByDescending { it.at } ?: emptyList()
        }
        syncDashboard()
    }

    fun signOut() {
        auth?.signOut()
        home(); closeLeague()
    }

    private fun ensurePersonal() {
        val d = db ?: return
        val me = uid ?: return
        val ref = d.collection("crease_leagues").document("p_$me")
        ref.get().addOnSuccessListener { s ->
            if (s.exists()) return@addOnSuccessListener
            val code = genCode(6)
            d.batch().apply {
                set(ref, leagueMap(LeagueDoc("p_$me", "My matches", "ME", TeamColors[0], "personal", code, listOf(me), mapOf(me to userName), me, System.currentTimeMillis(),
                    rules = Presets[0].rules, format = Presets[0].name)))
                set(d.collection("crease_codes").document(code), mapOf("lid" to "p_$me", "type" to "league"))
            }.commit()
        }
    }

    // ============================================================ dashboard listeners

    private fun syncDashboard() {
        val d = db ?: return
        val wanted = (myLeagueIds + listOfNotNull(personalId) + follows.filter { it.mid == null }.map { it.lid }).toSet()
        val matchFollows = follows.filter { it.mid != null }
        val keys = wanted.flatMap { listOf("L:$it", "M:$it") } + matchFollows.map { "F:${it.lid}/${it.mid}" }
        (dashRegs.keys - keys.toSet()).forEach { k ->
            dashRegs.remove(k)?.remove()
            if (k.startsWith("L:")) leagueDocs = leagueDocs - k.drop(2)
            if (k.startsWith("M:")) liveByLeague = liveByLeague - k.drop(2)
            if (k.startsWith("F:")) followedMatches = followedMatches - k.drop(2)
        }
        for (lid in wanted) {
            val ref = d.collection("crease_leagues").document(lid)
            if ("L:$lid" !in dashRegs) dashRegs["L:$lid"] = ref.addSnapshotListener { s, _ ->
                val l = s?.takeIf { it.exists() }?.let { leagueFrom(it.id, it.data ?: emptyMap()) } ?: return@addSnapshotListener
                leagueDocs = leagueDocs + (lid to l)
                if (league?.id == lid) league = l
            }
            if ("M:$lid" !in dashRegs) dashRegs["M:$lid"] = ref.collection("matches").whereEqualTo("status", "live").limit(10)
                .addSnapshotListener { s, _ ->
                    liveByLeague = liveByLeague + (lid to (s?.documents?.map { LiveCard(lid, it.id, Summary.from(it.get("summary"))) } ?: emptyList()))
                }
        }
        for (f in matchFollows) {
            val k = "F:${f.lid}/${f.mid}"
            if (k !in dashRegs) dashRegs[k] = d.collection("crease_leagues").document(f.lid).collection("matches").document(f.mid!!)
                .addSnapshotListener { s, _ ->
                    if (s == null || !s.exists()) return@addSnapshotListener
                    followedMatches = followedMatches + ("${f.lid}/${f.mid}" to LiveCard(f.lid, f.mid, Summary.from(s.get("summary"))))
                }
        }
    }

    // ============================================================ follows & codes

    private fun loadFollows(): List<Follow> = runCatching {
        val a = JSONArray(prefs.getString("follows", "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Follow(o.getString("code"), o.getString("lid"), o.optString("mid").ifEmpty { null }, o.optString("title"))
        }
    }.getOrDefault(emptyList())

    private fun saveFollows() {
        prefs.edit().putString("follows", JSONArray(follows.map {
            JSONObject().put("code", it.code).put("lid", it.lid).put("mid", it.mid ?: "").put("title", it.title)
        }).toString()).apply()
        syncDashboard()
    }

    fun isFollowing(lid: String, mid: String? = null) = follows.any { it.lid == lid && it.mid == mid }
    fun follow(f: Follow) { if (!isFollowing(f.lid, f.mid)) { follows = follows + f; saveFollows() } }
    fun unfollow(lid: String, mid: String? = null) { follows = follows.filterNot { it.lid == lid && it.mid == mid }; saveFollows() }

    /** Follow codes, scorer invites and shared links all come through here. Reports an error message or null. */
    fun useCode(raw: String, onDone: (String?) -> Unit = {}) {
        val code = raw.trim().uppercase().filter { it.isLetterOrDigit() }
        val d = db ?: return onDone("You're offline")
        if (code.length < 6) return onDone("Codes are 6 or 8 characters")
        busy = true
        viewModelScope.launch {
            val err = runCatching {
                val c = d.collection("crease_codes").document(code).get().await()
                if (!c.exists()) return@runCatching "No league or match has that code"
                val lid = c.getString("lid") ?: return@runCatching "That code is broken"
                val mid = c.getString("mid")
                if (c.getString("type") == "invite") {
                    val me = uid ?: return@runCatching "Sign in with Google first to join as a scorer"
                    d.collection("crease_leagues").document(lid).collection("scorers").document(me)
                        .set(mapOf("code" to code, "name" to userName, "email" to userEmail, "at" to System.currentTimeMillis())).await()
                    d.collection("crease_users").document(me).set(mapOf("leagues" to FieldValue.arrayUnion(lid)), SetOptions.merge()).await()
                    val l = d.collection("crease_leagues").document(lid).get().await()
                    message = "You're now a scorer for ${l.getString("name")}"
                    openLeague(lid); go(Screen.LeagueView(lid))
                } else {
                    val l = d.collection("crease_leagues").document(lid).get().await()
                    val ld = leagueFrom(lid, l.data ?: emptyMap())
                    if (mid == null) {
                        if (role(ld) == null) follow(Follow(code, lid, null, ld.name))
                        openLeague(lid); go(Screen.LeagueView(lid))
                    } else {
                        val m = d.collection("crease_leagues").document(lid).collection("matches").document(mid).get().await()
                        if (role(ld) == null) follow(Follow(code, lid, mid, Summary.from(m.get("summary")).title.ifBlank { "Match" }))
                        openLeague(lid); go(Screen.Score(mid))
                    }
                }
                null
            }.getOrElse { it.message ?: "Something went wrong" }
            busy = false
            onDone(err)
        }
    }

    // ============================================================ open a league

    fun openLeague(lid: String) {
        if (league?.id == lid && (leagueRegs.isNotEmpty() || !cloud)) return
        closeLeague()
        league = leagueDocs[lid]
        val d = db
        if (d == null) { leagueLoaded = true; return }
        val ref = d.collection("crease_leagues").document(lid)
        leagueRegs += ref.addSnapshotListener { s, _ -> s?.takeIf { it.exists() }?.let { league = leagueFrom(it.id, it.data ?: emptyMap()) } }
        leagueRegs += ref.collection("players").addSnapshotListener { s, _ ->
            s ?: return@addSnapshotListener
            players = s.documents.associate { it.id to playerFrom(it.id, it.data ?: emptyMap()) }
        }
        leagueRegs += ref.collection("teams").addSnapshotListener { s, _ ->
            s ?: return@addSnapshotListener
            teams = s.documents.map { teamFrom(it.id, it.data ?: emptyMap()) }.sortedBy { it.name.lowercase() }
        }
        leagueRegs += ref.collection("scorers").addSnapshotListener { s, _ ->
            s ?: return@addSnapshotListener
            scorers = s.documents.map { Scorer(it.id, it.getString("name") ?: "Scorer", it.getString("email") ?: "") }
        }
        leagueRegs += ref.collection("matches").addSnapshotListener { s, _ ->
            s ?: return@addSnapshotListener
            val list = s.documents.mapNotNull { doc -> runCatching { matchFrom(doc.id, doc.data ?: emptyMap()) }.getOrNull() }
            synchronized(cache) { cache.clear() }
            matches = sortMatches(list)
            leagueLoaded = true
        }
    }

    private fun sortMatches(l: List<StoredMatch>) =
        l.sortedWith(compareByDescending<StoredMatch> { it.setup?.createdAt ?: 0L }.thenBy { it.meta.round }.thenBy { it.meta.order })

    fun closeLeague() {
        leagueRegs.forEach { it.remove() }; leagueRegs.clear()
        if (cloud) {
            league = null; leagueLoaded = false
            players = emptyMap(); teams = emptyList(); matches = emptyList(); scorers = emptyList(); inviteCode = null
        }
        leagueTab = 0
        synchronized(cache) { cache.clear() }
    }

    private fun lref() = db?.collection("crease_leagues")?.document(league?.id ?: "none")
    private fun fail(e: Exception) { message = "Couldn't save: ${e.message}" }

    // ============================================================ leagues

    fun createLeague(name: String, short: String, color: Long, onDone: (String) -> Unit) {
        val me = uid ?: return
        val d = db
        val lid = newId()
        val l = LeagueDoc(lid, name.trim(), short.trim().uppercase().take(4), color, "league", genCode(6), listOf(me), mapOf(me to userName), me, System.currentTimeMillis(),
            rules = Presets[0].rules, format = Presets[0].name)
        leagueDocs = leagueDocs + (lid to l)
        if (d == null) { myLeagueIds = myLeagueIds + lid; onDone(lid); return }
        // Two steps: the invite code's rule checks that you're the league's admin,
        // which it can only see once the league itself exists.
        val invite = genCode(8)
        d.batch().apply {
            set(d.collection("crease_leagues").document(lid), leagueMap(l))
            set(d.collection("crease_codes").document(l.code), mapOf("lid" to lid, "type" to "league"))
            set(d.collection("crease_users").document(me), mapOf("leagues" to FieldValue.arrayUnion(lid)), SetOptions.merge())
        }.commit().addOnSuccessListener {
            d.batch().apply {
                set(d.collection("crease_leagues").document(lid).collection("private").document("invite"), mapOf("code" to invite))
                set(d.collection("crease_codes").document(invite), mapOf("lid" to lid, "type" to "invite"))
            }.commit().addOnFailureListener(::fail)
        }.addOnFailureListener { e -> leagueDocs = leagueDocs - lid; fail(e) }
        onDone(lid)
    }

    fun updateLeague(l: LeagueDoc) {
        league = l
        leagueDocs = leagueDocs + (l.id to l)
        lref()?.set(leagueMap(l), SetOptions.merge())?.addOnFailureListener(::fail)
    }

    fun deleteLeague() {
        val l = league ?: return
        if (l.personal) return
        db?.collection("crease_leagues")?.document(l.id)?.delete()?.addOnFailureListener(::fail)
        uid?.let { me -> db?.collection("crease_users")?.document(me)?.update("leagues", FieldValue.arrayRemove(l.id)) }
        leagueDocs = leagueDocs - l.id
        home(); closeLeague()
    }

    fun loadInvite() {
        if (!cloud) { inviteCode = inviteCode ?: "K7Q2M9XR"; return }
        lref()?.collection("private")?.document("invite")?.get()?.addOnSuccessListener { inviteCode = it.getString("code") }
    }

    fun newInvite() {
        val d = db ?: return
        val l = league ?: return
        val code = genCode(8)
        d.batch().apply {
            set(d.collection("crease_leagues").document(l.id).collection("private").document("invite"), mapOf("code" to code))
            set(d.collection("crease_codes").document(code), mapOf("lid" to l.id, "type" to "invite"))
        }.commit().addOnSuccessListener { inviteCode = code }.addOnFailureListener(::fail)
    }

    fun removeScorer(s: Scorer) {
        scorers = scorers.filterNot { it.uid == s.uid }
        lref()?.collection("scorers")?.document(s.uid)?.delete()?.addOnFailureListener(::fail)
    }

    fun makeAdmin(s: Scorer) {
        val l = league ?: return
        updateLeague(l.copy(admins = (l.admins + s.uid).distinct(), members = l.members + (s.uid to s.name)))
    }

    fun leaveLeague() {
        val l = league ?: return
        val me = uid ?: return
        lref()?.collection("scorers")?.document(me)?.delete()
        db?.collection("crease_users")?.document(me)?.update("leagues", FieldValue.arrayRemove(l.id))
        home(); closeLeague()
    }

    // ============================================================ players & teams

    fun addPlayer(name: String, role: String = "", bat: String = "RHB", bowl: String = ""): Player {
        val p = Player(newId(), name.trim(), role, bat, bowl)
        updatePlayer(p)
        return p
    }

    fun updatePlayer(p: Player) {
        players = players + (p.id to p)
        lref()?.collection("players")?.document(p.id)?.set(playerMap(p))?.addOnFailureListener(::fail)
    }

    fun playerInMatches(id: String) = matches.any { m -> m.setup?.teams?.any { id in it.squad } == true }

    fun deletePlayer(id: String) {
        teams.filter { id in it.players }.forEach { saveTeam(it.copy(players = it.players - id)) }
        if (!playerInMatches(id)) {
            players = players - id
            lref()?.collection("players")?.document(id)?.delete()
        }
    }

    fun saveTeam(t: Team) {
        teams = (if (teams.any { it.id == t.id }) teams.map { if (it.id == t.id) t else it } else teams + t).sortedBy { it.name.lowercase() }
        lref()?.collection("teams")?.document(t.id)?.set(teamMap(t))?.addOnFailureListener(::fail)
    }

    fun deleteTeam(id: String) {
        teams = teams.filterNot { it.id == id }
        lref()?.collection("teams")?.document(id)?.delete()
    }

    fun requestClaim(p: Player) {
        val me = uid ?: return
        val l = league ?: return
        players = players + (p.id to p.copy(claimRequest = me, claimName = userName))
        lref()?.collection("players")?.document(p.id)?.update(mapOf("claimRequest" to me, "claimName" to userName))?.addOnFailureListener(::fail)
        db?.collection("crease_users")?.document(me)?.set(mapOf("requests" to FieldValue.arrayUnion("${l.id}/${p.id}")), SetOptions.merge())
    }

    fun approveClaim(p: Player) = updatePlayer(p.copy(claimedBy = p.claimRequest, claimRequest = null))
    fun denyClaim(p: Player) = updatePlayer(p.copy(claimRequest = null, claimName = null))
    fun unclaim(p: Player) = updatePlayer(p.copy(claimedBy = null, claimName = null))

    // ============================================================ matches

    /** Start a match: either a brand new one or an existing fixture ([fixtureId]). */
    fun startMatch(setup: MatchSetup, fixtureId: String?, stage: String): String {
        val id = fixtureId ?: setup.id
        val s = setup.copy(id = id)
        val old = fixtureId?.let { match(it) }
        val code = genCode(6)
        val meta = (old?.meta ?: MatchMeta()).copy(
            status = "live", stage = old?.meta?.stage?.ifBlank { stage } ?: stage, scorer = uid, scorerName = userName,
            handoverTo = null, code = code, updatedAt = System.currentTimeMillis(),
        )
        val m = StoredMatch(id, s, emptyList(), meta)
        matches = sortMatches(listOf(m) + matches.filterNot { it.id == id })
        val d = db ?: return id
        val l = league ?: return id
        d.batch().apply {
            set(d.collection("crease_leagues").document(l.id).collection("matches").document(id), matchMap(m) + ("summary" to summary(m).toMap()))
            set(d.collection("crease_codes").document(code), mapOf("lid" to l.id, "mid" to id, "type" to "match"))
        }.commit().addOnFailureListener(::fail)
        return id
    }

    fun addEvent(id: String, e: Ev) = mutate(id) { it + e.copy(at = System.currentTimeMillis()) }
    fun undo(id: String) = mutate(id) { MatchState.undo(it) }

    private fun mutate(id: String, f: (List<Ev>) -> List<Ev>) {
        val m = match(id) ?: return
        val setup = m.setup ?: return
        val events = f(m.events)
        val st = MatchState(setup, events)
        val status = if (st.phase == Phase.OVER) "done" else "live"
        val n = m.copy(events = events, meta = m.meta.copy(status = status, updatedAt = System.currentTimeMillis()))
        matches = matches.map { if (it.id == id) n else it }
        synchronized(cache) { cache.remove(m); cache[n] = st }
        lref()?.collection("matches")?.document(id)?.update(
            mapOf("ev" to Json.events(events), "status" to status, "updatedAt" to n.meta.updatedAt, "summary" to summary(n).toMap()),
        )?.addOnFailureListener(::fail)
        if (status == "done" && m.meta.status != "done") onFinished(n, st)
    }

    /** Fill the final's slots as semi-finals finish. */
    private fun onFinished(m: StoredMatch, s: MatchState) {
        val stage = m.meta.stage
        if (!stage.startsWith("Semi-final")) return
        val w = s.result?.winner ?: return
        if (w < 0) return
        val winner = s.setup.teams[w].teamId
        val fin = matches.firstOrNull { it.meta.stage == "Final" && it.setup == null } ?: return
        val meta = if (stage.endsWith("1")) fin.meta.copy(teamA = winner, labelA = null) else fin.meta.copy(teamB = winner, labelB = null)
        saveMeta(fin.copy(meta = meta))
    }

    private fun saveMeta(m: StoredMatch) {
        matches = matches.map { if (it.id == m.id) m else it }
        lref()?.collection("matches")?.document(m.id)?.set(matchMap(m))?.addOnFailureListener(::fail)
    }

    fun deleteMatch(id: String) {
        matches = matches.filterNot { it.id == id }
        lref()?.collection("matches")?.document(id)?.delete()
    }

    fun handOver(m: StoredMatch, to: Scorer) {
        val me = uid ?: return
        val l = league ?: return
        lref()?.collection("matches")?.document(m.id)?.update(mapOf("handoverTo" to to.uid, "updatedAt" to System.currentTimeMillis()))?.addOnFailureListener(::fail)
        db?.collection("crease_users")?.document(to.uid)?.collection("inbox")?.document(m.id)?.set(
            mapOf("lid" to l.id, "mid" to m.id, "from" to me, "fromName" to userName, "title" to (m.setup?.title ?: "Match"), "at" to System.currentTimeMillis()),
        )?.addOnFailureListener(::fail)
        saveLocalMeta(m.copy(meta = m.meta.copy(handoverTo = to.uid)))
        message = "Waiting for ${to.name} to accept"
    }

    fun acceptHandover(h: Handover) {
        val d = db ?: return
        val me = uid ?: return
        d.collection("crease_leagues").document(h.lid).collection("matches").document(h.mid)
            .update(mapOf("scorer" to me, "scorerName" to userName, "handoverTo" to null, "updatedAt" to System.currentTimeMillis()))
            .addOnSuccessListener { openLeague(h.lid); go(Screen.Score(h.mid)) }
            .addOnFailureListener(::fail)
        d.collection("crease_users").document(me).collection("inbox").document(h.id).delete()
    }

    fun declineHandover(h: Handover) {
        val me = uid ?: return
        inbox = inbox.filterNot { it.id == h.id }
        db?.collection("crease_users")?.document(me)?.collection("inbox")?.document(h.id)?.delete()
    }

    fun takeOver(m: StoredMatch) {
        val me = uid ?: return
        lref()?.collection("matches")?.document(m.id)?.update(mapOf("scorer" to me, "scorerName" to userName, "handoverTo" to null, "updatedAt" to System.currentTimeMillis()))
            ?.addOnFailureListener(::fail)
        saveLocalMeta(m.copy(meta = m.meta.copy(scorer = me, scorerName = userName, handoverTo = null)))
    }

    private fun saveLocalMeta(m: StoredMatch) { matches = matches.map { if (it.id == m.id) m else it } }

    /** People who can receive the scoring: admins and scorers of this league, except me. */
    fun handoverTargets(): List<Scorer> {
        val l = league ?: return emptyList()
        val admins = l.admins.map { Scorer(it, l.members[it] ?: "Admin") }
        return (admins + scorers).distinctBy { it.uid }.filter { it.uid != uid }
    }

    // ============================================================ fixtures

    data class FixtureSpec(val a: String?, val b: String?, val stage: String, val round: Int, val order: Int, val labelA: String? = null, val labelB: String? = null)

    fun scheduledCount() = matches.count { it.setup == null }

    private fun createFixtures(specs: List<FixtureSpec>, replace: Boolean) {
        val l = league ?: return
        val old = if (replace) matches.filter { it.setup == null } else emptyList()
        val new = specs.map { f ->
            StoredMatch(newId(), null, emptyList(), MatchMeta(status = "scheduled", stage = f.stage, round = f.round, order = f.order,
                teamA = f.a, teamB = f.b, labelA = f.labelA, labelB = f.labelB, updatedAt = System.currentTimeMillis()))
        }
        matches = sortMatches(matches.filterNot { it in old } + new)
        val d = db ?: return
        val col = d.collection("crease_leagues").document(l.id).collection("matches")
        (old.map { it to false } + new.map { it to true }).chunked(400).forEach { chunk ->
            d.batch().apply { chunk.forEach { (m, add) -> if (add) set(col.document(m.id), matchMap(m)) else delete(col.document(m.id)) } }
                .commit().addOnFailureListener(::fail)
        }
    }

    /** Round robin for the league stage, optionally in groups. */
    fun generateLeague(teamIds: List<String>, double: Boolean, groups: Int, replace: Boolean) {
        val specs = mutableListOf<FixtureSpec>()
        if (groups <= 1) {
            League.roundRobin(teamIds.shuffled(), double).forEachIndexed { r, games ->
                games.forEachIndexed { i, (a, b) -> specs += FixtureSpec(a, b, "League", r + 1, i) }
            }
            teams.filter { it.id in teamIds && it.group != null }.forEach { saveTeam(it.copy(group = null)) }
        } else {
            League.groups(teamIds.shuffled(), groups).forEachIndexed { gi, g ->
                val gname = League.groupName(gi)
                g.forEach { tid -> team(tid)?.let { saveTeam(it.copy(group = gname)) } }
                League.roundRobin(g, double).forEachIndexed { r, games ->
                    games.forEachIndexed { i, (a, b) -> specs += FixtureSpec(a, b, gname, r + 1, gi * 100 + i) }
                }
            }
        }
        createFixtures(specs, replace)
    }

    /** Playoffs from the current table: top 2 → final, or top 4 → semis + final. */
    fun generatePlayoffs(top: Int) {
        val l = league ?: return
        val maxRound = matches.maxOfOrNull { it.meta.round } ?: 0
        val byGroup = teams.filter { it.group != null }.groupBy { it.group!! }.toSortedMap()
        val specs = mutableListOf<FixtureSpec>()
        if (byGroup.size >= 2) {
            val t = byGroup.values.map { ts -> League.standings(tableStates(), ts.map { it.id }, l.points).map { it.teamId } }
            if (top == 2) specs += FixtureSpec(t[0].getOrNull(0), t[1].getOrNull(0), "Final", maxRound + 1, 0)
            else {
                specs += FixtureSpec(t[0].getOrNull(0), t[1].getOrNull(1), "Semi-final 1", maxRound + 1, 0)
                specs += FixtureSpec(t[1].getOrNull(0), t[0].getOrNull(1), "Semi-final 2", maxRound + 1, 1)
                specs += FixtureSpec(null, null, "Final", maxRound + 2, 0, "Winner SF1", "Winner SF2")
            }
        } else {
            val t = League.standings(tableStates(), teams.map { it.id }, l.points).map { it.teamId }
            if (top == 2) specs += FixtureSpec(t.getOrNull(0), t.getOrNull(1), "Final", maxRound + 1, 0)
            else {
                specs += FixtureSpec(t.getOrNull(0), t.getOrNull(3), "Semi-final 1", maxRound + 1, 0)
                specs += FixtureSpec(t.getOrNull(1), t.getOrNull(2), "Semi-final 2", maxRound + 1, 1)
                specs += FixtureSpec(null, null, "Final", maxRound + 2, 0, "Winner SF1", "Winner SF2")
            }
        }
        createFixtures(specs, replace = false)
    }

    fun hasPlayoffs() = matches.any { it.meta.stage.startsWith("Semi") || it.meta.stage == "Final" }

    // ============================================================ summary (for home cards + web page)

    fun summary(m: StoredMatch): Summary {
        val setup = m.setup
        val l = league
        if (setup == null) return Summary(title = "Fixture", status = m.meta.status, league = l?.name ?: "", stage = m.meta.stage)
        val s = state(m) ?: MatchState(setup, m.events)
        val inn = s.current
        val bowlerId = inn?.let { it.bowler ?: it.lastOverBowler }
        return Summary(
            title = setup.title, format = setup.format, status = m.meta.status, line = s.status(),
            teams = setup.teams.mapIndexed { i, t -> SumTeam(t.name, t.short, t.color, teamScores(s, i)) },
            winner = s.result?.winner ?: -1,
            batting = inn?.batting ?: -1,
            score = inn?.let { s.scoreText(it) } ?: "",
            overs = inn?.let { s.oversText(it.balls) } ?: "",
            crr = inn?.let { String.format("%.2f", s.runRate(it)) } ?: "",
            rrr = inn?.let { s.requiredRate(it)?.let { r -> String.format("%.2f", r) } } ?: "",
            target = inn?.target ?: 0,
            bat = inn?.let { i -> listOfNotNull(i.striker, i.nonStriker).mapNotNull { id -> i.batters[id]?.let { SumBat(name(id), it.runs, it.balls, id == i.striker) } } } ?: emptyList(),
            bowl = bowlerId?.let { name(it) } ?: "",
            bowlFig = inn?.let { i -> bowlerId?.let { b -> i.bowlers[b]?.let { "${s.oversText(it.balls)}-${it.maidens}-${it.runs}-${it.wkts}" } } } ?: "",
            over = inn?.overs?.lastOrNull()?.balls ?: emptyList(),
            at = setup.createdAt,
            league = l?.name ?: "",
            stage = m.meta.stage,
        )
    }

    // ============================================================ mapping

    private fun leagueMap(l: LeagueDoc) = mapOf(
        "name" to l.name, "short" to l.short, "color" to l.color, "kind" to l.kind, "code" to l.code,
        "admins" to l.admins, "members" to l.members, "createdBy" to l.createdBy, "createdAt" to l.createdAt,
        "points" to mapOf("win" to l.points.win, "tie" to l.points.tie, "nr" to l.points.noResult, "loss" to l.points.loss),
        "rules" to Json.rules(l.rules).toString(), "format" to l.format,
    )

    @Suppress("UNCHECKED_CAST")
    private fun leagueFrom(id: String, d: Map<String, Any?>): LeagueDoc {
        val p = d["points"] as? Map<String, Any?> ?: emptyMap()
        fun pi(k: String, def: Int) = (p[k] as? Number)?.toInt() ?: def
        return LeagueDoc(
            id, d["name"] as? String ?: "League", d["short"] as? String ?: "", (d["color"] as? Number)?.toLong() ?: TeamColors[0],
            d["kind"] as? String ?: "league", d["code"] as? String ?: "",
            d["admins"] as? List<String> ?: emptyList(), d["members"] as? Map<String, String> ?: emptyMap(),
            d["createdBy"] as? String ?: "", (d["createdAt"] as? Number)?.toLong() ?: 0,
            PointsRule(pi("win", 2), pi("tie", 1), pi("nr", 1), pi("loss", 0)),
            (d["rules"] as? String)?.let { runCatching { Json.rules(JSONObject(it)) }.getOrNull() } ?: Presets[0].rules,
            d["format"] as? String ?: "T20",
        )
    }

    private fun playerMap(p: Player) = mapOf(
        "name" to p.name, "role" to p.role, "bat" to p.batHand, "bowl" to p.bowlStyle,
        "claimedBy" to p.claimedBy, "claimRequest" to p.claimRequest, "claimName" to p.claimName,
    )

    private fun playerFrom(id: String, d: Map<String, Any?>) = Player(
        id, d["name"] as? String ?: "Player", d["role"] as? String ?: "", d["bat"] as? String ?: "RHB", d["bowl"] as? String ?: "",
        d["claimedBy"] as? String, d["claimRequest"] as? String, d["claimName"] as? String,
    )

    private fun teamMap(t: Team) = mapOf("name" to t.name, "short" to t.short, "color" to t.color, "players" to t.players, "group" to t.group)

    @Suppress("UNCHECKED_CAST")
    private fun teamFrom(id: String, d: Map<String, Any?>) = Team(
        id, d["name"] as? String ?: "Team", d["short"] as? String ?: "", (d["color"] as? Number)?.toLong() ?: TeamColors[0],
        d["players"] as? List<String> ?: emptyList(), d["group"] as? String,
    )

    private fun matchMap(m: StoredMatch): Map<String, Any?> = mapOf(
        "setup" to m.setup?.let { Json.setup(it).toString() }, "ev" to Json.events(m.events),
        "status" to m.meta.status, "stage" to m.meta.stage, "round" to m.meta.round, "order" to m.meta.order,
        "teamA" to m.meta.teamA, "teamB" to m.meta.teamB, "labelA" to m.meta.labelA, "labelB" to m.meta.labelB,
        "scorer" to m.meta.scorer, "scorerName" to m.meta.scorerName, "handoverTo" to m.meta.handoverTo,
        "code" to m.meta.code, "updatedAt" to m.meta.updatedAt,
    )

    private fun matchFrom(id: String, d: Map<String, Any?>) = StoredMatch(
        id,
        (d["setup"] as? String)?.let { Json.setup(JSONObject(it)) },
        Json.events(d["ev"] as? String),
        MatchMeta(
            d["status"] as? String ?: "live", d["stage"] as? String ?: "", (d["round"] as? Number)?.toInt() ?: 0, (d["order"] as? Number)?.toInt() ?: 0,
            d["teamA"] as? String, d["teamB"] as? String, d["labelA"] as? String, d["labelB"] as? String,
            d["scorer"] as? String, d["scorerName"] as? String, d["handoverTo"] as? String,
            d["code"] as? String, (d["updatedAt"] as? Number)?.toLong() ?: 0,
        ),
    )

    // ============================================================ test seeding (offline only)

    fun seedLeague(l: LeagueDoc, mine: Boolean = true) {
        leagueDocs = leagueDocs + (l.id to l); league = l; leagueLoaded = true
        if (mine) myLeagueIds = (myLeagueIds + l.id).distinct()
    }
    fun seedFollow(f: Follow) { follows = follows + f }
    fun seedLive(c: LiveCard) { liveByLeague = liveByLeague + (c.lid to (liveByLeague[c.lid].orEmpty() + c)) }
    fun seedInbox(h: Handover) { inbox = inbox + h }
    fun seedScorer(s: Scorer) { scorers = scorers + s }
    fun seedMeta(id: String, f: (MatchMeta) -> MatchMeta) { matches = matches.map { if (it.id == id) it.copy(meta = f(it.meta)) else it } }

    companion object {
        fun newId() = UUID.randomUUID().toString().replace("-", "").take(16)
        private val rnd = SecureRandom()
        private const val ALPHA = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        fun genCode(n: Int) = String(CharArray(n) { ALPHA[rnd.nextInt(ALPHA.length)] })
        const val LINK = "https://ihossain9652.github.io/crease/?c="
    }
}

// ---------------------------------------------------------------- summary model

data class SumTeam(val name: String, val short: String, val color: Long, val score: String)
data class SumBat(val n: String, val r: Int, val b: Int, val strike: Boolean)

data class Summary(
    val title: String = "", val format: String = "", val status: String = "live", val line: String = "",
    val teams: List<SumTeam> = emptyList(), val winner: Int = -1,
    val batting: Int = -1, val score: String = "", val overs: String = "", val crr: String = "", val rrr: String = "", val target: Int = 0,
    val bat: List<SumBat> = emptyList(), val bowl: String = "", val bowlFig: String = "", val over: List<String> = emptyList(),
    val at: Long = 0, val league: String = "", val stage: String = "",
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "title" to title, "format" to format, "status" to status, "line" to line,
        "teams" to teams.map { mapOf("name" to it.name, "short" to it.short, "color" to it.color, "score" to it.score) },
        "winner" to winner, "batting" to batting, "score" to score, "overs" to overs, "crr" to crr, "rrr" to rrr, "target" to target,
        "bat" to bat.map { mapOf("n" to it.n, "r" to it.r, "b" to it.b, "s" to it.strike) },
        "bowl" to bowl, "bowlFig" to bowlFig, "over" to over, "at" to at, "league" to league, "stage" to stage,
    )

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun from(raw: Any?): Summary {
            val d = raw as? Map<String, Any?> ?: return Summary()
            fun s(k: String) = d[k] as? String ?: ""
            fun i(k: String, def: Int = 0) = (d[k] as? Number)?.toInt() ?: def
            return Summary(
                s("title"), s("format"), s("status").ifEmpty { "live" }, s("line"),
                (d["teams"] as? List<Map<String, Any?>>)?.map {
                    SumTeam(it["name"] as? String ?: "", it["short"] as? String ?: "", (it["color"] as? Number)?.toLong() ?: TeamColors[0], it["score"] as? String ?: "")
                } ?: emptyList(),
                i("winner", -1), i("batting", -1), s("score"), s("overs"), s("crr"), s("rrr"), i("target"),
                (d["bat"] as? List<Map<String, Any?>>)?.map {
                    SumBat(it["n"] as? String ?: "", (it["r"] as? Number)?.toInt() ?: 0, (it["b"] as? Number)?.toInt() ?: 0, it["s"] as? Boolean ?: false)
                } ?: emptyList(),
                s("bowl"), s("bowlFig"), (d["over"] as? List<String>) ?: emptyList(), (d["at"] as? Number)?.toLong() ?: 0, s("league"), s("stage"),
            )
        }
    }
}
