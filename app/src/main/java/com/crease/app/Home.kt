package com.crease.app

import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crease.app.engine.MatchState
import com.crease.app.engine.Phase
import kotlinx.coroutines.launch

fun shareText(ctx: Context, text: String) {
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share"))
}

fun teamScores(s: MatchState, team: Int): String {
    val inns = s.innings.filter { it.batting == team }
    if (inns.isEmpty()) return ""
    val last = inns.last()
    val main = inns.joinToString(" & ") { s.scoreText(it) }
    return if (s.rules.overs != null) "$main (${s.oversText(last.balls)})" else main
}

/** Shows toasts-as-snackbars for vm.message. */
@Composable
fun MessageHost(vm: AppVm): SnackbarHostState {
    val host = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let { host.showSnackbar(it); vm.message = null }
    }
    return host
}

// ================================================================== dashboard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: AppVm) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf(false) }
    var create by remember { mutableStateOf(false) }
    val host = MessageHost(vm)

    val mine = vm.leagueDocs.values.filter { vm.role(it) != null }.sortedWith(compareBy({ !it.personal }, { it.name.lowercase() }))
    val followedLeagues = vm.follows.filter { it.mid == null }.mapNotNull { f -> vm.leagueDocs[f.lid] ?: LeagueDoc(f.lid, f.title, "", TeamColors[1]) }
        .filter { vm.role(it) == null }
    val live = (vm.liveByLeague.values.flatten() + vm.followedMatches.values.filter { it.sum.status == "live" }).distinctBy { it.mid }
        .sortedByDescending { it.sum.at }
    val followedMatches = vm.followedMatches.values.filter { it.sum.status != "live" }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(host) },
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.SportsCricket, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(10.dp))
                Text("Crease", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(40.dp).clip(CircleShape)
                        .background(if (vm.signedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { vm.go(Screen.Account) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (vm.signedIn && vm.userName.isNotBlank()) Text(vm.userName.split(" ").take(2).joinToString("") { it.take(1).uppercase() }, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                    else Icon(Icons.Default.Person, "Account", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        floatingActionButton = {
            if (vm.signedIn) ExtendedFloatingActionButton(
                onClick = { vm.personalId?.let { vm.openLeague(it); vm.go(Screen.NewMatch()) } },
                icon = { Icon(Icons.Default.Add, null) }, text = { Text("Quick match") },
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 100.dp)) {
            if (!vm.signedIn) item {
                CardBox(Modifier.padding(top = 8.dp)) {
                    Column(Modifier.padding(18.dp)) {
                        Text("Run your league", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Sign in with Google to create leagues, score matches, and claim your player profile. You can follow any league or match with a code without signing in.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = { scope.launch { GoogleSignIn.signIn(ctx)?.let { vm.message = it } } }) { Text("Sign in with Google") }
                    }
                }
            }

            if (vm.inbox.isNotEmpty()) {
                item { SectionLabel("Scoring handed to you") }
                items(vm.inbox, key = { "h" + it.id }) { h ->
                    CardBox(Modifier.padding(vertical = 4.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.SwapHoriz, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(h.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${h.fromName} wants you to take over the scoring", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { vm.declineHandover(h) }) { Text("Decline") }
                                Spacer(Modifier.width(8.dp))
                                Button(onClick = { vm.acceptHandover(h) }) { Text("Accept") }
                            }
                        }
                    }
                }
            }

            if (live.isNotEmpty()) {
                item { SectionLabel("Live now") }
                items(live, key = { "l" + it.mid }) { c -> LiveCardView(vm, c, Modifier.padding(vertical = 5.dp)) }
            }

            if (vm.signedIn) {
                item { SectionLabel("Your leagues") }
                items(mine, key = { "m" + it.id }) { l -> LeagueRow(vm, l) }
                if (mine.isEmpty()) item { Text("Loading…", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp)) }
            }

            if (followedLeagues.isNotEmpty() || followedMatches.isNotEmpty()) {
                item { SectionLabel("Following") }
                items(followedLeagues, key = { "f" + it.id }) { l -> LeagueRow(vm, l) }
                items(followedMatches, key = { "fm" + it.mid }) { c -> LiveCardView(vm, c, Modifier.padding(vertical = 5.dp)) }
            }

            item {
                SectionLabel("Get started")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (vm.signedIn) OutlinedButton(onClick = { create = true }) { Icon(Icons.Default.EmojiEvents, null); Spacer(Modifier.width(8.dp)); Text("Create a league") }
                    OutlinedButton(onClick = { code = true }) { Icon(Icons.Default.GroupAdd, null); Spacer(Modifier.width(8.dp)); Text("Enter a code") }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Codes: a 6-letter code follows a league or match. An 8-letter scorer invite lets you score for a league.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (code) CodeDialog(vm) { code = false }
    if (create) CreateLeagueDialog(vm, { create = false }) { lid -> vm.openLeague(lid); vm.go(Screen.LeagueView(lid)) }
}

@Composable
fun LeagueRow(vm: AppVm, l: LeagueDoc) {
    val role = vm.role(l)
    val live = vm.liveByLeague[l.id].orEmpty().size
    CardBox(Modifier.padding(vertical = 5.dp), onClick = { vm.openLeague(l.id); vm.go(Screen.LeagueView(l.id)) }) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (l.personal) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.SportsCricket, null, tint = MaterialTheme.colorScheme.primary)
                }
            } else TeamBadge(l.short.ifBlank { l.name.take(3) }, l.color, 44.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(l.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        if (l.personal) "Friendlies and quick matches" else null,
                        if (live > 0) "$live live" else null,
                        if (!l.personal && l.code.isNotBlank()) "Code ${l.code}" else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (role != null && !l.personal) Chip(role)
            if (role == null) Icon(Icons.Default.Visibility, "Following", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Chip(text: String, color: Color = MaterialTheme.colorScheme.secondaryContainer, fg: Color = MaterialTheme.colorScheme.onSecondaryContainer) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(color).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun LiveBadge() {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.tertiary).padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text("LIVE", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
    }
}

/** A match card built from the cloud summary, for matches outside the open league. */
@Composable
fun LiveCardView(vm: AppVm, c: LiveCard, modifier: Modifier = Modifier) {
    val s = c.sum
    CardBox(modifier, onClick = { vm.openLeague(c.lid); vm.go(if (s.status == "done") Screen.Card(c.mid) else Screen.Score(c.mid)) }) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.status == "live") { LiveBadge(); Spacer(Modifier.width(8.dp)) }
                Text(
                    listOf(s.league, s.stage.takeIf { it.isNotBlank() && it != "League" }, s.format).filterNotNull().filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            s.teams.forEachIndexed { i, t ->
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TeamBadge(t.short, t.color, 28.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(t.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = if (s.winner == i || s.batting == i && s.status == "live") FontWeight.Black else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(t.score, style = MaterialTheme.typography.titleMedium.merge(Num))
                }
            }
            if (s.line.isNotBlank()) Text(
                s.line, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                color = if (s.status == "done") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            )
            if (s.status == "live" && s.bat.isNotEmpty()) Text(
                s.bat.joinToString("   ") { "${it.n}${if (it.strike) "*" else ""} ${it.r} (${it.b})" } + if (s.bowl.isNotBlank()) "   ·   ${s.bowl} ${s.bowlFig}" else "",
                Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall.merge(Num), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A match card from the open league (full state available). */
@Composable
fun MatchCard(vm: AppVm, m: StoredMatch, s: MatchState) {
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val over = s.phase == Phase.OVER
    CardBox(onClick = { vm.go(if (over) Screen.Card(m.id) else Screen.Score(m.id)) }) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 14.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!over) { LiveBadge(); Spacer(Modifier.width(8.dp)) }
                Text(
                    listOfNotNull(m.meta.stage.takeIf { it.isNotBlank() && it != "League" }, s.setup.format, dateText(s.setup.createdAt), s.setup.venue.ifBlank { null }).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Scorecard") }, onClick = { menu = false; vm.go(Screen.Card(m.id)) })
                        if (!over) DropdownMenuItem(text = { Text(if (vm.canScore(m)) "Continue scoring" else "Watch live") }, onClick = { menu = false; vm.go(Screen.Score(m.id)) })
                        if (vm.isAdmin) DropdownMenuItem(text = { Text("Delete match") }, leadingIcon = { Icon(Icons.Default.Delete, null) }, onClick = { menu = false; confirm = true })
                    }
                }
            }
            for (t in 0..1) {
                val team = s.setup.teams[t]
                val won = s.result?.winner == t
                Row(Modifier.padding(vertical = 4.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TeamBadge(team.short, team.color, 30.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(team.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), fontWeight = if (won) FontWeight.Black else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(teamScores(s, t), style = MaterialTheme.typography.titleMedium.merge(Num), fontWeight = if (won) FontWeight.Black else FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                s.status(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                color = if (over) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(end = 12.dp),
            )
            if (!over && m.meta.scorerName != null && vm.cloud) Text(
                if (vm.canScore(m)) "You're scoring" else "Scored by ${m.meta.scorerName}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
    if (confirm) ConfirmDialog("Delete match?", "${s.setup.title} and all its scoring will be removed. Player stats from it will go too.", "Delete", { confirm = false }) { vm.deleteMatch(m.id) }
}

@Composable
fun CodeDialog(vm: AppVm, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enter a code") },
        text = {
            Column {
                Text("A league or match code to follow it, or a scorer invite from a league admin.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    text, { text = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(8); err = null }, singleLine = true,
                    placeholder = { Text("e.g. K7Q2MX") }, isError = err != null, supportingText = err?.let { { Text(it) } },
                    textStyle = MaterialTheme.typography.titleLarge.copy(letterSpacing = 4.sp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            if (vm.busy) CircularProgressIndicator(Modifier.size(24.dp))
            else TextButton(enabled = text.length >= 6, onClick = { vm.useCode(text) { e -> if (e == null) onDismiss() else err = e } }) { Text("Go") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateLeagueDialog(vm: AppVm, onDismiss: () -> Unit, onCreated: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var short by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(TeamColors[0]) }
    val auto = name.split(" ").filter { it.isNotBlank() }.let { w -> if (w.size >= 2) w.take(3).joinToString("") { it.first().uppercase() } else name.take(3).uppercase() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New league") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("League name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(short, { short = it.take(4) }, label = { Text("Short name") }, placeholder = { Text(auto) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SectionLabel("Colour")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamColors.take(8).forEach { c ->
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(Color(c))
                                .then(if (c == color) Modifier.border(3.dp, MaterialTheme.colorScheme.onBackground, CircleShape) else Modifier)
                                .clickable { color = c },
                            contentAlignment = Alignment.Center,
                        ) { if (c == color) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("You'll be the admin. Invite scorers from the league's settings.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { vm.createLeague(name, short.ifBlank { auto }, color) { onDismiss(); onCreated(it) } }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ================================================================== account

@Composable
fun AccountScreen(vm: AppVm) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val host = MessageHost(vm)
    Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(host) }, topBar = { Bar("Account", { vm.back() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)) {
            item {
                if (vm.signedIn) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Initials(vm.userName.ifBlank { "?" }, 64.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(vm.userName, style = MaterialTheme.typography.headlineSmall)
                            Text(vm.userEmail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(onClick = { scope.launch { GoogleSignIn.clear(ctx) }; vm.signOut() }) {
                        Icon(Icons.AutoMirrored.Filled.Logout, null); Spacer(Modifier.width(8.dp)); Text("Sign out")
                    }
                } else {
                    Text("Not signed in", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(4.dp))
                    Text("Sign in to create leagues, score, take over scoring from others and claim your player profile.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = { scope.launch { GoogleSignIn.signIn(ctx)?.let { vm.message = it } } }) { Text("Sign in with Google") }
                }
            }
            if (vm.claims.isNotEmpty()) {
                item { SectionLabel("Your player profiles") }
                items(vm.claims, key = { it }) { c ->
                    val (lid, pid) = c.split("/").let { it[0] to it.getOrElse(1) { "" } }
                    val l = vm.leagueDocs[lid]
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.openLeague(lid); vm.go(Screen.LeagueView(lid)); vm.go(Screen.PlayerView(pid)) }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Person, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text(l?.name ?: "League", Modifier.weight(1f))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                    }
                }
            }
            item {
                SectionLabel("About")
                Text("Crease ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
                Text("Free and open source: github.com/ihossain9652/crease", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
