package com.portal.checkers

/** Which side a piece belongs to. RED starts at the bottom and moves up. */
enum class Player { RED, BLACK }

enum class PieceKind { MAN, KING }

data class Piece(val owner: Player, val kind: PieceKind)

data class Pos(val row: Int, val col: Int)

/** A single legal move. [captured] is non-null for a jump. */
data class Move(val from: Pos, val to: Pos, val captured: Pos? = null)

/** Result of applying a move, used to drive sound + animation. */
data class MoveResult(val captured: Boolean, val promoted: Boolean, val turnPassed: Boolean)

/**
 * American (English draughts) rules on an 8x8 board.
 *
 * Captures are MANDATORY: if any jump is available for the side to move, only
 * jumps are legal. Once a jump is started the same piece must keep jumping while
 * more jumps exist, unless it was just crowned (promotion ends the turn).
 */
class GameState {
    val board: Array<Array<Piece?>> = Array(8) { arrayOfNulls<Piece>(8) }

    var turn: Player = Player.RED
        private set
    var winner: Player? = null
        private set

    /** When a multi-jump is in progress, only this piece may move. */
    var mustContinueFrom: Pos? = null
        private set

    init { reset() }

    fun reset() {
        for (r in 0 until 8) for (c in 0 until 8) board[r][c] = null
        for (r in 0 until 3) for (c in 0 until 8)
            if (isDark(r, c)) board[r][c] = Piece(Player.BLACK, PieceKind.MAN)
        for (r in 5 until 8) for (c in 0 until 8)
            if (isDark(r, c)) board[r][c] = Piece(Player.RED, PieceKind.MAN)
        turn = Player.RED
        winner = null
        mustContinueFrom = null
    }

    fun clone(): GameState {
        val g = GameState()
        for (r in 0 until 8) for (c in 0 until 8) g.board[r][c] = board[r][c]
        g.turn = turn
        g.winner = winner
        g.mustContinueFrom = mustContinueFrom
        return g
    }

    fun pieceAt(pos: Pos): Piece? = board[pos.row][pos.col]

    /** Legal moves for the piece at [pos], honouring multi-jump + mandatory capture. */
    fun legalMovesFrom(pos: Pos): List<Move> {
        val piece = board[pos.row][pos.col] ?: return emptyList()
        if (piece.owner != turn || winner != null) return emptyList()
        val cont = mustContinueFrom
        if (cont != null) return if (cont == pos) jumpsFrom(pos) else emptyList()
        val jumps = jumpsFrom(pos)
        if (playerHasJump(turn)) return jumps          // captures are forced
        return jumps + simpleMovesFrom(pos)
    }

    /** All legal moves available to [player] right now (mandatory-capture aware). */
    fun allLegalMoves(player: Player): List<Move> {
        val cont = mustContinueFrom
        if (cont != null) {
            return if (board[cont.row][cont.col]?.owner == player) jumpsFrom(cont) else emptyList()
        }
        val jumps = ArrayList<Move>()
        val simple = ArrayList<Move>()
        for (r in 0 until 8) for (c in 0 until 8) {
            val p = board[r][c] ?: continue
            if (p.owner != player) continue
            val pos = Pos(r, c)
            jumps += jumpsFrom(pos)
            simple += simpleMovesFrom(pos)
        }
        return if (jumps.isNotEmpty()) jumps else simple
    }

    fun forcedCapturePieces(player: Player = turn): Set<Pos> {
        if (winner != null) return emptySet()
        mustContinueFrom?.let { pos ->
            return if (board[pos.row][pos.col]?.owner == player && jumpsFrom(pos).isNotEmpty()) {
                setOf(pos)
            } else {
                emptySet()
            }
        }
        val out = LinkedHashSet<Pos>()
        for (r in 0 until 8) for (c in 0 until 8) {
            val p = board[r][c] ?: continue
            if (p.owner == player && jumpsFrom(Pos(r, c)).isNotEmpty()) out += Pos(r, c)
        }
        return out
    }

