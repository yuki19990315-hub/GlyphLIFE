package dev.glyphlife.monsterquest.model

import org.junit.Assert.*
import org.junit.Test

class LifePetRulesTest {
    @Test fun offlineProgressAccumulatesAndCaps() {
        val t=1_000_000L
        val a=LifePetRules.start(t)
        assertEquals(a,LifePetRules.advance(a,t+20_000))
        val b=LifePetRules.advance(a,t+7_200_000L)
        assertTrue(b.experience>0)
        assertTrue(b.expeditions>0)
        val c=LifePetRules.advance(a,t+10L*86_400_000)
        assertEquals(t+10L*86_400_000,c.lastUpdatedMs)
        assertEquals(288,c.experience)
    }
    @Test fun frequentTicksMatchOfflineCatchup() {
        val t=1_000_000L
        val initial=LifePetRules.start(t)
        val once=LifePetRules.advance(initial,t+7_200_000L)
        var repeated=initial
        repeat(12){index ->
            repeated=LifePetRules.advance(repeated,t+(index+1)*600_000L)
        }
        assertEquals(once.expeditions,repeated.expeditions)
        assertEquals(once.supplies,repeated.supplies)
        assertEquals(once.experience,repeated.experience)
        assertEquals(once.fullness,repeated.fullness)
    }
    @Test fun stepsNeverGuessHistoricalSteps() {
        val a=LifePetRules.start(1_000)
        val b=LifePetRules.stepCounter(a,1_000)
        assertEquals(0L,b.steps)
        val c=LifePetRules.stepCounter(b,1_041)
        assertEquals(41L,c.steps)
        assertEquals(2,c.experience)
        val d=LifePetRules.stepCounter(c,17)
        assertEquals(41L,d.steps)
    }
    @Test fun careRespectsBoundaries() {
        val a=LifePetRules.start(1_000).copy(supplies=0)
        assertEquals(0,LifePetRules.feed(a).supplies)
        assertEquals(100,LifePetRules.pet(a.copy(friendship=99)).friendship)
    }
}
