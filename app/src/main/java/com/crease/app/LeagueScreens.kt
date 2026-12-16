package com.crease.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crease.app.engine.League
import com.crease.app.engine.MatchState
import com.crease.app.engine.StandRow
import com.crease.app.engine.Stats
import com.crease.app.engine.f1
import com.crease.app.engine.f2
import com.crease.app.engine.oversOf

private enum class LTab(val label: String) { MATCHES("Matches"), TABLE("Table"), STATS("Stats"), TEAMS("Teams"), PLAYERS("Players") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeagueScreen(vm: AppVm, lid: String) {
    LaunchedEffect(lid) { vm.openLeague(lid) }
    val ctx = LocalContext.current
    val host = MessageHost(vm)
    val l = vm.league?.takeIf { it.id == lid } ?: vm.leagueDocs[lid]
    var menu by remember { mutableStateOf(false) }
    var addPlayer by remember { mutableStateOf(false) }
    var leave by remember { mutableStateOf(false) }
    val tabs = if (l?.personal == true) listOf(LTab.MATCHES, LTab.STATS, LTab.TEAMS, LTab.PLAYERS) else LTab.entries
    val tab = tabs[vm.leagueTab.coerceIn(0, tabs.lastIndex)]
    val member = l != null && vm.role(l) != null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(host) },
        topBar = {
            Bar(
                l?.name ?: "League", { vm.back() },
                sub = l?.let { listOfNotNull(vm.role(it)?.takeIf { r -> r != "Mine" }, if (it.personal) "Friendlies" else "Code ${it.code}").joinToString(" · ") },
            ) {
                if (l != null && !l.personal) IconButton(onClick = {
                    shareText(ctx, "Follow ${l.name} live on Crease: ${AppVm.LINK}${l.code}\nOr enter code ${l.code} in the app.")
                }) { Icon(Icons.Default.Share, "Share league") }
                if (vm.isAdmin && l != null) IconButton(onClick = { vm.go(Screen.LeagueSettings) }) { Icon(Icons.Default.Settings, "League settings") }
                if (l != null && !l.personal) Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(menu, { menu = false }) {
                        if (!member) {
                            val following = vm.isFollowing(lid)
                            DropdownMenuItem(
                                text = { Text(if (following) "Unfollow" else "Follow") },
                                leadingIcon = { Icon(if (following) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) },
                                onClick = { menu = false; if (following) vm.unfollow(lid) else vm.follow(Follow(l.code, lid, null, l.name)) },
                            )
                        }
                        if (vm.isAdmin) DropdownMenuItem(text = { Text("Generate fixtures") }, leadingIcon = { Icon(Icons.Default.CalendarMonth, null) }, onClick = { menu = false; vm.go(Screen.Fixtures) })
                        if (member && !vm.isAdmin) DropdownMenuItem(text = { Text("Leave league") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, null) }, onClick = { menu = false; leave = true })
                    }
                }
            }
        },
        floatingActionButton = {
            if (vm.isScorer) when (tab) {
                LTab.MATCHES -> ExtendedFloatingActionButton(
                    onClick = { vm.go(Screen.NewMatch()) }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("New match") },
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                )
                LTab.TEAMS -> ExtendedFloatingActionButton(onClick = { vm.go(Screen.TeamEdit(null)) }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("New team") })
                LTab.PLAYERS -> ExtendedFloatingActionButton(onClick = { addPlayer = true }, icon = { Icon(Icons.Default.PersonAdd, null) }, text = { Text("Add player") })
                else -> {}
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            PrimaryScrollableTabRow(selectedTabIndex = tabs.indexOf(tab), edgePadding = 16.dp, containerColor = MaterialTheme.colorScheme.background) {
                tabs.forEachIndexed { i, t -> Tab(selected = t == tab, onClick = { vm.leagueTab = i }, text = { Text(t.label) }) }
            }
            if (!vm.leagueLoaded) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            when (tab) {
                LTab.MATCHES -> LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { matchesTab(vm) }
                LTab.TABLE -> TableTab(vm)
                LTab.STATS -> StatsTab(vm)
                LTab.TEAMS -> LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp)) { teamsList(vm) }
                LTab.PLAYERS -> PlayersList(vm)
            }
        }
    }
    if (addPlayer) PlayerEditDialog(null, onDismiss = { addPlayer = false }) { n, role, bat, bowl -> vm.addPlayer(n, role, bat, bowl) }
    if (leave) ConfirmDialog("Leave league?", "You'll stop being a scorer. You can follow it with its code.", "Leave", { leave = false }) { vm.leaveLeague() }
}

