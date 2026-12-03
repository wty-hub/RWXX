package io.github.rwx.ui.host

import de.fabmax.kool.modules.ui2.UiScene
import de.fabmax.kool.modules.ui2.UiSurface
import de.fabmax.kool.modules.ui2.mutableStateOf
import de.fabmax.kool.scene.Scene
import io.github.rwx.session.MultiplayerChatSnapshot
import io.github.rwx.ui.component.MessageDialog
import io.github.rwx.ui.component.PanelStyle
import io.github.rwx.ui.component.PlatformTextInputBridge
import io.github.rwx.ui.component.addPanelSurface
import io.github.rwx.ui.model.Dialog
import io.github.rwx.ui.model.SettingsModel


class DialogSceneHost(
    private val model: SettingsModel = SettingsModel(),
    private val onVisibilityChanged: (Boolean) -> Unit = {},
) {
    private val dialogState = mutableStateOf<Dialog?>(null)
    private val inputSession = mutableStateOf(0)
    private var dialogSurface: UiSurface? = null
    private var lastChatRefreshNanos: Long? = null

    val isShowing: Boolean
        get() = dialogState.value != null

    fun show(dialog: Dialog) {
        inputSession.value += 1
        lastChatRefreshNanos = null
        dialogState.value = dialog
        syncSurfaceInput()
        onVisibilityChanged(true)
    }

    internal fun refreshChatHistory(nowNanos: Long = System.nanoTime(), readHistory: () -> List<MultiplayerChatSnapshot>) {
        val dialog = dialogState.value ?: return
        val previous = dialog.chatHistory ?: return
        val lastRefresh = lastChatRefreshNanos
        if (lastRefresh != null && nowNanos - lastRefresh < CHAT_REFRESH_INTERVAL_NANOS) return
        lastChatRefreshNanos = nowNanos
        val history = readHistory()
        if (history !== previous) {
            // Updating the existing dialog keeps the draft, focus and input session in place.
            dialogState.value = dialog.copy(chatHistory = history)
        }
    }

    fun hide() {
        dialogState.value = null
        syncSurfaceInput()
        onVisibilityChanged(false)
        // The field is removed without a focus-loss frame, so the platform editor would keep
        // the keyboard and swallow the next Enter until something else (a click) takes focus.
        PlatformTextInputBridge.dismissKeyboard()
    }

    /** Closes the dialog without running a button action. Returns false when nothing is open. */
    fun dismissIfShowing(): Boolean {
        if (dialogState.value == null) return false
        hide()
        return true
    }

    fun createScene(): Scene = UiScene(ERROR_DIALOG_SCENE_NAME) {
        dialogSurface = addPanelSurface(PanelStyle.Dialog, "dialog-panel", model) { theme ->
            val session = inputSession.use()
            val dialog = dialogState.use() ?: return@addPanelSurface
            MessageDialog(dialog, theme, session) { hide() }
        }
        syncSurfaceInput()
    }

    private fun syncSurfaceInput() {
        dialogSurface?.inputMode = if (dialogState.value != null) {
            UiSurface.InputCaptureMode.CaptureInsideBounds
        } else {
            UiSurface.InputCaptureMode.CaptureDisabled
        }
    }

    companion object {
        const val ERROR_DIALOG_SCENE_NAME: String = "dialog"
        private const val CHAT_REFRESH_INTERVAL_NANOS = 50_000_000L
    }
}
