package dev.glyphlife.monsterquest.model

import org.junit.Assert.*
import org.junit.Test

class LifePetRulesTest {
    private val t=1_000_000L
    private fun creature(id:String,kind:String="炎の狼")=
        WildMonster(id,kind,"火",55,12,bodyType="BEAST")

    @Test fun catchUpHasOneDayCapAndNoFutureTime() {
        val start=LifePetRules.start(t)
        assertEquals(start,LifePetRules.advance(start,t+20_000L))
        val day=LifePetRules.advance(start,t+86_400_000L)
        assertEquals(432,day.experience)
        assertEquals(12,day.expeditions)
        assertEquals(27,day.supplies)
        assertEquals(day.experience,
            LifePetRules.advance(start,t+10L*86_400_000L).experience)
        assertEquals(t+10L*86_400_000L,
            LifePetRules.advance(start,t+10L*86_400_000L).lastUpdatedMs)
        assertEquals(day,LifePetRules.advance(day,day.lastUpdatedMs-60_000))
    }

    @Test fun shortAndLongUpdatesGiveSameRewards() {
        val start=LifePetRules.start(t)
        val once=LifePetRules.advance(start,t+7_200_000L)
        var repeated=start
        repeat(12){i ->
            repeated=LifePetRules.advance(repeated,t+(i+1)*600_000L)
        }
        assertEquals(once.experience,repeated.experience)
        assertEquals(once.expeditions,repeated.expeditions)
        assertEquals(once.supplies,repeated.supplies)
        assertEquals(once.friendship,repeated.friendship)
        assertEquals(once.energy,repeated.energy)
        assertEquals(once.fullness,repeated.fullness)
    }

    @Test fun walkingBaselineAndRebootAreSafe() {
        val start=LifePetRules.start(t)
        val base=LifePetRules.stepCounter(start,1000)
        assertEquals(0L,base.steps)
        val walked=LifePetRules.stepCounter(base,1041)
        assertEquals(41L,walked.steps)
        assertEquals(2,walked.experience)
        val reboot=LifePetRules.stepCounter(walked,17)
        assertEquals(41L,reboot.steps)
        assertEquals(17L,reboot.lastStepCounter)
    }

    @Test fun careCooldownSleepAndJournalAreBounded() {
        val a=LifePetRules.start(t).copy(supplies=0)
        assertEquals(0,LifePetRules.feed(a).supplies)
        assertEquals(100,LifePetRules.pet(a.copy(friendship=99),t).friendship)
        val p=LifePetRules.pet(a,t)
        assertEquals(p.friendship,LifePetRules.pet(p,t+10).friendship)
        val play=LifePetRules.play(a,t)
        assertTrue(play.experience>0)
        assertEquals(play.experience,LifePetRules.play(play,t+500).experience)
        assertEquals(play.experience,
            LifePetRules.play(LifePetRules.toggleSleep(play),t+610_000).experience)
        var journal=LifePetRules.start(t)
        repeat(20){journal=LifePetRules.pet(journal,t+120_001L*(it+1))}
        assertEquals(12,journal.journal.size)
    }

    @Test fun eggRequiresDistinctParentsAndSupplies() {
        val a=creature("a")
        val b=creature("b","水の鳥")
        val start=LifePetRules.start(t)
        assertThrows(IllegalArgumentException::class.java) {
            LifePetRules.layEgg(start,a,b,t)
        }
        val provided=start.copy(supplies=8)
        assertThrows(IllegalArgumentException::class.java) {
            LifePetRules.layEgg(provided,a,a,t)
        }
        val egg=LifePetRules.layEgg(provided,a,b,t)
        assertEquals(2,egg.supplies)
        assertFalse(LifePetRules.eggReady(egg,t))
        assertTrue(LifePetRules.eggReady(egg,t+10_800_000L))
        assertTrue(LifePetRules.eggReady(egg.copy(steps=800),t))
        val born=LifePetRules.hatchling(egg,a,b)
        assertEquals(1,born.stage)
        assertEquals(born.id,LifePetRules.hatchling(egg,a,b).id)
        assertTrue(born.lineage.isNotEmpty())
        val done=LifePetRules.finishHatch(egg,born)
        assertFalse(done.hasEgg)
        assertEquals(1,done.bornCount)
        assertEquals(born.id,done.selectedMonsterId)
    }

