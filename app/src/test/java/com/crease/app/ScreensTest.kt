package com.crease.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.crease.app.engine.Ev
import com.crease.app.engine.EvType
import com.crease.app.engine.Extra
import com.crease.app.engine.HowOut
import com.crease.app.engine.MatchSetup
import com.crease.app.engine.Phase
import com.crease.app.engine.Rules
import com.crease.app.engine.TeamSnap
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class ScreensTest {

    private val out = "build/shots"

    private class Seeded(val vm: AppVm, val done: String, val live: String, val fixture: String)

    private fun seed(): Seeded {
        val vm = AppVm(ApplicationProvider.getApplicationContext<Application>(), online = false)
        val apl = LeagueDoc("L1", "Arlington Premier League", "APL", 0xFF1D4E89, "league", "K7Q2MX", listOf("local"), mapOf("local" to "You"), "local", 0)
        vm.seedLeague(LeagueDoc("p_local", "My matches", "ME", 0xFF0F5132, "personal", "P2W3XZ", listOf("local"), emptyMap(), "local", 0))
        vm.seedLeague(apl)
        vm.seedScorer(Scorer("u2", "Tamim Iqbal", "tamim@example.com"))
        vm.seedScorer(Scorer("u3", "Rahim Khan", "rahim@example.com"))

        val names = listOf(
            listOf("Ibrahim Hossain", "Tamim Iqbal", "Rahim Khan", "Sakib Ahmed", "Liton Das", "Mahmud Ali", "Mehidy Hasan", "Taskin Ahmed", "Rubel Hossain", "Mustafiz Rahman", "Shoriful Islam"),
            listOf("Arjun Patel", "Dev Sharma", "Ravi Kumar", "Karan Mehta", "Vikram Singh", "Nikhil Rao", "Sanjay Iyer", "Rohan Das", "Aman Gill", "Faisal Khan", "Zubair Ahmed"),
            listOf("Omar Farooq", "Bilal Asif", "Hasan Ali", "Imad Wasim", "Junaid Khan", "Kamran Akmal", "Nasir Jamshed", "Sohail Tanvir", "Umar Gul", "Wahab Riaz", "Yasir Shah"),
            listOf("Chris Lynn", "Dan Christian", "Ben Cutting", "Jake Weather", "Mark Steketee", "Nathan Ellis", "Riley Meredith", "Sam Heazlett", "Tom Rogers", "Wes Agar", "Zak Evans"),
        )
        val teamDefs = listOf(Triple("Arlington Strikers", "ARL", 0xFF0F5132), Triple("Dallas Dynamos", "DAL", 0xFF1D4E89), Triple("Irving Royals", "IRV", 0xFFB5179E), Triple("Fort Worth Titans", "FTW", 0xFFF77F00))
        val teams = teamDefs.mapIndexed { i, (n, s, c) ->
            val ps = names[i].mapIndexed { k, nm -> vm.addPlayer(nm, if (k < 5) "Batter" else if (k < 7) "All-rounder" else "Bowler", if (k % 3 == 1) "LHB" else "RHB") }
            Team("t$i", n, s, c, ps.map { it.id }).also { vm.saveTeam(it) }
        }
        vm.players.values.first { it.name == "Liton Das" }.let { vm.updatePlayer(it.copy(claimRequest = "u9", claimName = "Liton D.")) }
        vm.players.values.first { it.name == "Tamim Iqbal" }.let { vm.updatePlayer(it.copy(claimedBy = "u2", claimName = "Tamim Iqbal")) }

        vm.generateLeague(teams.map { it.id }, double = false, groups = 1, replace = true)
        val fixtures = vm.matches.filter { it.setup == null }.sortedWith(compareBy({ it.meta.round }, { it.meta.order }))
        fun start(f: StoredMatch, at: Long, seed: Int, stop: Int): String {
            val a = vm.team(f.meta.teamA)!!; val b = vm.team(f.meta.teamB)!!
            val setup = MatchSetup(f.id, "${a.name} vs ${b.name}", at, listOf(TeamSnap(a.id, a.name, a.short, a.color, a.players), TeamSnap(b.id, b.name, b.short, b.color, b.players)),
                Rules(overs = 20, maxBowlerOvers = 4), 0, true, "UTA Fields", "T20")
            val id = vm.startMatch(setup, f.id, "League")
            play(vm, id, seed, stop)
            return id
        }
        val done = start(fixtures[0], 1765500000000L, 7, Int.MAX_VALUE)
        start(fixtures[1], 1765510000000L, 3, Int.MAX_VALUE)
        start(fixtures[2], 1765600000000L, 21, Int.MAX_VALUE)
        val live = start(fixtures[3], 1765800000000L, 11, 120 + 75)
        val fixture = fixtures[4].id

        vm.seedLive(LiveCard("L1", live, vm.summary(vm.match(live)!!)))
        vm.seedLeague(LeagueDoc("L2", "Houston Tape Ball Cup", "HTB", 0xFFD62828, "league", "H8T6BC", listOf("x"), emptyMap(), "x", 0), mine = false)
        vm.seedFollow(Follow("H8T6BC", "L2", null, "Houston Tape Ball Cup"))
        vm.seedInbox(Handover("h1", "L1", live, "u3", "Rahim Khan", "Irving Royals vs Fort Worth Titans", 0))
        vm.seedLeague(apl)
        return Seeded(vm, done, live, fixture)
    }

    /** Deterministic pretend match driven through the same events the UI creates. */
    private fun play(vm: AppVm, id: String, seed: Int, stopAfterBalls: Int) {
        val rnd = Random(seed)
        var balls = 0
        var guard = 0
        while (guard++ < 2000) {
            val s = vm.state(vm.match(id)!!)!!
            when (s.phase) {
                Phase.OVER -> return
                Phase.NEED_INNINGS -> {
                    if (s.innings.isNotEmpty() && balls >= stopAfterBalls) return
                    val bat = s.nextBatting()
                    val sq = s.squad(bat); val bw = s.squad(1 - bat)
                    vm.addEvent(id, Ev(EvType.START_INNINGS, team = bat, p1 = sq[0], p2 = sq[1], p3 = bw[10]))
                }
                Phase.NEED_BATTER -> vm.addEvent(id, Ev(EvType.NEW_BATTER, p1 = s.availableBatters().first(), flag = s.newBatterOnStrike()))
                Phase.NEED_BOWLER -> {
                    val opts = s.bowlerOptions().filter { it.second }.map { it.first }
                    val pref = s.squad(s.current!!.bowling).takeLast(5).reversed()
                    vm.addEvent(id, Ev(EvType.NEW_BOWLER, p1 = pref.firstOrNull { it in opts } ?: opts.first()))
                }
                Phase.PLAY -> {
                    if (balls >= stopAfterBalls) return
                    val inn = s.current!!
                    val x = rnd.nextInt(100)
                    val ang = rnd.nextFloat() * 360f
                    val dist = 0.35f + rnd.nextFloat() * 0.65f
                    val fielders = s.squad(inn.bowling)
                    val e = when {
                        x < 32 -> Ev(EvType.BALL, runs = 0)
                        x < 62 -> Ev(EvType.BALL, runs = 1, ang = ang, dist = dist * 0.6f)
                        x < 72 -> Ev(EvType.BALL, runs = 2, ang = ang, dist = dist * 0.8f)
                        x < 84 -> Ev(EvType.BALL, runs = 4, ang = ang, dist = 1f)
                        x < 89 -> Ev(EvType.BALL, runs = 6, ang = (ang + 180f) % 360f, dist = 1f)
                        x < 92 -> Ev(EvType.BALL, extra = Extra.WIDE)
                        x < 93 -> Ev(EvType.BALL, extra = Extra.NO_BALL, runs = 1)
                        x < 94 -> Ev(EvType.BALL, extra = Extra.LEG_BYE, extraRuns = 1)
                        else -> {
                            val kinds = if (inn.freeHit) listOf(HowOut.RUN_OUT) else listOf(HowOut.CAUGHT, HowOut.BOWLED, HowOut.CAUGHT, HowOut.LBW, HowOut.RUN_OUT, HowOut.STUMPED)
                            val k = kinds[rnd.nextInt(kinds.size)]
                            Ev(EvType.BALL, out = k, outBatter = inn.striker,
                                fielder = when (k) { HowOut.CAUGHT, HowOut.RUN_OUT -> fielders[rnd.nextInt(fielders.size)]; HowOut.STUMPED -> fielders[2]; else -> null })
                        }
                    }
                    vm.addEvent(id, e)
                    balls++
                }
            }
        }
    }

    @Test fun splash() {
        for (ms in listOf(520, 1750)) captureRoboImage("$out/00_splash_$ms.png") { CreaseTheme { SplashScreen(frameMs = ms.toFloat()) {} } }
    }

    @Config(qualifiers = "w400dp-h1300dp-xxhdpi")
    @Test fun home() { val d = seed(); captureRoboImage("$out/01_home.png") { CreaseTheme { HomeScreen(d.vm) } } }

    @Config(qualifiers = "w400dp-h1300dp-xxhdpi")
    @Test fun leagueMatches() { val d = seed(); d.vm.leagueTab = 0; captureRoboImage("$out/02_league_matches.png") { CreaseTheme { LeagueScreen(d.vm, "L1") } } }

    @Test fun leagueTable() { val d = seed(); d.vm.leagueTab = 1; captureRoboImage("$out/03_league_table.png") { CreaseTheme { LeagueScreen(d.vm, "L1") } } }

    @Config(qualifiers = "w400dp-h1500dp-xxhdpi")
    @Test fun leagueStats() { val d = seed(); d.vm.leagueTab = 2; captureRoboImage("$out/04_league_stats.png") { CreaseTheme { LeagueScreen(d.vm, "L1") } } }

    @Test fun leaguePlayers() { val d = seed(); d.vm.leagueTab = 4; captureRoboImage("$out/05_league_players.png") { CreaseTheme { LeagueScreen(d.vm, "L1") } } }

    @Test fun scoring() { val d = seed(); captureRoboImage("$out/06_scoring.png") { CreaseTheme { ScoringScreen(d.vm, d.live) } } }

    @Test fun watching() {
        val d = seed()
        d.vm.seedMeta(d.live) { it.copy(scorer = "u3", scorerName = "Rahim Khan") }
        captureRoboImage("$out/07_watching.png") { CreaseTheme { ScoringScreen(d.vm, d.live) } }
    }

    @Config(qualifiers = "w400dp-h2000dp-xxhdpi")
    @Test fun settings() { val d = seed(); captureRoboImage("$out/08_league_settings.png") { CreaseTheme { LeagueSettingsScreen(d.vm) } } }

    @Test fun fixtures() { val d = seed(); captureRoboImage("$out/09_fixtures.png") { CreaseTheme { FixturesScreen(d.vm) } } }

    @Test fun account() { val d = seed(); captureRoboImage("$out/10_account.png") { CreaseTheme { AccountScreen(d.vm) } } }

    @Test fun newMatchFixture() { val d = seed(); captureRoboImage("$out/11_new_match_fixture.png") { CreaseTheme { NewMatchScreen(d.vm, d.fixture) } } }

    @Config(qualifiers = "w400dp-h1500dp-xxhdpi")
    @Test fun playerClaim() {
        val d = seed()
        val p = d.vm.players.values.first { it.name == "Liton Das" }
        captureRoboImage("$out/12_player_claim.png") { CreaseTheme { PlayerScreen(d.vm, p.id) } }
    }

    @Config(qualifiers = "w400dp-h2200dp-xxhdpi")
    @Test fun scorecard() { val d = seed(); captureRoboImage("$out/13_scorecard.png") { CreaseTheme { ScorecardScreen(d.vm, d.done) } } }

    @Test fun shareCard() {
        val d = seed()
        val s = d.vm.state(d.vm.match(d.done)!!)!!
        val p = CardPainter(d.vm, s)
        val h = p.draw(null)
        val bmp = Bitmap.createBitmap(p.width, h, Bitmap.Config.ARGB_8888)
        p.draw(Canvas(bmp))
        bmp.captureRoboImage("$out/14_share_card.png")
    }
}
