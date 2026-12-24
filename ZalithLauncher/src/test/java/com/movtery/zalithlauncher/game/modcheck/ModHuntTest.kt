package com.movtery.zalithlauncher.game.modcheck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModHuntTest {
    private val mods = (1..60).map { "mod$it.jar" }

    /** Plays the part of the game */
    private fun solve(hunt: ModHunt, breaks: (Set<String>) -> Boolean): ModHunt {
        var state = hunt
        while (state.outcome == null) {
            state = state.next()
            if (state.outcome != null) break
            val on = checkNotNull(state.testing).toSet()
            on.forEach { mod -> assertTrue("$mod without what it needs", state.needs[mod].orEmpty().all { it in on }) }
            state = state.result(breaks(on))
            assertTrue("does not end", state.round < 40)
        }
        return state
    }

    @Test
    fun findsAnyMod() {
        for (bad in mods) {
            val end = solve(ModHunt("v", mods)) { bad in it }
            assertEquals(ModHunt.Outcome.FOUND, end.outcome)
            assertEquals(listOf(bad), end.suspects)
            assertTrue("${end.round} starts", end.round <= 8)
        }
        assertEquals(listOf("only.jar"), solve(ModHunt("v", listOf("only.jar"))) { "only.jar" in it }.suspects)
    }

    @Test
    fun knowsWhenItIsNotAMod() {
        val end = solve(ModHunt("v", mods)) { true }
        assertEquals(ModHunt.Outcome.NOT_A_MOD, end.outcome)
        assertEquals(1, end.round)
    }

    @Test
    fun twoThatDoNotGetAlong() {
        //one in each half, so no half breaks
        assertEquals(ModHunt.Outcome.COMBINATION, solve(ModHunt("v", mods)) { "mod1.jar" in it && "mod60.jar" in it }.outcome)
    }

    @Test
    fun keepsModsTogether() {
        val needs = mods.drop(1).associateWith { listOf("mod1.jar") }
        for (bad in listOf("mod2.jar", "mod33.jar", "mod60.jar")) {
            assertEquals(listOf(bad), solve(ModHunt("v", mods, needs = needs)) { bad in it }.suspects)
        }
        assertEquals("the library itself", listOf("mod1.jar"), solve(ModHunt("v", mods, needs = needs)) { "mod1.jar" in it }.suspects)
        val pair = listOf("a.jar", "b.jar")
        val both = solve(ModHunt("v", pair, needs = mapOf("a.jar" to listOf("b.jar"), "b.jar" to listOf("a.jar")))) { it.isNotEmpty() }
        assertEquals("cannot be told apart", pair, both.suspects)
    }

    @Test
    fun learnsWhatBelongsTogether() {
        //old mods do not say that they need a library, the game does
        var state = ModHunt("v", mods)
        val users = mods.drop(40)
        while (state.outcome == null) {
            state = state.next()
            if (state.outcome != null) break
            val on = checkNotNull(state.testing).toSet()
            val lacking = users.filter { it in on && "mod1.jar" !in on }
            state = if (lacking.isEmpty()) state.result("mod50.jar" in on) else checkNotNull(state.learned(lacking.associateWith { listOf("mod1.jar") }))
            assertTrue(state.round < 40)
        }
        assertEquals(listOf("mod50.jar"), state.suspects)
        assertEquals("nothing new", null, state.copy(outcome = null).learned(mapOf("mod50.jar" to listOf("mod1.jar"))))
    }
}
