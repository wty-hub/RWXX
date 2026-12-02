package io.github.rwx.ui.component

import de.fabmax.kool.KoolConfigJvm
import de.fabmax.kool.KoolContext
import de.fabmax.kool.KoolSystem
import de.fabmax.kool.KoolWindow
import de.fabmax.kool.math.Vec3i
import de.fabmax.kool.modules.ui2.UiSurface
import de.fabmax.kool.pipeline.RenderPass
import de.fabmax.kool.pipeline.RenderPassColorAttachment
import de.fabmax.kool.pipeline.RenderPassDepthAttachment
import de.fabmax.kool.pipeline.backend.RenderBackend
import de.fabmax.kool.scene.OrthographicCamera
import de.fabmax.kool.scene.Scene
import de.fabmax.kool.util.Viewport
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
        if (!KoolSystem.isInitialized) KoolSystem.initialize(KoolConfigJvm())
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
            val context = LayoutContext()
            layout(room, context)
            layout(dialog, context)
            assertContains(rasterized, roomEmoji)
            assertContains(rasterized, dialogEmoji)
        } finally {
            EmojiRasterizerBridge.uninstall(rasterizer)
            previousRasterizer?.let(EmojiRasterizerBridge::install)
            room.release()
            dialog.release()
        }
    }

    private fun layout(surface: UiSurface, context: KoolContext) {
        surface.inputMode = UiSurface.InputCaptureMode.CaptureDisabled
        val pass = LayoutPass(surface)
        try {
            val update = RenderPass.UpdateEvent(pass.views.single(), context)
            repeat(3) { surface.update(update) } // The lazy lists measure their viewport before composing rows.
        } finally {
            pass.release()
        }
    }

    private class LayoutPass(surface: UiSurface) : RenderPass(1, MipMode.Single, "test-layout") {
        override val colorAttachments = emptyList<RenderPassColorAttachment>()
        override val depthAttachment: RenderPassDepthAttachment? = null
        override val dimensions = Vec3i(1280, 720, 1)
        override val views = listOf(View("test-view", surface, OrthographicCamera()).apply {
            viewport = Viewport(0, 0, dimensions.x, dimensions.y)
        })
        override fun doRelease() = Unit
    }

    private class LayoutContext : KoolContext() {
        override val backend: RenderBackend get() = error("No GPU needed for UI layout")
        override val window: KoolWindow get() = error("No window needed for UI layout")
        override fun run() = error("No render loop needed for UI layout")
        override fun openUrl(url: String, sameWindow: Boolean) = error("No open URL requested")
        override fun getSysInfos() = emptyList<String>()
    }
}
