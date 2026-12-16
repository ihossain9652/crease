package com.crease.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crease.app.engine.Innings
import com.crease.app.engine.MatchState
import com.crease.app.engine.Phase
import com.crease.app.engine.dismissalText
import com.crease.app.engine.f1
import com.crease.app.engine.f2

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScorecardScreen(vm: AppVm, id: String) {
    val m = vm.match(id)
    if (m == null) {
        if (vm.leagueLoaded) LaunchedEffect(Unit) { vm.back() } else Loading()
        return
    }
    val s = vm.state(m) ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(maxOf(0, s.innings.size - 1)) }
    var menu by remember { mutableStateOf(false) }
    val tabs = s.innings.map { inn -> s.setup.teams[inn.batting].short + if (s.rules.inningsPerSide > 1) " ${ordinal(inn.number + 1)}" else "" } + "Charts"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Bar(s.setup.title, { vm.back() }, sub = dateText(s.setup.createdAt) + if (s.setup.venue.isNotBlank()) " · ${s.setup.venue}" else "") {
                if (s.phase != Phase.OVER) TextButton(onClick = { if (vm.stack.dropLast(1).lastOrNull() == Screen.Score(id)) vm.back() else vm.replace(Screen.Score(id)) }) { Text(if (vm.canScore(m)) "Score" else "Live") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.Share, "Share") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Share as image") }, leadingIcon = { Icon(Icons.Default.Image, null) }, onClick = { menu = false; shareScorecard(ctx, vm, s, pdf = false) })
                        DropdownMenuItem(text = { Text("Share as PDF") }, leadingIcon = { Icon(Icons.Default.PictureAsPdf, null) }, onClick = { menu = false; shareScorecard(ctx, vm, s, pdf = true) })
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Summary(s)
            if (s.innings.isEmpty()) {
                EmptyState(Icons.Default.SportsCricket, "No balls bowled yet", "The scorecard fills in as you score.")
                return@Column
            }
            PrimaryScrollableTabRow(selectedTabIndex = tab.coerceIn(0, tabs.lastIndex), edgePadding = 16.dp, containerColor = MaterialTheme.colorScheme.background) {
                tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
                if (tab < s.innings.size) InningsCard(vm, s, s.innings[tab]) else ChartsTab(vm, s)
            }
        }
    }
}

@Composable
private fun Summary(s: MatchState) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        for (t in 0..1) {
            val team = s.setup.teams[t]
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                TeamBadge(team.short, team.color, 28.dp)
                Spacer(Modifier.width(10.dp))
                Text(team.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(teamScores(s, t), style = MaterialTheme.typography.titleMedium.merge(Num), fontWeight = if (s.result?.winner == t) FontWeight.Black else FontWeight.Medium)
            }
        }
        Text(s.status(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
    }
}

