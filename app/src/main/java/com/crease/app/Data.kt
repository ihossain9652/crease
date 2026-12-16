package com.crease.app

import com.crease.app.engine.Ev
import com.crease.app.engine.EvType
import com.crease.app.engine.Extra
import com.crease.app.engine.HowOut
import com.crease.app.engine.MatchSetup
import com.crease.app.engine.Rules
import com.crease.app.engine.TeamSnap
import org.json.JSONArray
import org.json.JSONObject

data class Player(
    val id: String,
    val name: String,
    val role: String = "",       // Batter, Bowler, All-rounder, Keeper
    val batHand: String = "RHB",
    val bowlStyle: String = "",
    val claimedBy: String? = null,     // uid of the signed-in user this player belongs to
    val claimRequest: String? = null,  // uid asking to claim, waiting for an admin
    val claimName: String? = null,
)

data class Team(
    val id: String,
    val name: String,
    val short: String,
    val color: Long,
    val players: List<String>,
    val group: String? = null,
)

/** Fixture / scheduling and cloud bookkeeping for a match. */
data class MatchMeta(
    val status: String = "live",          // scheduled, live, done
    val stage: String = "",               // "", "League", "Group A", "Semi-final 1", "Final" …
    val round: Int = 0,
    val order: Int = 0,
    val teamA: String? = null,            // fixture sides before the match starts
    val teamB: String? = null,
    val labelA: String? = null,           // "Winner SF1" etc. while a playoff slot is unknown
    val labelB: String? = null,
    val scorer: String? = null,
    val scorerName: String? = null,
    val handoverTo: String? = null,
    val code: String? = null,
    val updatedAt: Long = 0,
)

/** A match: [setup] is null while it's only a fixture. */
data class StoredMatch(val id: String, val setup: MatchSetup?, val events: List<Ev>, val meta: MatchMeta = MatchMeta())

data class LeagueDoc(
    val id: String,
    val name: String,
    val short: String,
    val color: Long,
    val kind: String = "league",          // league | personal
    val code: String = "",
    val admins: List<String> = emptyList(),
    val members: Map<String, String> = emptyMap(),   // uid -> display name (admins)
    val createdBy: String = "",
    val createdAt: Long = 0,
    val points: com.crease.app.engine.PointsRule = com.crease.app.engine.PointsRule(),
    val rules: Rules = Rules(),
    val format: String = "T20",
) {
    val personal get() = kind == "personal"
}

data class Scorer(val uid: String, val name: String, val email: String = "")

data class Follow(val code: String, val lid: String, val mid: String?, val title: String)

data class Handover(val id: String, val lid: String, val mid: String, val from: String, val fromName: String, val title: String, val at: Long)

val TeamColors = listOf(
    0xFF0F5132, 0xFF1D4E89, 0xFFB5179E, 0xFFD62828, 0xFFF77F00, 0xFF6A4C93,
    0xFF2A9D8F, 0xFF264653, 0xFF8D6E63, 0xFF3A86FF, 0xFFE63946, 0xFF457B9D,
)

/** Hand-written JSON so the format stays stable and readable on disk. */
object Json {
    private fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null
    private fun JSONObject.intOrNull(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null
    private fun strList(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it) }

    fun player(p: Player) = JSONObject().put("id", p.id).put("name", p.name).put("role", p.role)
        .put("bat", p.batHand).put("bowl", p.bowlStyle)

    fun player(o: JSONObject) = Player(o.getString("id"), o.getString("name"), o.optString("role"), o.optString("bat", "RHB"), o.optString("bowl"))

    fun team(t: Team) = JSONObject().put("id", t.id).put("name", t.name).put("short", t.short)
        .put("color", t.color).put("players", JSONArray(t.players))

    fun team(o: JSONObject) = Team(o.getString("id"), o.getString("name"), o.getString("short"), o.getLong("color"), strList(o.optJSONArray("players")))

