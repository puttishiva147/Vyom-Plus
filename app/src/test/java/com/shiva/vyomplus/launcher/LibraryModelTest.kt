package com.shiva.vyomplus.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryModelTest {
    private val apps = linkedMapOf("mail" to "chat", "sms" to "chat", "game" to "games")
    private val base = LibState().withCategories(listOf(LibGroup("chat", "Chat", "chat"), LibGroup("games", "Games", "games")))

    @Test fun foldersTakeAppsAndDeletingGivesThemBack() {
        val made = base.create("f1", "Mine", apps = listOf("mail", "game"))
        assertEquals(listOf("mail", "game"), made.members("f1", apps))
        assertEquals(listOf("sms"), made.members("chat", apps))
        assertEquals("f1", made.groups.first().id)
        val gone = made.delete("f1")
        assertNull(gone.group("f1"))
        assertEquals(listOf("mail", "sms"), gone.members("chat", apps))
    }

    @Test fun categoriesCannotBeDeleted() = assertEquals(base, base.delete("chat"))

    @Test fun removingFromLibraryIsReversible() {
        val hidden = base.remove("sms")
        assertEquals(listOf("mail"), hidden.members("chat", apps))
        assertEquals(listOf("mail", "sms"), hidden.restore("sms").members("chat", apps))
    }

    @Test fun appsAndGroupsKeepTheUsersOrder() {
        val arranged = base.arrange("chat", base.members("chat", apps), 1, 0).moveGroup("games", "chat")
        assertEquals(listOf("sms", "mail"), arranged.members("chat", apps))
        assertEquals(listOf("games", "chat"), arranged.groups.map { it.id })
    }

    @Test fun survivesSaveAndLoad() {
        val state = base.create("f 1", "Tab\there; & there", "work", -5, listOf("mail"))
            .remove("sms").arrange("games", listOf("game", "mail"), 0, 1)
        assertEquals(state, LibState.decode(state.encode()))
        assertTrue(LibState.decode("garbage\n%%%\nG\tx").groups.isEmpty())
    }
}
