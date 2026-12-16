package com.crease.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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

    private class Seeded(val vm: AppVm, val done: String, val live: String, val brk: String)

    private fun seed(): Seeded {
        val vm = AppVm(ApplicationProvider.getApplicationContext<Application>())
        val a = listOf("Ibrahim Hossain", "Tamim Iqbal", "Rahim Khan", "Sakib Ahmed", "Liton Das", "Mahmud Ali", "Mehidy Hasan", "Taskin Ahmed", "Rubel Hossain", "Mustafiz Rahman", "Shoriful Islam")
        val b = listOf("Arjun Patel", "Dev Sharma", "Ravi Kumar", "Karan Mehta", "Vikram Singh", "Nikhil Rao", "Sanjay Iyer", "Rohan Das", "Aman Gill", "Faisal Khan", "Zubair Ahmed")
        val pa = a.mapIndexed { i, n -> vm.addPlayer(n, if (i < 5) "Batter" else if (i < 7) "All-rounder" else "Bowler", if (i % 3 == 1) "LHB" else "RHB") }
        val pb = b.mapIndexed { i, n -> vm.addPlayer(n, if (i == 2) "Keeper" else if (i < 5) "Batter" else "Bowler") }
        val ta = Team("t1", "Arlington Strikers", "ARL", 0xFF0F5132, pa.map { it.id })
        val tb = Team("t2", "Dallas Dynamos", "DAL", 0xFF1D4E89, pb.map { it.id })
        vm.saveTeam(ta); vm.saveTeam(tb)
        vm.saveTeam(Team("t3", "Irving Royals", "IRV", 0xFFB5179E, emptyList()))

        fun mk(title: String, at: Long, r: Rules = Rules(overs = 20, maxBowlerOvers = 4), fmt: String = "T20"): String {
            val setup = MatchSetup(
                AppVm.newId(), title, at,
                listOf(TeamSnap(ta.id, ta.name, ta.short, ta.color, ta.players), TeamSnap(tb.id, tb.name, tb.short, tb.color, tb.players)),
                r, 0, true, "UTA Fields", fmt,
            )
            return vm.createMatch(setup)
        }

        val done = mk("League match 4", 1765500000000L)
        play(vm, done, seed = 7, stopAfterBalls = Int.MAX_VALUE)
        val live = mk("League match 5", 1765800000000L)
        play(vm, live, seed = 11, stopAfterBalls = 120 + 75)
        val brk = mk("Friendly", 1765850000000L, Rules(overs = 8, maxBowlerOvers = 2, lastManBats = true), "Tape ball")
        play(vm, brk, seed = 3, stopAfterBalls = 48)
        return Seeded(vm, done, live, brk)
    }

    /** Deterministic pretend match driven through the same events the UI creates. */
    private fun play(vm: AppVm, id: String, seed: Int, stopAfterBalls: Int) {
        val rnd = Random(seed)
        var balls = 0
        var guard = 0
        while (guard++ < 2000) {
            val s = vm.state(vm.match(id)!!)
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
                            Ev(
                                EvType.BALL, out = k, outBatter = inn.striker,
                                fielder = when (k) { HowOut.CAUGHT, HowOut.RUN_OUT -> fielders[rnd.nextInt(fielders.size)]; HowOut.STUMPED -> fielders[2]; else -> null },
                            )
                        }
                    }
                    vm.addEvent(id, e)
                    balls++
                }
            }
        }
    }

    @Test fun splash() {
        for (ms in listOf(0, 300, 520, 700, 950, 1250, 1550, 1750)) {
            captureRoboImage("$out/00_splash_${ms.toString().padStart(4, '0')}.png") { CreaseTheme { SplashScreen(frameMs = ms.toFloat()) {} } }
        }
    }

    @Test fun home() {
        val d = seed()
        captureRoboImage("$out/01_home_matches.png") { CreaseTheme { HomeScreen(d.vm) } }
    }

    @Test fun scoring() {
        val d = seed()
        captureRoboImage("$out/02_scoring_live.png") { CreaseTheme { ScoringScreen(d.vm, d.live) } }
    }

    @Config(qualifiers = "w400dp-h860dp-night-xxhdpi")
    @Test fun scoringDark() {
        val d = seed()
        captureRoboImage("$out/03_scoring_dark.png") { CreaseTheme { ScoringScreen(d.vm, d.live) } }
    }

    @Test fun inningsBreak() {
        val d = seed()
        captureRoboImage("$out/04_innings_break.png") { CreaseTheme { ScoringScreen(d.vm, d.brk) } }
    }

    @Test fun result() {
        val d = seed()
        captureRoboImage("$out/05_result.png") { CreaseTheme { ScoringScreen(d.vm, d.done) } }
    }

    @Config(qualifiers = "w400dp-h2200dp-xxhdpi")
    @Test fun scorecard() {
        val d = seed()
        captureRoboImage("$out/06_scorecard.png") { CreaseTheme { ScorecardScreen(d.vm, d.done) } }
    }

    @Config(qualifiers = "w400dp-h2000dp-xxhdpi")
    @Test fun charts() {
        val d = seed()
        val s = d.vm.state(d.vm.match(d.done)!!)
        captureRoboImage("$out/07_charts.png") {
            CreaseTheme { Surface(color = MaterialTheme.colorScheme.background) { Column(Modifier.padding(16.dp)) { ChartsTab(d.vm, s) } } }
        }
    }

    @Test fun teamsAndPlayers() {
        val d = seed()
        d.vm.homeTab = 1
        captureRoboImage("$out/08_teams.png") { CreaseTheme { HomeScreen(d.vm) } }
    }

    @Test fun players() {
        val d = seed()
        d.vm.homeTab = 2
        captureRoboImage("$out/09_players.png") { CreaseTheme { HomeScreen(d.vm) } }
    }

    @Config(qualifiers = "w400dp-h1500dp-xxhdpi")
    @Test fun player() {
        val d = seed()
        val top = d.vm.players.values.first { it.name == "Tamim Iqbal" }
        captureRoboImage("$out/10_player.png") { CreaseTheme { PlayerScreen(d.vm, top.id) } }
    }

    @Test fun newMatchTeams() {
        val d = seed()
        val dr = d.vm.draft()
        dr.teamIds = listOf("t1", "t2")
        dr.squads = listOf(d.vm.team("t1")!!.players, d.vm.team("t2")!!.players.take(9))
        captureRoboImage("$out/11_new_match_teams.png") { CreaseTheme { NewMatchScreen(d.vm) } }
    }

    @Config(qualifiers = "w400dp-h1400dp-xxhdpi")
    @Test fun newMatchRules() {
        val d = seed()
        val dr = d.vm.draft()
        dr.teamIds = listOf("t1", "t2")
        dr.squads = listOf(d.vm.team("t1")!!.players, d.vm.team("t2")!!.players)
        dr.step = 1
        dr.preset = Presets[3]; dr.rules = Presets[3].rules
        captureRoboImage("$out/12_new_match_rules.png") { CreaseTheme { NewMatchScreen(d.vm) } }
    }

    @Test fun newMatchToss() {
        val d = seed()
        val dr = d.vm.draft()
        dr.teamIds = listOf("t1", "t2")
        dr.squads = listOf(d.vm.team("t1")!!.players, d.vm.team("t2")!!.players)
        dr.step = 2
        captureRoboImage("$out/13_new_match_toss.png") { CreaseTheme { NewMatchScreen(d.vm) } }
    }

    @Test fun shareCard() {
        val d = seed()
        val s = d.vm.state(d.vm.match(d.done)!!)
        val p = CardPainter(d.vm, s)
        val h = p.draw(null)
        val bmp = Bitmap.createBitmap(p.width, h, Bitmap.Config.ARGB_8888)
        p.draw(Canvas(bmp))
        bmp.captureRoboImage("$out/14_share_card.png")
    }
}
