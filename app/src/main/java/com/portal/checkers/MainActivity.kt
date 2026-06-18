package com.portal.checkers

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

private val Bg = Color(0xFF15171C)
private val Panel = Color(0xFF1F232B)
private val PanelInset = Color(0xFF15181E)
private val LightSquare = Color(0xFFE8D8B0)
private val DarkSquare = Color(0xFF5A4632)
private val RedPiece = Color(0xFFD64545)
private val RedPieceEdge = Color(0xFF7A1F1F)
private val BlackPiece = Color(0xFF2B2B2B)
private val BlackPieceEdge = Color(0xFF000000)
private val Gold = Color(0xFFE9C46A)
private val SelectGlow = Color(0xFF54C7EC)
private val MoveDot = Color(0x9954C7EC)
private val CaptureDot = Color(0xCCE9C46A)
private val LastMoveTint = Color(0x4654C7EC)
private val GreyDisc = Color(0xFFBDBDBD)
private val Ink = Color(0xFF0A1014)

enum class Mode { VS_COMPUTER, TWO_PLAYER }
enum class Difficulty(val label: String, val depth: Int) { EASY("Easy", 2), MEDIUM("Medium", 5), HARD("Hard", 7) }

private val AI_PLAYER = Player.BLACK   // the computer plays Black (top of board)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { CheckersApp() }
    }
}

