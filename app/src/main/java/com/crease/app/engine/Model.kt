package com.crease.app.engine

enum class Extra { NONE, WIDE, NO_BALL, BYE, LEG_BYE }

enum class HowOut(val label: String, val bowlerCredit: Boolean) {
    BOWLED("Bowled", true),
    CAUGHT("Caught", true),
    LBW("LBW", true),
    RUN_OUT("Run out", false),
    STUMPED("Stumped", true),
    HIT_WICKET("Hit wicket", true),
    OBSTRUCTING("Obstructing", false),
    RETIRED_OUT("Retired out", false);

    /** Dismissals possible off this kind of delivery. */
    fun allowedOn(extra: Extra, freeHit: Boolean): Boolean = when {
        this == RETIRED_OUT -> false
        extra == Extra.NO_BALL || freeHit -> this == RUN_OUT || this == OBSTRUCTING
        extra == Extra.WIDE -> this == RUN_OUT || this == STUMPED || this == HIT_WICKET || this == OBSTRUCTING
        extra == Extra.BYE || extra == Extra.LEG_BYE -> this == RUN_OUT || this == OBSTRUCTING
        else -> true
    }
}

enum class EvType { START_INNINGS, BALL, NEW_BATTER, NEW_BOWLER, SWAP_STRIKE, RETIRE, DECLARE, END_INNINGS, END_MATCH, PENALTY, REVISE }

/**
 * One scoring event. The whole match is just the list of these, replayed in order.
 * Field meaning depends on [type]:
 *  START_INNINGS: team = batting side, p1 striker, p2 non-striker, p3 bowler, flag = follow-on
 *  BALL: runs off bat, extra, extraRuns (wide/bye/leg-bye runs, or byes off a no-ball),
 *        out/outBatter/fielder for a wicket, ang/dist for shot direction
 *  NEW_BATTER: p1 batter, flag = takes strike
 *  NEW_BOWLER: p1 bowler
 *  RETIRE: p1 batter, flag = retired out (else retired hurt / not out)
 *  END_MATCH: team = winner (-1 none), note = result text
 *  PENALTY: runs awarded to batting side
 *  REVISE: team = new overs limit (0 keeps), runs = new target (0 keeps)
 */
data class Ev(
    val type: EvType,
    val team: Int = -1,
    val p1: String? = null,
    val p2: String? = null,
    val p3: String? = null,
    val runs: Int = 0,
    val extra: Extra = Extra.NONE,
    val extraRuns: Int = 0,
    val out: HowOut? = null,
    val outBatter: String? = null,
    val fielder: String? = null,
    val ang: Float? = null,
    val dist: Float? = null,
    val flag: Boolean = false,
    val note: String? = null,
    val at: Long = 0L,
)

data class Rules(
    val overs: Int? = 20,            // per innings; null = unlimited (Test / timeless)
    val inningsPerSide: Int = 1,
    val ballsPerOver: Int = 6,
    val wideRuns: Int = 1,
    val noBallRuns: Int = 1,
    val wideReball: Boolean = true,
    val noBallReball: Boolean = true,
    val freeHit: Boolean = true,
    val lastManBats: Boolean = false,
    val maxBowlerOvers: Int? = 4,
    val followOn: Int? = null,       // lead needed to enforce follow-on
    val shotDirection: Boolean = true,
)

data class TeamSnap(
    val teamId: String,
    val name: String,
    val short: String,
    val color: Long,
    val squad: List<String>,
)

data class MatchSetup(
    val id: String,
    val title: String,
    val createdAt: Long,
    val teams: List<TeamSnap>,
    val rules: Rules,
    val tossWinner: Int,
    val tossBat: Boolean,
    val venue: String = "",
    val format: String = "T20",
)

data class Shot(val ang: Float, val dist: Float, val runs: Int)

class BatCard(val id: String) {
    var runs = 0; var balls = 0; var fours = 0; var sixes = 0; var dots = 0
    var out: HowOut? = null; var bowler: String? = null; var fielder: String? = null
    var retiredHurt = false
    val shots = mutableListOf<Shot>()
    val isOut get() = out != null
    val sr get() = if (balls == 0) 0.0 else runs * 100.0 / balls
}

class BowlCard(val id: String) {
    var balls = 0; var runs = 0; var wkts = 0; var maidens = 0; var wides = 0; var noBalls = 0; var dots = 0
}

class Extras {
    var wides = 0; var noBalls = 0; var byes = 0; var legByes = 0; var penalty = 0
    val total get() = wides + noBalls + byes + legByes + penalty
}

class OverSum(val index: Int, val bowler: String?) {
    var runs = 0; var wkts = 0; var legal = 0; var bowlerRuns = 0; var changed = false
    val balls = mutableListOf<String>()
    var scoreAtEnd = 0
}

data class Fow(val wkt: Int, val score: Int, val balls: Int, val batter: String)

class Partnership(val a: String?, var b: String?) { var runs = 0; var balls = 0 }

enum class Close(val label: String) { ALL_OUT("All out"), OVERS("Overs complete"), TARGET("Target reached"), DECLARED("Declared"), ENDED("Innings ended") }

class Innings(val number: Int, val batting: Int, val followOn: Boolean) {
    var runs = 0; var wkts = 0; var balls = 0
    val batters = LinkedHashMap<String, BatCard>()
    val bowlers = LinkedHashMap<String, BowlCard>()
    val extras = Extras()
    var striker: String? = null; var nonStriker: String? = null; var bowler: String? = null
    var lastOverBowler: String? = null
    var alone = false
    var freeHit = false
    val overs = mutableListOf<OverSum>()
    val fow = mutableListOf<Fow>()
    val partnerships = mutableListOf<Partnership>()
    var closed: Close? = null
    var target: Int? = null
    var oversLimit: Int? = null
    val bowling get() = 1 - batting
    val partnership get() = partnerships.lastOrNull()
}

data class Result(val winner: Int, val text: String)

enum class Phase { NEED_INNINGS, NEED_BATTER, NEED_BOWLER, PLAY, OVER }
