package com.crease.app.engine

class Career(val id: String) {
    var matches = 0
    // batting
    var innings = 0; var notOuts = 0; var runs = 0; var balls = 0; var fours = 0; var sixes = 0
    var best = 0; var bestNotOut = false; var fifties = 0; var hundreds = 0; var ducks = 0
    // bowling
    var bowlInnings = 0; var bowlBalls = 0; var conceded = 0; var wkts = 0; var maidens = 0
    var bestW = 0; var bestR = 0; var fiveW = 0; var threeW = 0
    // fielding
    var catches = 0; var stumpings = 0; var runOuts = 0
    var wins = 0

    val outs get() = innings - notOuts
    val avg: Double? get() = if (outs == 0) null else runs.toDouble() / outs
    val sr: Double? get() = if (balls == 0) null else runs * 100.0 / balls
    val bowlAvg: Double? get() = if (wkts == 0) null else conceded.toDouble() / wkts
    val econ: Double? get() = if (bowlBalls == 0) null else conceded * 6.0 / bowlBalls
    val bowlSr: Double? get() = if (wkts == 0) null else bowlBalls.toDouble() / wkts
    val bestText get() = if (innings == 0) "-" else "$best${if (bestNotOut) "*" else ""}"
    val bestBowlText get() = if (bowlInnings == 0) "-" else "$bestW/$bestR"
}

/** One player's line in one match, for "recent form" lists. */
data class MatchLine(
    val matchId: String, val title: String, val date: Long,
    val bat: String?, val bowl: String?,
)

object Stats {
    fun careers(matches: List<MatchState>): Map<String, Career> {
        val map = HashMap<String, Career>()
        fun c(id: String) = map.getOrPut(id) { Career(id) }
        for (m in matches) {
            for ((t, team) in m.setup.teams.withIndex()) for (p in team.squad) {
                val cc = c(p); cc.matches++
                if (m.result?.winner == t) cc.wins++
            }
            for (inn in m.innings) {
                for (b in inn.batters.values) {
                    val cc = c(b.id)
                    cc.innings++
                    if (!b.isOut) cc.notOuts++
                    cc.runs += b.runs; cc.balls += b.balls; cc.fours += b.fours; cc.sixes += b.sixes
                    if (b.runs > cc.best || (b.runs == cc.best && !b.isOut)) { cc.best = b.runs; cc.bestNotOut = !b.isOut }
                    if (b.runs >= 100) cc.hundreds++ else if (b.runs >= 50) cc.fifties++
                    if (b.runs == 0 && b.isOut && b.out != HowOut.RETIRED_OUT) cc.ducks++
                    when (b.out) {
                        HowOut.CAUGHT -> b.fielder?.let { c(it).catches++ }
                        HowOut.STUMPED -> b.fielder?.let { c(it).stumpings++ }
                        HowOut.RUN_OUT -> b.fielder?.let { c(it).runOuts++ }
                        else -> {}
                    }
                }
                for (w in inn.bowlers.values) {
                    if (w.balls == 0 && w.runs == 0 && w.wkts == 0) continue
                    val cc = c(w.id)
                    cc.bowlInnings++
                    cc.bowlBalls += w.balls; cc.conceded += w.runs; cc.wkts += w.wkts; cc.maidens += w.maidens
                    if (cc.bowlInnings == 1 || w.wkts > cc.bestW || (w.wkts == cc.bestW && w.runs < cc.bestR)) { cc.bestW = w.wkts; cc.bestR = w.runs }
                    if (w.wkts >= 5) cc.fiveW++ else if (w.wkts >= 3) cc.threeW++
                }
            }
        }
        return map
    }

    fun lines(player: String, matches: List<MatchState>): List<MatchLine> =
        matches.filter { m -> m.setup.teams.any { player in it.squad } }
            .sortedByDescending { it.setup.createdAt }
            .map { m ->
                val bats = m.innings.mapNotNull { it.batters[player] }
                val bowls = m.innings.mapNotNull { inn -> inn.bowlers[player]?.takeIf { it.balls > 0 || it.runs > 0 } }
                val bpo = m.rules.ballsPerOver
                MatchLine(
                    m.setup.id, m.setup.title, m.setup.createdAt,
                    bats.takeIf { it.isNotEmpty() }?.joinToString(" & ") { "${it.runs}${if (it.isOut) "" else "*"} (${it.balls})" },
                    bowls.takeIf { it.isNotEmpty() }?.joinToString(" & ") { "${it.wkts}/${it.runs} (${it.balls / bpo}.${it.balls % bpo})" },
                )
            }
}

fun Double?.f1(): String = if (this == null) "-" else String.format("%.1f", this)
fun Double?.f2(): String = if (this == null) "-" else String.format("%.2f", this)
fun oversOf(balls: Int, bpo: Int = 6) = "${balls / bpo}.${balls % bpo}"
