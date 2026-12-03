package io.github.rwx.ui.component

import com.corrodinggames.rts.gameFramework.GameEngine
import de.fabmax.kool.input.KeyEvent
import de.fabmax.kool.input.KeyboardInput
import de.fabmax.kool.input.LocalKeyCode
import de.fabmax.kool.modules.ui2.*
import io.github.rwx.i18n.I18n
import io.github.rwx.ui.ColorSchemeDefinition
import io.github.rwx.ui.UiTheme
import io.github.rwx.ui.model.BattleRoomChatLine
import io.github.rwx.ui.model.BattleRoomPlayer
import io.github.rwx.ui.model.BattleRoomTeamColors
import io.github.rwx.ui.model.battleRoomChatColorIndexFor
import io.github.rwx.ui.smallCornerRadius
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun UiScope.BattleRoomChatHistory(
    chatLines: List<BattleRoomChatLine>,
    players: List<BattleRoomPlayer>,
    theme: ColorSchemeDefinition,
    height: Dimension,
) {
    val history = remember { ChatHistorySelection() }
    val touch = GameEngine.isAndroidPlatform()
    history.updateFirstLine(chatLines.firstOrNull())
    val selected = history.selection.use()?.indices
    val feedback = history.copyFeedback.use()
    val scope = coroutineScope
    history.onCopy = copy@{
        val text = history.selection.value?.textFrom(chatLines) ?: return@copy
        val copied = PlatformTextInputBridge.copyToClipboard(text)
        if (copied && touch) history.selection.value = null
        history.feedbackJob?.cancel()
        history.copyFeedback.value = if (copied) I18n.battleroom.chatCopied() else I18n.battleroom.chatCopyFailed()
        history.feedbackJob = scope.launch {
            delay(1800)
            history.copyFeedback.value = null
        }
    }

    Row(width = Grow.Std) {
        modifier.margin(bottom = UiTheme.Spacing.xs)
        Text(I18n.battleroom.chat()) {
            modifier.alignY(AlignmentY.Center).font(UiTheme.Fonts.headingSmall).textColor(theme.palette.primary)
        }
        if (chatLines.isNotEmpty()) {
            val hint = if (touch) I18n.battleroom.chatSelectTouch() else I18n.battleroom.chatSelectDesktop()
            Text(feedback ?: hint) {
                modifier
                    .width(Grow.Std)
                    .alignY(AlignmentY.Center)
                    .margin(horizontal = UiTheme.Spacing.sm)
                    .font(UiTheme.Fonts.caption)
                    .isWrapText(true)
                    .textColor(theme.palette.textSecondary)
            }
            Button(I18n.battleroom.chatCopy()) {
                val enabled = selected != null
                val textColor = if (enabled) theme.palette.textPrimary else theme.palette.textDisabled
                modifier
                    .alignY(AlignmentY.Center)
                    .padding(horizontal = UiTheme.Spacing.sm, vertical = UiTheme.Spacing.xs)
                    .font(UiTheme.Fonts.bodySmall)
                    .colors(
                        textColor = textColor,
                        textHoverColor = textColor,
                        buttonColor = theme.palette.surfaceRaised,
                        buttonHoverColor = if (enabled) theme.palette.primaryContainer else theme.palette.surfaceRaised,
                    )
                    .isClickFeedback(enabled)
                    .onClick { history.onCopy() }
            }
        }
    }

    Box(width = Grow.Std, height = height) {
        modifier
            .background(RoundRectBackground(theme.palette.surfaceSunken, theme.smallCornerRadius))
            .border(RoundRectBorder(theme.palette.borderSubtle, theme.smallCornerRadius, Dp(1f)))

        val rows = ArrayList<UiNode>(chatLines.size)
        StickToEndScrollColumn(
            items = chatLines,
            theme = theme,
            contentModifier = {
                if (!touch && chatLines.isNotEmpty()) {
                    onDragStart { event ->
                        if (event.pointer.isLeftButtonDown) {
                            val y = event.screenPosition.y
                            val anchor = rows.indexAtY(y - event.pointer.dragMovement.y)
                            history.selection.value = ChatMessageRange(anchor, rows.indexAtY(y))
                            surface.requestFocus(history)
                        } else {
                            event.reject()
                        }
                    }
                    onDrag { event -> history.select(rows.indexAtY(event.screenPosition.y), extend = true) }
                    onDragEnd { event -> history.select(rows.indexAtY(event.screenPosition.y), extend = true) }
                }
            },
        ) { line ->
            val index = rows.size
            val color = battleRoomChatColorIndexFor(line, players)
                ?.let { BattleRoomTeamColors.colorFor(it, theme.palette.textPrimary) }
                ?: theme.palette.textSecondary
            val background = if (selected != null && index in selected) {
                theme.palette.primaryContainer
            } else {
                theme.palette.surfaceRaised.withAlpha(0.55f)
            }
            Box(width = Grow.Std) {
                rows += uiNode
                modifier
                    .margin(horizontal = UiTheme.Spacing.xs, vertical = Dp(2f))
                    .padding(horizontal = UiTheme.Spacing.sm, vertical = Dp(3f))
                    .background(RoundRectBackground(background, theme.smallCornerRadius))
                    .onClick { event ->
                        if (event.pointer.isLeftButtonClicked) {
                            if (touch && index == history.selection.value?.anchor) {
                                history.selection.value = null
                            } else {
                                history.select(index, extend = touch || KeyboardInput.isShiftDown)
                                if (!touch) surface.requestFocus(history)
                            }
                        } else {
                            event.reject()
                        }
                    }
                EmojiAwareText(
                    text = line.text,
                    textFont = UiTheme.Fonts.bodySmall,
                    textColor = color,
                    contentWidth = Grow.Std,
                    wrap = true,
                )
            }
        }
        if (chatLines.isEmpty()) {
            Text(I18n.battleroom.emptyChat()) {
                modifier
                    .width(Grow.Std)
                    .height(Grow.Std)
                    .font(UiTheme.Fonts.bodySmall)
                    .textAlign(AlignmentX.Center, AlignmentY.Center)
                    .textColor(theme.palette.textSecondary)
            }
        }
    }
}