@Composable
fun CheckersApp() {
    val game = remember { GameState() }
    val sfx = remember { SoundFx() }
    DisposableEffect(Unit) { onDispose { sfx.release() } }
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf(Mode.VS_COMPUTER) }
    var difficulty by remember { mutableStateOf(Difficulty.MEDIUM) }
    var selected by remember { mutableStateOf<Pos?>(null) }
    var lastMove by remember { mutableStateOf<Pair<Pos, Pos>?>(null) }
    var thinking by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }

    val targets: Map<Pos, Move> = remember(tick, selected) {
        selected?.let { sel -> game.legalMovesFrom(sel).associateBy { it.to } } ?: emptyMap()
    }
    val forcedPieces: Set<Pos> = remember(tick) { game.forcedCapturePieces() }
    val captureMoves = remember(tick) { game.allLegalMoves(game.turn).count { it.captured != null } }

    fun playResult(res: MoveResult) {
        when {
            game.winner != null -> sfx.win()
            res.promoted -> sfx.king()
            res.captured -> sfx.capture()
            else -> sfx.move()
        }
    }

    fun humanCanMove(): Boolean =
        game.winner == null && !thinking && (mode == Mode.TWO_PLAYER || game.turn == Player.RED)

    fun runAi() {
        if (thinking) return
        if (mode != Mode.VS_COMPUTER || game.winner != null || game.turn != AI_PLAYER) return
        thinking = true
        scope.launch {
            delay(450)
            while (game.turn == AI_PLAYER && game.winner == null) {
                val mv = withContext(Dispatchers.Default) {
                    Ai.bestMove(game, AI_PLAYER, difficulty.depth)
                } ?: break
                val res = game.applyMove(mv)
                lastMove = mv.from to mv.to
                selected = null
                tick++
                playResult(res)
                if (game.turn == AI_PLAYER && game.winner == null) delay(420)
            }
            thinking = false
        }
    }

    fun newGame() {
        game.reset()
        selected = null
        lastMove = null
        thinking = false
        tick++
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF222832), Bg), radius = 1400f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 72.dp, bottom = 20.dp, start = 28.dp, end = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF2B2118))
                    .border(4.dp, Color(0xFF85683F), RoundedCornerShape(18.dp))
                    .padding(8.dp)
            ) {
                Column(Modifier.fillMaxSize()) {
                    for (r in 0 until 8) {
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            for (c in 0 until 8) {
                                val pos = Pos(r, c)
                                val isLast = lastMove?.let { it.first == pos || it.second == pos } ?: false
                                SquareCell(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    row = r, col = c,
                                    piece = game.board[r][c],
                                    isSelected = selected == pos,
                                    isForcedPiece = forcedPieces.contains(pos),
                                    isTarget = targets.containsKey(pos),
                                    isCaptureTarget = targets[pos]?.captured != null,
                                    isLastMove = isLast,
                                    enabled = humanCanMove(),
                                    onClick = {
                                        val move = targets[pos]
                                        when {
                                            move != null -> {
                                                val res = game.applyMove(move)
                                                lastMove = move.from to move.to
                                                selected = game.mustContinueFrom
                                                tick++
                                                playResult(res)
                                                if (res.turnPassed) runAi()
                                            }
                                            game.board[r][c]?.owner == game.turn &&
                                                game.mustContinueFrom == null -> selected = pos
                                            else -> selected = null
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            SidePanel(
                game = game,
                modifier = Modifier.fillMaxHeight().weight(1f),
                mode = mode,
                difficulty = difficulty,
                thinking = thinking,
                forcedCaptures = captureMoves,
                onModeChange = { mode = it; newGame(); runAi() },
                onDifficultyChange = { difficulty = it; if (mode == Mode.VS_COMPUTER) newGame() },
                onReset = { newGame() }
            )
        }

        if (game.winner != null) {
            WinOverlay(winner = game.winner!!, onPlayAgain = { newGame() })
        }
    }
}

@Composable
private fun SquareCell(
    modifier: Modifier,
    row: Int,
    col: Int,
    piece: Piece?,
    isSelected: Boolean,
    isForcedPiece: Boolean,
    isTarget: Boolean,
    isCaptureTarget: Boolean,
    isLastMove: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val dark = GameState.isDark(row, col)
    Box(
        modifier = modifier
            .background(if (dark) DarkSquare else LightSquare)
            .then(if (isLastMove) Modifier.background(LastMoveTint) else Modifier)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (piece != null) PieceView(piece, selected = isSelected, forced = isForcedPiece)
        if (isTarget) {
            Box(
                Modifier
                    .fillMaxSize(if (isCaptureTarget) 0.46f else 0.28f)
                    .clip(CircleShape)
                    .background(if (isCaptureTarget) CaptureDot else MoveDot)
                    .then(if (isCaptureTarget) Modifier.border(4.dp, Color.White, CircleShape) else Modifier)
            )
        }
    }
}

@Composable
private fun PieceView(piece: Piece, selected: Boolean, forced: Boolean) {
    val fill = if (piece.owner == Player.RED) RedPiece else BlackPiece
    val edge = if (piece.owner == Player.RED) RedPieceEdge else BlackPieceEdge
    Box(
        modifier = Modifier
            .fillMaxSize(0.78f)
            .clip(CircleShape)
            .background(edge)
            .padding(4.dp)
            .clip(CircleShape)
            .background(fill)
            .then(if (selected) Modifier.border(5.dp, SelectGlow, CircleShape) else Modifier)
            .then(if (forced) Modifier.border(5.dp, Gold, CircleShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (piece.kind == PieceKind.KING) {
            Text("K", color = Gold, fontSize = 28.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun SidePanel(
    game: GameState,
    modifier: Modifier,
    mode: Mode,
    difficulty: Difficulty,
    thinking: Boolean,
    forcedCaptures: Int,
    onModeChange: (Mode) -> Unit,
    onDifficultyChange: (Difficulty) -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Panel)
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("PORTAL CHECKERS", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Black)

        // Mode selector.
        Segmented(
            options = listOf("vs Computer" to Mode.VS_COMPUTER, "2 Player" to Mode.TWO_PLAYER),
            selected = mode, onSelect = onModeChange
        )
        if (mode == Mode.VS_COMPUTER) {
            Segmented(
                options = Difficulty.entries.map { it.label to it },
                selected = difficulty, onSelect = onDifficultyChange
            )
        }

        // Status banner.
        val status = when {
            game.winner == Player.RED -> "Red wins!"
            game.winner == Player.BLACK -> if (mode == Mode.VS_COMPUTER) "Computer wins!" else "Black wins!"
            thinking -> "Computer thinking..."
            game.mustContinueFrom != null -> "${sideName(game.turn, mode)}: keep jumping!"
            forcedCaptures > 0 -> "${sideName(game.turn, mode)} must capture"
            else -> "${sideName(game.turn, mode)} to move"
        }
        val statusColor = when (game.winner ?: game.turn) {
            Player.RED -> RedPiece
            Player.BLACK -> GreyDisc
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(PanelInset)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(statusColor))
            Text(status, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        }

        if (forcedCaptures > 0 && game.winner == null) {
            RuleBanner(
                title = "Forced capture",
                body = "$forcedCaptures jump option${if (forcedCaptures == 1) "" else "s"} available"
            )
        }

        CapturedTray("Red has captured", 12 - game.count(Player.BLACK), GreyDisc)
        CapturedTray(
            if (mode == Mode.VS_COMPUTER) "Computer has captured" else "Black has captured",
            12 - game.count(Player.RED), RedPiece
        )

        Spacer(Modifier.weight(1f))

        Button(
            onClick = onReset,
            colors = ButtonDefaults.buttonColors(containerColor = SelectGlow),
            modifier = Modifier.fillMaxWidth().height(72.dp)
        ) {
            Text("New Game", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }

        Text("Gold rings mark forced jumps. Gold landings capture.", color = Color(0xFFB9C2CF), fontSize = 18.sp)
    }
}

@Composable
private fun RuleBanner(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF3A2F18))
            .border(2.dp, Gold, RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Text(body, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun <T> Segmented(options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PanelInset)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        options.forEach { (label, value) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) SelectGlow else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (active) Ink else Color(0xFFC7CDD6),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun CapturedTray(label: String, count: Int, pieceColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label + ": " + count.coerceAtLeast(0), color = Color.White, fontSize = 19.sp,
            fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(12) { i ->
                Box(
                    Modifier.size(22.dp).clip(CircleShape)
                        .background(if (i < count) pieceColor else Color(0xFF2C313A))
                )
            }
        }
    }
}

@Composable
private fun WinOverlay(winner: Player, onPlayAgain: () -> Unit) {
    val color = if (winner == Player.RED) RedPiece else GreyDisc
    val transition = rememberInfiniteTransition(label = "win")
    val pulse by transition.animateFloat(
        initialValue = 0.92f, targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse"
    )
    val fall by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600), RepeatMode.Restart), label = "fall"
    )
    val confetti = remember {
        List(80) {
            ConfettiSpec(
                x = Random.nextFloat(),
                phase = Random.nextFloat(),
                speed = 0.6f + Random.nextFloat(),
                size = 8f + Random.nextFloat() * 16f,
                red = Random.nextBoolean()
            )
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color(0xCC0A0C10)).clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            confetti.forEach { c ->
                val t = (fall * c.speed + c.phase) % 1f
                val y = t * size.height
                val px = c.x * size.width
                drawCircle(
                    color = if (c.red) RedPiece else GreyDisc,
                    radius = c.size,
                    center = Offset(px, y)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(
                Modifier.size((120f * pulse).dp).clip(CircleShape).background(color),
                contentAlignment = Alignment.Center
            ) {
                Text("K", color = Color(0xFF0A0C10),
                    fontSize = (54f * pulse).sp, fontWeight = FontWeight.Black)
            }
            Text(
                if (winner == Player.RED) "RED WINS!" else "BLACK WINS!",
                color = Color.White, fontSize = (52f * pulse).sp, fontWeight = FontWeight.Black
            )
            Button(
                onClick = onPlayAgain,
                colors = ButtonDefaults.buttonColors(containerColor = SelectGlow),
                modifier = Modifier.height(72.dp).fillMaxWidth(0.4f)
            ) {
                Text("Play Again", color = Ink, fontSize = 26.sp,
                    fontWeight = FontWeight.Bold)
            }
        }
    }
}

private data class ConfettiSpec(
    val x: Float, val phase: Float, val speed: Float, val size: Float, val red: Boolean
)

private fun sideName(p: Player, mode: Mode): String = when {
    p == Player.RED -> "Red"
    mode == Mode.VS_COMPUTER -> "Computer"
    else -> "Black"
}
