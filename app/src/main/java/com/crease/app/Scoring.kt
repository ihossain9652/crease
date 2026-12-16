package com.crease.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crease.app.engine.Ev
import com.crease.app.engine.EvType
import com.crease.app.engine.Extra
import com.crease.app.engine.HowOut
import com.crease.app.engine.Innings
import com.crease.app.engine.MatchState
import com.crease.app.engine.Phase
import com.crease.app.engine.f1
import com.crease.app.engine.f2

/** A delivery waiting for extra input (shot direction / wicket details) before it's recorded. */
private data class Pending(val runs: Int = 0, val extra: Extra = Extra.NONE, val extraRuns: Int = 0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScoringScreen(vm: AppVm, id: String) {
    val m = vm.match(id)
    if (m == null) {
        if (vm.leagueLoaded) LaunchedEffect(Unit) { vm.back() } else Loading()
        return
    }
    val s = vm.state(m) ?: run { LaunchedEffect(Unit) { vm.back() }; return }
    val inn = s.current
    val mine = vm.canScore(m)
    var handover by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val ctx = LocalContext.current

    var extraSheet by remember { mutableStateOf<Extra?>(null) }
    var wicket by remember { mutableStateOf<Pending?>(null) }
    var shotFor by remember { mutableStateOf<Pending?>(null) }
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf("") }

    fun add(e: Ev) { vm.addEvent(id, e); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }

    fun ball(p: Pending, out: HowOut? = null, outBatter: String? = null, fielder: String? = null, ang: Float? = null, dist: Float? = null) {
        add(Ev(EvType.BALL, runs = p.runs, extra = p.extra, extraRuns = p.extraRuns, out = out, outBatter = outBatter, fielder = fielder, ang = ang, dist = dist))
    }

    fun scored(p: Pending) {
        if (s.rules.shotDirection && p.runs > 0) shotFor = p else ball(p)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Bar(s.setup.title, { vm.back() }, sub = "${s.setup.format} · ${rulesShort(s)}") {
                IconButton(onClick = { vm.go(Screen.Card(id)) }) { Icon(Icons.Outlined.Assessment, "Scorecard") }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                    DropdownMenu(menu, { menu = false }) {
                        val playing = mine && s.phase != Phase.OVER && inn != null && inn.closed == null
                        if (playing) {
                            DropdownMenuItem(text = { Text("Swap strike") }, onClick = { menu = false; add(Ev(EvType.SWAP_STRIKE)) })
                            DropdownMenuItem(text = { Text("Retire batter") }, onClick = { menu = false; dialog = "retire" })
                            DropdownMenuItem(text = { Text("Change bowler") }, onClick = { menu = false; dialog = "bowler" })
                            DropdownMenuItem(text = { Text("Penalty runs") }, onClick = { menu = false; dialog = "penalty" })
                            DropdownMenuItem(text = { Text("Revise overs / target") }, onClick = { menu = false; dialog = "revise" })
                            if (s.rules.overs == null) DropdownMenuItem(text = { Text("Declare") }, onClick = { menu = false; dialog = "declare" })
                            DropdownMenuItem(text = { Text("End innings") }, onClick = { menu = false; dialog = "endinn" })
                        }
                        if (mine && s.phase != Phase.OVER) DropdownMenuItem(text = { Text("End match") }, onClick = { menu = false; dialog = "endmatch" })
                        if (vm.cloud && mine && s.phase != Phase.OVER && vm.handoverTargets().isNotEmpty())
                            DropdownMenuItem(text = { Text("Hand over scoring") }, onClick = { menu = false; handover = true })
                        if (vm.cloud && !mine && vm.isAdmin && s.phase != Phase.OVER)
                            DropdownMenuItem(text = { Text("Take over scoring") }, onClick = { menu = false; vm.takeOver(m) })
                        m.meta.code?.let { code ->
                            DropdownMenuItem(text = { Text("Share live link") }, onClick = {
                                menu = false
                                shareText(ctx, "Follow ${s.setup.title} live on Crease: ${AppVm.LINK}$code\nOr enter code $code in the app.")
                            })
                        }
                        DropdownMenuItem(text = { Text("Share scorecard") }, onClick = { menu = false; shareScorecard(ctx, vm, s, pdf = false) })
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                if (!mine && s.phase != Phase.OVER) WatchingBanner(vm, m)
                ScoreHeader(vm, s)
                if (inn != null && inn.closed == null && s.phase != Phase.OVER) {
                    Spacer(Modifier.height(12.dp))
                    BattersCard(vm, s, inn)
                    Spacer(Modifier.height(10.dp))
                    BowlerCard(vm, s, inn)
                    Spacer(Modifier.height(10.dp))
                    ThisOver(s, inn)
                }
                if (s.phase == Phase.NEED_INNINGS) {
                    Spacer(Modifier.height(14.dp))
                    InningsBreak(vm, s, mine) { dialog = "start" }
                }
                if (s.phase == Phase.OVER) {
                    Spacer(Modifier.height(14.dp))
                    ResultCard(vm, s)
                }
                Spacer(Modifier.height(16.dp))
            }
            if (!mine) {
                // followers and other scorers just watch
            } else if (s.phase != Phase.OVER && inn != null && inn.closed == null) {
                ScoringPad(
                    enabled = s.phase == Phase.PLAY,
                    canUndo = m.events.isNotEmpty(),
                    onRuns = { r -> scored(Pending(runs = r)) },
                    onExtra = { extraSheet = it },
                    onWicket = { wicket = Pending() },
                    onUndo = { vm.undo(id) },
                )
            } else if (m.events.isNotEmpty() && s.phase != Phase.OVER) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(onClick = { vm.undo(id) }) { Icon(Icons.AutoMirrored.Filled.Undo, null); Spacer(Modifier.width(6.dp)); Text("Undo last") }
                }
            }
        }
    }

    // ---------------------------------------------------------- automatic prompts
    if (mine && inn != null && s.phase == Phase.NEED_BATTER) {
        var onStrike by remember(m.events.size) { mutableStateOf(s.newBatterOnStrike()) }
        val partner = inn.striker ?: inn.nonStriker
        PlayerPicker(
            vm, "Next batter", s.availableBatters(),
            extra = { pid -> inn.batters[pid]?.let { c -> if (c.retiredHurt) "Retired hurt on ${c.runs} (${c.balls})" else null } },
            header = {
                if (partner != null) {
                    SwitchRow("New batter on strike", onStrike, if (onStrike) "${vm.name(partner)} at the non-striker's end" else "${vm.name(partner)} keeps strike") { onStrike = it }
                    Spacer(Modifier.height(4.dp))
                }
            },
            secondary = "Undo last ball" to { vm.undo(id) },
        ) { pid -> add(Ev(EvType.NEW_BATTER, p1 = pid, flag = if (partner == null) true else onStrike)) }
    }
    if (mine && inn != null && (s.phase == Phase.NEED_BOWLER || dialog == "bowler")) {
        val opts = s.bowlerOptions(inn)
        val ok = opts.filter { it.second }.map { it.first }.toSet()
        val bpo = s.rules.ballsPerOver
        PlayerPicker(
            vm, if (dialog == "bowler") "Change bowler" else "Next over: bowler",
            opts.map { it.first }.sortedByDescending { pid -> inn.bowlers[pid]?.balls ?: -1 },
            disabled = opts.map { it.first }.filter { it !in ok || it == inn.bowler }.toSet(),
            disabledNote = "Can't bowl now",
            extra = { pid -> inn.bowlers[pid]?.let { b -> "${b.balls / bpo}.${b.balls % bpo}-${b.maidens}-${b.runs}-${b.wkts}" } },
            onDismiss = if (dialog == "bowler") ({ dialog = "" }) else null,
            secondary = if (dialog == "bowler") null else ("Undo last ball" to { vm.undo(id) }),
        ) { pid -> dialog = ""; add(Ev(EvType.NEW_BOWLER, p1 = pid)) }
    }
    if (handover) {
        val targets = vm.handoverTargets()
        PlayerPickerPeople(
            "Hand over scoring", targets.map { it.uid to it.name },
            note = "They'll get a request on their Crease home screen. You keep scoring until they accept.",
            onDismiss = { handover = false },
        ) { uid -> targets.firstOrNull { it.uid == uid }?.let { vm.handOver(m, it) }; handover = false }
    }
    if (dialog == "start") StartInningsDialog(vm, s, onDismiss = { dialog = "" }) { add(it); dialog = "" }

    extraSheet?.let { x ->
        ExtraDialog(s, x, onDismiss = { extraSheet = null }, onWicket = { p -> extraSheet = null; wicket = p }) { p ->
            extraSheet = null
            if (p.extra == Extra.NO_BALL && p.runs > 0 && s.rules.shotDirection) shotFor = p else ball(p)
        }
    }
    wicket?.let { p ->
        WicketDialog(vm, s, inn!!, p, onDismiss = { wicket = null }) { how, who, fielder, pend ->
            wicket = null
            ball(pend, how, who, fielder)
        }
    }
    shotFor?.let { p ->
        ShotDialog(vm.players[inn?.striker]?.batHand == "LHB", p.runs, onSkip = { shotFor = null; ball(p) }) { a, d ->
            shotFor = null; ball(p, ang = a, dist = d)
        }
    }
    when (dialog) {
        "retire" -> if (inn != null) {
            var out by remember { mutableStateOf(false) }
            PlayerPicker(
                vm, "Retire batter", listOfNotNull(inn.striker, inn.nonStriker),
                header = { SwitchRow("Retired out", out, if (out) "Counts as a wicket" else "Retired hurt: can come back later") { out = it } },
                onDismiss = { dialog = "" },
            ) { pid -> dialog = ""; add(Ev(EvType.RETIRE, p1 = pid, flag = out)) }
        }
        "penalty" -> NumberDialog("Penalty runs to ${s.setup.teams[inn!!.batting].name}", 5, 1..10, { dialog = "" }) { add(Ev(EvType.PENALTY, runs = it)) }
        "revise" -> ReviseDialog(s, inn!!, { dialog = "" }) { ov, t -> add(Ev(EvType.REVISE, team = ov, runs = t)) }
        "declare" -> ConfirmDialog("Declare?", "${s.setup.teams[inn!!.batting].name} close their innings on ${s.scoreText(inn)}.", "Declare", { dialog = "" }) { add(Ev(EvType.DECLARE)) }
        "endinn" -> ConfirmDialog("End innings?", "Close this innings now, e.g. if play was cut short.", "End innings", { dialog = "" }) { add(Ev(EvType.END_INNINGS)) }
        "endmatch" -> EndMatchDialog(s, { dialog = "" }) { w, t -> add(Ev(EvType.END_MATCH, team = w, note = t)) }
    }
}