    fun rules(r: Rules) = JSONObject().apply {
        put("overs", r.overs ?: JSONObject.NULL)
        put("ips", r.inningsPerSide); put("bpo", r.ballsPerOver)
        put("wd", r.wideRuns); put("nb", r.noBallRuns)
        put("wdRe", r.wideReball); put("nbRe", r.noBallReball)
        put("fh", r.freeHit); put("last", r.lastManBats)
        put("maxOv", r.maxBowlerOvers ?: JSONObject.NULL)
        put("fo", r.followOn ?: JSONObject.NULL)
        put("shots", r.shotDirection)
    }

    fun rules(o: JSONObject) = Rules(
        overs = o.intOrNull("overs"),
        inningsPerSide = o.optInt("ips", 1), ballsPerOver = o.optInt("bpo", 6),
        wideRuns = o.optInt("wd", 1), noBallRuns = o.optInt("nb", 1),
        wideReball = o.optBoolean("wdRe", true), noBallReball = o.optBoolean("nbRe", true),
        freeHit = o.optBoolean("fh", true), lastManBats = o.optBoolean("last", false),
        maxBowlerOvers = o.intOrNull("maxOv"), followOn = o.intOrNull("fo"),
        shotDirection = o.optBoolean("shots", true),
    )

    fun snap(t: TeamSnap) = JSONObject().put("id", t.teamId).put("name", t.name).put("short", t.short)
        .put("color", t.color).put("squad", JSONArray(t.squad))

    fun snap(o: JSONObject) = TeamSnap(o.getString("id"), o.getString("name"), o.getString("short"), o.getLong("color"), strList(o.optJSONArray("squad")))

    fun setup(s: MatchSetup) = JSONObject().apply {
        put("id", s.id); put("title", s.title); put("at", s.createdAt)
        put("teams", JSONArray(s.teams.map { snap(it) }))
        put("rules", rules(s.rules))
        put("toss", s.tossWinner); put("tossBat", s.tossBat)
        put("venue", s.venue); put("format", s.format)
    }

    fun setup(o: JSONObject): MatchSetup {
        val ts = o.getJSONArray("teams")
        return MatchSetup(
            o.getString("id"), o.getString("title"), o.getLong("at"),
            (0 until ts.length()).map { snap(ts.getJSONObject(it)) },
            rules(o.getJSONObject("rules")), o.getInt("toss"), o.getBoolean("tossBat"),
            o.optString("venue"), o.optString("format", "Custom"),
        )
    }

    fun ev(e: Ev) = JSONObject().apply {
        put("t", e.type.name)
        if (e.team != -1) put("tm", e.team)
        e.p1?.let { put("p1", it) }; e.p2?.let { put("p2", it) }; e.p3?.let { put("p3", it) }
        if (e.runs != 0) put("r", e.runs)
        if (e.extra != Extra.NONE) put("x", e.extra.name)
        if (e.extraRuns != 0) put("xr", e.extraRuns)
        e.out?.let { put("o", it.name) }
        e.outBatter?.let { put("ob", it) }
        e.fielder?.let { put("f", it) }
        e.ang?.let { put("a", it.toDouble()) }
        e.dist?.let { put("d", it.toDouble()) }
        if (e.flag) put("fl", true)
        e.note?.let { put("n", it) }
        if (e.at != 0L) put("at", e.at)
    }

    fun ev(o: JSONObject) = Ev(
        type = EvType.valueOf(o.getString("t")),
        team = o.optInt("tm", -1),
        p1 = o.str("p1"), p2 = o.str("p2"), p3 = o.str("p3"),
        runs = o.optInt("r", 0),
        extra = o.str("x")?.let { Extra.valueOf(it) } ?: Extra.NONE,
        extraRuns = o.optInt("xr", 0),
        out = o.str("o")?.let { HowOut.valueOf(it) },
        outBatter = o.str("ob"), fielder = o.str("f"),
        ang = if (o.has("a")) o.getDouble("a").toFloat() else null,
        dist = if (o.has("d")) o.getDouble("d").toFloat() else null,
        flag = o.optBoolean("fl", false),
        note = o.str("n"),
        at = o.optLong("at", 0L),
    )

    fun events(list: List<Ev>): String = JSONArray(list.map { ev(it) }).toString()

    fun events(text: String?): List<Ev> {
        if (text.isNullOrBlank()) return emptyList()
        val a = JSONArray(text)
        return (0 until a.length()).map { ev(a.getJSONObject(it)) }
    }
}
