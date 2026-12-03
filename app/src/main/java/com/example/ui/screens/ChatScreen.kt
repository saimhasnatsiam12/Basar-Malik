package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ChatMessageEntity
import com.example.data.local.UserEntity
import com.example.data.model.PrivateChatThreadSummary
import com.example.data.model.UserRole
import com.example.data.security.DateUtils
import com.example.i18n.AppStrings
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.MonoFontFamily

@Composable
fun ChatScreen(
    currentUser: UserEntity,
    groupMessages: List<ChatMessageEntity>,
    adminInbox: List<PrivateChatThreadSummary>,
    privateMessages: List<ChatMessageEntity>,
    selectedPrivateTenantId: Long?,
    strings: AppStrings,
    onSelectPrivateTenant: (Long?) -> Unit,
    onSendGroupMessage: (String) -> Unit,
    onSendPrivateMessage: (String) -> Unit,
    onTogglePinGroupMessage: (messageId: Long, pin: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Group, 1 = Private
    val isAdmin = currentUser.role == UserRole.ADMIN

    if (selectedTab == 1 && isAdmin && selectedPrivateTenantId != null) {
        BackHandler { onSelectPrivateTenant(null) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("chat_tab_group")
            ) {
                Text(strings.groupChat, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val totalUnread = adminInbox.sumOf { it.unreadCount }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("chat_tab_private")
            ) {
                val label = if (isAdmin && totalUnread > 0) "${strings.privateChat} ($totalUnread)" else strings.privateChat
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(10.dp))

        if (selectedTab == 0) {
            GroupChatPane(
                currentUser = currentUser,
                messages = groupMessages,
                strings = strings,
                onSend = onSendGroupMessage,
                onTogglePin = onTogglePinGroupMessage,
                modifier = Modifier.weight(1f)
            )
        } else {
            if (isAdmin && selectedPrivateTenantId == null) {
                AdminPrivateInbox(
                    threads = adminInbox,
                    strings = strings,
                    onOpenThread = { onSelectPrivateTenant(it) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                val selectedThread = adminInbox.firstOrNull { it.tenantUser.id == selectedPrivateTenantId }
                PrivateChatPane(
                    currentUser = currentUser,
                    headerTitle = if (isAdmin) {
                        "${selectedThread?.tenantUser?.fullName ?: ""} (${selectedThread?.tenancy?.flatNumber ?: ""})"
                    } else strings.chatWithAdmin,
                    showBackButton = isAdmin,
                    messages = privateMessages,
                    strings = strings,
                    onBack = { onSelectPrivateTenant(null) },
                    onSend = onSendPrivateMessage,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun GroupChatPane(
    currentUser: UserEntity,
    messages: List<ChatMessageEntity>,
    strings: AppStrings,
    onSend: (String) -> Unit,
    onTogglePin: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val pinned = messages.lastOrNull { it.isPinned }
    val isAdmin = currentUser.role == UserRole.ADMIN
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (pinned != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.PushPin,
                        contentDescription = strings.pinnedMessage,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.pinnedMessage} • ${pinned.senderName}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = pinned.content,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    if (isAdmin) {
                        TextButton(onClick = { onTogglePin(pinned.id, false) }) {
                            Text(strings.unpinMessage, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        if (messages.isEmpty()) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    icon = Icons.Default.Forum,
                    title = strings.groupChat,
                    subtitle = strings.noMessagesYet
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    ChatMessageBubble(
                        message = msg,
                        isMine = msg.senderUserId == currentUser.id,
                        canPin = isAdmin,
                        strings = strings,
                        onTogglePin = { onTogglePin(msg.id, !msg.isPinned) }
                    )
                }
            }
        }

        MessageComposer(
            hint = strings.typeMessageHint,
            sendContentDescription = strings.send,
            onSend = onSend
        )
    }
}

@Composable
private fun AdminPrivateInbox(
    threads: List<PrivateChatThreadSummary>,
    strings: AppStrings,
    onOpenThread: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (threads.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            EmptyStateCard(
                icon = Icons.Default.Lock,
                title = strings.tenantInbox,
                subtitle = strings.noTenantsHint
            )
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 6.dp)
        ) {
            items(threads, key = { it.tenantUser.id }) { thread ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenThread(thread.tenantUser.id) }
                        .testTag("inbox_thread_${thread.tenantUser.id}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = thread.tenancy?.flatNumber ?: "--",
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = thread.tenantUser.fullName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = thread.lastMessage?.content ?: strings.noMessagesYet,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (thread.unreadCount > 0) {
                            Badge(containerColor = MaterialTheme.colorScheme.secondary) {
                                Text("${thread.unreadCount}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivateChatPane(
    currentUser: UserEntity,
    headerTitle: String,
    showBackButton: Boolean,
    messages: List<ChatMessageEntity>,
    strings: AppStrings,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBackButton) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backToInbox)
                    }
                } else {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp).size(18.dp)
                    )
                }
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (messages.isEmpty()) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    icon = Icons.Default.Lock,
                    title = headerTitle,
                    subtitle = strings.noMessagesYet
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    ChatMessageBubble(
                        message = msg,
                        isMine = msg.senderUserId == currentUser.id,
                        canPin = false,
                        strings = strings,
                        onTogglePin = {}
                    )
                }
            }
        }

        MessageComposer(
            hint = strings.typeMessageHint,
            sendContentDescription = strings.send,
            onSend = onSend
        )
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageEntity,
    isMine: Boolean,
    canPin: Boolean,
    strings: AppStrings,
    onTogglePin: () -> Unit
) {
    val isFromAdmin = message.senderRole == UserRole.ADMIN
    val bubbleColor = when {
        isFromAdmin && !isMine -> MaterialTheme.colorScheme.secondaryContainer
        isMine -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isMine) 16.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 16.dp
            ),
            color = bubbleColor,
            border = if (!isMine && !isFromAdmin) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
            } else null
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (isFromAdmin) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondary
                        ) {
                            Text(
                                text = strings.adminBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    } else if (!message.senderFlat.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = message.senderFlat,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (canPin) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = if (message.isPinned) strings.unpinMessage else strings.pinMessage,
                            tint = if (message.isPinned) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onTogglePin)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = DateUtils.formatTime(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MessageComposer(
    hint: String,
    sendContentDescription: String,
    onSend: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(hint) },
            maxLines = 3,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .weight(1f)
                .testTag("chat_message_input")
        )
        FilledIconButton(
            onClick = {
                if (text.isNotBlank()) {
                    onSend(text)
                    text = ""
                }
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("chat_send_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = sendContentDescription)
        }
    }
}