@Composable
private fun Cols(first: String, cols: List<String>, header: Boolean = false, sub: String? = null, onClick: (() -> Unit)? = null) {
    val style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium
    val color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(horizontal = 14.dp, vertical = if (header) 8.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(first, style = style, color = color, fontWeight = if (header) FontWeight.Normal else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        cols.forEachIndexed { i, c ->
            Text(
                c, Modifier.width(if (i == cols.lastIndex) 48.dp else 32.dp), textAlign = TextAlign.End,
                style = style.merge(Num), color = if (i == cols.lastIndex && !header) MaterialTheme.colorScheme.onSurfaceVariant else color,
                fontWeight = if (i == 0 && !header) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InningsCard(vm: AppVm, s: MatchState, inn: Innings) {
    val bpo = s.rules.ballsPerOver
    Spacer(Modifier.height(10.dp))
    CardBox {
        Column(Modifier.padding(vertical = 4.dp)) {
            Cols("Batter", listOf("R", "B", "4s", "6s", "SR"), header = true)
            Divider()
            inn.batters.values.forEach { b ->
                val live = inn.closed == null && (b.id == inn.striker || b.id == inn.nonStriker)
                Cols(
                    vm.name(b.id) + if (live && b.id == inn.striker) " *" else "",
                    listOf("${b.runs}", "${b.balls}", "${b.fours}", "${b.sixes}", b.sr.f1()),
                    sub = if (live) "batting" else dismissalText(b) { vm.name(it) },
                    onClick = { vm.go(Screen.PlayerView(b.id)) },
                )
            }
            Divider()
            val x = inn.extras
            Cols("Extras", listOf("${x.total}", "", "", "", ""), sub = "wd ${x.wides}, nb ${x.noBalls}, b ${x.byes}, lb ${x.legByes}" + if (x.penalty > 0) ", pen ${x.penalty}" else "")
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Total", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(
                    "${s.scoreText(inn)}  (${s.oversText(inn.balls)} ov, RR ${s.runRate(inn).f2()})",
                    style = MaterialTheme.typography.titleMedium.merge(Num),
                )
            }
            val dnb = s.squad(inn.batting).filter { it !in inn.batters }
            if (dnb.isNotEmpty()) {
                Text(
                    (if (inn.closed == null) "Yet to bat: " else "Did not bat: ") + dnb.joinToString(", ") { vm.name(it) },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
    if (inn.fow.isNotEmpty()) {
        SectionLabel("Fall of wickets")
        Text(
            inn.fow.joinToString(",  ") { "${it.wkt}-${it.score} (${vm.name(it.batter)}, ${s.oversText(it.balls)})" },
            style = MaterialTheme.typography.bodyMedium.merge(Num),
        )
    }
    SectionLabel("Bowling")
    CardBox {
        Column(Modifier.padding(vertical = 4.dp)) {
            Cols("Bowler", listOf("O", "M", "R", "W", "Econ"), header = true)
            Divider()
            inn.bowlers.values.filter { it.balls > 0 || it.runs > 0 }.forEach { w ->
                val extras = listOfNotNull(if (w.wides > 0) "${w.wides} wd" else null, if (w.noBalls > 0) "${w.noBalls} nb" else null).joinToString(", ")
                Cols(
                    vm.name(w.id), listOf(s.oversText(w.balls), "${w.maidens}", "${w.runs}", "${w.wkts}", (if (w.balls == 0) null else w.runs * bpo.toDouble() / w.balls).f2()),
                    sub = extras.ifEmpty { null }, onClick = { vm.go(Screen.PlayerView(w.id)) },
                )
            }
        }
    }
    if (inn.partnerships.any { it.runs > 0 }) {
        SectionLabel("Partnerships")
        CardBox {
            Column(Modifier.padding(vertical = 6.dp)) {
                inn.partnerships.forEachIndexed { i, p ->
                    if (p.runs == 0 && p.balls == 0) return@forEachIndexed
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                        Text("${ordinal(i + 1)} wkt", Modifier.width(64.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${vm.short(p.a)} & ${vm.short(p.b)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${p.runs} (${p.balls})", style = MaterialTheme.typography.bodyMedium.merge(Num), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    if (inn.overs.isNotEmpty()) {
        SectionLabel("Over by over")
        CardBox {
            Column(Modifier.padding(vertical = 6.dp)) {
                inn.overs.reversed().forEach { o ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(76.dp)) {
                            Text("Over ${o.index + 1}", style = MaterialTheme.typography.labelLarge)
                            Text(vm.short(o.bowler), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            o.balls.forEach { BallChip(it, 28) }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${o.runs}", style = MaterialTheme.typography.titleSmall.merge(Num), fontWeight = FontWeight.Bold)
                            Text("${o.scoreAtEnd}", style = MaterialTheme.typography.bodySmall.merge(Num), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChartsTab(vm: AppVm, s: MatchState) {
    val inns = s.innings.filter { it.overs.isNotEmpty() }
    if (inns.isEmpty()) { Text("Charts appear after the first over.", Modifier.padding(16.dp)); return }
    SectionLabel("Manhattan · runs per over")
    CardBox { Column(Modifier.padding(14.dp)) { Manhattan(s, inns); ChartLegend(s, inns) } }
    SectionLabel("Worm · total runs")
    CardBox { Column(Modifier.padding(14.dp)) { Worm(s, inns); ChartLegend(s, inns) } }
    SectionLabel("Run rate")
    CardBox { Column(Modifier.padding(14.dp)) { Worm(s, inns, rate = true); ChartLegend(s, inns) } }

    val withShots = s.innings.flatMap { inn -> inn.batters.values.filter { it.shots.isNotEmpty() }.map { inn to it } }
    if (withShots.isNotEmpty()) {
        var who by remember { mutableStateOf<String?>(null) }
        var innPick by remember { mutableStateOf(inns.last().number) }
        SectionLabel("Wagon wheel")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            s.innings.forEach { inn ->
                FilterChip(selected = innPick == inn.number, onClick = { innPick = inn.number; who = null }, label = {
                    Text(s.setup.teams[inn.batting].short + if (s.rules.inningsPerSide > 1) " ${ordinal(inn.number + 1)}" else "")
                })
            }
        }
        val inn = s.innings.getOrNull(innPick) ?: s.innings.last()
        val batters = inn.batters.values.filter { it.shots.isNotEmpty() }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = who == null, onClick = { who = null }, label = { Text("Everyone") })
            batters.forEach { b -> FilterChip(selected = who == b.id, onClick = { who = b.id }, label = { Text(vm.short(b.id)) }) }
        }
        val shots = if (who == null) batters.flatMap { it.shots } else inn.batters[who]?.shots ?: emptyList()
        Spacer(Modifier.height(8.dp))
        CardBox { Box(Modifier.padding(14.dp)) { WagonWheel(shots, lhb = who?.let { vm.players[it]?.batHand == "LHB" } ?: false) } }
    }
}
