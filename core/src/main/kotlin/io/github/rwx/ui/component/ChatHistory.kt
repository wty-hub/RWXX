package io.github.rwx.ui.component

import com.corrodinggames.rts.gameFramework.GameEngine
import de.fabmax.kool.input.KeyEvent
import de.fabmax.kool.input.KeyboardInput
import de.fabmax.kool.input.LocalKeyCode
import de.fabmax.kool.modules.ui2.*
import de.fabmax.kool.util.Color
import io.github.rwx.i18n.I18n
import io.github.rwx.ui.ColorSchemeDefinition
import io.github.rwx.ui.UiTheme
import io.github.rwx.ui.smallCornerRadius
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun <T : Any> UiScope.ChatHistory(
    chatLines: List<T>,
    theme: ColorSchemeDefinition,
    width: Dp,
    height: Dimension,
    stickToEnd: Boolean,
    title: String? = null,
    messageText: (T) -> String,
    messageColor: (T) -> Color,
) {
    val history = remember { ChatHistorySelection() }
    val touch = GameEngine.isAndroidPlatform()
    val newestFirstList = if (stickToEnd) null else rememberListState()
    val oldest = if (stickToEnd) chatLines.firstOrNull() else chatLines.lastOrNull()
    history.updateLines(oldest, chatLines.size, newestFirstList)
    val selected = history.selection.use()?.indices
    val feedback = history.copyFeedback.use()
    val scope = coroutineScope
    history.onCopy = copy@{
        val text = history.selection.value?.textFrom(chatLines, messageText) ?: return@copy
        val copied = PlatformTextInputBridge.copyToClipboard(text)
        if (copied && touch) history.selection.value = null
        history.feedbackJob?.cancel()
        history.copyFeedback.value = if (copied) I18n.battleroom.chatCopied() else I18n.battleroom.chatCopyFailed()
        history.feedbackJob = scope.launch {
            delay(1800)
            history.copyFeedback.value = null
        }
    }

    Row(width = width) {
        modifier.margin(bottom = UiTheme.Spacing.xs)
        if (title != null) {
            Text(title) {
                modifier.alignY(AlignmentY.Center).font(UiTheme.Fonts.headingSmall).textColor(theme.palette.primary)
            }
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

    Box(width = width, height = height) {
        modifier
            .background(RoundRectBackground(theme.palette.surfaceSunken, theme.smallCornerRadius))
            .border(RoundRectBorder(theme.palette.borderSubtle, theme.smallCornerRadius, Dp(1f)))

        val rows = ArrayList<IndexedValue<UiNode>>()
        val wrapWidth = Dp((width.value - SCROLLBAR_LANE_DP.value -
            2f * (UiTheme.Spacing.xs.value + UiTheme.Spacing.sm.value)).coerceAtLeast(1f))
        val dragSelection: UiModifier.() -> Unit = {
            if (!touch) {
                onPointer { event ->
                    if (event.pointer.isLeftButtonPressed) history.dragStartY = event.screenPosition.y
                    event.reject()
                }
                onDragStart { event ->
                    val y = event.screenPosition.y
                    val startY = history.dragStartY ?: (y - event.pointer.dragMovement.y)
                    val anchor = rows.indexAtY(startY)
                    val end = rows.indexAtY(startY + event.pointer.dragMovement.y)
                    if (event.pointer.isLeftButtonDown && anchor != null && end != null) {
                        history.dragStartY = startY
                        history.selection.value = ChatMessageRange(anchor, end)
                        surface.requestFocus(history)
                    } else {
                        event.reject()
                    }
                }
                onDrag { event ->
                    val y = history.dragStartY?.plus(event.pointer.dragMovement.y) ?: event.screenPosition.y
                    rows.indexAtY(y)?.let { history.select(it, extend = true) }
                }
                onDragEnd { history.dragStartY = null }
            }
        }
        val chatRow: UiScope.(Int) -> Unit = { index ->
            val line = chatLines[index]
            val background = if (selected != null && index in selected) {
                theme.palette.primaryContainer
            } else {
                theme.palette.surfaceRaised.withAlpha(0.55f)
            }
            Box(width = Grow.Std) {
                rows += IndexedValue(index, uiNode)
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
                            }
                            surface.requestFocus(history)
                        } else {
                            event.reject()
                        }
                    }
                EmojiAwareText(
                    text = messageText(line),
                    textFont = UiTheme.Fonts.bodySmall,
                    textColor = messageColor(line),
                    contentWidth = Grow.Std,
                    wrap = true,
                    wrapWidth = wrapWidth,
                )
            }
        }
        if (newestFirstList == null) {
            StickToEndScrollColumn(
                items = chatLines.indices.toList(),
                theme = theme,
                contentModifier = dragSelection,
                itemContent = chatRow,
            )
        } else {
            // The in-game log retains every message. Only the visible rows need to be laid out.
            LazyColumn(
                width = Grow.Std,
                height = Grow.Std,
                withVerticalScrollbar = true,
                withHorizontalScrollbar = false,
                isScrollableHorizontal = false,
                isScrollByDrag = touch,
                state = newestFirstList,
                scopeName = "chat-history-rows-${history.listLayoutId}",
                scrollbarColor = theme.palette.primary,
                containerModifier = { it.backgroundColor(null).apply(dragSelection) },
                scrollPaneModifier = { it.allowOverScroll(x = false, y = false).padding(end = SCROLLBAR_LANE_DP) },
            ) {
                rows.clear()
                indices(chatLines.size, chatRow)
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
    var dragStartY: Float? = null
    var listLayoutId = 0
        private set
    private var oldestLine: Any? = null
    private var lineCount = 0

    fun updateLines(oldest: Any?, count: Int, newestFirstList: LazyListState?) {
        if (oldestLine !== oldest || count < lineCount) {
            dragStartY = null
            selection.value = null
            feedbackJob?.cancel()
            copyFeedback.value = null
            if (newestFirstList != null && lineCount > 0) {
                moveListAnchor(newestFirstList, 0)
            }
        } else if (newestFirstList != null && count > lineCount) {
            val added = count - lineCount
            selection.value = selection.value?.let { ChatMessageRange(it.anchor + added, it.end + added) }
            val firstVisible = newestFirstList.itemsFrom.value
            if (firstVisible > 0) {
                moveListAnchor(newestFirstList, firstVisible + added)
            }
        }
        oldestLine = oldest
        lineCount = count
    }

    private fun moveListAnchor(state: LazyListState, index: Int) {
        state.itemsFrom.value = index
        state.yScrollDpDesired.value = state.yScrollDp.value
        state.scrollToItem.value = -1
        // Recreate the lazy rows whose previous layout still uses the old indices.
        listLayoutId++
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

    fun <T> textFrom(lines: List<T>, messageText: (T) -> String): String? {
        val selected = indices
        if (selected.first < 0 || selected.last >= lines.size) return null
        return lines.subList(selected.first, selected.last + 1).joinToString("\n", transform = messageText)
    }
}

private fun List<IndexedValue<UiNode>>.indexAtY(y: Float): Int? {
    val index = binarySearch { (_, row) ->
        when {
            row.bottomPx < y -> -1
            row.topPx > y -> 1
            else -> 0
        }
    }
    val row = if (index >= 0) index else (-index - 1).coerceAtMost(lastIndex)
    return getOrNull(row)?.index
}
