package io.github.rwx.ui.component

import de.fabmax.kool.modules.ui2.UiSurface
import de.fabmax.kool.scene.Scene
import io.github.rwx.ui.ColorSchemeRegistry
import io.github.rwx.ui.emoji.EmojiRaster
import io.github.rwx.ui.emoji.EmojiRasterizer
import io.github.rwx.ui.emoji.EmojiRasterizerBridge
import io.github.rwx.ui.model.BattleRoomActions
import io.github.rwx.ui.model.BattleRoomInfo
import io.github.rwx.ui.model.BattleRoomModel
import io.github.rwx.ui.model.BattleRoomPlayer
import io.github.rwx.ui.model.Dialog
import io.github.rwx.ui.model.DialogListItem
import kotlin.test.Test
import kotlin.test.assertContains

class PlayerNameEmojiTest {
    @Test
    fun `player names in the room and in game use the emoji renderer`() {
        val context = UiLayoutContext.create()
        val rasterized = mutableListOf<String>()
        val rasterizer = object : EmojiRasterizer {
            override fun rasterize(emoji: String, sizePx: Int): EmojiRaster {
                rasterized += emoji
                return EmojiRaster(1, 1, byteArrayOf(-1, -1, -1, -1))
            }
        }
        val room = UiSurface(Scene("test-room"))
        val dialog = UiSurface(Scene("test-player-list"))
        val theme = ColorSchemeRegistry.schemeFor(ColorSchemeRegistry.defaultSchemeId)
        val roomEmoji = "👩🏽‍🚀"
        val dialogEmoji = "🇨🇳"
        val previousRasterizer = EmojiRasterizerBridge.currentRasterizer()
        EmojiRasterizerBridge.install(rasterizer)
        try {
            room.content = {
                BattleRoom(
                    BattleRoomModel(
                        BattleRoomInfo("Test map", "Skirmish"),
                        listOf(BattleRoomPlayer("player", "玩家${roomEmoji}A", "1", "A")),
                        emptyList(),
                        isHost = false,
                    ),
                    theme,
                    BattleRoomActions({}, {}, {}, {}, {}, {}, {}),
                )
            }
            dialog.content = {
                MessageDialog(
                    Dialog("Players", "", listItems = listOf(DialogListItem("玩家${dialogEmoji}B  1  A"))),
                    theme,
                ) {}
            }
            context.layout(room)
            context.layout(dialog)
            assertContains(rasterized, roomEmoji)
            assertContains(rasterized, dialogEmoji)
        } finally {
            EmojiRasterizerBridge.uninstall(rasterizer)
            previousRasterizer?.let(EmojiRasterizerBridge::install)
            room.release()
            dialog.release()
        }
    }

}
