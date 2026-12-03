package io.github.rwx.ui.component

import de.fabmax.kool.KoolConfigJvm
import de.fabmax.kool.KoolContext
import de.fabmax.kool.KoolSystem
import de.fabmax.kool.KoolWindow
import de.fabmax.kool.input.CursorMode
import de.fabmax.kool.input.CursorShape
import de.fabmax.kool.input.PlatformInput
import de.fabmax.kool.math.Vec3i
import de.fabmax.kool.modules.ui2.UiSurface
import de.fabmax.kool.pipeline.RenderPass
import de.fabmax.kool.pipeline.RenderPassColorAttachment
import de.fabmax.kool.pipeline.RenderPassDepthAttachment
import de.fabmax.kool.pipeline.backend.RenderBackend
import de.fabmax.kool.platform.WindowSubsystem
import de.fabmax.kool.platform.glfw.GlfwWindowSubsystem
import de.fabmax.kool.scene.OrthographicCamera
import de.fabmax.kool.util.Viewport

internal class UiLayoutContext private constructor() : KoolContext() {
    fun layout(surface: UiSurface) {
        surface.inputMode = UiSurface.InputCaptureMode.CaptureDisabled
        val pass = LayoutPass(surface)
        try {
            val update = RenderPass.UpdateEvent(pass.views.single(), this)
            repeat(3) { surface.update(update) } // The lazy lists measure their viewport before composing rows.
        } finally {
            pass.release()
        }
    }

    fun installHeadlessInput(): AutoCloseable {
        // Kool initializes its global input from the config, even for a layout-only surface.
        val config = KoolSystem.config as KoolConfigJvm
        val configField = KoolSystem::class.java.getDeclaredField("initConfig").apply { isAccessible = true }
        configField.set(null, config.copy(windowSubsystem = HeadlessWindowSubsystem))
        return AutoCloseable { configField.set(null, config) }
    }

    override val backend: RenderBackend get() = error("No GPU needed for UI layout")
    override val window: KoolWindow get() = error("No window needed for UI layout")
    override fun run() = error("No render loop needed for UI layout")
    override fun openUrl(url: String, sameWindow: Boolean) = error("No open URL requested")
    override fun getSysInfos() = emptyList<String>()

    companion object {
        fun create(): UiLayoutContext {
            if (!KoolSystem.isInitialized) KoolSystem.initialize(KoolConfigJvm())
            return UiLayoutContext()
        }
    }

    private object HeadlessWindowSubsystem : WindowSubsystem by GlfwWindowSubsystem {
        override val input = object : PlatformInput {
            override fun setCursorMode(cursorMode: CursorMode) = Unit
            override fun applyCursorShape(cursorShape: CursorShape) = Unit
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
}
