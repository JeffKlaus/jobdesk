package dev.career.desk

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class OrbitTest {
    @Test fun shortestTurnsWrapThroughTheEnds(){
        assertEquals(-1f,orbitDestination(0f,4),.0001f)
        assertEquals(4f,orbitDestination(3f,1),.0001f)
        assertEquals(4.5f,orbitDestination(4f,0),.0001f)
        for(step in -160..160)for(n in 0..4){
            val t=step*.05f
            assertTrue(abs(orbitDestination(t,n)-t)<=2.001f)
        }
    }
    @Test fun fourCitiesInOverviewAndThreeWhenFocused(){
        val all=orbitViews(.5f,1f)
        assertEquals(4,all.count{it.alpha>.1f})
        for(i in 0..3){
            val group=orbitViews(i.toFloat(),0f).filter{it.alpha>.01f}
            assertEquals(3,group.size)
            assertEquals(i,group.last().id)
            for(x in group){
                val p=Offset(x.x*410f,(x.y-.08f)*410f)
                assertEquals(x.id,orbitHit(i.toFloat(),0f,p,410f))
            }
        }
        assertEquals(-1,orbitHit(0f,0f,Offset(3f,3f),410f))
    }
    @Test fun frameBoundsAndOcclusion(){
        for(step in 0..320) for(mix in listOf(0f,.5f,1f)){
            val stack=orbitViews(step/80f,mix)
            assertEquals(4,stack.map{it.id}.toSet().size)
            assertTrue(stack.zipWithNext().all{(a,b)->a.depth<=b.depth})
            for(view in stack){
                assertTrue(abs(view.yaw)<=4.001f)
                assertTrue(view.alpha in 0f..1f)
                assertTrue(view.w in .2f.. .8f)
                if(view.alpha>.15f)assertTrue(abs(view.x-.5f)+view.w*.45f<.509f)
            }
        }
    }
}