    fun hasForcedCapture(player: Player = turn): Boolean = forcedCapturePieces(player).isNotEmpty()

    fun applyMove(move: Move): MoveResult {
        val piece = board[move.from.row][move.from.col] ?: return MoveResult(false, false, false)
        board[move.from.row][move.from.col] = null

        var moved = piece
        var promoted = false
        if (piece.kind == PieceKind.MAN) {
            if (piece.owner == Player.RED && move.to.row == 0) { moved = piece.copy(kind = PieceKind.KING); promoted = true }
            if (piece.owner == Player.BLACK && move.to.row == 7) { moved = piece.copy(kind = PieceKind.KING); promoted = true }
        }
        board[move.to.row][move.to.col] = moved
        move.captured?.let { board[it.row][it.col] = null }

        val captured = move.captured != null
        val turnPassed: Boolean
        if (captured && !promoted && jumpsFrom(move.to).isNotEmpty()) {
            mustContinueFrom = move.to
            turnPassed = false
        } else {
            mustContinueFrom = null
            turn = if (turn == Player.RED) Player.BLACK else Player.RED
            turnPassed = true
        }
        checkWinner()
        return MoveResult(captured, promoted, turnPassed)
    }

    private fun playerHasJump(player: Player): Boolean {
        for (r in 0 until 8) for (c in 0 until 8) {
            val p = board[r][c] ?: continue
            if (p.owner == player && jumpsFrom(Pos(r, c)).isNotEmpty()) return true
        }
        return false
    }

    private fun simpleMovesFrom(pos: Pos): List<Move> {
        val piece = board[pos.row][pos.col] ?: return emptyList()
        val out = ArrayList<Move>()
        for (dr in forwardDirs(piece)) for (dc in intArrayOf(-1, 1)) {
            val nr = pos.row + dr; val nc = pos.col + dc
            if (inBounds(nr, nc) && board[nr][nc] == null) out += Move(pos, Pos(nr, nc))
        }
        return out
    }

    private fun jumpsFrom(pos: Pos): List<Move> {
        val piece = board[pos.row][pos.col] ?: return emptyList()
        val out = ArrayList<Move>()
        for (dr in forwardDirs(piece)) for (dc in intArrayOf(-1, 1)) {
            val mr = pos.row + dr; val mc = pos.col + dc      // square jumped over
            val lr = pos.row + 2 * dr; val lc = pos.col + 2 * dc  // landing square
            if (!inBounds(lr, lc) || board[lr][lc] != null) continue
            val mid = if (inBounds(mr, mc)) board[mr][mc] else null
            if (mid != null && mid.owner != piece.owner) out += Move(pos, Pos(lr, lc), Pos(mr, mc))
        }
        return out
    }

    /** Row deltas a piece may travel: men forward only, kings both ways. */
    private fun forwardDirs(piece: Piece): IntArray = when {
        piece.kind == PieceKind.KING -> intArrayOf(-1, 1)
        piece.owner == Player.RED -> intArrayOf(-1)   // RED moves up the board
        else -> intArrayOf(1)                          // BLACK moves down
    }

    private fun checkWinner() {
        if (!hasAnyPiece(Player.RED)) { winner = Player.BLACK; return }
        if (!hasAnyPiece(Player.BLACK)) { winner = Player.RED; return }
        if (allLegalMoves(turn).isEmpty()) winner = if (turn == Player.RED) Player.BLACK else Player.RED
    }

    private fun hasAnyPiece(player: Player): Boolean {
        for (r in 0 until 8) for (c in 0 until 8) if (board[r][c]?.owner == player) return true
        return false
    }

    fun count(player: Player): Int {
        var n = 0
        for (r in 0 until 8) for (c in 0 until 8) if (board[r][c]?.owner == player) n++
        return n
    }

    companion object {
        fun isDark(r: Int, c: Int) = (r + c) % 2 == 1
        fun inBounds(r: Int, c: Int) = r in 0..7 && c in 0..7
    }
}
