package app.stillday

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class RulesTest {
    private val monday=LocalDateTime.of(2026,12,21,15,0)
    private val r=Rule("1","Social",mapOf("a" to "A","b" to "B"),2,false,1320,420,setOf(1))
    private fun state(at:LocalDateTime=monday,focus:Boolean=false,pass:Long=0,hold:Long=0,rescue:Long=0,used:Long=2*MIN,pkg:String="a")=
        evaluate(r,pkg,at,focus,pass,hold,rescue){used}
    @Test fun cutoffWhileOpen(){
        assertEquals(Block.OPEN,state(used=2*MIN-1))
        assertEquals(Block.BUDGET,state())
    }
    @Test fun reblocksOnExpiry(){
        assertEquals(Block.OPEN,state(pass=MIN))
        assertEquals(Block.OPEN,state(pass=1))
        assertEquals(Block.BUDGET,state(pass=0))
    }
    @Test fun focusWins(){assertEquals(Block.FOCUS,state(focus=true,pass=MIN,used=0))}
    @Test fun holdWins(){assertEquals(Block.HOLD,state(pass=MIN,hold=1))}
    @Test fun unrelatedAppAlwaysOpen(){assertEquals(Block.OPEN,state(pkg="other",focus=true))}
    @Test fun emergencyWins(){assertEquals(Block.OPEN,state(focus=true,rescue=1,hold=1))}
    @Test fun overnight(){
        assertFalse(r.scheduled(monday.withHour(6)))
        assertTrue(r.scheduled(monday.withHour(22)))
        assertTrue(r.scheduled(monday.plusDays(1).withHour(6)))
        assertFalse(r.scheduled(monday.plusDays(1).withHour(7)))
        assertEquals(Block.OPEN,state(monday.plusDays(1)))
        assertEquals(Block.HOURS,state(monday.withHour(23),pass=MIN))
    }
    @Test fun daytime(){
        val q=r.copy(from=600,until=840)
        assertTrue(q.scheduled(monday.withHour(10)))
        assertFalse(q.scheduled(monday.withHour(14)))
    }
    @Test fun pooled(){
        assertFalse(r.reached("a",monday){MIN})
        assertTrue(r.copy(pooled=true).reached("a",monday){MIN})
    }
    @Test fun allowance(){
        assertEquals(30,capacity(1,0))
        assertEquals(1,capacity(5,0))
        assertEquals(1,capacity(5,1))
        assertEquals(0,capacity(5,2))
        assertEquals(0,capacity(5,6))
    }
    @Test fun sessions(){
        assertEquals(Phase(false,25*MIN,1),phase(25,5,2,0))
        assertEquals(Phase(true,5*MIN,1),phase(25,5,2,25*MIN))
        assertEquals(Phase(false,25*MIN,2),phase(25,5,2,30*MIN))
        assertNull(phase(25,5,2,55*MIN))
        assertNull(phase(1,0,1,MIN))
    }
    @Test fun monotonic(){
        assertEquals(500L,remaining(44000,1500,4,4,90000,1000))
        assertEquals(0L,remaining(44000,1500,4,5,90000,1000))
    }
    @Test fun roundedTimer(){assertEquals("01:00",clock(59999));assertEquals("00:00",clock(0))}
}
