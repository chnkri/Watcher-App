package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SyncDisabled
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.NetflixCountry
import com.example.data.model.RecommendedTitle
import com.example.data.model.StreamingTitle
import com.example.data.model.TitleMaturityClassifier
import com.example.data.model.WatchlistItem
import com.example.ui.components.AgeCertificationBadge
import com.example.ui.components.ImdbRatingPill
import com.example.ui.components.MediaTypeBadge
import com.example.ui.components.QuickWatchlistBookmarkButton
import com.example.ui.components.RottenTomatoesPill
import com.example.ui.components.StreamingAppIcon
import com.example.ui.components.TitlePosterThumbnail
import com.example.ui.components.luxuryHairlineBorder
import com.example.ui.components.sPenHoverGlow
import com.example.ui.viewmodel.MovieChatMessage
import com.example.ui.viewmodel.MovieChatUiState

@Composable
fun AiChatScreen(
    uiState: MovieChatUiState,
    isAiEnabled: Boolean,
    savedTitleIds: Set<String>,
    homeCountry: NetflixCountry,
    watchlistCount: Int,
    onSetAiEnabled: (Boolean) -> Unit,
    onSendMessage: (String) -> Unit,
    onRetryLastMessage: () -> Unit,
    onToggleWatchlistContext: () -> Unit,
    onClearConversation: () -> Unit,
    onDismissError: () -> Unit,
    onTitleClick: (StreamingTitle) -> Unit,
    onToggleWatchlist: (StreamingTitle) -> Unit,
    onOpenCustomWatchlist: (String) -> Unit = {},
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var draftInput by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val lastMessage = uiState.messages.lastOrNull()
    LaunchedEffect(
        uiState.messages.size,
        lastMessage?.text?.length,
        lastMessage?.suggestedTitles?.size,
        lastMessage?.isSyncingWatchlist,
        lastMessage?.watchlistActionSummary,
        uiState.errorMessage
    ) {
        val totalItems = listState.layoutInfo.totalItemsCount
        if (totalItems > 0 && (uiState.messages.isNotEmpty() || uiState.errorMessage != null)) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val sendDraft: () -> Unit = {
        val trimmed = draftInput.trim()
        if (trimmed.isNotEmpty() && !uiState.isSending) {
            draftInput = ""
            focusManager.clearFocus()
            onSendMessage(trimmed)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .imePadding()
        ) {
            AiChatTopBar(
                isAiEnabled = isAiEnabled,
                useWatchlistContext = uiState.useWatchlistContext,
                watchlistCount = watchlistCount,
                hasMessages = uiState.messages.isNotEmpty(),
                isSending = uiState.isSending,
                onSetAiEnabled = onSetAiEnabled,
                onBackClick = onBackClick,
                onToggleWatchlistContext = onToggleWatchlistContext,
                onClearConversation = onClearConversation
            )

            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outline
            )

            if (!isAiEnabled) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AiDisabledCard(
                        onEnableAi = { onSetAiEnabled(true) }
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("ai_chat_message_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (uiState.messages.isEmpty()) {
                        item(key = "welcome_card") {
                            AiChatWelcomeSection(
                                homeCountry = homeCountry,
                                useWatchlistContext = uiState.useWatchlistContext,
                                watchlistCount = watchlistCount,
                                onPromptSelected = { prompt ->
                                    if (!uiState.isSending) {
                                        focusManager.clearFocus()
                                        onSendMessage(prompt)
                                    }
                                }
                            )
                        }
                    } else {
                        items(
                            items = uiState.messages,
                            key = { it.id }
                        ) { message ->
                            if (message.isUser) {
                                UserChatBubble(message = message)
                            } else {
                                AssistantChatTurn(
                                    message = message,
                                    savedTitleIds = savedTitleIds,
                                    onTitleClick = onTitleClick,
                                    onToggleWatchlist = onToggleWatchlist,
                                    onOpenCustomWatchlist = onOpenCustomWatchlist
                                )
                            }
                        }
                    }

                    uiState.errorMessage?.let { errorText ->
                        item(key = "chat_error_card") {
                            AiChatErrorCard(
                                message = errorText,
                                canRetry = uiState.lastFailedPrompt != null && !uiState.isSending,
                                onRetry = onRetryLastMessage,
                                onDismiss = onDismissError
                            )
                        }
                    }
                }

                AiChatComposerBar(
                    inputValue = draftInput,
                    isSending = uiState.isSending,
                    onValueChange = { draftInput = it },
                    onSendClick = sendDraft
                )
            }
        }
    }
}

