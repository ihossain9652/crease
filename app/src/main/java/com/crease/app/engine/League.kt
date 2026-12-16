package com.crease.app.engine

data class PointsRule(val win: Int = 2, val tie: Int = 1, val noResult: Int = 1, val loss: Int = 0)

enum class ResultKind { WIN, TIE, DRAW, NO_RESULT }

fun resultKind(r: Result): ResultKind = when {
    r.winner >= 0 -> ResultKind.WIN
    r.text.contains("tied", true) -> ResultKind.TIE
    r.text.contains("drawn", true) -> ResultKind.DRAW
    else -> ResultKind.NO_RESULT
}

class StandRow(val teamId: String) {
    var played = 0; var won = 0; var lost = 0; var tied = 0; var noResult = 0; var points = 0
    var runsFor = 0; var ballsFor = 0; var runsAgainst = 0; var ballsAgainst = 0
    var bpo = 6
    val form = mutableListOf<Char>()   // W L T N, most recent last
    val nrr: Double
        get() {
            if (ballsFor == 0 || ballsAgainst == 0) return 0.0
            return runsFor * bpo.toDouble() / ballsFor - runsAgainst * bpo.toDouble() / ballsAgainst
        }
}

object League {
    /**
     * Points table from finished matches. NRR follows the usual convention: a side bowled out
     * is treated as having faced its full quota of overs; no-results don't count towards NRR.
     */
    fun standings(matches: List<MatchState>, teamIds: List<String>, pts: PointsRule = PointsRule()): List<StandRow> {
        val rows = LinkedHashMap<String, StandRow>()
        teamIds.forEach { rows[it] = StandRow(it) }
        for (m in matches.sortedBy { it.setup.createdAt }) {
            val res = m.result ?: continue
            val ids = m.setup.teams.map { it.teamId }
            val r = ids.map { rows.getOrPut(it) { StandRow(it) } }
            val kind = resultKind(res)
            for (i in 0..1) {
                val row = r[i]
                row.played++
                row.bpo = m.rules.ballsPerOver
                when (kind) {
                    ResultKind.WIN -> if (res.winner == i) { row.won++; row.points += pts.win; row.form += 'W' } else { row.lost++; row.points += pts.loss; row.form += 'L' }
                    ResultKind.TIE, ResultKind.DRAW -> { row.tied++; row.points += pts.tie; row.form += if (kind == ResultKind.TIE) 'T' else 'D' }
                    ResultKind.NO_RESULT -> { row.noResult++; row.points += pts.noResult; row.form += 'N' }
                }
            }
            if (kind == ResultKind.NO_RESULT || m.rules.overs == null) continue
            for (inn in m.innings) {
                val bat = r[inn.batting]; val bowl = r[1 - inn.batting]
                val quota = (inn.oversLimit ?: m.rules.overs ?: 0) * m.rules.ballsPerOver
                val faced = if (inn.closed == Close.ALL_OUT) quota else inn.balls
                bat.runsFor += inn.runs; bat.ballsFor += faced
                bowl.runsAgainst += inn.runs; bowl.ballsAgainst += faced
            }
        }
        return rows.values.sortedWith(compareByDescending<StandRow> { it.points }.thenByDescending { it.nrr }.thenByDescending { it.won })
    }

    /** Round robin by the circle method. Returns rounds of pairings; with an odd count one side sits out each round. */
    fun roundRobin(teams: List<String>, double: Boolean = false): List<List<Pair<String, String>>> {
        if (teams.size < 2) return emptyList()
        val list: MutableList<String?> = teams.toMutableList()
        if (list.size % 2 == 1) list += null
        val n = list.size
        val rounds = mutableListOf<List<Pair<String, String>>>()
        val rot = list.toMutableList()
        for (r in 0 until n - 1) {
            val games = mutableListOf<Pair<String, String>>()
            for (i in 0 until n / 2) {
                val a = rot[i]; val b = rot[n - 1 - i]
                if (a != null && b != null) games += if ((r + i) % 2 == 0) a to b else b to a
            }
            rounds += games
            // keep the first fixed, rotate the rest
            val last = rot.removeAt(n - 1)
            rot.add(1, last)
        }
        if (double) rounds += rounds.map { round -> round.map { (a, b) -> b to a } }
        return rounds
    }

    /** Split into groups in snake order (A B B A A B …) to keep groups balanced by seeding. */
    fun groups(teams: List<String>, count: Int): List<List<String>> {
        val g = List(count) { mutableListOf<String>() }
        teams.forEachIndexed { i, t ->
            val lap = i / count; val pos = i % count
            g[if (lap % 2 == 0) pos else count - 1 - pos] += t
        }
        return g
    }

    fun groupName(i: Int) = "Group ${'A' + i}"
}
