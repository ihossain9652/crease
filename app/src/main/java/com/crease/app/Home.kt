package com.crease.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crease.app.engine.Career
import com.crease.app.engine.MatchState
import com.crease.app.engine.Phase
import com.crease.app.engine.Stats
import com.crease.app.engine.f1
import com.crease.app.engine.f2
import com.crease.app.engine.oversOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(vm: AppVm) {
    var addPlayer by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp, start = 20.dp, end = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.SportsCricket, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(10.dp))
                Text("Crease", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary)
            }
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                val tabs = listOf(
                    Triple("Matches", Icons.Filled.SportsCricket, Icons.Outlined.SportsCricket),
                    Triple("Teams", Icons.Filled.Groups, Icons.Outlined.Groups),
                    Triple("Players", Icons.Filled.Person, Icons.Outlined.Person),
                )
                tabs.forEachIndexed { i, (label, on, off) ->
                    NavigationBarItem(
                        selected = vm.homeTab == i, onClick = { vm.homeTab = i },
                        icon = { Icon(if (vm.homeTab == i) on else off, label) }, label = { Text(label) },
                    )
                }
            }
        },
        floatingActionButton = {
            when (vm.homeTab) {
                0 -> ExtendedFloatingActionButton(
                    onClick = { vm.go(Screen.NewMatch) }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("New match") },
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                )
                1 -> ExtendedFloatingActionButton(onClick = { vm.go(Screen.TeamEdit(null)) }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("New team") })
                else -> ExtendedFloatingActionButton(onClick = { addPlayer = true }, icon = { Icon(Icons.Default.PersonAdd, null) }, text = { Text("Add player") })
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (vm.homeTab) {
                0 -> MatchesTab(vm)
                1 -> TeamsTab(vm)
                else -> PlayersTab(vm)
            }
        }
    }
    if (addPlayer) PlayerEditDialog(null, onDismiss = { addPlayer = false }) { n, role, bat, bowl -> vm.addPlayer(n, role, bat, bowl) }
}

private val dateFmt = SimpleDateFormat("EEE d MMM yyyy", Locale.getDefault())
fun dateText(t: Long): String = dateFmt.format(Date(t))

@Composable
private fun MatchesTab(vm: AppVm) {
    if (vm.matches.isEmpty()) {
        EmptyState(Icons.Outlined.SportsCricket, "No matches yet", "Tap New match to set up teams, pick the format and start scoring ball by ball.")
        return
    }
    val live = vm.matches.filter { vm.state(it).phase != Phase.OVER }
    val done = vm.matches.filter { vm.state(it).phase == Phase.OVER }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (live.isNotEmpty()) {
            item { SectionLabel("In progress") }
            items(live, key = { it.setup.id }) { MatchCard(vm, vm.state(it)) }
        }
        if (done.isNotEmpty()) {
            item { SectionLabel("Completed") }
            items(done, key = { it.setup.id }) { MatchCard(vm, vm.state(it)) }
        }
    }
}

fun teamScores(s: MatchState, team: Int): String {
    val inns = s.innings.filter { it.batting == team }
    if (inns.isEmpty()) return ""
    val last = inns.last()
    val main = inns.joinToString(" & ") { s.scoreText(it) }
    return if (s.rules.overs != null) "$main (${s.oversText(last.balls)})" else main
}