@Composable
fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator() }
}

@Composable
private fun WatchingBanner(vm: AppVm, m: StoredMatch) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
        Spacer(Modifier.width(10.dp))
        Text(
            "Live" + (m.meta.scorerName?.let { " · scored by $it" } ?: ""), Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
        )
        if (vm.cloud && vm.isAdmin) TextButton(onClick = { vm.takeOver(m) }) { Text("Take over") }
    }
}

/** Simple list of people (uid to name) to pick one. */
@Composable
fun PlayerPickerPeople(title: String, people: List<Pair<String, String>>, note: String? = null, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (note != null) { Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Spacer(Modifier.height(8.dp)) }
                people.forEach { (uid, name) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(uid) }.padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Initials(name, 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(name)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

fun rulesShort(s: MatchState) = if (s.rules.overs == null) "${s.rules.inningsPerSide} inns" else "${s.rules.overs} ov"

// ---------------------------------------------------------------- header

@Composable
fun ScoreHeader(vm: AppVm, s: MatchState) {
    val inn = s.current
    val team = inn?.let { s.setup.teams[it.batting] } ?: s.setup.teams[s.nextBatting()]
    val base = Color(team.color)
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(base, lerpDark(base)))),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamBadge(team.short, 0x33FFFFFFL, 34.dp)
                Spacer(Modifier.width(10.dp))
                Text(team.name, color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (inn != null && s.rules.inningsPerSide > 1) {
                    Text(ordinal(inn.number + 1) + " inns", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                AnimatedContent(
                    targetState = inn?.let { s.scoreText(it) } ?: "0/0",
                    transitionSpec = { (slideInVertically { -it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut()) },
                    label = "score",
                ) { t -> Text(t, color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.Black, style = Num, letterSpacing = (-2).sp) }
                Spacer(Modifier.width(10.dp))
                if (inn != null) {
                    val lim = inn.oversLimit?.let { "/$it" } ?: ""
                    Text("(${s.oversText(inn.balls)}$lim)", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleLarge.merge(Num), modifier = Modifier.padding(bottom = 10.dp))
                }
            }
            if (inn != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    HeaderStat("CRR", s.runRate(inn).f2())
                    s.requiredRate(inn)?.let { HeaderStat("RRR", it.f2()) }
                    inn.target?.let { HeaderStat("Target", "$it") }
                    inn.partnership?.takeIf { inn.closed == null }?.let { HeaderStat("P'ship", "${it.runs} (${it.balls})") }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(s.status(), color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            AnimatedVisibility(inn != null && inn.freeHit && inn.closed == null) {
                Box(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(8.dp)).background(C.Gold).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("FREE HIT", color = Color(0xFF3A2D05), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private fun lerpDark(c: Color) = Color(c.red * 0.55f, c.green * 0.55f, c.blue * 0.55f, 1f)

fun ordinal(n: Int) = n.toString() + when { n % 100 in 11..13 -> "th"; n % 10 == 1 -> "st"; n % 10 == 2 -> "nd"; n % 10 == 3 -> "rd"; else -> "th" }

@Composable
private fun HeaderStat(k: String, v: String) {
    Column {
        Text(k, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
        Text(v, color = Color.White, style = MaterialTheme.typography.titleSmall.merge(Num), fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------- batters / bowler

@Composable
private fun TableHead(first: String, cols: List<String>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(first, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        cols.forEachIndexed { i, c ->
            Text(c, Modifier.width(if (i == cols.lastIndex) 50.dp else 34.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TableRow(name: String, mark: Boolean, cols: List<String>, bold: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(name, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (mark) {
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiary))
            }
        }
        cols.forEachIndexed { i, c ->
            Text(
                c, Modifier.width(if (i == cols.lastIndex) 50.dp else 34.dp), textAlign = TextAlign.End, style = Num,
                fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                color = if (i == cols.lastIndex) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun BattersCard(vm: AppVm, s: MatchState, inn: Innings) {
    CardBox {
        Column(Modifier.padding(vertical = 4.dp)) {
            TableHead("Batter", listOf("R", "B", "4s", "6s", "SR"))
            for (pid in listOfNotNull(inn.striker, inn.nonStriker)) {
                val c = inn.batters[pid] ?: continue
                TableRow(vm.name(pid), pid == inn.striker, listOf("${c.runs}", "${c.balls}", "${c.fours}", "${c.sixes}", c.sr.f1()))
            }
            if (inn.striker == null || (inn.nonStriker == null && !inn.alone)) {
                Text("Waiting for next batter…", Modifier.padding(horizontal = 14.dp, vertical = 7.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (inn.alone) Text("Last man batting", Modifier.padding(horizontal = 14.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
        }
    }
}

@Composable
private fun BowlerCard(vm: AppVm, s: MatchState, inn: Innings) {
    val id = inn.bowler ?: inn.lastOverBowler
    CardBox {
        Column(Modifier.padding(vertical = 4.dp)) {
            TableHead("Bowler", listOf("O", "M", "R", "W", "Econ"))
            if (id != null) {
                val b = inn.bowlers[id]
                val bpo = s.rules.ballsPerOver
                if (b != null) TableRow(
                    vm.name(id), inn.bowler == id,
                    listOf(s.oversText(b.balls), "${b.maidens}", "${b.runs}", "${b.wkts}", (if (b.balls == 0) null else b.runs * bpo.toDouble() / b.balls).f2()),
                )
            }
        }
    }
}

@Composable
fun BallChip(label: String, size: Int = 34) {
    val (bg, fg) = when {
        label.contains("W") -> C.Ball to Color.White
        label == "4" -> C.Four to Color.White
        label == "6" -> C.Six to Color.White
        label.any { it.isLetter() } -> C.Gold to Color(0xFF3A2D05)
        label == "•" -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    Box(Modifier.size(size.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Text(label, color = fg, fontWeight = FontWeight.Bold, fontSize = if (label.length > 2) 10.sp else 13.sp, maxLines = 1)
    }
}

@Composable
private fun ThisOver(s: MatchState, inn: Innings) {
    val o = inn.overs.lastOrNull()
    val showing = if (o == null || (o.legal >= s.rules.ballsPerOver && inn.bowler != null)) null else o
    CardBox {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (showing != null) "Over ${showing.index + 1}" else "New over", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                if (showing != null) Text("${showing.runs} run${if (showing.runs == 1) "" else "s"}", style = MaterialTheme.typography.labelLarge.merge(Num), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            val st = rememberLazyListState()
            val balls = showing?.balls ?: emptyList()
            LaunchedEffect(balls.size) { if (balls.isNotEmpty()) st.animateScrollToItem(balls.lastIndex) }
            LazyRow(state = st, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(balls.size) { i -> BallChip(balls[i]) }
                if (balls.size < s.rules.ballsPerOver) items(s.rules.ballsPerOver - (showing?.legal ?: 0)) {
                    Box(Modifier.size(34.dp).clip(CircleShape).border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
                }
            }
            val prev = inn.overs.dropLast(if (showing != null) 1 else 0).takeLast(3).reversed()
            if (prev.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                prev.forEach { p ->
                    Text(
                        "Ov ${p.index + 1}: ${p.balls.joinToString(" ")}  =  ${p.runs}",
                        style = MaterialTheme.typography.bodySmall.merge(Num), color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- pad

@Composable
private fun ScoringPad(enabled: Boolean, canUndo: Boolean, onRuns: (Int) -> Unit, onExtra: (Extra) -> Unit, onWicket: () -> Unit, onUndo: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Column(Modifier.navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in listOf(0, 1, 2, 3)) PadKey(if (r == 0) "•" else "$r", Modifier.weight(1f), enabled) { onRuns(r) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PadKey("4", Modifier.weight(1f), enabled, bg = C.Four, fg = Color.White) { onRuns(4) }
                PadKey("6", Modifier.weight(1f), enabled, bg = C.Six, fg = Color.White) { onRuns(6) }
                PadKey("5", Modifier.weight(1f), enabled, small = true) { onRuns(5) }
                PadKey("7", Modifier.weight(1f), enabled, small = true) { onRuns(7) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PadKey("WD", Modifier.weight(1f), enabled, bg = MaterialTheme.colorScheme.secondaryContainer, fg = MaterialTheme.colorScheme.onSecondaryContainer, small = true) { onExtra(Extra.WIDE) }
                PadKey("NB", Modifier.weight(1f), enabled, bg = MaterialTheme.colorScheme.secondaryContainer, fg = MaterialTheme.colorScheme.onSecondaryContainer, small = true) { onExtra(Extra.NO_BALL) }
                PadKey("BYE", Modifier.weight(1f), enabled, bg = MaterialTheme.colorScheme.secondaryContainer, fg = MaterialTheme.colorScheme.onSecondaryContainer, small = true) { onExtra(Extra.BYE) }
                PadKey("LB", Modifier.weight(1f), enabled, bg = MaterialTheme.colorScheme.secondaryContainer, fg = MaterialTheme.colorScheme.onSecondaryContainer, small = true) { onExtra(Extra.LEG_BYE) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PadKey("WICKET", Modifier.weight(3f), enabled, bg = C.Ball, fg = Color.White, small = true) { onWicket() }
                Box(
                    Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .clickable(enabled = canUndo) { onUndo() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (canUndo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

@Composable
private fun PadKey(
    label: String, modifier: Modifier, enabled: Boolean,
    bg: Color = MaterialTheme.colorScheme.surfaceContainerLowest, fg: Color = MaterialTheme.colorScheme.onSurface,
    small: Boolean = false, onClick: () -> Unit,
) {
    Box(
        modifier.height(54.dp).clip(RoundedCornerShape(16.dp)).background(if (enabled) bg else bg.copy(alpha = 0.4f)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = fg, fontWeight = FontWeight.Black, fontSize = if (small) 16.sp else 24.sp, letterSpacing = if (small) 1.sp else 0.sp)
    }
}

// ---------------------------------------------------------------- dialogs

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtraDialog(s: MatchState, x: Extra, onDismiss: () -> Unit, onWicket: (Pending) -> Unit, onDone: (Pending) -> Unit) {
    var offBat by remember { mutableStateOf(true) }
    val title = when (x) {
        Extra.WIDE -> "Wide"; Extra.NO_BALL -> "No ball"; Extra.BYE -> "Byes"; else -> "Leg byes"
    }
    val penalty = when (x) { Extra.WIDE -> s.rules.wideRuns; Extra.NO_BALL -> s.rules.noBallRuns; else -> 0 }
    val choices = when (x) {
        Extra.WIDE -> (0..5).toList()
        Extra.NO_BALL -> (0..7).toList()
        else -> (1..5).toList()
    }
    fun pend(r: Int) = when (x) {
        Extra.NO_BALL -> if (offBat) Pending(runs = r, extra = x) else Pending(extra = x, extraRuns = r)
        else -> Pending(extra = x, extraRuns = r)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (x == Extra.NO_BALL) {
                    Segmented(listOf(true, false), offBat, { if (it) "Runs off bat" else "Byes / leg byes" }) { offBat = it }
                    Spacer(Modifier.height(12.dp))
                }
                Text(
                    when (x) {
                        Extra.WIDE -> "Extra runs run (or 4 for a boundary). $penalty added for the wide."
                        Extra.NO_BALL -> "$penalty added for the no ball, plus:"
                        else -> "Runs taken"
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    choices.forEach { r ->
                        Box(
                            Modifier.size(52.dp).clip(CircleShape)
                                .background(if (r == 4 || r == 6) (if (r == 4) C.Four else C.Six) else MaterialTheme.colorScheme.secondaryContainer)
                                .clickable { onDone(pend(r)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (x == Extra.WIDE || x == Extra.NO_BALL) "+$r" else "$r",
                                fontWeight = FontWeight.Black, fontSize = 18.sp,
                                color = if (r == 4 || r == 6) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedButton(onClick = { onWicket(pend(0)) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (x == Extra.WIDE) "Wicket on this ball (stumped / run out)" else "Run out on this ball")
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WicketDialog(vm: AppVm, s: MatchState, inn: Innings, base: Pending, onDismiss: () -> Unit, onDone: (HowOut, String, String?, Pending) -> Unit) {
    val allowed = HowOut.entries.filter { it.allowedOn(base.extra, inn.freeHit) }
    var how by remember { mutableStateOf(allowed.first()) }
    var who by remember { mutableStateOf(inn.striker ?: inn.nonStriker ?: "") }
    var fielder by remember { mutableStateOf<String?>(null) }
    var ran by remember { mutableStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    val needsFielder = how == HowOut.CAUGHT || how == HowOut.RUN_OUT || how == HowOut.STUMPED
    val bowlingSquad = s.squad(inn.bowling)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (inn.freeHit && base.extra == Extra.NONE) "Wicket (free hit)" else "Wicket") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    allowed.forEach { h -> FilterChip(selected = how == h, onClick = { how = h; fielder = null }, label = { Text(h.label) }) }
                }
                if (how == HowOut.RUN_OUT || how == HowOut.OBSTRUCTING) {
                    SectionLabel("Who's out?")
                    Segmented(listOfNotNull(inn.striker, inn.nonStriker), who, { vm.short(it) }) { who = it }
                }
                if (how == HowOut.RUN_OUT) {
                    SectionLabel("Runs completed before the run out")
                    Segmented(listOf(0, 1, 2, 3), ran, { "$it" }) { ran = it }
                }
                if (needsFielder) {
                    SectionLabel(if (how == HowOut.STUMPED) "Keeper" else "Fielder")
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            .clickable { picking = true }.padding(14.dp),
                    ) {
                        Text(
                            fielder?.let { if (it == inn.bowler && how == HowOut.CAUGHT) "${vm.name(it)} (caught & bowled)" else vm.name(it) } ?: "Choose (optional)",
                            color = if (fielder == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                if (how.bowlerCredit && inn.bowler != null) {
                    Spacer(Modifier.height(10.dp))
                    Text("Wicket to ${vm.name(inn.bowler)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            Button(colors = ButtonDefaults.buttonColors(containerColor = C.Ball), onClick = {
                val out = if (how == HowOut.RUN_OUT || how == HowOut.OBSTRUCTING) who else (inn.striker ?: who)
                val p = if (how == HowOut.RUN_OUT && ran > 0) {
                    when (base.extra) {
                        Extra.NONE -> base.copy(runs = ran)
                        Extra.NO_BALL -> base.copy(runs = ran)
                        else -> base.copy(extraRuns = ran)
                    }
                } else base
                onDone(how, out, fielder, p)
            }) { Text("Out") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (picking) {
        PlayerPicker(
            vm, if (how == HowOut.STUMPED) "Keeper" else "Fielder", bowlingSquad,
            extra = { if (it == inn.bowler) "Bowler" else null },
            onDismiss = { picking = false },
        ) { fielder = it; picking = false }
    }
}

@Composable
private fun StartInningsDialog(vm: AppVm, s: MatchState, onDismiss: () -> Unit, onStart: (Ev) -> Unit) {
    val canFo = s.canFollowOn()
    var followOn by remember { mutableStateOf(false) }
    val batting = if (followOn) s.innings.last().batting else s.nextBatting()
    var striker by remember(batting) { mutableStateOf<String?>(null) }
    var non by remember(batting) { mutableStateOf<String?>(null) }
    var bowler by remember(batting) { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(0) }
    val one = s.squad(batting).size < 2

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${s.setup.teams[batting].name} to bat") },
        text = {
            Column {
                if (canFo) {
                    SwitchRow("Enforce follow-on", followOn, "${s.setup.teams[s.innings[0].batting].name} lead by ${s.innings[0].runs - s.innings[1].runs}") { followOn = it }
                    Spacer(Modifier.height(6.dp))
                }
                SlotRow("Striker", striker?.let(vm::name)) { picking = 1 }
                if (!one) SlotRow("Non-striker", non?.let(vm::name)) { picking = 2 }
                SlotRow("Opening bowler", bowler?.let(vm::name)) { picking = 3 }
            }
        },
        confirmButton = {
            Button(enabled = striker != null && (one || non != null) && bowler != null, onClick = {
                onStart(Ev(EvType.START_INNINGS, team = batting, p1 = striker, p2 = if (one) null else non, p3 = bowler, flag = followOn))
            }) { Text("Play") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    when (picking) {
        1, 2 -> PlayerPicker(
            vm, if (picking == 1) "Striker" else "Non-striker", s.squad(batting),
            disabled = setOfNotNull(if (picking == 1) non else striker), disabledNote = "Already picked",
            onDismiss = { picking = 0 },
        ) { if (picking == 1) striker = it else non = it; picking = 0 }
        3 -> PlayerPicker(vm, "Opening bowler", s.squad(1 - batting), onDismiss = { picking = 0 }) { bowler = it; picking = 0 }
    }
}

@Composable
private fun SlotRow(label: String, value: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))
        Text(value ?: "Choose", fontWeight = if (value != null) FontWeight.SemiBold else FontWeight.Normal, color = if (value != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun NumberDialog(title: String, start: Int, range: IntRange, onDismiss: () -> Unit, onDone: (Int) -> Unit) {
    var v by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = { Stepper("Runs", v, range) { v = it } },
        confirmButton = { TextButton(onClick = { onDone(v); onDismiss() }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ReviseDialog(s: MatchState, inn: Innings, onDismiss: () -> Unit, onDone: (Int, Int) -> Unit) {
    var overs by remember { mutableStateOf((inn.oversLimit ?: 20).toString()) }
    var target by remember { mutableStateOf(inn.target?.toString() ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Revise overs / target") },
        text = {
            Column {
                Text("For rain-shortened games. Leave blank to keep the current value.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(overs, { overs = it.filter(Char::isDigit) }, label = { Text("Overs this innings") }, singleLine = true)
                if (inn.target != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(target, { target = it.filter(Char::isDigit) }, label = { Text("Target") }, singleLine = true)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDone(overs.toIntOrNull() ?: 0, if (inn.target != null) target.toIntOrNull() ?: 0 else 0); onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EndMatchDialog(s: MatchState, onDismiss: () -> Unit, onDone: (Int, String) -> Unit) {
    val opts = buildList {
        add(-1 to (if (s.rules.overs == null) "Match drawn" else "No result"))
        add(-2 to "Abandoned")
        add(0 to "${s.setup.teams[0].name} won")
        add(1 to "${s.setup.teams[1].name} won")
    }
    var pick by remember { mutableStateOf(opts.first()) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("End match") },
        text = {
            Column {
                opts.forEach { o ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { pick = o }.padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(20.dp).clip(CircleShape).border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                .padding(4.dp).clip(CircleShape).background(if (pick == o) MaterialTheme.colorScheme.primary else Color.Transparent),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(o.second)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(maxOf(pick.first, -1), pick.second); onDismiss() }) { Text("End match") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------- breaks

@Composable
private fun InningsBreak(vm: AppVm, s: MatchState, mine: Boolean, onStart: () -> Unit) {
    CardBox {
        Column(Modifier.padding(18.dp)) {
            if (s.innings.isEmpty()) {
                Text("Ready to play", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(rulesSummary(s.rules), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            } else {
                val last = s.current!!
                Text("Innings break", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${s.setup.teams[last.batting].name} ${s.scoreText(last)} (${s.oversText(last.balls)} ov) · ${last.closed?.label ?: ""}",
                    style = MaterialTheme.typography.bodyLarge,
                )
                val next = s.nextBatting()
                val lastInnings = s.innings.size == s.totalInnings - 1
                if (lastInnings) {
                    val target = s.teamTotal(1 - next) - s.teamTotal(next) + 1
                    Text("${s.setup.teams[next].name} need ${maxOf(target, 1)} to win", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (mine) {
                Spacer(Modifier.height(14.dp))
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
                    Text(if (s.innings.isEmpty()) "Choose openers & bowler" else "Start next innings")
                }
            }
        }
    }
}

@Composable
private fun ResultCard(vm: AppVm, s: MatchState) {
    val ctx = LocalContext.current
    val winner = s.result?.winner ?: -1
    val color = if (winner >= 0) Color(s.setup.teams[winner].color) else MaterialTheme.colorScheme.primary
    CardBox {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedVisibility(true, enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy))) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.EmojiEvents, null, tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(s.result?.text ?: "", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            potm(s)?.let { (pid, why) ->
                Spacer(Modifier.height(10.dp))
                Text("Player of the match", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(vm.name(pid), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text(why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { vm.replace(Screen.Card(s.setup.id)) }) { Text("Full scorecard") }
                OutlinedButton(onClick = { shareScorecard(ctx, vm, s, pdf = false) }) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text("Share") }
            }
        }
    }
}

/** Impact points per player: runs (plus a strike-rate bonus), 22 per wicket, 10 per catch/stumping/run out, 8 for being on the winning side. */
fun impact(s: MatchState): Map<String, Double> {
    val pts = HashMap<String, Double>()
    for (inn in s.innings) {
        for (b in inn.batters.values) {
            pts[b.id] = (pts[b.id] ?: 0.0) + b.runs + (if (b.balls > 0 && b.runs >= 20) (b.sr - 100) / 10 else 0.0)
            val f = b.fielder
            if (f != null && (b.out == HowOut.CAUGHT || b.out == HowOut.STUMPED || b.out == HowOut.RUN_OUT)) pts[f] = (pts[f] ?: 0.0) + 10
        }
        for (w in inn.bowlers.values) {
            pts[w.id] = (pts[w.id] ?: 0.0) + w.wkts * 22 + w.maidens * 4 - (if (w.balls >= 6) (w.runs * 6.0 / w.balls - 7) * 2 else 0.0)
        }
    }
    val win = s.result?.winner ?: -1
    if (win >= 0) for (p in s.squad(win)) pts[p] = (pts[p] ?: 0.0) + 8
    return pts
}

fun potm(s: MatchState): Pair<String, String>? {
    val best = impact(s).maxByOrNull { it.value } ?: return null
    if (best.value <= 8) return null
    val why = mutableListOf<String>()
    for (inn in s.innings) {
        inn.batters[best.key]?.takeIf { it.runs > 0 }?.let { why += "${it.runs}${if (it.isOut) "" else "*"} (${it.balls})" }
        inn.bowlers[best.key]?.takeIf { it.wkts > 0 }?.let { why += "${it.wkts}/${it.runs}" }
    }
    return best.key to why.joinToString(" · ")
}
