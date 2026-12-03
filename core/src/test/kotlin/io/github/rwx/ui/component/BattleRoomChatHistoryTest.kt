package io.github.rwx.ui.component

import io.github.rwx.ui.model.BattleRoomChatLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BattleRoomChatHistoryTest {
    @Test
    fun `copy preserves chronological order and original text when selecting backwards`() {
        val lines = listOf("unselected", "玩家：你好 👋", "系统消息\n第二行", "玩家：你好 👋", "unselected")
            .map { BattleRoomChatLine(it) }

        val expected = "玩家：你好 👋\n系统消息\n第二行\n玩家：你好 👋"
        assertEquals(expected, ChatMessageRange(1, 3).textFrom(lines))
        assertEquals(expected, ChatMessageRange(3, 1).textFrom(lines))
    }

    @Test
    fun `copy accepts a single message and ignores a range that no longer exists`() {
        val lines = listOf(BattleRoomChatLine("消息"))

        assertEquals("消息", ChatMessageRange(0, 0).textFrom(lines))
        assertNull(ChatMessageRange(0, 1).textFrom(lines))
    }
}