@Composable
fun MatchCard(vm: AppVm, s: MatchState) {
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val over = s.phase == Phase.OVER
    CardBox(onClick = { vm.go(if (over) Screen.Card(s.setup.id) else Screen.Score(s.setup.id)) }) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 14.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!over) {
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.tertiary).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text("LIVE", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    "${s.setup.format} · ${dateText(s.setup.createdAt)}" + if (s.setup.venue.isNotBlank()) " · ${s.setup.venue}" else "",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Scorecard") }, onClick = { menu = false; vm.go(Screen.Card(s.setup.id)) })
                        if (!over) DropdownMenuItem(text = { Text("Continue scoring") }, onClick = { menu = false; vm.go(Screen.Score(s.setup.id)) })
                        DropdownMenuItem(text = { Text("Delete match") }, leadingIcon = { Icon(Icons.Default.Delete, null) }, onClick = { menu = false; confirm = true })
                    }
                }
            }
            for (t in 0..1) {
                val team = s.setup.teams[t]
                val won = s.result?.winner == t
                Row(Modifier.padding(vertical = 4.dp, horizontal = 0.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TeamBadge(team.short, team.color, 30.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        team.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                        fontWeight = if (won) FontWeight.Black else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(teamScores(s, t), style = MaterialTheme.typography.titleMedium.merge(Num), fontWeight = if (won) FontWeight.Black else FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                s.status(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                color = if (over) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(end = 12.dp),
            )
        }
    }
    if (confirm) ConfirmDialog("Delete match?", "${s.setup.title} and all its scoring will be removed. Player stats from it will go too.", "Delete", { confirm = false }) { vm.deleteMatch(s.setup.id) }
}

@Composable
private fun TeamsTab(vm: AppVm) {
    if (vm.teams.isEmpty()) {
        EmptyState(Icons.Outlined.Groups, "No teams yet", "Create your league's teams and add their players. You can also create teams while setting up a match.")
        return
    }
    val states = vm.allStates()
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(vm.teams, key = { it.id }) { t ->
            val played = states.filter { s -> s.setup.teams.any { it.teamId == t.id } }
            val wins = played.count { s -> s.result?.winner?.let { w -> w >= 0 && s.setup.teams[w].teamId == t.id } == true }
            CardBox(onClick = { vm.go(Screen.TeamEdit(t.id)) }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    TeamBadge(t.short, t.color, 46.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${t.players.size} players · ${played.size} played · $wins won",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayersTab(vm: AppVm) {
    var q by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(0) }
    val careers = remember(vm.matches) { Stats.careers(vm.allStates()) }
    if (vm.players.isEmpty()) {
        EmptyState(Icons.Outlined.Person, "No players yet", "Add players here or while building a team. Their batting, bowling and fielding records build up as you score.")
        return
    }
    val list = vm.players.values.filter { q.isBlank() || it.name.contains(q, true) }.let { l ->
        when (sort) {
            1 -> l.sortedByDescending { careers[it.id]?.runs ?: 0 }
            2 -> l.sortedByDescending { careers[it.id]?.wkts ?: 0 }
            else -> l.sortedBy { it.name.lowercase() }
        }
    }
    Column {
        OutlinedTextField(
            q, { q = it }, singleLine = true, placeholder = { Text("Search players") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(14.dp),
        )
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("A–Z", "Most runs", "Most wickets").forEachIndexed { i, s ->
                FilterChip(selected = sort == i, onClick = { sort = i }, label = { Text(s) })
            }
        }
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
            items(list, key = { it.id }) { p ->
                val c = careers[p.id]
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.go(Screen.PlayerView(p.id)) }.padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Initials(p.name, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        val sub = buildList {
                            if (p.role.isNotBlank()) add(p.role)
                            add("${c?.matches ?: 0} matches")
                        }.joinToString(" · ")
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${c?.runs ?: 0} runs", style = MaterialTheme.typography.bodyMedium.merge(Num), fontWeight = FontWeight.SemiBold)
                        Text("${c?.wkts ?: 0} wkts", style = MaterialTheme.typography.bodySmall.merge(Num), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

val Roles = listOf("Batter", "Bowler", "All-rounder", "Keeper")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerEditDialog(p: Player?, onDismiss: () -> Unit, onSave: (String, String, String, String) -> Unit) {
    var name by remember { mutableStateOf(p?.name ?: "") }
    var role by remember { mutableStateOf(p?.role ?: "") }
    var bat by remember { mutableStateOf(p?.batHand ?: "RHB") }
    var bowl by remember { mutableStateOf(p?.bowlStyle ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (p == null) "Add player" else "Edit player") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SectionLabel("Role")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Roles.forEach { r -> FilterChip(selected = role == r, onClick = { role = if (role == r) "" else r }, label = { Text(r) }) }
                }
                SectionLabel("Bats")
                Segmented(listOf("RHB", "LHB"), bat, { if (it == "RHB") "Right" else "Left" }) { bat = it }
                SectionLabel("Bowls")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Fast", "Medium", "Off spin", "Leg spin", "Left-arm spin").forEach { b ->
                        FilterChip(selected = bowl == b, onClick = { bowl = if (bowl == b) "" else b }, label = { Text(b) })
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), role, bat, bowl); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ------------------------------------------------------------------ team editor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeamEditScreen(vm: AppVm, id: String?) {
    val existing = id?.let { vm.team(it) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var short by remember { mutableStateOf(existing?.short ?: "") }
    var color by remember { mutableStateOf(existing?.color ?: TeamColors[vm.teams.size % TeamColors.size]) }
    var players by remember { mutableStateOf(existing?.players ?: emptyList()) }
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val tid = remember { existing?.id ?: AppVm.newId() }
    val autoShort = name.split(" ").filter { it.isNotBlank() }.let { w -> if (w.size >= 2) w.take(3).joinToString("") { it.first().uppercase() } else name.take(3).uppercase() }

    fun save() {
        vm.saveTeam(Team(tid, name.trim(), short.ifBlank { autoShort }.uppercase().take(4), color, players))
        vm.back()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Bar(if (existing == null) "New team" else "Edit team", { vm.back() }) {
                if (existing != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete team") }
                TextButton(enabled = name.isNotBlank(), onClick = { save() }) { Text("Save") }
            }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamBadge(short.ifBlank { autoShort.ifBlank { "?" } }, color, 64.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        OutlinedTextField(name, { name = it }, label = { Text("Team name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(short, { short = it.take(4) }, label = { Text("Short name") }, placeholder = { Text(autoShort) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
                SectionLabel("Colour")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeamColors.forEach { c ->
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(Color(c))
                                .then(if (c == color) Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, CircleShape) else Modifier)
                                .clickable { color = c },
                            contentAlignment = Alignment.Center,
                        ) { if (c == color) Icon(Icons.Default.Check, null, tint = Color.White) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Players · ${players.size}", Modifier.weight(1f))
                    TextButton(onClick = { picking = true }) { Icon(Icons.Default.PersonAdd, null); Spacer(Modifier.width(6.dp)); Text("Add") }
                }
            }
            if (players.isEmpty()) item {
                Text("No players yet. Tap Add to pick existing players or type new names.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            items(players, key = { it }) { pid ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Initials(vm.name(pid), 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(vm.name(pid))
                        vm.players[pid]?.role?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    IconButton(onClick = { players = players - pid }) { Icon(Icons.Default.Close, "Remove") }
                }
            }
        }
    }
    if (picking) {
        val others = vm.players.values.sortedBy { it.name.lowercase() }.map { it.id }.filter { it !in players }
        val elsewhere = vm.teams.filter { it.id != tid }.flatMap { t -> t.players.map { it to t.short } }.toMap()
        PlayerPicker(
            vm, "Add player", others,
            extra = { elsewhere[it]?.let { s -> "Also in $s" } },
            onAdd = { n -> players = players + vm.addPlayer(n).id },
            onDismiss = { picking = false },
        ) { players = players + it }
    }
    if (confirmDelete) ConfirmDialog("Delete team?", "Past matches keep their scorecards and stats.", "Delete", { confirmDelete = false }) {
        vm.deleteTeam(tid); vm.back()
    }
}

// ------------------------------------------------------------------ player profile

@Composable
fun PlayerScreen(vm: AppVm, id: String) {
    val p = vm.players[id]
    var edit by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val states = remember(vm.matches) { vm.allStates() }
    val c = remember(states) { Stats.careers(states)[id] ?: Career(id) }
    val lines = remember(states) { Stats.lines(id, states) }
    val shots = remember(states) { states.flatMap { s -> s.innings.mapNotNull { it.batters[id] }.flatMap { it.shots } } }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Bar(p?.name ?: "Player", { vm.back() }) {
                IconButton(onClick = { edit = true }) { Icon(Icons.Default.Edit, "Edit") }
                IconButton(onClick = { confirm = true }) { Icon(Icons.Default.Delete, "Delete") }
            }
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Initials(p?.name ?: "?", 64.dp)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(p?.name ?: "Unknown", style = MaterialTheme.typography.headlineSmall)
                        val sub = listOfNotNull(
                            p?.role?.takeIf { it.isNotBlank() },
                            if (p?.batHand == "LHB") "Left-hand bat" else "Right-hand bat",
                            p?.bowlStyle?.takeIf { it.isNotBlank() },
                        ).joinToString(" · ")
                        Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        val teams = vm.teams.filter { id in it.players }.joinToString { it.name }
                        if (teams.isNotBlank()) Text(teams, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                }
                SectionLabel("Batting")
                StatGrid(
                    listOf(
                        "Mat" to "${c.matches}", "Inns" to "${c.innings}", "Runs" to "${c.runs}", "HS" to c.bestText,
                        "Avg" to c.avg.f2(), "SR" to c.sr.f1(), "50s" to "${c.fifties}", "100s" to "${c.hundreds}",
                        "4s" to "${c.fours}", "6s" to "${c.sixes}", "NO" to "${c.notOuts}", "Ducks" to "${c.ducks}",
                    ),
                )
                SectionLabel("Bowling")
                StatGrid(
                    listOf(
                        "Inns" to "${c.bowlInnings}", "Overs" to oversOf(c.bowlBalls), "Wkts" to "${c.wkts}", "Best" to c.bestBowlText,
                        "Avg" to c.bowlAvg.f2(), "Econ" to c.econ.f2(), "SR" to c.bowlSr.f1(), "Mdns" to "${c.maidens}",
                        "3w" to "${c.threeW}", "5w" to "${c.fiveW}", "Runs" to "${c.conceded}", "Wins" to "${c.wins}",
                    ),
                )
                SectionLabel("Fielding")
                StatGrid(listOf("Catches" to "${c.catches}", "Stumpings" to "${c.stumpings}", "Run outs" to "${c.runOuts}", "" to ""))
                if (shots.isNotEmpty()) {
                    SectionLabel("Career wagon wheel")
                    CardBox { Box(Modifier.padding(12.dp)) { WagonWheel(shots, Modifier.fillMaxWidth(), lhb = p?.batHand == "LHB") } }
                }
                SectionLabel("Recent matches")
                if (lines.isEmpty()) Text("No matches yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(lines.take(30), key = { it.matchId }) { l ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { vm.go(Screen.Card(l.matchId)) }.padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(l.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(dateText(l.date), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(l.bat ?: "DNB", style = MaterialTheme.typography.bodyMedium.merge(Num), fontWeight = FontWeight.SemiBold)
                        Text(l.bowl ?: "", style = MaterialTheme.typography.bodySmall.merge(Num), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    if (edit && p != null) PlayerEditDialog(p, { edit = false }) { n, r, b, bw -> vm.updatePlayer(p.copy(name = n, role = r, batHand = b, bowlStyle = bw)) }
    if (confirm) ConfirmDialog(
        "Delete player?",
        if (vm.playerInMatches(id)) "They'll be removed from their teams. Because they've played matches, their scorecards and stats stay." else "They'll be removed from all teams.",
        "Delete", { confirm = false },
    ) { vm.deletePlayer(id); vm.back() }
}

@Composable
fun StatGrid(items: List<Pair<String, String>>) {
    CardBox {
        Column(Modifier.padding(vertical = 6.dp)) {
            items.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    row.forEach { (k, v) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(v, style = MaterialTheme.typography.titleMedium.merge(Num), fontWeight = FontWeight.Bold)
                            Text(k, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