@Composable
private fun AiDisabledCard(
    onEnableAi: () -> Unit
) {
    val switchCd = stringResource(R.string.ai_chat_master_switch_cd)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_chat_disabled_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = luxuryHairlineBorder()
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(12.dp)
                        .size(24.dp)
                )
            }
            Text(
                text = stringResource(R.string.ai_chat_disabled_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.ai_chat_disabled_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = luxuryHairlineBorder(highlighted = true),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.ai_chat_enable_switch_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Switch(
                        checked = false,
                        onCheckedChange = { if (it) onEnableAi() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                            checkedTrackColor = MaterialTheme.colorScheme.secondary
                        ),
                        modifier = Modifier
                            .semantics { contentDescription = switchCd }
                            .testTag("ai_chat_reenable_switch")
                    )
                }
            }
        }
    }
}

@Composable
private fun AiChatTopBar(
    isAiEnabled: Boolean,
    useWatchlistContext: Boolean,
    watchlistCount: Int,
    hasMessages: Boolean,
    isSending: Boolean,
    onSetAiEnabled: (Boolean) -> Unit,
    onBackClick: () -> Unit,
    onToggleWatchlistContext: () -> Unit,
    onClearConversation: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .displayCutoutPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_chat_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.ai_chat_back_cd),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }

                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(
                        0.85.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .padding(7.dp)
                            .size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ai_chat_eyebrow),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        letterSpacing = 1.3.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.ai_chat_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val switchCd = stringResource(R.string.ai_chat_master_switch_cd)
            Switch(
                checked = isAiEnabled,
                onCheckedChange = onSetAiEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                    checkedTrackColor = MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier
                    .padding(start = 8.dp, end = 4.dp)
                    .semantics { contentDescription = switchCd }
                    .testTag("ai_chat_master_switch")
            )
        }

        if (isAiEnabled) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val pillShape = RoundedCornerShape(12.dp)
                Surface(
                    modifier = Modifier
                        .clip(pillShape)
                        .clickable(enabled = !isSending, onClick = onToggleWatchlistContext)
                        .minimumInteractiveComponentSize()
                        .testTag("ai_chat_watchlist_toggle"),
                    shape = pillShape,
                    color = if (useWatchlistContext) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.52f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = 0.8.dp,
                        color = if (useWatchlistContext) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (useWatchlistContext) {
                                Icons.Rounded.Sync
                            } else {
                                Icons.Rounded.SyncDisabled
                            },
                            contentDescription = stringResource(R.string.ai_chat_watchlist_context_cd),
                            tint = if (useWatchlistContext) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (useWatchlistContext) {
                                stringResource(R.string.ai_chat_watchlist_synced_format, watchlistCount)
                            } else {
                                stringResource(R.string.ai_chat_watchlist_sync_off)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (useWatchlistContext) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }

                if (hasMessages) {
                    val clearCd = stringResource(R.string.ai_chat_clear_cd)
                    Surface(
                        modifier = Modifier
                            .clip(pillShape)
                            .clickable(onClick = onClearConversation)
                            .minimumInteractiveComponentSize()
                            .semantics { contentDescription = clearCd }
                            .testTag("ai_chat_clear_button"),
                        shape = pillShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.ai_chat_new_chat),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiChatWelcomeSection(
    homeCountry: NetflixCountry,
    useWatchlistContext: Boolean,
    watchlistCount: Int,
    onPromptSelected: (String) -> Unit
) {
    val starterPrompts = listOf(
        stringResource(R.string.ai_chat_prompt_5),
        stringResource(R.string.ai_chat_prompt_1),
        stringResource(R.string.ai_chat_prompt_2),
        stringResource(R.string.ai_chat_prompt_3),
        stringResource(R.string.ai_chat_prompt_4)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_chat_welcome_card"),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = luxuryHairlineBorder(highlighted = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.22f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(
                        0.85.dp,
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.ai_chat_welcome_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(
                        R.string.ai_chat_welcome_body,
                        "${homeCountry.flag} ${homeCountry.name}"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (useWatchlistContext) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.42f),
                        border = BorderStroke(
                            0.75.dp,
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.testTag("ai_chat_welcome_sync_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.ai_chat_welcome_sync_pill, watchlistCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.ai_chat_starter_header),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                letterSpacing = 1.4.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            starterPrompts.forEachIndexed { index, prompt ->
                val chipShape = RoundedCornerShape(16.dp)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .sPenHoverGlow(shape = chipShape)
                        .clip(chipShape)
                        .clickable { onPromptSelected(prompt) }
                        .minimumInteractiveComponentSize()
                        .testTag("ai_chat_starter_prompt_$index"),
                    shape = chipShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = luxuryHairlineBorder()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UserChatBubble(message: MovieChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .testTag("ai_chat_user_msg_${message.id}"),
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = 20.dp,
                bottomEnd = 6.dp
            ),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(
                width = 0.85.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            )
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp)
            )
        }
    }
}

@Composable
private fun AssistantChatTurn(
    message: MovieChatMessage,
    savedTitleIds: Set<String>,
    onTitleClick: (StreamingTitle) -> Unit,
    onToggleWatchlist: (StreamingTitle) -> Unit,
    onOpenCustomWatchlist: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_chat_assistant_msg_${message.id}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    0.8.dp,
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                ),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(6.dp)
                        .size(14.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                modifier = Modifier.weight(1f, fill = false),
                shape = RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 20.dp,
                    bottomStart = 20.dp,
                    bottomEnd = 20.dp
                ),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = luxuryHairlineBorder()
            ) {
                if (message.isStreaming && message.text.isBlank()) {
                    AiThinkingIndicator(
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp)
                    )
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp)
                    )
                }
            }
        }

        if (message.isSyncingWatchlist) {
            Row(
                modifier = Modifier
                    .padding(start = 36.dp)
                    .testTag("ai_chat_syncing_watchlist_${message.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = stringResource(R.string.ai_chat_syncing_watchlist),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }

        message.watchlistActionSummary?.let { summary ->
            Column(
                modifier = Modifier.padding(start = 34.dp, end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.testTag("ai_chat_watchlist_action_${message.id}"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.52f),
                    border = BorderStroke(
                        width = 0.85.dp,
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.72f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (message.createdCustomListId != null) {
                                Icons.AutoMirrored.Rounded.PlaylistAddCheck
                            } else {
                                Icons.Rounded.BookmarkAdded
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }

                val createdId = message.createdCustomListId
                val createdName = message.createdCustomListName
                if (createdId != null && createdName != null) {
                    val openChipShape = RoundedCornerShape(12.dp)
                    Surface(
                        modifier = Modifier
                            .clip(openChipShape)
                            .clickable { onOpenCustomWatchlist(createdId) }
                            .minimumInteractiveComponentSize()
                            .testTag("ai_chat_open_custom_list_${message.id}"),
                        shape = openChipShape,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                        border = BorderStroke(
                            width = 0.85.dp,
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.75f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAddCheck,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.ai_chat_open_custom_list_cta, createdName),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (message.isHydratingPicks) {
            Row(
                modifier = Modifier.padding(start = 36.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = stringResource(R.string.ai_chat_hydrating_picks),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        if (message.suggestedTitles.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(start = 34.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_chat_picks_row_${message.id}")
            ) {
                items(
                    items = message.suggestedTitles,
                    key = { "${message.id}_${it.title.id}" }
                ) { pick ->
                    val isSaved = pick.title.id in savedTitleIds ||
                        WatchlistItem.sanitizeDocId(pick.title.id) in savedTitleIds
                    ChatSuggestedTitleCard(
                        recommendation = pick,
                        isInWatchlist = isSaved,
                        onClick = { onTitleClick(pick.title) },
                        onToggleWatchlist = { onToggleWatchlist(pick.title) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AiThinkingIndicator(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "ai_thinking")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ai_thinking_alpha"
    )
    Row(
        modifier = modifier.alpha(pulseAlpha),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.secondary
        )
        Text(
            text = stringResource(R.string.ai_chat_thinking),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

@Composable
private fun ChatSuggestedTitleCard(
    recommendation: RecommendedTitle,
    isInWatchlist: Boolean,
    onClick: () -> Unit,
    onToggleWatchlist: () -> Unit
) {
    val title = recommendation.title
    val surfaceLow = MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        modifier = Modifier
            .width(196.dp)
            .sPenHoverGlow(shape = MaterialTheme.shapes.medium)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("ai_chat_pick_card_${title.id}"),
        shape = MaterialTheme.shapes.medium,
        color = surfaceLow,
        border = luxuryHairlineBorder(highlighted = isInWatchlist)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 11f)
            ) {
                TitlePosterThumbnail(
                    posterUrl = title.posterUrl,
                    title = title.title,
                    mediaType = title.mediaType,
                    modifier = Modifier.fillMaxSize(),
                    rounded = false
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.56f),
                                0.45f to Color.Transparent,
                                1.0f to surfaceLow
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MediaTypeBadge(mediaType = title.mediaType)
                    val isAdult = TitleMaturityClassifier.is18PlusOrAdult(title)
                    if (isAdult || !title.ageCertification.isNullOrBlank()) {
                        AgeCertificationBadge(
                            certification = title.ageCertification,
                            is18Plus = isAdult,
                            modifier = Modifier.testTag("maturity_badge_chat_${title.id}")
                        )
                    }
                }

                if (title.homeStreamingOffers.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        title.homeStreamingOffers.take(2).forEach { offer ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.78f),
                                border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                StreamingAppIcon(
                                    iconUrl = offer.iconUrl,
                                    providerName = offer.providerName,
                                    size = 20.dp
                                )
                            }
                        }
                    }
                }

                if (title.imdbScore != null || title.rottenTomatoesScore != null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 8.dp, end = 48.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        title.imdbScore?.let { ImdbRatingPill(score = it) }
                        title.rottenTomatoesScore?.let {
                            RottenTomatoesPill(
                                scorePercent = it,
                                isCertifiedFresh = title.rottenTomatoesCertifiedFresh
                            )
                        }
                    }
                }

                QuickWatchlistBookmarkButton(
                    isInWatchlist = isInWatchlist,
                    titleName = title.title,
                    onClick = onToggleWatchlist,
                    testTagName = "ai_chat_pick_watchlist_${title.id}",
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildList {
                    title.releaseYear?.let { add(it.toString()) }
                    if (title.genres.isNotEmpty()) add(title.genres.first())
                }.joinToString(" • ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (recommendation.reason.isNotBlank()) {
                    Text(
                        text = recommendation.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun AiChatErrorCard(
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_chat_error_card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.42f),
        border = BorderStroke(0.85.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_chat_dismiss_error_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.ai_chat_dismiss_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            if (canRetry) {
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_chat_retry_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.ai_chat_retry))
                }
            }
        }
    }
}

@Composable
private fun AiChatComposerBar(
    inputValue: String,
    isSending: Boolean,
    onValueChange: (String) -> Unit,
    onSendClick: () -> Unit
) {
    val canSend = inputValue.isNotBlank() && !isSending
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputValue,
                onValueChange = onValueChange,
                placeholder = {
                    Text(
                        text = stringResource(R.string.ai_chat_input_placeholder),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSendClick() }),
                shape = RoundedCornerShape(22.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.secondary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    cursorColor = MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_chat_input")
            )

            Surface(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canSend, onClick = onSendClick)
                    .minimumInteractiveComponentSize()
                    .testTag("ai_chat_send_button"),
                shape = CircleShape,
                color = if (canSend) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = BorderStroke(
                    width = 0.85.dp,
                    color = if (canSend) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.ai_chat_send_cd),
                            tint = if (canSend) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
