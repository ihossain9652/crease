package com.crease.app.engine

/** Rebuilds the full match state by replaying the event list. */
class MatchState(val setup: MatchSetup, val events: List<Ev>) {
    val rules get() = setup.rules
    val innings = mutableListOf<Innings>()
    var result: Result? = null
        private set

    init {
        for (e in events) apply(e)
    }

    val current: Innings? get() = innings.lastOrNull()
    val totalInnings get() = 2 * rules.inningsPerSide

    val phase: Phase
        get() {
            if (result != null) return Phase.OVER
            val inn = current ?: return Phase.NEED_INNINGS
            if (inn.closed != null) return Phase.NEED_INNINGS
            if (inn.striker == null || (inn.nonStriker == null && !inn.alone)) return Phase.NEED_BATTER
            if (inn.bowler == null) return Phase.NEED_BOWLER
            return Phase.PLAY
        }

    fun squad(team: Int) = setup.teams[team].squad

    fun allOutWkts(team: Int): Int {
        val n = squad(team).size
        return if (rules.lastManBats) n else n - 1
    }

    /** Batters who can still come in for the current innings. */
    fun availableBatters(inn: Innings = current!!): List<String> =
        squad(inn.batting).filter { id ->
            val c = inn.batters[id]
            id != inn.striker && id != inn.nonStriker && (c == null || (!c.isOut && c.retiredHurt))
        }

    /** Bowling side with whether each may bowl now. */
    fun bowlerOptions(inn: Innings = current!!): List<Pair<String, Boolean>> {
        val max = rules.maxBowlerOvers
        return squad(inn.bowling).map { id ->
            val done = (inn.bowlers[id]?.balls ?: 0) / rules.ballsPerOver
            val ok = id != inn.lastOverBowler && (max == null || done < max)
            id to ok
        }
    }

    fun teamTotal(team: Int) = innings.filter { it.batting == team }.sumOf { it.runs }
    fun inningsCount(team: Int) = innings.count { it.batting == team }

    /** Which side bats next, and whether the follow-on may be enforced instead. */
    fun nextBatting(): Int {
        val n = innings.size
        if (n == 0) return if (setup.tossBat) setup.tossWinner else 1 - setup.tossWinner
        val last = innings.last().batting
        val other = 1 - last
        return if (inningsCount(other) < rules.inningsPerSide) other else last
    }

    fun canFollowOn(): Boolean {
        val f = rules.followOn ?: return false
        if (innings.size != 2 || rules.inningsPerSide < 2) return false
        val first = innings[0]; val second = innings[1]
        return first.runs - second.runs >= f
    }

    fun oversText(balls: Int) = "${balls / rules.ballsPerOver}.${balls % rules.ballsPerOver}"

    fun runRate(inn: Innings): Double = if (inn.balls == 0) 0.0 else inn.runs * rules.ballsPerOver.toDouble() / inn.balls

    fun requiredRate(inn: Innings): Double? {
        val t = inn.target ?: return null
        val lim = inn.oversLimit ?: return null
        val left = lim * rules.ballsPerOver - inn.balls
        if (left <= 0) return null
        return (t - inn.runs) * rules.ballsPerOver.toDouble() / left
    }

    fun ballsLeft(inn: Innings): Int? = inn.oversLimit?.let { it * rules.ballsPerOver - inn.balls }

    /** Whether the new batter should default to the striker's end. */
    fun newBatterOnStrike(): Boolean = current?.striker == null

    // ---------------------------------------------------------------- replay

    private fun apply(e: Ev) {
        if (result != null) return
        when (e.type) {
            EvType.START_INNINGS -> startInnings(e)
            EvType.BALL -> ball(e)
            EvType.NEW_BATTER -> newBatter(e)
            EvType.NEW_BOWLER -> newBowler(e)
            EvType.SWAP_STRIKE -> current?.let { swap(it) }
            EvType.RETIRE -> retire(e)
            EvType.DECLARE -> current?.let { close(it, Close.DECLARED) }
            EvType.END_INNINGS -> current?.let { close(it, Close.ENDED) }
            EvType.END_MATCH -> result = Result(e.team, e.note ?: "Match ended")
            EvType.PENALTY -> current?.let {
                it.extras.penalty += e.runs; it.runs += e.runs
                it.partnership?.let { p -> p.runs += e.runs }
                currentOver(it)?.let { o -> o.runs += e.runs; o.scoreAtEnd = it.runs }
                checkTarget(it)
            }
            EvType.REVISE -> current?.let {
                if (e.team > 0) it.oversLimit = e.team
                if (e.runs > 0) it.target = e.runs
                if (it.closed == null) { checkTarget(it); checkOvers(it) }
            }
        }
    }

