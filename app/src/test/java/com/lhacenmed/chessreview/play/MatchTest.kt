package com.lhacenmed.chessreview.play

import com.lhacenmed.chessreview.engine.EngineNetwork
import java.nio.file.Files
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchTest {
    // The network is missing, so the engine waits for it and never answers: only the person's moves count here.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private var time = 0L
    private val match = Match("stockfish", EngineNetwork(Files.createTempDirectory("engine").toFile(), scope), scope) { time }
    @After fun close() = scope.cancel()

    @Test fun `against the engine a takeback goes back to the person's own move`() {
        match.start(Setup("You", "Stockfish", bot = 'b'))
        match.play("e2e4")
        assertFalse(match.state.value!!.yourMove) // the engine's turn
        match.play("d2d4") // not theirs to play
        assertEquals(2, match.state.value!!.line.size)
        match.undo()
        assertEquals(1, match.state.value!!.line.size)
        assertTrue(match.state.value!!.yourMove)
    }

    @Test fun `between two people each takeback is one move, and resigning ends it for the side to move`() {
        match.start(Setup("A", "B"))
        match.play("e2e4"); match.play("e7e5")
        match.undo()
        assertEquals("e2e4", match.state.value!!.last.move)
        match.resign()
        assertEquals('b', match.state.value!!.resigned)
        assertEquals('w', match.state.value!!.winner)
        match.play("e7e5")
        assertEquals(2, match.state.value!!.line.size) // over
    }

    @Test fun `a clock runs for the side to move, gains the increment, stands off screen and goes back with a takeback`() {
        match.start(Setup("A", "B", time = TimeControl(1, 2)))
        time += 5_000
        assertEquals(55_000L, match.state.value!!.left(white = true, time))
        match.play("e2e4")
        assertEquals(57_000L, match.state.value!!.left(white = true, time))
        match.setVisible(false)
        time += 30_000
        assertEquals(60_000L, match.state.value!!.left(white = false, time))
        match.setVisible(true)
        time += 10_000
        assertEquals(50_000L, match.state.value!!.left(white = false, time))
        match.undo()
        assertEquals(60_000L, match.state.value!!.left(white = true, time)) // as it was before the move
        assertNull(Setup("A", "B").time)
    }

    @Test fun `time controls read back from their ids`() {
        assertEquals(TimeControl(15, 10), TimeControl.of(TimeControl(15, 10).id))
        assertNull(TimeControl.of(""))
        assertEquals("15 + 10", TimeControl(15, 10).text)
        assertEquals("10 min", TimeControl(10, 0).text)
        assertEquals("14:55", clockText(895_000))
        assertEquals("0:09.8", clockText(9_800))
    }

    @Test fun `the weakest levels leave the best move now and then, the strongest never`() {
        val moves = listOf("e2e4", "d2d4", "g1f3")
        val random = Random(1)
        assertTrue((1..200).count { weaker(moves, 250, random) != "e2e4" } in 100..180)
        assertTrue((1..200).all { weaker(moves, 1320, random) == "e2e4" })
    }
}
