package com.example.mamale.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mamale.AppModel
import com.example.mamale.R
import com.example.mamale.domain.*

enum class Destination(val title: String) {
    BOARD("记分"),
    PLAYERS("玩家"),
    HISTORY("历史"),
    RULES("玩法"),
    RULE_EDITOR("编辑规则"),
    FIRST_RULE("首套玩法"),
    SETUP("开始一场"),
    SUMMARY("已结算"),
    PAST_DETAILS("历史明细"),
    DETAILS("明细"),
    SETTLE("结算"),
    CORRECT("更正"),
    KONG("记杠"),
    WIN("胡牌"),
}

@Composable
fun Mamale(vm: AppModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val book = state.ledger
    val night =
        when (book?.theme) {
            1 -> false
            2 -> true
            else -> isSystemInDarkTheme()
        }
    val view = androidx.compose.ui.platform.LocalView.current
    SideEffect {
        val window = (view.context as android.app.Activity).window
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
    }
    MaterialTheme(colorScheme = if (night) dark else light) {
        Surface(Modifier.fillMaxSize(), color = colors.background) {
            Box(Modifier.fillMaxSize()) {
                if (book != null)
                    CompositionLocalProvider(LocalBook provides book) {
                        Workspace(book, vm::details, vm::save)
                    }
                if (state.busy) {
                    BackHandler {}
                    Box(
                        Modifier.fillMaxSize().clickable(enabled = false) {},
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                state.error?.let { msg ->
                    AlertDialog(
                        {},
                        title = { Text("未能完成操作") },
                        text = { Text(msg) },
                        confirmButton = {
                            Link(if (book == null) "重试" else "知道了") {
                                if (book == null) vm.load() else vm.dismiss()
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun Workspace(book: Ledger, loadDetails: suspend (Game) -> Game = { it }, save: Save) {
    var page by rememberSaveable { mutableStateOf(Destination.BOARD) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var gameId by rememberSaveable { mutableStateOf("") }
    var ruleId by rememberSaveable { mutableStateOf("") }
    var editRound by rememberSaveable { mutableIntStateOf(-1) }
    var editItem by rememberSaveable { mutableIntStateOf(-1) }
    val tabs =
        listOf(Destination.BOARD, Destination.PLAYERS, Destination.HISTORY, Destination.RULES)
    val glyphs =
        listOf(
            R.drawable.ic_mml_session,
            R.drawable.ic_mml_players,
            R.drawable.ic_mml_history,
            R.drawable.ic_mml_rules,
        )
    val root: Action = { page = tabs[tab] }
    val game = book.active
    val history = book.games.find { it.id == gameId && it.closed != null }
    val nav: (Destination) -> Unit = { page = it }
    fun showHistory(g: Game) {
        gameId = g.id
        page = Destination.SUMMARY
    }
    val goBack: Action = {
        when (page) {
            Destination.PAST_DETAILS -> page = Destination.SUMMARY
            Destination.CORRECT -> page = Destination.DETAILS
            else -> root()
        }
    }
    val showNavigation = page in tabs
    // The navigation surface draws behind the gesture bar and insets its own controls.
    val contentInsets =
        if (showNavigation)
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        else WindowInsets.safeDrawing
    Column {
        Box(Modifier.weight(1f).windowInsetsPadding(contentInsets)) {
            key(page) {
                when (page) {
                    Destination.BOARD -> Board(game, save, nav)
                    Destination.PLAYERS ->
                        Players(save) {
                            tab = 0
                            root()
                        }
                    Destination.HISTORY -> History(::showHistory)
                    Destination.RULES ->
                        Rules {
                            ruleId = it
                            page = Destination.RULE_EDITOR
                        }
                    Destination.RULE_EDITOR,
                    Destination.FIRST_RULE ->
                        RuleForm(
                            book.rules.find { it.id == ruleId && page != Destination.FIRST_RULE },
                            save,
                            goBack,
                        ) {
                            if (page == Destination.FIRST_RULE) page = Destination.SETUP else root()
                        }
                    Destination.SETUP -> CreateGame(save, goBack)
                    Destination.SUMMARY ->
                        if (history != null)
                            HistorySummary(history, loadDetails, goBack) { page = Destination.PAST_DETAILS }
                        else LaunchedEffect(Unit) { root() }
                    Destination.PAST_DETAILS ->
                        if (history != null) HistoryDetails(history, loadDetails, goBack)
                        else LaunchedEffect(Unit) { root() }
                    else ->
                        if (game == null) LaunchedEffect(Unit) { root() }
                        else {
                            when (page) {
                                Destination.DETAILS ->
                                    Details(
                                        game,
                                        goBack,
                                        edit = { i, j ->
                                            editRound = i
                                            editItem = j
                                            page = Destination.CORRECT
                                        },
                                        insert = { i ->
                                            editRound = i
                                            editItem = -1
                                            page = Destination.CORRECT
                                        },
                                    )
                                Destination.SETTLE ->
                                    Summary(game, goBack, { page = Destination.DETAILS }) { final ->
                                        save(book.update(game, final)) {
                                            gameId = ""
                                            tab = 0
                                            page = Destination.BOARD
                                        }
                                    }
                                Destination.CORRECT ->
                                    Record(game, page, save, goBack, editRound, editItem)
                                Destination.KONG,
                                Destination.WIN -> Record(game, page, save, goBack)
                                else -> error("invalid route")
                            }
                        }
                }
            }
        }
        if (showNavigation) {
            BackHandler(tab != 0 && page != Destination.PLAYERS) {
                tab = 0
                root()
            }
            NavigationBar(containerColor = colors.surface) {
                tabs.forEachIndexed { i, title ->
                    NavigationBarItem(
                        tab == i,
                        {
                            tab = i
                            root()
                        },
                        icon = { Glyph(glyphs[i]) },
                        label = { Text(title.title) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryDetails(game: Game, load: suspend (Game) -> Game, back: Action) {
    var result by remember(game.id) { mutableStateOf<Result<Game>?>(null) }
    LaunchedEffect(game.id) { result = runCatching { load(game) } }
    val full = result?.getOrNull()
    if (full != null) Details(full, back)
    else Page("逐局明细", back) { Note(if (result == null) "正在读取…" else "明细读取失败，请返回重试") }
}

// 已结算详情需要逐局明细来绘制本场积分变化，因此和逐局明细一样按需读取整场。
@Composable
private fun HistorySummary(game: Game, load: suspend (Game) -> Game, back: Action, details: Action) {
    var result by remember(game.id) { mutableStateOf<Result<Game>?>(null) }
    LaunchedEffect(game.id) { result = runCatching { load(game) } }
    val full = result?.getOrNull()
    if (full != null) Summary(full, back, details)
    else Page("已结算", back) { Note(if (result == null) "正在读取…" else "明细读取失败，请返回重试") }
}
