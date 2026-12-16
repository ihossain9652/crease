package com.crease.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private val vm: AppVm by viewModels()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    /** crease://f/CODE, or https://ihossain9652.github.io/crease/?c=CODE */
    private fun handleLink(intent: Intent?) {
        val u = intent?.data ?: return
        val code = u.getQueryParameter("c") ?: u.lastPathSegment
        if (code.isNullOrBlank() || code.length < 6) return
        vm.useCode(code) { err -> if (err != null) vm.message = err }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleLink(intent)
        setContent {
            CreaseTheme {
                var splash by rememberSaveable { mutableStateOf(savedInstanceState == null) }
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    BackHandler(enabled = vm.stack.size > 1) { vm.back() }
                    val depth = vm.stack.size
                    AnimatedContent(
                        targetState = vm.screen to depth,
                        transitionSpec = {
                            val forward = targetState.second >= initialState.second
                            (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                                (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
                        },
                        label = "nav",
                    ) { (s, _) ->
                        when (s) {
                            Screen.Home -> HomeScreen(vm)
                            Screen.Account -> AccountScreen(vm)
                            is Screen.LeagueView -> LeagueScreen(vm, s.id)
                            Screen.LeagueSettings -> LeagueSettingsScreen(vm)
                            Screen.Fixtures -> FixturesScreen(vm)
                            is Screen.NewMatch -> NewMatchScreen(vm, s.fixtureId)
                            is Screen.Score -> ScoringScreen(vm, s.id)
                            is Screen.Card -> ScorecardScreen(vm, s.id)
                            is Screen.TeamEdit -> TeamEditScreen(vm, s.id)
                            is Screen.PlayerView -> PlayerScreen(vm, s.id)
                        }
                    }
                    AnimatedVisibility(
                        visible = splash,
                        enter = fadeIn(snap()),
                        exit = fadeOut(tween(200)),
                    ) {
                        SplashScreen { splash = false }
                    }
                }
            }
        }
    }
}

object C {
    val Pitch = Color(0xFF0F5132)
    val PitchLight = Color(0xFF6BCB94)
    val Ball = Color(0xFFD62828)
    val Gold = Color(0xFFE9C46A)
    val Ivory = Color(0xFFF6F3EA)
    val Four = Color(0xFF1D4E89)
    val Six = Color(0xFF6A4C93)
}

private val Light = lightColorScheme(
    primary = C.Pitch, onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EBDD), onPrimaryContainer = Color(0xFF07301D),
    secondary = Color(0xFF8A6D1F), secondaryContainer = Color(0xFFF5E6BE), onSecondaryContainer = Color(0xFF3A2D05),
    tertiary = C.Ball, tertiaryContainer = Color(0xFFFFDAD6), onTertiaryContainer = Color(0xFF5C0A0A),
    background = C.Ivory, onBackground = Color(0xFF1B1D1A),
    surface = C.Ivory, onSurface = Color(0xFF1B1D1A),
    surfaceVariant = Color(0xFFE7E3D6), onSurfaceVariant = Color(0xFF55584F),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFCFAF4),
    surfaceContainer = Color(0xFFF1EDE2),
    surfaceContainerHigh = Color(0xFFEBE7DB),
    surfaceContainerHighest = Color(0xFFE4E0D3),
    outline = Color(0xFF8B8E84), outlineVariant = Color(0xFFD8D4C7),
    error = C.Ball,
)

private val Dark = darkColorScheme(
    primary = C.PitchLight, onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF1C4A33), onPrimaryContainer = Color(0xFFD6EBDD),
    secondary = C.Gold, secondaryContainer = Color(0xFF4A3D17), onSecondaryContainer = Color(0xFFF5E6BE),
    tertiary = Color(0xFFFF8A80), tertiaryContainer = Color(0xFF6B1515), onTertiaryContainer = Color(0xFFFFDAD6),
    background = Color(0xFF101512), onBackground = Color(0xFFE3E6E0),
    surface = Color(0xFF101512), onSurface = Color(0xFFE3E6E0),
    surfaceVariant = Color(0xFF2B322D), onSurfaceVariant = Color(0xFFB9C0B8),
    surfaceContainerLowest = Color(0xFF0B0F0D),
    surfaceContainerLow = Color(0xFF161C18),
    surfaceContainer = Color(0xFF1A211D),
    surfaceContainerHigh = Color(0xFF222A25),
    surfaceContainerHighest = Color(0xFF2B342E),
    outline = Color(0xFF8A938B), outlineVariant = Color(0xFF3A433D),
    error = Color(0xFFFF8A80),
)

@Composable
fun CreaseTheme(content: @Composable () -> Unit) {
    val base = Typography()
    val t = base.copy(
        displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = t, content = content)
}

val Num = TextStyle(fontFeatureSettings = "tnum")
