package com.shiva.vyomplus.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceModelTest {
    private fun apps(n: Int, cols: Int = 4, rows: Int = 5) =
        (1..n).fold(Layout(cols, rows)) { l, i -> l.add(ItemType.APP, "app$i") }

    private fun assertNoOverlap(l: Layout) {
        l.items.forEach { a ->
            assertTrue("out of bounds $a", l.inBounds(a.x, a.y, a.w, a.h) && a.page in 0 until l.pages)
            l.items.filter { it.id > a.id && it.page == a.page }.forEach { b ->
                assertTrue("overlap $a $b", a.x + a.w <= b.x || b.x + b.w <= a.x || a.y + a.h <= b.y || b.y + b.h <= a.y)
            }
        }
    }

    @Test fun fullPageCreatesANewPage() {
        val l = apps(21)
        assertEquals(2, l.pages)
        assertEquals(1, l.items.last().page)
        assertNoOverlap(l)
    }

    @Test fun widgetThatDoesNotFitGoesToANewPage() {
        val l = apps(17).add(ItemType.WIDGET, "7", 4, 2)
        assertEquals(1, l.items.last().page)
        assertNoOverlap(l)
    }

    @Test fun movingOntoAnItemSwapsIt() {
        val l = apps(3).move(1, 0, 1, 0)!!
        assertEquals(1, l.item(1)!!.x)
        assertEquals(0, l.item(2)!!.x)
        assertNoOverlap(l)
    }

    @Test fun moveCanCreateAPage() {
        val l = apps(2).move(2, 1, 3, 4)!!
        assertEquals(2, l.pages)
        assertNull(apps(2).move(2, 2, 0, 0))
    }

    @Test fun moveIsRefusedWhenDisplacedItemsHaveNowhereToGo() {
        val full = apps(20).add(ItemType.WIDGET, "7", 4, 2)
        assertNull(full.move(full.items.last().id, 0, 0, 0))
    }

    @Test fun moveOutOfBoundsIsRefused() {
        assertNull(apps(1).move(1, 0, 4, 0))
    }

    @Test fun resizeNeedsFreeSpace() {
        val l = Layout(4, 5).add(ItemType.WIDGET, "7", 2, 2).add(ItemType.APP, "a")
        assertNull(l.resize(1, 0, 0, 3, 2))
        assertNotNull(l.resize(1, 0, 0, 2, 3))
    }

    @Test fun removingAPageKeepsItsItems() {
        val l = apps(25).removePage(1)
        assertEquals(25, l.items.size)
        assertEquals(25, l.items.map { it.id }.toSet().size)
        assertNoOverlap(l)
    }

    @Test fun reorderingPagesMovesItemsAndHome() {
        val l = apps(21).movePage(1, 0)
        assertEquals(0, l.item(21)!!.page)
        assertEquals(1, l.home)
    }

    @Test fun shrinkingTheGridKeepsEveryItem() {
        val l = apps(30).add(ItemType.WIDGET, "7", 4, 3).regrid(3, 4)
        assertEquals(31, l.items.size)
        assertNoOverlap(l)
    }

    @Test fun clearingMovesItemsOutFromUnderTheClock() {
        val cells = setOf(0 to 0, 1 to 0, 2 to 0, 3 to 0)
        val l = apps(20).clear(0, cells)
        assertEquals(20, l.items.size)
        assertNoOverlap(l)
        assertTrue(cells.none { (x, y) -> l.itemAt(0, x, y) != null })
        assertSame(l, l.clear(0, cells))
    }

    @Test fun encodeRoundTrips() {
        val l = apps(23).add(ItemType.WIDGET, "7", 2, 2).add(ItemType.FOLDER, "a;b").setHome(1)
        assertEquals(l.encode(), Layout.decode(l.encode())!!.encode())
    }

    @Test fun corruptDataIsRejectedOrDropped() {
        assertNull(Layout.decode("garbage"))
        val l = Layout.decode("V1;4;5;1;0\n1;APP;0;0;0;1;1;a\n2;APP;0;0;0;1;1;b\n3;APP;9;0;0;1;1;c\nx")!!
        assertEquals(listOf("a"), l.items.map { it.ref })
    }

    @Test fun insertingAtATakenCellPushesTheOccupantAside() {
        val l = apps(2).insert(ItemType.APP, "new", 0, 0, 0)!!
        assertEquals("new", l.itemAt(0, 0, 0)!!.ref)
        assertEquals(3, l.items.size)
        assertNoOverlap(l)
    }
}