// ------------------------------------------------------------------ matches tab

private fun LazyListScope.matchesTab(vm: AppVm) {
    val played = vm.matches.filter { it.setup != null }
    val live = played.filter { vm.state(it)?.result == null }
    val done = played.filter { vm.state(it)?.result != null }
    val fixtures = vm.matches.filter { it.setup == null }.sortedWith(compareBy({ it.meta.round }, { it.meta.order }))
    if (played.isEmpty() && fixtures.isEmpty()) {
        item {
            EmptyState(
                Icons.Outlined.SportsCricket, "No matches yet",
                when {
                    vm.isAdmin && vm.league?.personal != true -> "Add teams, then generate the season's fixtures from the menu, or start a one-off match with New match."
                    vm.isScorer -> "Tap New match to set up teams and start scoring."
                    else -> "Matches appear here as soon as the league starts scoring."
                },
            )
            if (vm.isAdmin && vm.league?.personal != true) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                OutlinedButton(onClick = { vm.go(Screen.Fixtures) }) { Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(8.dp)); Text("Generate fixtures") }
            }
        }
        return
    }
    if (live.isNotEmpty()) {
        item { SectionLabel("Live") }
        items(live, key = { it.id }) { m -> vm.state(m)?.let { MatchCard(vm, m, it) } }
    }
    if (fixtures.isNotEmpty()) {
        item { SectionLabel("Upcoming") }
        var lastRound = -1
        fixtures.forEach { f ->
            val header = if (f.meta.stage == "League" || f.meta.stage.startsWith("Group")) "Round ${f.meta.round}" else null
            if (header != null && f.meta.round != lastRound) {
                lastRound = f.meta.round
                item(key = "r${f.meta.round}") { Text(header, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
            }
            item(key = f.id) { FixtureCard(vm, f) }
        }
    }
    if (done.isNotEmpty()) {
        item { SectionLabel("Results") }
        items(done, key = { it.id }) { m -> vm.state(m)?.let { MatchCard(vm, m, it) } }
    }
}

@Composable
fun FixtureCard(vm: AppVm, f: StoredMatch) {
    val a = vm.team(f.meta.teamA); val b = vm.team(f.meta.teamB)
    var confirm by remember { mutableStateOf(false) }
    CardBox {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (f.meta.stage != "League") Text(f.meta.stage, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                for ((t, label) in listOf(a to f.meta.labelA, b to f.meta.labelB)) {
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (t != null) TeamBadge(t.short, t.color, 26.dp)
                        else Box(Modifier.size(26.dp).clip(CircleShape).border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
                        Spacer(Modifier.width(10.dp))
                        Text(t?.name ?: label ?: "TBD", style = MaterialTheme.typography.titleSmall, color = if (t == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (vm.isScorer && a != null && b != null) Button(onClick = { vm.go(Screen.NewMatch(f.id)) }) { Text("Start") }
            if (vm.isAdmin) IconButton(onClick = { confirm = true }) { Icon(Icons.Default.Delete, "Delete fixture", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    if (confirm) ConfirmDialog("Delete fixture?", "${a?.name ?: f.meta.labelA ?: "TBD"} v ${b?.name ?: f.meta.labelB ?: "TBD"}", "Delete", { confirm = false }) { vm.deleteMatch(f.id) }
}

// ------------------------------------------------------------------ table tab

@Composable
private fun TableTab(vm: AppVm) {
    val l = vm.league ?: return
    val states = vm.tableStates()
    val grouped = vm.teams.filter { it.group != null }.groupBy { it.group!! }.toSortedMap()
    var playoffs by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 60.dp)) {
        if (vm.teams.isEmpty()) {
            item { EmptyState(Icons.Outlined.Leaderboard, "No table yet", "The points table builds itself from league matches once teams are added.") }
            return@LazyColumn
        }
        if (grouped.size >= 2) grouped.forEach { (g, ts) ->
            item(key = g) { SectionLabel(g); StandingsCard(vm, League.standings(states, ts.map { it.id }, l.points)) }
        } else item { Spacer(Modifier.height(10.dp)); StandingsCard(vm, League.standings(states, vm.teams.map { it.id }, l.points)) }
        item {
            Text(
                "Win ${l.points.win} · Tie ${l.points.tie} · No result ${l.points.noResult}${if (l.points.loss != 0) " · Loss ${l.points.loss}" else ""} · NRR breaks ties",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
            )
        }
        val knockouts = vm.matches.filter { it.meta.stage.startsWith("Semi") || it.meta.stage == "Final" }.sortedBy { it.meta.round * 10 + it.meta.order }
        if (knockouts.isNotEmpty()) {
            item { SectionLabel("Playoffs") }
            item { Bracket(vm, knockouts) }
        } else if (vm.isAdmin) item {
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = { playoffs = true }) { Icon(Icons.Outlined.EmojiEvents, null); Spacer(Modifier.width(8.dp)); Text("Create playoffs") }
        }
    }
    if (playoffs) {
        var top by remember { mutableStateOf(4) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { playoffs = false },
            title = { Text("Create playoffs") },
            text = {
                Column {
                    Text("Uses the table as it stands now.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Segmented(listOf(2, 4), top, { if (it == 2) "Top 2: final" else "Top 4: semis + final" }) { top = it }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (grouped.size >= 2) (if (top == 2) "Group winners play the final." else "A1 v B2 and B1 v A2, winners meet in the final.")
                        else (if (top == 2) "1st v 2nd in the final." else "1st v 4th and 2nd v 3rd, winners meet in the final."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { vm.generatePlayoffs(top); playoffs = false; vm.leagueTab = 0 }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { playoffs = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StandingsCard(vm: AppVm, rows: List<StandRow>) {
    CardBox {
        Column(Modifier.padding(vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text("#", Modifier.width(22.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Team", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (h in listOf("P", "W", "L", "T/N", "Pts", "NRR")) Text(
                    h, Modifier.width(if (h == "NRR") 52.dp else if (h == "T/N") 34.dp else 28.dp), textAlign = TextAlign.End,
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Divider()
            rows.forEachIndexed { i, r ->
                val t = vm.team(r.teamId)
                Row(Modifier.fillMaxWidth().clickable { vm.go(Screen.TeamEdit(r.teamId)) }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.width(22.dp), style = Num, fontWeight = FontWeight.Bold, color = if (i < 4) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        TeamBadge(t?.short ?: "?", t?.color ?: TeamColors[0], 24.dp)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(t?.short ?: "?", fontWeight = FontWeight.SemiBold, maxLines = 1)
                            if (r.form.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                r.form.takeLast(5).forEach { f ->
                                    Box(
                                        Modifier.size(9.dp).clip(CircleShape).background(
                                            when (f) { 'W' -> MaterialTheme.colorScheme.primary; 'L' -> MaterialTheme.colorScheme.tertiary; else -> MaterialTheme.colorScheme.outline },
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    for ((v, w) in listOf("${r.played}" to 28, "${r.won}" to 28, "${r.lost}" to 28, "${r.tied + r.noResult}" to 34)) {
                        Text(v, Modifier.width(w.dp), textAlign = TextAlign.End, style = Num)
                    }
                    Text("${r.points}", Modifier.width(28.dp), textAlign = TextAlign.End, style = Num, fontWeight = FontWeight.Black)
                    Text((if (r.nrr >= 0) "+" else "") + String.format("%.3f", r.nrr), Modifier.width(52.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall.merge(Num), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Bracket(vm: AppVm, ko: List<StoredMatch>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ko.forEach { m ->
            val s = vm.state(m)
            if (s != null) MatchCard(vm, m, s) else FixtureCard(vm, m)
        }
    }
}

// ------------------------------------------------------------------ stats tab

private data class Leader(val pid: String, val value: String, val sub: String)

@Composable
private fun StatsTab(vm: AppVm) {
    val states = remember(vm.matches) { vm.allStates() }
    val boards = remember(states, vm.players) { leaderboards(vm, states) }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 60.dp)) {
        if (boards.all { it.second.isEmpty() }) {
            item { EmptyState(Icons.Outlined.Leaderboard, "No stats yet", "Leaderboards fill in as matches are scored.") }
            return@LazyColumn
        }
        for ((title, list) in boards) if (list.isNotEmpty()) {
            item(key = title) {
                SectionLabel(title)
                CardBox {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        list.forEachIndexed { i, ld ->
                            Row(
                                Modifier.fillMaxWidth().clickable { vm.go(Screen.PlayerView(ld.pid)) }.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(26.dp).clip(CircleShape).background(if (i == 0) C.Gold else MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center,
                                ) { Text("${i + 1}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = if (i == 0) Color(0xFF3A2D05) else MaterialTheme.colorScheme.onSurfaceVariant) }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(vm.name(ld.pid), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(ld.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(ld.value, style = MaterialTheme.typography.titleMedium.merge(Num), fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun teamOf(vm: AppVm, pid: String) = vm.teams.firstOrNull { pid in it.players }?.short

private fun leaderboards(vm: AppVm, states: List<MatchState>): List<Pair<String, List<Leader>>> {
    val c = Stats.careers(states).values
    fun sub(pid: String, s: String) = listOfNotNull(teamOf(vm, pid), s).joinToString(" · ")
    val runs = c.filter { it.runs > 0 }.sortedByDescending { it.runs }.take(5).map { Leader(it.id, "${it.runs}", sub(it.id, "${it.innings} inns · avg ${it.avg.f1()} · SR ${it.sr.f1()}")) }
    val wkts = c.filter { it.wkts > 0 }.sortedWith(compareByDescending<com.crease.app.engine.Career> { it.wkts }.thenBy { it.econ ?: 99.0 }).take(5)
        .map { Leader(it.id, "${it.wkts}", sub(it.id, "${oversOf(it.bowlBalls)} ov · econ ${it.econ.f2()} · best ${it.bestBowlText}")) }
    val sixes = c.filter { it.sixes > 0 }.sortedByDescending { it.sixes }.take(5).map { Leader(it.id, "${it.sixes}", sub(it.id, "${it.fours} fours")) }
    data class Inn(val pid: String, val runs: Int, val balls: Int, val out: Boolean, val vs: String)
    val hs = states.flatMap { s -> s.innings.flatMap { inn -> inn.batters.values.map { Inn(it.id, it.runs, it.balls, it.isOut, s.setup.teams[inn.bowling].short) } } }
        .filter { it.runs > 0 }.sortedWith(compareByDescending<Inn> { it.runs }.thenBy { it.balls }).take(5)
        .map { Leader(it.pid, "${it.runs}${if (it.out) "" else "*"}", sub(it.pid, "${it.balls} balls v ${it.vs}")) }
    data class Fig(val pid: String, val w: Int, val r: Int, val balls: Int, val bpo: Int, val vs: String)
    val bb = states.flatMap { s -> s.innings.flatMap { inn -> inn.bowlers.values.map { Fig(it.id, it.wkts, it.runs, it.balls, s.rules.ballsPerOver, s.setup.teams[inn.batting].short) } } }
        .filter { it.w > 0 }.sortedWith(compareByDescending<Fig> { it.w }.thenBy { it.r }).take(5)
        .map { Leader(it.pid, "${it.w}/${it.r}", sub(it.pid, "${oversOf(it.balls, it.bpo)} ov v ${it.vs}")) }
    val mvp = HashMap<String, Double>()
    states.forEach { s -> impact(s).forEach { (k, v) -> mvp[k] = (mvp[k] ?: 0.0) + v } }
    val mvpL = mvp.entries.filter { it.value > 0 }.sortedByDescending { it.value }.take(5)
        .map { Leader(it.key, "${it.value.toInt()}", sub(it.key, "impact points")) }
    return listOf("Most valuable" to mvpL, "Most runs" to runs, "Most wickets" to wkts, "Highest scores" to hs, "Best bowling" to bb, "Most sixes" to sixes)
}

// ------------------------------------------------------------------ league settings (admins)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeagueSettingsScreen(vm: AppVm) {
    val l0 = vm.league ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var name by remember { mutableStateOf(l0.name) }
    var short by remember { mutableStateOf(l0.short) }
    var color by remember { mutableStateOf(l0.color) }
    var pts by remember { mutableStateOf(l0.points) }
    var preset by remember { mutableStateOf(Presets.firstOrNull { it.name == l0.format } ?: Presets.last()) }
    var rules by remember { mutableStateOf(l0.rules) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(l0.id) { if (!l0.personal) vm.loadInvite() }

    fun save() {
        vm.updateLeague(l0.copy(name = name.trim().ifBlank { l0.name }, short = short.trim().uppercase().take(4), color = color, points = pts, rules = rules, format = preset.name))
        vm.back()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { Bar("League settings", { vm.back() }) { TextButton(onClick = { save() }) { Text("Save") } } },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 40.dp)) {
            if (!l0.personal) {
                SectionLabel("League")
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(short, { short = it.take(4) }, label = { Text("Short name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeamColors.forEach { c ->
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                                .then(if (c == color) Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, CircleShape) else Modifier)
                                .clickable { color = c },
                            contentAlignment = Alignment.Center,
                        ) { if (c == color) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                }

                SectionLabel("Codes")
                CodeRow("Follow code", "Anyone can follow live scores", l0.code, onCopy = { clip.setText(AnnotatedString(l0.code)) }) {
                    shareText(ctx, "Follow ${l0.name} live on Crease: ${AppVm.LINK}${l0.code}")
                }
                Spacer(Modifier.height(8.dp))
                CodeRow(
                    "Scorer invite", "Gives scoring rights, so share it only with your scorers", vm.inviteCode ?: "…",
                    onCopy = { vm.inviteCode?.let { clip.setText(AnnotatedString(it)) } },
                    extra = { IconButton(onClick = { vm.newInvite() }) { Icon(Icons.Default.Refresh, "New invite code") } },
                ) {
                    vm.inviteCode?.let { shareText(ctx, "You're invited to score for ${l0.name} on Crease. In the app, tap Enter a code and type $it") }
                }

                SectionLabel("Admins & scorers")
                CardBox {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        l0.admins.forEach { a ->
                            PersonRow(l0.members[a] ?: "Admin", if (a == vm.uid) "Admin · you" else "Admin") {}
                        }
                        vm.scorers.filter { it.uid !in l0.admins }.forEach { s ->
                            PersonRow(s.name, "Scorer · ${s.email}") {
                                TextButton(onClick = { vm.makeAdmin(s) }) { Icon(Icons.Default.Star, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Admin") }
                                IconButton(onClick = { vm.removeScorer(s) }) { Icon(Icons.Default.Delete, "Remove scorer") }
                            }
                        }
                        if (vm.scorers.none { it.uid !in l0.admins }) Text(
                            "No scorers yet. Share the invite code above.", Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                SectionLabel("Points")
                CardBox {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Stepper("Win", pts.win, 0..10) { pts = pts.copy(win = it) }
                        Stepper("Tie / draw", pts.tie, 0..10) { pts = pts.copy(tie = it) }
                        Stepper("No result", pts.noResult, 0..10) { pts = pts.copy(noResult = it) }
                        Stepper("Loss", pts.loss, -5..5) { pts = pts.copy(loss = it) }
                    }
                }
            }

            SectionLabel("Default format for new matches")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Presets.forEach { p ->
                    androidx.compose.material3.FilterChip(selected = p == preset, onClick = { preset = p; rules = p.rules }, label = { Text(p.name) })
                }
            }
            RulesEditor(rules) { rules = it }

            if (!l0.personal) {
                SectionLabel("Danger zone")
                OutlinedButton(onClick = { confirm = true }) { Icon(Icons.Default.Delete, null); Spacer(Modifier.width(8.dp)); Text("Delete league") }
            }
        }
    }
    if (confirm) ConfirmDialog("Delete ${l0.name}?", "Followers and scorers lose access. This can't be undone.", "Delete", { confirm = false }) { vm.deleteLeague() }
}

@Composable
private fun CodeRow(title: String, sub: String, code: String, onCopy: () -> Unit, extra: @Composable () -> Unit = {}, onShare: () -> Unit) {
    CardBox {
        Row(Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(code, style = MaterialTheme.typography.headlineSmall.merge(Num), letterSpacing = 3.sp, fontWeight = FontWeight.Black)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            extra()
            IconButton(onClick = onCopy) { Icon(Icons.Default.ContentCopy, "Copy") }
            IconButton(onClick = onShare) { Icon(Icons.Default.Share, "Share") }
        }
    }
}

@Composable
private fun PersonRow(name: String, sub: String, actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Initials(name, 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

// ------------------------------------------------------------------ fixture generator (admins)

@Composable
fun FixturesScreen(vm: AppVm) {
    var chosen by remember { mutableStateOf(vm.teams.map { it.id }.toSet()) }
    var kind by remember { mutableStateOf(0) }       // 0 single, 1 double, 2 groups
    var groups by remember { mutableStateOf(2) }
    var replace by remember { mutableStateOf(true) }
    val n = chosen.size
    val existing = vm.scheduledCount()
    val per = if (kind == 2) (0 until groups).sumOf { g -> val size = (n + groups - 1 - g) / groups; size * (size - 1) / 2 } else n * (n - 1) / 2
    val total = if (kind == 1) per * 2 else per
    val ok = if (kind == 2) n >= groups * 2 else n >= 2

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { Bar("Generate fixtures", { vm.back() }) },
        bottomBar = {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (ok) "$total matches" else "Pick more teams", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Button(enabled = ok, onClick = {
                    vm.generateLeague(vm.teams.map { it.id }.filter { it in chosen }, double = kind == 1, groups = if (kind == 2) groups else 1, replace = replace)
                    vm.leagueTab = 0
                    vm.back()
                }) { Text("Generate") }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionLabel("Format")
            Segmented(listOf(0, 1, 2), kind, { listOf("Round robin", "Home & away", "Groups")[it] }) { kind = it }
            Text(
                when (kind) {
                    0 -> "Every team plays every other team once."
                    1 -> "Every team plays every other team twice."
                    else -> "Teams are split into groups and play within their group. Create playoffs from the Table once the groups finish."
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
            )
            if (kind == 2) Stepper("Number of groups", groups, 2..4) { groups = it }
            if (existing > 0) SwitchRow("Replace unplayed fixtures", replace, "$existing fixture${if (existing == 1) "" else "s"} not started yet") { replace = it }
            SectionLabel("Teams · ${chosen.size}")
            if (vm.teams.isEmpty()) Text("Add teams first, from the Teams tab.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            vm.teams.forEach { t ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { chosen = if (t.id in chosen) chosen - t.id else chosen + t.id },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = t.id in chosen, onCheckedChange = null, modifier = Modifier.padding(10.dp))
                    TeamBadge(t.short, t.color, 30.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(t.name)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