    private fun startInnings(e: Ev) {
        val inn = Innings(innings.size, e.team, e.flag)
        inn.oversLimit = rules.overs
        innings += inn
        if (inn.number == totalInnings - 1) {
            inn.target = teamTotal(1 - inn.batting) - teamTotal(inn.batting) + 1
        }
        e.p1?.let { inn.striker = it; inn.batters[it] = BatCard(it) }
        e.p2?.let { inn.nonStriker = it; inn.batters[it] = BatCard(it) }
        if (e.p2 == null && rules.lastManBats) inn.alone = true
        inn.partnerships += Partnership(e.p1, e.p2)
        e.p3?.let { inn.bowler = it; inn.bowlers.getOrPut(it) { BowlCard(it) } }
        // Target may already be met (e.g. negative chase after an innings lead) — unlikely, but keep it sane
        if (inn.target != null && inn.target!! <= 0) inn.target = 1
    }

    private fun currentOver(inn: Innings): OverSum? = inn.overs.lastOrNull()

    private fun overFor(inn: Innings): OverSum {
        val last = inn.overs.lastOrNull()
        if (last == null || last.legal >= rules.ballsPerOver) {
            val o = OverSum(inn.overs.size, inn.bowler)
            inn.overs += o
            return o
        }
        return last
    }

    private fun swap(inn: Innings) {
        if (inn.alone) return
        val s = inn.striker; inn.striker = inn.nonStriker; inn.nonStriker = s
    }

    private fun ball(e: Ev) {
        val inn = current ?: return
        if (inn.closed != null) return
        val strikerId = inn.striker ?: return
        val bowlerId = inn.bowler ?: return
        val bat = inn.batters.getOrPut(strikerId) { BatCard(strikerId) }
        val bowl = inn.bowlers.getOrPut(bowlerId) { BowlCard(bowlerId) }
        val over = overFor(inn)
        if (over.bowler != bowlerId) over.changed = true

        val legal = when (e.extra) {
            Extra.WIDE -> !rules.wideReball
            Extra.NO_BALL -> !rules.noBallReball
            else -> true
        }
        var total = 0
        var conceded = 0
        when (e.extra) {
            Extra.NONE -> { total = e.runs; conceded = e.runs; bat.runs += e.runs }
            Extra.WIDE -> {
                val x = rules.wideRuns + e.extraRuns
                inn.extras.wides += x; total = x; conceded = x; bowl.wides++
            }
            Extra.NO_BALL -> {
                inn.extras.noBalls += rules.noBallRuns
                inn.extras.byes += e.extraRuns
                bat.runs += e.runs
                total = rules.noBallRuns + e.runs + e.extraRuns
                conceded = rules.noBallRuns + e.runs
                bowl.noBalls++
            }
            Extra.BYE -> { inn.extras.byes += e.extraRuns; total = e.extraRuns }
            Extra.LEG_BYE -> { inn.extras.legByes += e.extraRuns; total = e.extraRuns }
        }
        if (e.extra != Extra.WIDE) {
            bat.balls++
            if (e.runs == 4) bat.fours++
            if (e.runs == 6) bat.sixes++
            if (e.runs == 0) bat.dots++
        }
        if (e.ang != null && e.runs > 0) bat.shots += Shot(e.ang, e.dist ?: 0.8f, e.runs)
        bowl.runs += conceded
        if (legal) {
            bowl.balls++; inn.balls++; over.legal++
            if (conceded == 0) bowl.dots++
        }
        inn.runs += total; over.runs += total; over.bowlerRuns += conceded
        inn.partnership?.let { it.runs += total; if (legal) it.balls++ }

        val wasFree = inn.freeHit
        inn.freeHit = (e.extra == Extra.NO_BALL && rules.freeHit) || (wasFree && e.extra == Extra.WIDE)

        over.balls += label(e, total)

        // Runs completed decide whether the batters crossed
        val ran = e.runs + e.extraRuns
        if (ran % 2 == 1) swap(inn)

        if (e.out != null) {
            val outId = e.outBatter ?: strikerId
            val card = inn.batters.getOrPut(outId) { BatCard(outId) }
            card.out = e.out
            card.fielder = e.fielder
            if (e.out.bowlerCredit) { card.bowler = bowlerId; bowl.wkts++ }
            inn.wkts++; over.wkts++
            inn.fow += Fow(inn.wkts, inn.runs, inn.balls, outId)
            if (inn.striker == outId) inn.striker = null
            else if (inn.nonStriker == outId) inn.nonStriker = null
            if (inn.alone) { inn.striker = null }
            // Caught: incoming batter takes strike
            if (e.out == HowOut.CAUGHT && inn.striker != null && inn.nonStriker == null) swap(inn)
        }

        over.scoreAtEnd = inn.runs

        if (legal && over.legal == rules.ballsPerOver) {
            if (!over.changed && over.bowlerRuns == 0) bowl.maidens++
            swap(inn)
            inn.lastOverBowler = bowlerId
            inn.bowler = null
        }

        if (checkTarget(inn)) return
        if (e.out != null && checkAllOut(inn)) return
        checkOvers(inn)
    }

