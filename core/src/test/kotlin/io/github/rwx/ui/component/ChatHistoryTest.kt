package io.github.rwx.ui.component

import com.corrodinggames.rts.gameFramework.GameEngine
import com.corrodinggames.rts.gameFramework.network.ChatLog
import de.fabmax.kool.input.KeyEvent
import de.fabmax.kool.input.KeyboardInput
import de.fabmax.kool.input.LocalKeyCode
import de.fabmax.kool.modules.ui2.Focusable
import de.fabmax.kool.modules.ui2.PointerEvent
import de.fabmax.kool.modules.ui2.TextFieldScope
import de.fabmax.kool.modules.ui2.TextNode
import de.fabmax.kool.modules.ui2.UiNode
import de.fabmax.kool.modules.ui2.UiSurface
import de.fabmax.kool.scene.Scene
import io.github.rwx.ui.ColorSchemeRegistry
import io.github.rwx.ui.model.BattleRoomChatLine
import io.github.rwx.ui.model.Dialog
import io.github.rwx.ui.model.DialogButton
import io.github.rwx.ui.model.DialogListItem
import io.github.rwx.ui.model.DialogTextInput
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ChatHistoryTest {
    @Test
    fun `copy preserves chronological order and original text when selecting backwards`() {
        val lines = listOf("unselected", "玩家：你好 👋", "系统消息\n第二行", "玩家：你好 👋", "unselected")
            .map { BattleRoomChatLine(it) }

        val expected = "玩家：你好 👋\n系统消息\n第二行\n玩家：你好 👋"
        assertEquals(expected, ChatMessageRange(1, 3).textFrom(lines, BattleRoomChatLine::text))
        assertEquals(expected, ChatMessageRange(3, 1).textFrom(lines, BattleRoomChatLine::text))
    }

    @Test
    fun `copy accepts a single message and ignores a range that no longer exists`() {
        val lines = listOf(BattleRoomChatLine("消息"))

        assertEquals("消息", ChatMessageRange(0, 0).textFrom(lines, BattleRoomChatLine::text))
        assertNull(ChatMessageRange(0, 1).textFrom(lines, BattleRoomChatLine::text))
    }

    @Test
    fun `full history retains older messages until the connection is reset`() {
        val log = ChatLog()
        repeat(80) { index -> log.addMessage(3, "Player", "Message $index\n🙂", null) }

        val history = log.historySnapshot
        assertEquals(80, history.size)
        assertEquals("Player: Message 0\n🙂", history.first().displayText)
        assertEquals("Player: Message 79\n🙂", history.last().displayText)
        assertEquals(45, log.messages.size)
        assertSame(history, log.historySnapshot)

        log.clearMessages()
        log.addMessage(-1, null, "New room", null)
        assertEquals(listOf("New room"), log.historySnapshot.map { it.displayText })
        assertEquals(80, history.size)
    }

    @Test
    fun `in game chat copies a dragged range and accepts the pasted draft for sending`() {
        val context = UiLayoutContext.create()
        val scene = Scene("test-in-game-chat")
        val surface = UiSurface(scene)
        val theme = ColorSchemeRegistry.schemeFor(ColorSchemeRegistry.defaultSchemeId)
        val platform = TestClipboardEditor()
        val sent = mutableListOf<String>()
        val history = (80 downTo 1).map { DialogListItem("Message $it") }
        val headlessInput = context.installHeadlessInput()
        val previousNonAndroidVersion = GameEngine.isNonAndroidVersion
        GameEngine.isNonAndroidVersion = true
        PlatformTextInputBridge.install(platform)
        try {
            surface.content = {
                MessageDialog(
                    Dialog(
                        title = "Chat",
                        message = "",
                        chatHistory = history,
                        textInput = DialogTextInput(hint = "Send a message", focusOnShow = true),
                        buttons = listOf(DialogButton("Send", onInputPress = { sent += it })),
                    ),
                    theme,
                ) {}
            }
            context.layout(surface)
            assertNotNull(platform.request)

            val top = surface.viewport.descendants().filterIsInstance<TextNode>().single { it.modifier.text == "Message 80" }
            val end = surface.viewport.descendants().filterIsInstance<TextNode>().single { it.modifier.text == "Message 78" }
            assertTrue(top.isInClip && end.isInClip)
            val historyColumn = generateSequence(top.parent) { it.parent }.first { it.modifier.onDragStart.isNotEmpty() }
            val pointer = UiTestPointer.press(end.leftPx, (end.topPx + end.bottomPx) / 2)
            surface.inputHandler.handlePointerEvents(listOf(historyColumn), PointerEvent(pointer, context))
            UiTestPointer.dragTo(pointer, top.leftPx, (top.topPx + top.bottomPx) / 2)
            surface.inputHandler.handlePointerEvents(listOf(historyColumn), PointerEvent(pointer, context))
            context.layout(surface)
            assertNull(platform.request)

            val copyKey = LocalKeyCode('c')
            val copy = KeyEvent(copyKey, copyKey, KeyboardInput.KEY_EV_DOWN, KeyboardInput.KEY_MOD_CTRL)
            surface.inputHandler.blockAllKeyboardInput = true
            surface.inputHandler.handleKeyEvents(listOf(copy), context)
            assertTrue(copy.isConsumed)
            val copied = assertNotNull(platform.clipboard)
            assertEquals("Message 80\nMessage 79\nMessage 78", copied)

            val editor = surface.viewport.descendants().filterIsInstance<TextFieldScope>().single()
            surface.requestFocus(editor as Focusable)
            context.layout(surface)
            val pasted = copied.replace('\n', ' ')
            assertNotNull(platform.request).onChange(pasted)
            context.layout(surface)
            assertEquals(emptyList(), sent)
            val request = assertNotNull(platform.request)
            assertEquals(pasted, request.text)
            assertNotNull(request.onEnter)(request.text)
            assertEquals(listOf(pasted), sent)
        } finally {
            PlatformTextInputBridge.uninstall(platform)
            GameEngine.isNonAndroidVersion = previousNonAndroidVersion
            surface.release()
            scene.release()
            headlessInput.close()
        }
    }

    private fun UiNode.descendants(): Sequence<UiNode> = sequence {
        for (child in children) {
            yield(child)
            yieldAll(child.descendants())
        }
    }

    private class TestClipboardEditor : PlatformTextInputController {
        var request: PlatformTextInputRequest? = null
        var clipboard: String? = null

        override fun showOrUpdate(request: PlatformTextInputRequest) {
            this.request = request
        }

        override fun hide(owner: Any) {
            if (request?.owner === owner) request = null
        }

        override fun copyToClipboard(text: String): Boolean {
            clipboard = text
            return true
        }
    }
}
