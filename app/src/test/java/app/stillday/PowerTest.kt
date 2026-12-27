package app.stillday

import org.junit.Assert.*
import org.junit.Test

class PowerTest {
    @Test fun noIdlePolling(){
        assertEquals(0L,monitorDelay(false,false,35000L,listOf(300L)))
        assertEquals(0L,monitorDelay(false,true,35000L,listOf()))
    }
    @Test fun ordinaryChecksAreSpaced(){
        assertEquals(10000L,monitorDelay(true,false,55000L,listOf(0L,-1L,45000L)))
    }
    @Test fun earliestDeadlineWins(){
        assertEquals(420L,monitorDelay(true,false,4900L,listOf(0L,1000L,420L)))
        assertEquals(2100L,monitorDelay(true,false,2100L,listOf(40000L)))
    }
    @Test fun countdownStaysLive(){
        assertEquals(1000L,monitorDelay(true,true,29000L,listOf(6500L)))
        assertEquals(550L,monitorDelay(true,true,29000L,listOf(550L)))
    }
    @Test fun avoidsTightLoops(){
        assertEquals(32L,monitorDelay(true,false,1L,listOf(1L)))
    }
    @Test fun budgetAndPassTiming(){
        var elapsed=0L
        var ticks=0
        val rule=Rule("x","Group",mapOf("a" to "A","b" to "B"),2,true)
        val now=java.time.LocalDateTime.of(2026,12,26,9,0)
        fun mode(pass:Long)=evaluate(rule,"a",now,false,pass,0,0){if(it=="a")elapsed else 0}
        while(mode(0)==Block.OPEN && ticks<20){
            elapsed+=monitorDelay(true,false,MIN-elapsed%MIN,listOf(2*MIN-elapsed))
            ticks++
        }
        assertEquals(120000L,elapsed)
        assertEquals(12,ticks)
        val expiry=elapsed+MIN
        while(mode(expiry-elapsed)==Block.OPEN && ticks<30){
            elapsed+=monitorDelay(true,false,MIN-elapsed%MIN,listOf(expiry-elapsed))
            ticks++
        }
        assertEquals(180000L,elapsed)
        assertEquals(Block.BUDGET,mode(0))
        assertEquals(18,ticks)
    }
    @Test fun powerSavingOverridesFast(){
        assertEquals(4,threadCount(2,false,0,8))
        assertEquals(2,threadCount(2,true,0,8))
        assertEquals(2,threadCount(2,false,2,8))
        assertEquals(1,threadCount(2,false,0,1))
        assertEquals(3,threadCount(0,false,0,8))
        assertEquals(2,threadCount(1,false,0,8))
    }
}
