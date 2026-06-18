package com.portal.checkers

/**
 * Minimax + alpha-beta checkers AI. Because a multi-jump keeps the same side to
 * move, [bestMove] returns a single board step; the caller re-invokes it until
 * the turn actually passes, which naturally walks a full jump chain.
 */
object Ai {

    private const val WIN = 1_000_000

    /** Best immediate step for the side to move, or null if it has no move. */
    fun bestMove(state: GameState, aiPlayer: Player, depth: Int): Move? {
        val moves = orderMoves(state.allLegalMoves(state.turn))
        if (moves.isEmpty()) return null
        if (moves.size == 1) return moves[0]

        val maximizing = state.turn == aiPlayer
        var best: Move? = null
        var bestVal = if (maximizing) Int.MIN_VALUE else Int.MAX_VALUE
        var alpha = Int.MIN_VALUE
        var beta = Int.MAX_VALUE
        for (m in moves) {
            val child = state.clone(); child.applyMove(m)
            val v = search(child, aiPlayer, depth - if (child.turn == state.turn) 0 else 1, alpha, beta)
            if (maximizing) {
                if (v > bestVal || best == null) { bestVal = v; best = m }
                alpha = maxOf(alpha, bestVal)
            } else {
                if (v < bestVal || best == null) { bestVal = v; best = m }
                beta = minOf(beta, bestVal)
            }
        }
        return best
    }

    private fun search(state: GameState, aiPlayer: Player, depth: Int, a0: Int, b0: Int): Int {
        state.winner?.let { return if (it == aiPlayer) WIN + depth else -WIN - depth }
        if (depth <= 0) return evaluate(state, aiPlayer)

        val moves = state.allLegalMoves(state.turn)
        if (moves.isEmpty()) {
            return if (state.turn == aiPlayer) -WIN - depth else WIN + depth
        }
        var alpha = a0
        var beta = b0
        return if (state.turn == aiPlayer) {
            var value = Int.MIN_VALUE
            for (m in orderMoves(moves)) {
                val c = state.clone(); c.applyMove(m)
                val nextDepth = depth - if (c.turn == state.turn) 0 else 1
                value = maxOf(value, search(c, aiPlayer, nextDepth, alpha, beta))
                alpha = maxOf(alpha, value)
                if (alpha >= beta) break
            }
            value
        } else {
            var value = Int.MAX_VALUE
            for (m in orderMoves(moves)) {
                val c = state.clone(); c.applyMove(m)
                val nextDepth = depth - if (c.turn == state.turn) 0 else 1
                value = minOf(value, search(c, aiPlayer, nextDepth, alpha, beta))
                beta = minOf(beta, value)
                if (beta <= alpha) break
            }
            value
        }
    }

    /** Tactical moves first improves alpha-beta pruning. */
    private fun orderMoves(moves: List<Move>): List<Move> =
        moves.sortedByDescending {
            var score = 0
            if (it.captured != null) score += 1000
            if (it.to.row == 0 || it.to.row == 7) score += 80
            if (it.to.col in 2..5) score += 8
            score
        }

    /** Board value from [aiPlayer]'s perspective (higher is better for the AI). */
    private fun evaluate(state: GameState, aiPlayer: Player): Int {
        var score = 0
        for (r in 0 until 8) for (c in 0 until 8) {
            val p = state.board[r][c] ?: continue
            var v = if (p.kind == PieceKind.KING) 175 else 100
            if (p.kind == PieceKind.MAN) {
                // Reward advancement toward the crowning row.
                v += if (p.owner == Player.RED) (7 - r) * 3 else r * 3
            }
            if (c in 2..5) v += 3                    // central files are stronger
            if (c == 0 || c == 7) v += 4             // side edge safety
            if (r == 0 || r == 7) v += 2
            score += if (p.owner == aiPlayer) v else -v
        }
        score += state.allLegalMoves(aiPlayer).size * 2
        score -= state.allLegalMoves(if (aiPlayer == Player.RED) Player.BLACK else Player.RED).size * 2
        if (state.hasForcedCapture(aiPlayer)) score += 35
        if (state.hasForcedCapture(if (aiPlayer == Player.RED) Player.BLACK else Player.RED)) score -= 45
        return score
    }
}