    private fun label(e: Ev, total: Int): String {
        val w = if (e.out != null) "W" else ""
        val core = when (e.extra) {
            Extra.NONE -> if (e.out != null) "" else if (e.runs == 0) "•" else "${e.runs}"
            Extra.WIDE -> if (total == 1) "wd" else "${total}wd"
            Extra.NO_BALL -> if (e.runs + e.extraRuns == 0) "nb" else "${e.runs + e.extraRuns}nb"
            Extra.BYE -> "${e.extraRuns}b"
            Extra.LEG_BYE -> "${e.extraRuns}lb"
        }
        return if (w.isNotEmpty() && core.isNotEmpty()) "$core+W" else core + w
    }

    private fun checkTarget(inn: Innings): Boolean {
        val t = inn.target ?: return false
        if (inn.closed == null && inn.runs >= t) { close(inn, Close.TARGET); return true }
        return false
    }

    private fun checkOvers(inn: Innings): Boolean {
        val lim = inn.oversLimit ?: return false
        if (inn.closed == null && inn.balls >= lim * rules.ballsPerOver) { close(inn, Close.OVERS); return true }
        return false
    }

    /** After a dismissal: close the innings if nobody is left to come in. */
    private fun checkAllOut(inn: Innings): Boolean {
        val vacant = inn.striker == null || inn.nonStriker == null
        if (!vacant) return false
        if (availableBatters(inn).isNotEmpty()) return false
        val remaining = inn.striker ?: inn.nonStriker
        if (rules.lastManBats && remaining != null && !inn.alone) {
            inn.alone = true
            inn.striker = remaining; inn.nonStriker = null
            return false
        }
        if (inn.closed == null) close(inn, Close.ALL_OUT)
        return true
    }

    private fun newBatter(e: Ev) {
        val inn = current ?: return
        val id = e.p1 ?: return
        val card = inn.batters.getOrPut(id) { BatCard(id) }
        card.retiredHurt = false
        if (inn.alone && inn.striker != null) {
            // Someone came back (retired hurt) to join the last batter
            inn.alone = false
        }
        when {
            inn.striker == null && inn.nonStriker == null -> { inn.striker = id }
            inn.striker == null -> inn.striker = id
            inn.nonStriker == null -> inn.nonStriker = id
            else -> return
        }
        val onStrikeNow = inn.striker == id
        if (e.flag != onStrikeNow && inn.striker != null && inn.nonStriker != null) swap(inn)
        val partner = if (inn.striker == id) inn.nonStriker else inn.striker
        inn.partnerships += Partnership(partner, id)
    }

    private fun newBowler(e: Ev) {
        val inn = current ?: return
        val id = e.p1 ?: return
        inn.bowler = id
        inn.bowlers.getOrPut(id) { BowlCard(id) }
        val o = inn.overs.lastOrNull()
        if (o != null && o.legal in 1 until rules.ballsPerOver) o.changed = true
    }

    private fun retire(e: Ev) {
        val inn = current ?: return
        val id = e.p1 ?: return
        val card = inn.batters.getOrPut(id) { BatCard(id) }
        if (e.flag) {
            card.out = HowOut.RETIRED_OUT
            inn.wkts++
            inn.fow += Fow(inn.wkts, inn.runs, inn.balls, id)
        } else card.retiredHurt = true
        if (inn.striker == id) inn.striker = null else if (inn.nonStriker == id) inn.nonStriker = null
        if (inn.alone) inn.striker = null
        checkAllOut(inn)
    }

    private fun close(inn: Innings, why: Close) {
        if (inn.closed != null) return
        inn.closed = why
        inn.freeHit = false
        decide(inn)
    }

