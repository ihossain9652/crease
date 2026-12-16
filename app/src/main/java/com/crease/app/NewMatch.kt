package com.crease.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.crease.app.engine.MatchSetup
import com.crease.app.engine.Rules
import com.crease.app.engine.TeamSnap

class NewMatchDraft {
    var step by mutableStateOf(0)
    var teamIds by mutableStateOf(listOf<String?>(null, null))
    var squads by mutableStateOf(listOf<List<String>>(emptyList(), emptyList()))
    var preset by mutableStateOf(Presets[0])
    var rules by mutableStateOf(Presets[0].rules)
    var title by mutableStateOf("")
    var venue by mutableStateOf("")
    var toss by mutableStateOf(0)
    var tossBat by mutableStateOf(true)
    var fixtureId: String? = null
    var leagueId: String? = null
    var counts by mutableStateOf(true)
}

data class Preset(val name: String, val sub: String, val rules: Rules)

val Presets = listOf(
    Preset("T20", "20 overs", Rules(overs = 20, maxBowlerOvers = 4)),
    Preset("T10", "10 overs", Rules(overs = 10, maxBowlerOvers = 2)),
    Preset("ODI", "50 overs", Rules(overs = 50, maxBowlerOvers = 10)),
    Preset("Tape ball", "Gully rules", Rules(overs = 8, maxBowlerOvers = 2, lastManBats = true, freeHit = true)),
    Preset("Test", "2 innings", Rules(overs = null, inningsPerSide = 2, maxBowlerOvers = null, freeHit = false, followOn = 200)),
    Preset("Custom", "Your rules", Rules(overs = 15, maxBowlerOvers = 3)),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewMatchScreen(vm: AppVm, fixtureId: String? = null) {
    val fixture = fixtureId?.let { vm.match(it) }
    val league = vm.league
    val d = vm.draft().let { cur ->
        if (cur.fixtureId == fixtureId && cur.leagueId == league?.id) cur
        else NewMatchDraft().also { n ->
            n.fixtureId = fixtureId; n.leagueId = league?.id
            league?.let { l ->
                n.preset = Presets.firstOrNull { it.name == l.format } ?: Presets.last()
                n.rules = l.rules
                n.counts = !l.personal
            }
            if (fixture != null) {
                val a = vm.team(fixture.meta.teamA); val b = vm.team(fixture.meta.teamB)
                n.teamIds = listOf(a?.id, b?.id)
                n.squads = listOf(a?.players ?: emptyList(), (b?.players ?: emptyList()).filter { it !in (a?.players ?: emptyList()) })
                n.title = "${a?.name ?: "?"} vs ${b?.name ?: "?"}" + if (fixture.meta.stage != "League" && fixture.meta.stage.isNotBlank()) " · ${fixture.meta.stage}" else ""
            }
            vm.draft = n
        }
    }
    val locked = fixture != null
    var step by d::step
    var teamIds by d::teamIds
    var squads by d::squads
    var preset by d::preset
    var rules by d::rules
    var title by d::title
    var venue by d::venue
    var toss by d::toss
    var tossBat by d::tossBat
    var pickTeam by remember { mutableStateOf(-1) }
    var addTo by remember { mutableStateOf(-1) }

    BackHandler(step > 0) { step-- }
    val teams = teamIds.map { it?.let(vm::team) }
    val ready0 = teams.all { it != null } && squads.all { it.size >= 2 } && squads[0].intersect(squads[1].toSet()).isEmpty()

    fun chooseTeam(i: Int, id: String) {
        val t = vm.team(id) ?: return
        teamIds = teamIds.toMutableList().also { it[i] = id }
        val other = squads[1 - i].toSet()
        squads = squads.toMutableList().also { it[i] = t.players.filter { p -> p !in other } }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { Bar("New match", { if (step > 0) step-- else { vm.draft = null; vm.back() } }, sub = listOf("Teams & squads", "Format & rules", "Toss")[step]) },
        bottomBar = {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { i ->
                        Box(
                            Modifier.size(width = if (i == step) 22.dp else 8.dp, height = 8.dp).clip(RoundedCornerShape(4.dp))
                                .background(if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                }
                if (step < 2) {
                    Button(enabled = step != 0 || ready0, onClick = { step++ }) { Text("Next") }
                } else {
                    Button(onClick = {
                        val t = teams.map { it!! }
                        val snaps = t.mapIndexed { i, tm -> TeamSnap(tm.id, tm.name, tm.short, tm.color, squads[i]) }
                        val setup = MatchSetup(
                            id = AppVm.newId(),
                            title = title.ifBlank { "${t[0].name} vs ${t[1].name}" },
                            createdAt = System.currentTimeMillis(),
                            teams = snaps, rules = rules, tossWinner = toss, tossBat = tossBat,
                            venue = venue.trim(), format = preset.name,
                        )
                        val stage = when {
                            fixture != null -> fixture.meta.stage
                            league?.personal == true || !d.counts -> ""
                            else -> "League"
                        }
                        val id = vm.startMatch(setup, fixtureId, stage)
                        vm.draft = null
                        vm.replace(Screen.Score(id))
                    }) { Text("Start match") }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            when (step) {
                0 -> {
                    for (i in 0..1) {
                        val t = teams[i]
                        SectionLabel(if (i == 0) "Home team" else "Away team")
                        CardBox(onClick = if (locked) null else ({ pickTeam = i })) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (t != null) {
                                    TeamBadge(t.short, t.color, 44.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(t.name, style = MaterialTheme.typography.titleMedium)
                                        Text(if (locked) "${squads[i].size} in squad" else "${squads[i].size} in squad · tap to change team", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                } else {
                                    Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Text("Choose team", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        if (t != null) {
                            val pool = (t.players + squads[i]).distinct()
                            val otherSquad = squads[1 - i].toSet()
                            Column(Modifier.padding(top = 4.dp)) {
                                pool.forEach { pid ->
                                    val clash = pid in otherSquad
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = !clash) {
                                            squads = squads.toMutableList().also { s -> s[i] = if (pid in s[i]) s[i] - pid else s[i] + pid }
                                        },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(checked = pid in squads[i], onCheckedChange = null, enabled = !clash, modifier = Modifier.padding(8.dp))
                                        Text(vm.name(pid), modifier = Modifier.weight(1f), color = if (clash) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface)
                                        if (pid !in t.players) Text("Guest", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(end = 12.dp))
                                        if (clash) Text("In other squad", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(end = 12.dp))
                                    }
                                }
                                TextButton(onClick = { addTo = i }) { Icon(Icons.Default.PersonAdd, null); Spacer(Modifier.width(6.dp)); Text("Add player to this match") }
                            }
                        }
                    }
                    if (teams.all { it != null } && teamIds[0] == teamIds[1]) {
                        Text("Pick two different teams.", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))
                    } else if (teams.all { it != null } && squads.any { it.size < 2 }) {
                        Text("Each squad needs at least 2 players.", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))
                    }
                }
                1 -> {
                    SectionLabel("Format")
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Presets.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { p ->
                                    val on = p == preset
                                    Column(
                                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                            .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest)
                                            .border(1.dp, if (on) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                            .clickable { preset = p; rules = p.rules }
                                            .padding(vertical = 12.dp, horizontal = 12.dp),
                                    ) {
                                        Text(p.name, fontWeight = FontWeight.Bold, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                        Text(p.sub, style = MaterialTheme.typography.bodySmall, color = if (on) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    RulesEditor(rules) { rules = it }
                    if (league != null && !league.personal && fixture == null) {
                        SectionLabel("League")
                        CardBox {
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                SwitchRow("Counts for the points table", d.counts, "Off for friendlies and practice games") { d.counts = it }
                            }
                        }
                    }
                    SectionLabel("Details")
                    OutlinedTextField(title, { title = it }, label = { Text("Match title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(venue, { venue = it }, label = { Text("Ground / venue (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                else -> {
                    SectionLabel("Who won the toss?")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (i in 0..1) {
                            val t = teams[i]!!
                            val on = toss == i
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                                    .background(if (on) Color(t.color) else MaterialTheme.colorScheme.surfaceContainerLowest)
                                    .border(1.dp, if (on) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                                    .clickable { toss = i }.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                TeamBadge(t.short, if (on) 0x33FFFFFFL else t.color, 48.dp)
                                Spacer(Modifier.height(8.dp))
                                Text(t.name, fontWeight = FontWeight.Bold, color = if (on) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1)
                            }
                        }
                    }
                    SectionLabel("${teams[toss]!!.name} chose to")
                    Segmented(listOf(true, false), tossBat, { if (it) "Bat" else "Bowl" }) { tossBat = it }
                    Spacer(Modifier.height(20.dp))
                    val batFirst = if (tossBat) toss else 1 - toss
                    CardBox {
                        Column(Modifier.padding(16.dp)) {
                            Text("${teams[batFirst]!!.name} bat first", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(rulesSummary(rules), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (pickTeam >= 0) {
        AlertDialog(
            onDismissRequest = { pickTeam = -1 },
            title = { Text("Choose team") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    vm.teams.forEach { t ->
                        val used = teamIds[1 - pickTeam] == t.id
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = !used) { chooseTeam(pickTeam, t.id); pickTeam = -1 }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TeamBadge(t.short, t.color, 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(t.name, color = if (used) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface)
                                Text(if (used) "Already picked" else "${t.players.size} players", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (vm.teams.isEmpty()) Text("You don't have any teams yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { pickTeam = -1; vm.go(Screen.TeamEdit(null)) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Create a new team")
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickTeam = -1 }) { Text("Cancel") } },
        )
    }

    if (addTo >= 0) {
        val taken = (squads[0] + squads[1]).toSet()
        PlayerPicker(
            vm, "Add to ${teams[addTo]?.name ?: "squad"}",
            vm.players.values.sortedBy { it.name.lowercase() }.map { it.id }.filter { it !in taken },
            onAdd = { n ->
                val p = vm.addPlayer(n)
                // New names also join the team for next time
                teams[addTo]?.let { t -> vm.saveTeam(t.copy(players = t.players + p.id)) }
                squads = squads.toMutableList().also { s -> s[addTo] = s[addTo] + p.id }
                addTo = -1
            },
            onDismiss = { addTo = -1 },
        ) { pid -> squads = squads.toMutableList().also { s -> s[addTo] = s[addTo] + pid }; addTo = -1 }
    }
}

fun rulesSummary(r: Rules): String = buildList {
    add(if (r.overs == null) "Unlimited overs" else "${r.overs} overs")
    if (r.inningsPerSide == 2) add("2 innings each")
    if (r.ballsPerOver != 6) add("${r.ballsPerOver}-ball overs")
    r.maxBowlerOvers?.let { add("max $it overs/bowler") }
    if (r.wideRuns != 1 || r.noBallRuns != 1) add("wd ${r.wideRuns} · nb ${r.noBallRuns}")
    if (!r.wideReball) add("wides not re-bowled")
    if (!r.noBallReball) add("no-balls not re-bowled")
    if (r.freeHit) add("free hits")
    if (r.lastManBats) add("last man bats")
    r.followOn?.takeIf { r.inningsPerSide == 2 }?.let { add("follow-on at $it") }
}.joinToString(" · ")

@Composable
fun RulesEditor(rules: Rules, onChange: (Rules) -> Unit) {
    SectionLabel("Overs & innings")
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Segmented(listOf(1, 2), rules.inningsPerSide, { if (it == 1) "1 innings" else "2 innings" }, Modifier.padding(vertical = 6.dp)) {
                onChange(rules.copy(inningsPerSide = it, followOn = if (it == 2) (rules.followOn ?: 200) else rules.followOn))
            }
            SwitchRow("Limited overs", rules.overs != null) { onChange(rules.copy(overs = if (it) 20 else null)) }
            AnimatedVisibility(rules.overs != null) {
                Stepper("Overs per innings", rules.overs ?: 20, 1..100) { onChange(rules.copy(overs = it)) }
            }
            Stepper("Balls per over", rules.ballsPerOver, 4..10) { onChange(rules.copy(ballsPerOver = it)) }
            Stepper(
                "Max overs per bowler", rules.maxBowlerOvers ?: 0, 0..50,
                display = { if (it == 0) "No limit" else "$it" },
            ) { onChange(rules.copy(maxBowlerOvers = if (it == 0) null else it)) }
            AnimatedVisibility(rules.inningsPerSide == 2) {
                Stepper(
                    "Follow-on lead", rules.followOn ?: 0, 0..400, sub = "Lead needed to enforce it",
                    display = { if (it == 0) "Off" else "$it" },
                ) { onChange(rules.copy(followOn = if (it == 0) null else it)) }
            }
        }
    }
    SectionLabel("Extras")
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Stepper("Runs for a wide", rules.wideRuns, 0..5) { onChange(rules.copy(wideRuns = it)) }
            Stepper("Runs for a no-ball", rules.noBallRuns, 0..5) { onChange(rules.copy(noBallRuns = it)) }
            SwitchRow("Wides re-bowled", rules.wideReball, "Off: a wide counts as a ball") { onChange(rules.copy(wideReball = it)) }
            SwitchRow("No-balls re-bowled", rules.noBallReball, "Off: a no-ball counts as a ball") { onChange(rules.copy(noBallReball = it)) }
            SwitchRow("Free hit after no-ball", rules.freeHit) { onChange(rules.copy(freeHit = it)) }
        }
    }
    SectionLabel("Other")
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            SwitchRow("Last man bats", rules.lastManBats, "The final batter can carry on alone") { onChange(rules.copy(lastManBats = it)) }
            SwitchRow("Record shot direction", rules.shotDirection, "Tap where each scoring shot went, for wagon wheels") { onChange(rules.copy(shotDirection = it)) }
        }
    }
}