    @Test fun missingParentsMayReleaseBlockedEgg() {
        val egg=LifePetRules.layEgg(
            LifePetRules.start(t).copy(supplies=7),
            creature("a"),creature("b"),t)
        val restored=LifePetRules.cancelMissingParents(egg)
        assertFalse(restored.hasEgg)
        assertEquals(4,restored.supplies)
    }

    @Test fun individualPetsKeepTheirOwnCareAndLevels() {
        val legacy=LifePetRules.start(t).copy(experience=450,friendship=83,
            fullness=62,energy=40,supplies=10)
        val first=LifePetRules.choose(legacy,"first")
        assertEquals(450,first.experience)
        val second=LifePetRules.choose(first,"second")
        assertEquals(0,second.experience)
        assertEquals(30,second.friendship)
        val cared=LifePetRules.feed(second)
        assertEquals(9,cared.supplies)
        val returnFirst=LifePetRules.choose(cared,"first")
        assertEquals(450,returnFirst.experience)
        assertEquals(83,returnFirst.friendship)
        assertEquals(62,returnFirst.fullness)
        val returnSecond=LifePetRules.choose(returnFirst,"second")
        assertEquals(100,returnSecond.fullness)
        assertEquals(9,returnSecond.supplies)
    }

    @Test fun newbornStartsFreshWithoutResettingParentProgress() {
        val start=LifePetRules.choose(
            LifePetRules.start(t).copy(supplies=10,experience=350),"a")
        val second=LifePetRules.choose(start,"b")
        val egg=LifePetRules.layEgg(second,creature("a"),creature("b"),t)
        val newborn=LifePetRules.hatchling(egg,creature("a"),creature("b"))
        val completed=LifePetRules.finishHatch(egg,newborn)
        assertEquals(0,completed.experience)
        assertEquals(newborn.id,completed.selectedMonsterId)
        assertEquals(350,LifePetRules.choose(completed,"a").experience)
    }

    @Test fun manualOutingsGiveEarlyProgressWithoutSpamming() {
        val initial=LifePetRules.start(t)
        val trip=LifePetRules.shortTrip(initial,t)
        assertEquals(20,trip.experience)
        assertEquals(4,trip.supplies)
        assertEquals(1,trip.expeditions)
        assertEquals(60,trip.energy)
        val spam=LifePetRules.shortTrip(trip,t+20L)
        assertEquals(4,spam.supplies)
        val rested=LifePetRules.shortTrip(trip,t+300_001L)
        assertEquals(5,rested.supplies)
        val hungry=LifePetRules.shortTrip(
            initial.copy(fullness=0),t)
        assertEquals(0,hungry.experience)
        val asleep=LifePetRules.shortTrip(
            initial.copy(sleeping=true),t)
        assertEquals(0,asleep.experience)
    }

    @Test fun threeOutingsUnlockAVisitorWithoutCombat() {
        var state=LifePetRules.choose(LifePetRules.start(t),"first")
        assertFalse(LifePetRules.meetingAvailable(state))
        repeat(3) { n ->
            state=LifePetRules.shortTrip(state,t+n*300_001L)
        }
        assertEquals(3,state.expeditions)
        assertEquals(6,state.supplies)
        assertTrue(LifePetRules.meetingAvailable(state))
        assertEquals(1,LifePetRules.nextMeeting(state))
        val visitor=creature("visitor","白い獣")
        val welcomed=LifePetRules.befriend(state,visitor)
        assertEquals(3,welcomed.supplies)
        assertEquals(1,welcomed.befriended)
        assertEquals(visitor.id,welcomed.selectedMonsterId)
        assertFalse(LifePetRules.meetingAvailable(welcomed))
        assertThrows(IllegalArgumentException::class.java) {
            LifePetRules.befriend(welcomed,visitor)
        }
    }
}