    /** Called when an innings closes: settle the match if it is decided. */
    private fun decide(inn: Innings) {
        val b = inn.batting
        val o = 1 - b
        val ips = rules.inningsPerSide
        val isLast = inn.number >= totalInnings - 1 || inn.target != null
        if (isLast) {
            val name = setup.teams
            if (inn.closed == Close.TARGET) {
                val left = allOutWkts(b) - inn.wkts
                result = Result(b, "${name[b].name} won by $left wicket${if (left == 1) "" else "s"}")
                return
            }
            if (rules.overs == null && (inn.closed == Close.ENDED || inn.closed == Close.DECLARED)) {
                result = Result(-1, "Match drawn"); return
            }
            val diff = teamTotal(o) - teamTotal(b)
            result = when {
                diff == 0 -> Result(-1, "Match tied")
                diff > 0 -> Result(o, "${name[o].name} won by $diff run${if (diff == 1) "" else "s"}")
                else -> Result(b, "${name[b].name} won") // shouldn't happen without TARGET
            }
            return
        }
        // Innings victory: one side has used all its innings and still trails the other's total
        if (inningsCount(b) >= ips && inn.closed != Close.DECLARED) {
            if (teamTotal(b) < teamTotal(o)) {
                val diff = teamTotal(o) - teamTotal(b)
                val byInnings = inningsCount(o) < ips
                result = Result(o, "${setup.teams[o].name} won by " + (if (byInnings) "an innings and " else "") + "$diff run${if (diff == 1) "" else "s"}")
            }
        }
    }

    // ---------------------------------------------------------------- text helpers

    fun scoreText(inn: Innings): String {
        val allOut = inn.closed == Close.ALL_OUT && inn.wkts >= allOutWkts(inn.batting)
        val w = if (allOut) "" else "/${inn.wkts}"
        val d = if (inn.closed == Close.DECLARED) "d" else ""
        return "${inn.runs}$w$d"
    }

    fun status(): String {
        result?.let { return it.text }
        val inn = current ?: return "${setup.teams[setup.tossWinner].name} won the toss and chose to ${if (setup.tossBat) "bat" else "bowl"}"
        val bat = setup.teams[inn.batting].name
        if (inn.closed != null) {
            return "End of innings · " + leadText()
        }
        inn.target?.let { t ->
            val need = t - inn.runs
            val bl = ballsLeft(inn)
            return if (bl != null) "$bat need $need run${if (need == 1) "" else "s"} from $bl ball${if (bl == 1) "" else "s"}"
            else "$bat need $need to win"
        }
        if (innings.size == 1 && rules.inningsPerSide == 1) {
            return "${setup.teams[setup.tossWinner].name} won the toss and chose to ${if (setup.tossBat) "bat" else "bowl"}"
        }
        return leadText()
    }

    fun leadText(): String {
        if (innings.isEmpty()) return ""
        val b = current!!.batting
        val diff = teamTotal(b) - teamTotal(1 - b)
        val n = setup.teams[b].name
        return when {
            innings.size == 1 -> "${setup.teams[b].name} ${scoreText(current!!)}"
            diff > 0 -> "$n lead by $diff"
            diff < 0 -> "$n trail by ${-diff}"
            else -> "Scores level"
        }
    }

    companion object {
        /** Remove the last meaningful action (and any batter/bowler picks that followed it). */
        fun undo(events: List<Ev>): List<Ev> {
            val l = events.toMutableList()
            while (l.isNotEmpty() && (l.last().type == EvType.NEW_BATTER || l.last().type == EvType.NEW_BOWLER)) l.removeAt(l.lastIndex)
            if (l.isNotEmpty()) l.removeAt(l.lastIndex)
            return l
        }
    }
}

fun dismissalText(c: BatCard, name: (String?) -> String): String {
    val o = c.out ?: return if (c.retiredHurt) "retired hurt" else "not out"
    val b = name(c.bowler); val f = name(c.fielder)
    return when (o) {
        HowOut.BOWLED -> "b $b"
        HowOut.CAUGHT -> if (c.fielder == null) "c ? b $b" else if (c.fielder == c.bowler) "c & b $b" else "c $f b $b"
        HowOut.LBW -> "lbw b $b"
        HowOut.STUMPED -> "st ${if (c.fielder == null) "?" else f} b $b"
        HowOut.HIT_WICKET -> "hit wicket b $b"
        HowOut.RUN_OUT -> if (c.fielder == null) "run out" else "run out ($f)"
        HowOut.OBSTRUCTING -> "obstructing the field"
        HowOut.RETIRED_OUT -> "retired out"
    }
}