private class ChatHistorySelection : Focusable {
    override val isFocused = mutableStateOf(false)
    val selection = mutableStateOf<ChatMessageRange?>(null)
    val copyFeedback = mutableStateOf<String?>(null)
    var feedbackJob: Job? = null
    var onCopy: () -> Unit = {}
    private var firstLine: BattleRoomChatLine? = null

    fun updateFirstLine(line: BattleRoomChatLine?) {
        if (firstLine === line) return
        firstLine = line
        selection.value = null
        feedbackJob?.cancel()
        copyFeedback.value = null
    }

    fun select(index: Int, extend: Boolean) {
        val anchor = selection.value?.takeIf { extend }?.anchor ?: index
        selection.value = ChatMessageRange(anchor, index)
    }

    override fun onKeyEvent(keyEvent: KeyEvent) {
        if (keyEvent.isPressed && (keyEvent.isCtrlDown || keyEvent.isSuperDown) && keyEvent.localKeyCode == copyKey) {
            onCopy()
            keyEvent.isConsumed = true
        }
    }

    private companion object {
        val copyKey = LocalKeyCode('c')
    }
}

internal data class ChatMessageRange(val anchor: Int, val end: Int) {
    val indices: IntRange get() = minOf(anchor, end)..maxOf(anchor, end)

    fun textFrom(lines: List<BattleRoomChatLine>): String? {
        val selected = indices
        if (selected.first < 0 || selected.last >= lines.size) return null
        return lines.subList(selected.first, selected.last + 1).joinToString("\n", transform = BattleRoomChatLine::text)
    }
}

private fun List<UiNode>.indexAtY(y: Float): Int {
    val index = binarySearch { row ->
        when {
            row.bottomPx < y -> -1
            row.topPx > y -> 1
            else -> 0
        }
    }
    return if (index >= 0) index else (-index - 1).coerceAtMost(lastIndex)
}
