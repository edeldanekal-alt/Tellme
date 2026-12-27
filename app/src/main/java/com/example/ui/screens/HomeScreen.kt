package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aistudio.tellme.kqmtxz.R
import com.example.data.AppThemeMode
import com.example.data.CallLogDirection
import com.example.data.CallLogEntry
import com.example.data.FriendRequest
import com.example.data.GroupInvite
import com.example.data.OutgoingFriendRequest
import com.example.data.TellmeGroup
import com.example.data.TellmeUser
import com.example.data.UserStatusGroup
import com.example.data.VoipCallType
import com.example.data.formatLastSeenWhatsApp
import com.example.data.resolveEnglishGreeting
import com.example.ui.MainTab
import com.example.ui.TellmeUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.components.SparkleStarsOverlay
import com.example.ui.components.TellmeUserAvatar
import com.example.ui.components.copyPinToClipboard
import com.example.ui.components.sharePinIntent
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeMintOnline
import com.example.ui.theme.TellmeOfflineGray
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeSoftMintBg
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeThemeColors
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    uiState: TellmeUiState,
    onSelectTab: (MainTab) -> Unit,
    onOpenMyProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPrivateChat: (TellmeUser) -> Unit,
    onOpenGroupChat: (TellmeGroup) -> Unit,
    onInspectFriendProfile: (TellmeUser) -> Unit,
    onAddFriendInputChanged: (String) -> Unit,
    onAddFriendClick: () -> Unit,
    onAcceptFriendRequest: (FriendRequest) -> Unit,
    onDeclineFriendRequest: (FriendRequest) -> Unit,
    onCancelOutgoingFriendRequest: (OutgoingFriendRequest) -> Unit = {},
    onBlockFriend: (TellmeUser) -> Unit,
    onUnfriendFriend: (TellmeUser) -> Unit = {},
    onUnblockUser: (TellmeUser) -> Unit,
    onCreateGroup: (String, List<String>) -> Unit,
    onAcceptGroupInvite: (GroupInvite) -> Unit,
    onDeclineGroupInvite: (GroupInvite) -> Unit,
    onStartVoiceCallFromLog: (TellmeUser) -> Unit = {},
    onStartVideoCallFromLog: (TellmeUser) -> Unit = {},
    onDeleteCallLog: (String) -> Unit = {},
    onDeleteCallLogs: (Set<String>) -> Unit = {},
    onDeleteAllCallLogs: () -> Unit = {},
    onDeleteRecentChats: (Set<String>) -> Unit = {},
    onPinOrUnpinChat: (String) -> Unit = {},
    onDeleteRecentChatsWithOption: (Set<String>, Boolean) -> Unit = { uids, _ -> onDeleteRecentChats(uids) },
    onBlockedCallAttempt: (TellmeUser) -> Unit = {},
    onRefresh: () -> Unit = {},
    onOpenStatusComposer: () -> Unit = {},
    onOpenMyStatuses: () -> Unit = {},
    onOpenGroupStatus: (UserStatusGroup) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentUser = uiState.currentUser ?: return
    var greetingText by remember { mutableStateOf(resolveEnglishGreeting()) }
    LaunchedEffect(Unit) {
        while (true) {
            greetingText = resolveEnglishGreeting()
            delay(60_000L)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(TellmeThemeColors.surfaceScreenBg)
                .imePadding()
        ) {
        // Sticky Glossy Header
        Surface(
            color = Color.Transparent,
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .background(TellmeThemeColors.headerBrush)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(id = R.drawable.tellme_logo_wordmark),
                        contentDescription = stringResource(id = R.string.app_name),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(44.dp)
                            .widthIn(max = 128.dp)
                            .testTag("home_brand_wordmark")
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = greetingText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White.copy(alpha = 0.94f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("top_english_greeting")
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!uiState.isOnline) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = stringResource(id = R.string.offline_showing_last_data),
                                    tint = Color(0xFFFCA5A5),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(id = R.string.offline_showing_last_data),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    color = Color(0xFFFECACA),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("home_no_connection_label")
                                )
                            } else if (currentUser.stealthMode) {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = null,
                                    tint = Color(0xFFFCD34D),
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(id = R.string.status_stealth_self),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                    color = Color(0xFFFDE68A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(TellmeMintOnline)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(id = R.string.status_online),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onOpenMyProfile,
                        modifier = Modifier.testTag("top_profile_button")
                    ) {
                        TellmeUserAvatar(
                            photoUrl = currentUser.foto,
                            displayName = currentUser.nama.ifBlank { currentUser.username },
                            size = 34.dp,
                            containerColor = TellmeSoftMintBg,
                            textColor = TellmeDarkGreen
                        )
                    }
                }

                // Tabs: Chat | Chat Umum | Teman + Setting button right next to Teman
                val selectedIndex = uiState.selectedTab.ordinal
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TabRow(
                        selectedTabIndex = selectedIndex,
                        containerColor = Color.Transparent,
                        contentColor = Color.White,
                        modifier = Modifier.weight(1f),
                        indicator = { tabPositions ->
                            if (selectedIndex < tabPositions.size) {
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIndex]),
                                    height = 3.dp,
                                    color = Color.White
                                )
                            }
                        },
                        divider = {}
                    ) {
                        Tab(
                            selected = uiState.selectedTab == MainTab.CHATS,
                            onClick = { onSelectTab(MainTab.CHATS) },
                            modifier = Modifier.testTag("tab_chats"),
                            text = {
                                Text(
                                    text = stringResource(id = R.string.tab_chats),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = if (uiState.selectedTab == MainTab.CHATS) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        }
                                    ),
                                    color = Color.White.copy(
                                        alpha = if (uiState.selectedTab == MainTab.CHATS) 1f else 0.75f
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                        val hasUnviewedStatus = uiState.friendStatusGroups.any { it.hasUnviewed }
                        Tab(
                            selected = uiState.selectedTab == MainTab.STATUS,
                            onClick = { onSelectTab(MainTab.STATUS) },
                            modifier = Modifier.testTag("tab_status"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = stringResource(id = R.string.tab_status),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = if (uiState.selectedTab == MainTab.STATUS) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Medium
                                            }
                                        ),
                                        color = Color.White.copy(
                                            alpha = if (uiState.selectedTab == MainTab.STATUS) 1f else 0.75f
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (hasUnviewedStatus) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(TellmeMintOnline)
                                        )
                                    }
                                }
                            }
                        )
                        val inviteCount = uiState.incomingGroupInvites.size
                        val groupsLabel = if (inviteCount > 0) {
                            "${stringResource(id = R.string.tab_groups)} ($inviteCount)"
                        } else {
                            stringResource(id = R.string.tab_groups)
                        }
                        Tab(
                            selected = uiState.selectedTab == MainTab.GROUPS,
                            onClick = { onSelectTab(MainTab.GROUPS) },
                            modifier = Modifier.testTag("tab_groups"),
                            text = {
                                Text(
                                    text = groupsLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = if (uiState.selectedTab == MainTab.GROUPS) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        }
                                    ),
                                    color = Color.White.copy(
                                        alpha = if (uiState.selectedTab == MainTab.GROUPS) 1f else 0.75f
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                        val reqCount = uiState.incomingFriendRequests.size
                        val friendsLabel = if (reqCount > 0) {
                            "${stringResource(id = R.string.tab_friends)} ($reqCount)"
                        } else {
                            stringResource(id = R.string.tab_friends)
                        }
                        Tab(
                            selected = uiState.selectedTab == MainTab.FRIENDS,
                            onClick = { onSelectTab(MainTab.FRIENDS) },
                            modifier = Modifier.testTag("tab_friends"),
                            text = {
                                Text(
                                    text = friendsLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = if (uiState.selectedTab == MainTab.FRIENDS) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        }
                                    ),
                                    color = Color.White.copy(
                                        alpha = if (uiState.selectedTab == MainTab.FRIENDS) 1f else 0.75f
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }

                    // Compact Settings icon button beside tabs so all 4 tab labels fit cleanly without truncation
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("top_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(id = R.string.settings_title),
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(TellmeThemeColors.glassHighlight)
                )
            }
        }

        // Tab Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (uiState.selectedTab) {
                MainTab.CHATS -> ChatsTabContent(
                    currentUser = currentUser,
                    friends = uiState.friends,
                    blockedUsers = uiState.blockedUsers,
                    hiddenRecentChatUids = uiState.hiddenRecentChatUids,
                    pinnedChatOrder = uiState.pinnedChatOrder,
                    chatSearchIndex = uiState.privateChatSearchIndex,
                    lastMessageTimestamps = uiState.privateChatLastTimestamp,
                    unreadCounts = uiState.privateChatUnreadCounts,
                    incomingGroupInvitesCount = uiState.incomingGroupInvites.size,
                    callLogs = uiState.callLogs,
                    isLoadingFriends = uiState.isLoadingFriends,
                    isRefreshing = uiState.isRefreshingHome,
                    isOnline = uiState.isOnline,
                    onRefresh = onRefresh,
                    onOpenMyProfile = onOpenMyProfile,
                    onOpenGroupsTab = { onSelectTab(MainTab.GROUPS) },
                    onOpenFriendsTab = { onSelectTab(MainTab.FRIENDS) },
                    onFriendClick = onOpenPrivateChat,
                    onInspectFriendProfile = onInspectFriendProfile,
                    onStartVoiceCallFromLog = onStartVoiceCallFromLog,
                    onStartVideoCallFromLog = onStartVideoCallFromLog,
                    onBlockedCallAttempt = onBlockedCallAttempt,
                    onDeleteCallLog = onDeleteCallLog,
                    onDeleteCallLogs = onDeleteCallLogs,
                    onDeleteAllCallLogs = onDeleteAllCallLogs,
                    onPinOrUnpinChat = onPinOrUnpinChat,
                    onDeleteRecentChats = onDeleteRecentChatsWithOption
                )

                MainTab.STATUS -> StatusScreen(
                    currentUser = currentUser,
                    myStatuses = uiState.myStatuses,
                    friendStatusGroups = uiState.friendStatusGroups,
                    onOpenMyStatuses = onOpenMyStatuses,
                    onOpenGroupStatus = onOpenGroupStatus,
                    onAddStatusClick = onOpenStatusComposer
                )

                MainTab.GROUPS -> GroupsTabContent(
                    groups = uiState.groups,
                    incomingInvites = uiState.incomingGroupInvites,
                    friends = uiState.friends,
                    isCreatingGroup = uiState.isCreatingGroup,
                    onCreateGroup = onCreateGroup,
                    onAcceptInvite = onAcceptGroupInvite,
                    onDeclineInvite = onDeclineGroupInvite,
                    onOpenGroupChat = onOpenGroupChat
                )

                MainTab.FRIENDS -> FriendsTabContent(
                    currentUser = currentUser,
                    friends = uiState.friends,
                    incomingRequests = uiState.incomingFriendRequests,
                    outgoingRequests = uiState.outgoingFriendRequests,
                    blockedUsers = uiState.blockedUsers,
                    addFriendInput = uiState.addFriendInput,
                    isAddingFriend = uiState.isAddingFriend,
                    isRefreshing = uiState.isRefreshingHome,
                    addFriendFeedback = uiState.addFriendFeedback,
                    addFriendIsError = uiState.addFriendIsError,
                    addFriendBlockedTarget = uiState.addFriendBlockedTarget,
                    onRefresh = onRefresh,
                    onInputChanged = onAddFriendInputChanged,
                    onAddFriendClick = onAddFriendClick,
                    onAcceptRequest = onAcceptFriendRequest,
                    onDeclineRequest = onDeclineFriendRequest,
                    onCancelOutgoingRequest = onCancelOutgoingFriendRequest,
                    onBlockFriend = onBlockFriend,
                    onUnfriendFriend = onUnfriendFriend,
                    onUnblockUser = onUnblockUser,
                    onFriendClick = onOpenPrivateChat,
                    onInspectFriendProfile = onInspectFriendProfile
                )
            }
        }
        }

        // Optional subtle twinkling stars overlay (Settings -> Sparkle Mode)
        if (uiState.sparkleModeEnabled) {
            SparkleStarsOverlay(
                isDarkTheme = uiState.themeMode == AppThemeMode.DARK,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("home_sparkle_overlay")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatsTabContent(
    currentUser: TellmeUser,
    friends: List<TellmeUser>,
    blockedUsers: List<TellmeUser> = emptyList(),
    hiddenRecentChatUids: Set<String>,
    pinnedChatOrder: List<String> = emptyList(),
    chatSearchIndex: Map<String, String>,
    lastMessageTimestamps: Map<String, Long>,
    unreadCounts: Map<String, Int> = emptyMap(),
    incomingGroupInvitesCount: Int,
    callLogs: List<CallLogEntry>,
    isLoadingFriends: Boolean,
    isRefreshing: Boolean = false,
    isOnline: Boolean = true,
    onRefresh: () -> Unit = {},
    onOpenMyProfile: () -> Unit,
    onOpenGroupsTab: () -> Unit,
    onOpenFriendsTab: () -> Unit,
    onFriendClick: (TellmeUser) -> Unit,
    onInspectFriendProfile: (TellmeUser) -> Unit,
    onStartVoiceCallFromLog: (TellmeUser) -> Unit,
    onStartVideoCallFromLog: (TellmeUser) -> Unit,
    onBlockedCallAttempt: (TellmeUser) -> Unit = {},
    onDeleteCallLog: (String) -> Unit,
    onDeleteCallLogs: (Set<String>) -> Unit,
    onDeleteAllCallLogs: () -> Unit,
    onPinOrUnpinChat: (String) -> Unit = {},
    onDeleteRecentChats: (Set<String>, Boolean) -> Unit
) {
    val context = LocalContext.current
    var showCallLogs by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedRecentUids by remember { mutableStateOf(setOf<String>()) }
    var pendingDeleteUids by remember { mutableStateOf<Set<String>?>(null) }
    var deleteMediaWithChat by remember { mutableStateOf(false) }
    var longPressActionFriend by remember { mutableStateOf<TellmeUser?>(null) }
    var callLogPopupPeer by remember { mutableStateOf<TellmeUser?>(null) }
    var isCallLogSelectionMode by remember { mutableStateOf(false) }
    var selectedCallLogIds by remember { mutableStateOf(setOf<String>()) }
    var longPressCallLog by remember { mutableStateOf<CallLogEntry?>(null) }
    var showDeleteAllCallLogsConfirm by remember { mutableStateOf(false) }
    var showDeleteSelectedCallLogsConfirm by remember { mutableStateOf(false) }

    val recentFriends = remember(friends, hiddenRecentChatUids, lastMessageTimestamps) {
        val visible = if (hiddenRecentChatUids.isEmpty()) friends
        else friends.filterNot { it.uid in hiddenRecentChatUids }
        visible.sortedWith(
            compareByDescending<TellmeUser> { lastMessageTimestamps[it.uid] ?: 0L }
                .thenBy { it.username.ifBlank { it.nama }.lowercase() }
        )
    }
    val filteredRecentFriends = remember(recentFriends, searchQuery, chatSearchIndex) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            recentFriends
        } else {
            recentFriends.filter { f ->
                val presenceText = if (f.isVisibleOnline) "online" else "offline"
                val msgBlob = chatSearchIndex[f.uid].orEmpty()
                f.username.lowercase().contains(q) ||
                    f.nama.lowercase().contains(q) ||
                    f.pin.lowercase().contains(q) ||
                    f.email.lowercase().contains(q) ||
                    f.statusText.lowercase().contains(q) ||
                    presenceText.contains(q) ||
                    msgBlob.contains(q)
            }
        }
    }
    val pinnedFriends = remember(filteredRecentFriends, pinnedChatOrder) {
        if (pinnedChatOrder.isEmpty()) emptyList()
        else {
            val orderMap = pinnedChatOrder.withIndex().associate { (idx, uid) -> uid to idx }
            filteredRecentFriends
                .filter { it.uid in orderMap }
                .sortedBy { orderMap[it.uid] ?: Int.MAX_VALUE }
        }
    }
    val unpinnedFriends = remember(filteredRecentFriends, pinnedChatOrder) {
        if (pinnedChatOrder.isEmpty()) filteredRecentFriends
        else {
            val pinnedSet = pinnedChatOrder.toSet()
            filteredRecentFriends.filterNot { it.uid in pinnedSet }
        }
    }

    LaunchedEffect(recentFriends) {
        val validUids = recentFriends.map { it.uid }.toSet()
        if (isSelectionMode) {
            selectedRecentUids = selectedRecentUids.intersect(validUids)
            if (selectedRecentUids.isEmpty() && validUids.isEmpty()) {
                isSelectionMode = false
            }
        }
    }

    BackHandler(enabled = isSelectionMode && !showCallLogs) {
        isSelectionMode = false
        selectedRecentUids = emptySet()
    }

    LaunchedEffect(callLogs) {
        val validIds = callLogs.map { it.id }.toSet()
        if (isCallLogSelectionMode) {
            selectedCallLogIds = selectedCallLogIds.intersect(validIds)
            if (validIds.isEmpty()) {
                isCallLogSelectionMode = false
            }
        }
    }

    BackHandler(enabled = showCallLogs && isCallLogSelectionMode) {
        isCallLogSelectionMode = false
        selectedCallLogIds = emptySet()
    }

    val missedCount = remember(callLogs) {
        callLogs.count { it.direction == CallLogDirection.MISSED }
    }
    var pendingLogCall by remember { mutableStateOf<Pair<TellmeUser, VoipCallType>?>(null) }

    val voicePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingLogCall
        pendingLogCall = null
        if (granted && pending != null) {
            onStartVoiceCallFromLog(pending.first)
        }
    }

    val videoPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val pending = pendingLogCall
        pendingLogCall = null
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micOk && camOk && pending != null) {
            onStartVideoCallFromLog(pending.first)
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .testTag("chats_pull_to_refresh")
    ) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TellmeThemeColors.listBgBrush)
            .navigationBarsPadding()
            .testTag("chats_list"),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item(key = "chats_mode_switcher") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { showCallLogs = false },
                    shape = RoundedCornerShape(16.dp),
                    color = if (!showCallLogs) TellmeSendGreen else TellmeThemeColors.glassCard,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(
                            1.dp,
                            if (!showCallLogs) TellmeSendGreen else TellmeThemeColors.borderGreen,
                            RoundedCornerShape(16.dp)
                        )
                        .testTag("chats_subtab_conversations")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Chat,
                            contentDescription = null,
                            tint = if (!showCallLogs) Color.White else TellmeThemeColors.accentDarkOrMint,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(id = R.string.call_logs_tab_chats),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            ),
                            color = if (!showCallLogs) Color.White else TellmeThemeColors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = { showCallLogs = true },
                    shape = RoundedCornerShape(16.dp),
                    color = if (showCallLogs) TellmeSendGreen else TellmeThemeColors.glassCard,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .border(
                            1.dp,
                            if (showCallLogs) TellmeSendGreen else TellmeThemeColors.borderGreen,
                            RoundedCornerShape(16.dp)
                        )
                        .testTag("chats_subtab_call_logs")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = if (showCallLogs) Color.White else TellmeThemeColors.accentDarkOrMint,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (missedCount > 0) {
                                "${stringResource(id = R.string.call_logs_tab_history)} ($missedCount)"
                            } else {
                                stringResource(id = R.string.call_logs_tab_history)
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            ),
                            color = if (showCallLogs) Color.White else TellmeThemeColors.textPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (showCallLogs) {
            if (callLogs.isEmpty()) {
                item(key = "call_logs_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(id = R.string.call_logs_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TellmeThemeColors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(id = R.string.call_logs_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeThemeColors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                if (isCallLogSelectionMode) {
                    item(key = "call_logs_selection_bar") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .border(1.dp, TellmeSendGreen.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .testTag("call_logs_selection_bar")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        isCallLogSelectionMode = false
                                        selectedCallLogIds = emptySet()
                                    },
                                    modifier = Modifier.testTag("call_logs_cancel_select")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Batal pilih",
                                        tint = TellmeThemeColors.textPrimary
                                    )
                                }
                                Text(
                                    text = "${selectedCallLogIds.size} dipilih",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        val allIds = callLogs.map { it.id }.toSet()
                                        selectedCallLogIds = if (allIds.isNotEmpty() && selectedCallLogIds.containsAll(allIds)) {
                                            emptySet()
                                        } else {
                                            allIds
                                        }
                                    },
                                    modifier = Modifier.testTag("call_logs_select_all")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SelectAll,
                                        contentDescription = "Pilih semua",
                                        tint = TellmeThemeColors.accentDarkOrMint
                                    )
                                }
                                IconButton(
                                    enabled = selectedCallLogIds.isNotEmpty(),
                                    onClick = { showDeleteSelectedCallLogsConfirm = true },
                                    modifier = Modifier.testTag("call_logs_delete_selected")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Hapus terpilih",
                                        tint = if (selectedCallLogIds.isNotEmpty()) TellmeErrorRed else TellmeThemeColors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
                items(items = callLogs, key = { "call_log_${it.id}" }) { log ->
                    val peerFriend = friends.firstOrNull { it.uid == log.peerUid }
                        ?: blockedUsers.firstOrNull { it.uid == log.peerUid }
                        ?: TellmeUser(
                            uid = log.peerUid,
                            username = log.peerName,
                            nama = log.peerName,
                            foto = log.peerFoto
                        )
                    val isPeerBlocked = blockedUsers.any { it.uid == log.peerUid }
                    val isLogSelected = log.id in selectedCallLogIds
                    CallLogListRow(
                        entry = log,
                        isSelectionMode = isCallLogSelectionMode,
                        isSelected = isLogSelected,
                        onToggleSelect = {
                            selectedCallLogIds = if (isLogSelected) {
                                selectedCallLogIds - log.id
                            } else {
                                selectedCallLogIds + log.id
                            }
                        },
                        onLongClick = {
                            if (isCallLogSelectionMode) {
                                selectedCallLogIds = if (isLogSelected) {
                                    selectedCallLogIds - log.id
                                } else {
                                    selectedCallLogIds + log.id
                                }
                            } else {
                                longPressCallLog = log
                            }
                        },
                        onAvatarClick = {
                            if (isCallLogSelectionMode) {
                                selectedCallLogIds = if (isLogSelected) {
                                    selectedCallLogIds - log.id
                                } else {
                                    selectedCallLogIds + log.id
                                }
                            } else if (log.peerUid.isNotBlank()) {
                                callLogPopupPeer = peerFriend
                            }
                        },
                        onCallback = {
                            if (log.peerUid.isNotBlank()) {
                                if (isPeerBlocked) {
                                    onBlockedCallAttempt(peerFriend)
                                } else if (log.callType == VoipCallType.VIDEO) {
                                    val micOk = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    val camOk = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (micOk && camOk) {
                                        onStartVideoCallFromLog(peerFriend)
                                    } else {
                                        pendingLogCall = peerFriend to VoipCallType.VIDEO
                                        videoPermLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.RECORD_AUDIO,
                                                Manifest.permission.CAMERA
                                            )
                                        )
                                    }
                                } else {
                                    val micOk = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (micOk) {
                                        onStartVoiceCallFromLog(peerFriend)
                                    } else {
                                        pendingLogCall = peerFriend to VoipCallType.AUDIO
                                        voicePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            }
                        },
                        onDelete = { onDeleteCallLog(log.id) }
                    )
                    HorizontalDivider(
                        color = TellmeThemeColors.divider,
                        modifier = Modifier.padding(start = 78.dp)
                    )
                }
            }
            return@LazyColumn
        }

        if (incomingGroupInvitesCount > 0) {
            item(key = "group_invites_hint") {
                Surface(
                    onClick = onOpenGroupsTab,
                    shape = RoundedCornerShape(16.dp),
                    color = TellmeThemeColors.softMint,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .border(1.dp, TellmeSendGreen.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .testTag("pending_group_invites_hint")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GroupAdd,
                            contentDescription = null,
                            tint = TellmeSendGreen,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "$incomingGroupInvitesCount undangan grup menunggu persetujuan Anda",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TellmeThemeColors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Lihat",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = TellmeSendGreen
                        )
                    }
                }
            }
        }

        item(key = "recent_chats_header") {
            if (isSelectionMode) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = TellmeThemeColors.softMint,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .border(1.dp, TellmeSendGreen.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .testTag("recent_chats_selection_bar")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                isSelectionMode = false
                                selectedRecentUids = emptySet()
                            },
                            modifier = Modifier.testTag("recent_chats_cancel_select")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Batal pilih",
                                tint = TellmeThemeColors.textPrimary
                            )
                        }
                        Text(
                            text = stringResource(id = R.string.selected_count_format, selectedRecentUids.size),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TellmeThemeColors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val targetUids = filteredRecentFriends.map { it.uid }.toSet()
                                selectedRecentUids = if (targetUids.isNotEmpty() && selectedRecentUids.containsAll(targetUids)) {
                                    emptySet()
                                } else {
                                    targetUids
                                }
                            },
                            modifier = Modifier.testTag("recent_chats_select_all")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SelectAll,
                                contentDescription = stringResource(id = R.string.select_all_action),
                                tint = TellmeThemeColors.accentDarkOrMint
                            )
                        }
                        IconButton(
                            enabled = selectedRecentUids.isNotEmpty(),
                            onClick = { pendingDeleteUids = selectedRecentUids },
                            modifier = Modifier.testTag("recent_chats_delete_selected")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(id = R.string.recent_chat_delete_single),
                                tint = if (selectedRecentUids.isNotEmpty()) TellmeErrorRed else TellmeThemeColors.textSecondary
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(id = R.string.recent_chats_section_title),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            ),
                            color = TellmeTealGreen,
                            modifier = Modifier.testTag("recent_chats_header_text")
                        )
                        if (!isOnline) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFEE2E2)
                            ) {
                                Text(
                                    text = stringResource(id = R.string.status_offline),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color(0xFFB91C1C),
                                    modifier = Modifier
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .testTag("recent_chats_offline_badge")
                                )
                            }
                        }
                    }
                    if (recentFriends.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                isSelectionMode = true
                                selectedRecentUids = emptySet()
                            },
                            modifier = Modifier.testTag("recent_chats_enter_select_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(id = R.string.recent_chat_select_multiple),
                                tint = TellmeTealGreen,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        if (recentFriends.isNotEmpty()) {
            item(key = "recent_chats_search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(id = R.string.recent_chats_search_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = TellmeTealGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("recent_chats_search_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hapus pencarian",
                                    tint = TellmeThemeColors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TellmeThemeColors.accentDarkOrMint,
                        unfocusedBorderColor = TellmeThemeColors.borderGreen,
                        cursorColor = TellmeThemeColors.accentDarkOrMint,
                        focusedContainerColor = TellmeThemeColors.glassCard,
                        unfocusedContainerColor = TellmeThemeColors.glassCard
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("recent_chats_search_input")
                )
            }
        }

        when {
            isLoadingFriends && friends.isEmpty() -> {
                items(count = 4, key = { idx -> "friends_skeleton_$idx" }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(TellmeThemeColors.softMint.copy(alpha = 0.6f))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.45f)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(TellmeThemeColors.softMint.copy(alpha = 0.65f))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.72f)
                                    .height(11.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(TellmeThemeColors.softMint.copy(alpha = 0.42f))
                            )
                        }
                    }
                }
            }

            friends.isEmpty() -> {
                item(key = "friends_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAdd,
                                    contentDescription = null,
                                    tint = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(id = R.string.friends_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TellmeThemeColors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(id = R.string.friends_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeThemeColors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onOpenFriendsTab,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TellmeSendGreen,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Tambah Teman",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            recentFriends.isEmpty() -> {
                item(key = "recent_chats_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(id = R.string.recent_chats_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TellmeThemeColors.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(id = R.string.recent_chats_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeThemeColors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = onOpenFriendsTab,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Buka Tab Teman", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            filteredRecentFriends.isEmpty() -> {
                item(key = "recent_chats_search_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = TellmeThemeColors.textSecondary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${stringResource(id = R.string.recent_chats_search_empty)} \"$searchQuery\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeThemeColors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            else -> {
                if (pinnedFriends.isNotEmpty()) {
                    item(key = "pinned_chats_section_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = TellmeSendGreen,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Chat yang Disematkan",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.4.sp
                                ),
                                color = TellmeSendGreen,
                                modifier = Modifier.testTag("pinned_chats_header")
                            )
                        }
                    }

                    items(items = pinnedFriends, key = { "pin_${it.uid}" }) { friend ->
                        val isSelected = friend.uid in selectedRecentUids
                        val isHighlighted = longPressActionFriend?.uid == friend.uid
                        FriendChatListRow(
                            friend = friend,
                            unreadCount = unreadCounts[friend.uid] ?: 0,
                            isPinned = true,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            isHighlighted = isHighlighted,
                            onClick = {
                                if (isSelectionMode) {
                                    selectedRecentUids = if (isSelected) {
                                        selectedRecentUids - friend.uid
                                    } else {
                                        selectedRecentUids + friend.uid
                                    }
                                    if (selectedRecentUids.isEmpty()) isSelectionMode = false
                                } else {
                                    onFriendClick(friend)
                                }
                            },
                            onLongClick = {
                                if (isSelectionMode) {
                                    selectedRecentUids = selectedRecentUids + friend.uid
                                } else {
                                    longPressActionFriend = friend
                                }
                            },
                            onAvatarClick = {
                                if (isSelectionMode) {
                                    selectedRecentUids = if (isSelected) {
                                        selectedRecentUids - friend.uid
                                    } else {
                                        selectedRecentUids + friend.uid
                                    }
                                    if (selectedRecentUids.isEmpty()) isSelectionMode = false
                                } else {
                                    onInspectFriendProfile(friend)
                                }
                            },
                            onTogglePin = { onPinOrUnpinChat(friend.uid) },
                            onDeleteSingle = {
                                deleteMediaWithChat = false
                                pendingDeleteUids = setOf(friend.uid)
                            },
                            onEnterSelectMode = {
                                isSelectionMode = true
                                selectedRecentUids = setOf(friend.uid)
                            }
                        )
                        HorizontalDivider(
                            color = TellmeThemeColors.divider,
                            modifier = Modifier.padding(start = 80.dp)
                        )
                    }
                }

                if (pinnedFriends.isNotEmpty() && unpinnedFriends.isNotEmpty()) {
                    item(key = "unpinned_chats_section_header") {
                        Text(
                            text = "Semua Chat",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp
                            ),
                            color = TellmeTealGreen,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp)
                        )
                    }
                }

                items(items = unpinnedFriends, key = { it.uid }) { friend ->
                    val isSelected = friend.uid in selectedRecentUids
                    val isHighlighted = longPressActionFriend?.uid == friend.uid
                    FriendChatListRow(
                        friend = friend,
                        unreadCount = unreadCounts[friend.uid] ?: 0,
                        isPinned = false,
                        isSelectionMode = isSelectionMode,
                        isSelected = isSelected,
                        isHighlighted = isHighlighted,
                        onClick = {
                            if (isSelectionMode) {
                                selectedRecentUids = if (isSelected) {
                                    selectedRecentUids - friend.uid
                                } else {
                                    selectedRecentUids + friend.uid
                                }
                                if (selectedRecentUids.isEmpty()) isSelectionMode = false
                            } else {
                                onFriendClick(friend)
                            }
                        },
                        onLongClick = {
                            if (isSelectionMode) {
                                selectedRecentUids = selectedRecentUids + friend.uid
                            } else {
                                longPressActionFriend = friend
                            }
                        },
                        onAvatarClick = {
                            if (isSelectionMode) {
                                selectedRecentUids = if (isSelected) {
                                    selectedRecentUids - friend.uid
                                } else {
                                    selectedRecentUids + friend.uid
                                }
                                if (selectedRecentUids.isEmpty()) isSelectionMode = false
                            } else {
                                onInspectFriendProfile(friend)
                            }
                        },
                        onTogglePin = { onPinOrUnpinChat(friend.uid) },
                        onDeleteSingle = {
                            deleteMediaWithChat = false
                            pendingDeleteUids = setOf(friend.uid)
                        },
                        onEnterSelectMode = {
                            isSelectionMode = true
                            selectedRecentUids = setOf(friend.uid)
                        }
                    )
                    HorizontalDivider(
                        color = TellmeThemeColors.divider,
                        modifier = Modifier.padding(start = 80.dp)
                    )
                }
            }
        }
    }
    }

    val popupPeer = callLogPopupPeer?.let { p -> friends.firstOrNull { it.uid == p.uid } ?: p }
    if (popupPeer != null) {
        AlertDialog(
            onDismissRequest = { callLogPopupPeer = null },
            title = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TellmeUserAvatar(
                        photoUrl = popupPeer.foto,
                        displayName = popupPeer.username.ifBlank { popupPeer.nama },
                        size = 64.dp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = popupPeer.nama.ifBlank { popupPeer.username },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TellmeThemeColors.textPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val popupOnline = popupPeer.isVisibleOnline
                    Text(
                        text = formatLastSeenWhatsApp(
                            isOnline = popupPeer.isOnline,
                            lastSeenMillis = popupPeer.lastSeen,
                            stealthMode = popupPeer.stealthMode
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = if (popupOnline) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (popupOnline) TellmeMintOnline else TellmeThemeColors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        softWrap = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                    )
                }
            },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            callLogPopupPeer = null
                            showCallLogs = false
                            onFriendClick(popupPeer)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TellmeSendGreen,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("call_log_popup_chat_button")
                    ) {
                        Text("Chat", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            callLogPopupPeer = null
                            onInspectFriendProfile(popupPeer)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("call_log_popup_profile_button")
                    ) {
                        Text(
                            text = "Profile",
                            color = TellmeThemeColors.accentDarkOrMint,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { callLogPopupPeer = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    // Long-press quick options menu (Pin / Unpin, Hapus Chat, Pilih Banyak)
    val actionFriend = longPressActionFriend
    if (actionFriend != null) {
        val isActionPinned = actionFriend.uid in pinnedChatOrder
        AlertDialog(
            onDismissRequest = { longPressActionFriend = null },
            title = {
                Text(
                    text = actionFriend.username.ifBlank { actionFriend.nama },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                longPressActionFriend = null
                                onPinOrUnpinChat(actionFriend.uid)
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("longpress_pin_chat_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = TellmeSendGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = if (isActionPinned) "Lepas Sematan" else "Pin Chat",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = TellmeThemeColors.textPrimary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                longPressActionFriend = null
                                deleteMediaWithChat = false
                                pendingDeleteUids = setOf(actionFriend.uid)
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("longpress_delete_chat_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = TellmeErrorRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Hapus Chat",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = TellmeErrorRed
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                longPressActionFriend = null
                                isSelectionMode = true
                                selectedRecentUids = setOf(actionFriend.uid)
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("longpress_multiselect_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = TellmeTealGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(id = R.string.recent_chat_select_multiple),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = TellmeThemeColors.textPrimary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { longPressActionFriend = null }) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }

    val confirmUids = pendingDeleteUids
    if (!confirmUids.isNullOrEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingDeleteUids = null },
            title = {
                Text(
                    text = if (confirmUids.size == 1) {
                        "Hapus chat ini untuk saya?"
                    } else {
                        "Hapus ${confirmUids.size} chat untuk saya?"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Hapus chat ini untuk saya? Semua isi chat dan media akan dihapus permanen dari HP kamu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TellmeThemeColors.textSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (deleteMediaWithChat) {
                            TellmeErrorRed.copy(alpha = 0.08f)
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (deleteMediaWithChat) TellmeErrorRed.copy(alpha = 0.45f) else TellmeThemeColors.divider,
                                RoundedCornerShape(12.dp)
                            )
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { deleteMediaWithChat = true }
                            .testTag("delete_option_include_media")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = deleteMediaWithChat,
                                onClick = { deleteMediaWithChat = true },
                                colors = RadioButtonDefaults.colors(selectedColor = TellmeErrorRed)
                            )
                            Column(modifier = Modifier.padding(start = 4.dp, top = 4.dp)) {
                                Text(
                                    text = "Hapus Semua Termasuk Media yang Sudah di Save",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Semua chat dan media yang sudah tersimpan di perangkat akan ikut terhapus permanen.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TellmeErrorRed
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (!deleteMediaWithChat) {
                            TellmeSendGreen.copy(alpha = 0.1f)
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (!deleteMediaWithChat) TellmeSendGreen.copy(alpha = 0.5f) else TellmeThemeColors.divider,
                                RoundedCornerShape(12.dp)
                            )
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { deleteMediaWithChat = false }
                            .testTag("delete_option_keep_media")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            RadioButton(
                                selected = !deleteMediaWithChat,
                                onClick = { deleteMediaWithChat = false },
                                colors = RadioButtonDefaults.colors(selectedColor = TellmeSendGreen)
                            )
                            Column(modifier = Modifier.padding(start = 4.dp, top = 4.dp)) {
                                Text(
                                    text = "Hapus Chat Saja, Skip Media yang Sudah Tersimpan",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Media yang sudah kamu simpan di perangkat tidak akan dihapus.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                        }
                    }

                    Text(
                        text = "Pertemanan di tab Teman tidak akan terhapus.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TellmeThemeColors.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val removeMedia = deleteMediaWithChat
                        pendingDeleteUids = null
                        isSelectionMode = false
                        selectedRecentUids = emptySet()
                        onDeleteRecentChats(confirmUids, removeMedia)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TellmeErrorRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_delete_recent_chats_button")
                ) {
                    Text("Hapus", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteUids = null }) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }

    val pressedLog = longPressCallLog
    if (pressedLog != null) {
        AlertDialog(
            onDismissRequest = { longPressCallLog = null },
            title = {
                Text(
                    text = pressedLog.peerName.ifBlank { "Log Panggilan" },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                longPressCallLog = null
                                isCallLogSelectionMode = true
                                selectedCallLogIds = setOf(pressedLog.id)
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("call_log_longpress_multiselect_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = TellmeTealGreen,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Pilih beberapa",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = TellmeThemeColors.textPrimary
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                longPressCallLog = null
                                showDeleteAllCallLogsConfirm = true
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("call_log_longpress_delete_all_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = TellmeErrorRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Hapus semua",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = TellmeErrorRed
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { longPressCallLog = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    if (showDeleteSelectedCallLogsConfirm) {
        val countToDelete = selectedCallLogIds.size
        AlertDialog(
            onDismissRequest = { showDeleteSelectedCallLogsConfirm = false },
            title = { Text("Hapus $countToDelete Log Panggilan?") },
            text = { Text("Log panggilan yang dipilih akan dihapus secara permanen.") },
            confirmButton = {
                Button(
                    onClick = {
                        val toDelete = selectedCallLogIds
                        showDeleteSelectedCallLogsConfirm = false
                        isCallLogSelectionMode = false
                        selectedCallLogIds = emptySet()
                        onDeleteCallLogs(toDelete)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed),
                    modifier = Modifier.testTag("call_logs_confirm_delete_selected")
                ) {
                    Text("Hapus", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSelectedCallLogsConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showDeleteAllCallLogsConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllCallLogsConfirm = false },
            title = { Text("Hapus Semua Log Panggilan?") },
            text = { Text("Seluruh riwayat panggilan akan dihapus secara permanen.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAllCallLogsConfirm = false
                        isCallLogSelectionMode = false
                        selectedCallLogIds = emptySet()
                        onDeleteAllCallLogs()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed),
                    modifier = Modifier.testTag("call_logs_confirm_delete_all")
                ) {
                    Text("Hapus Semua", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllCallLogsConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallLogListRow(
    entry: CallLogEntry,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onAvatarClick: () -> Unit,
    onCallback: () -> Unit,
    onDelete: () -> Unit
) {
    val isMissed = entry.direction == CallLogDirection.MISSED
    val dirIcon = when (entry.direction) {
        CallLogDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
        CallLogDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
        CallLogDirection.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
    }
    val dirColor = when (entry.direction) {
        CallLogDirection.INCOMING -> TellmeSendGreen
        CallLogDirection.OUTGOING -> TellmeTealGreen
        CallLogDirection.MISSED -> TellmeErrorRed
    }
    val dirLabel = when (entry.direction) {
        CallLogDirection.INCOMING -> "Masuk"
        CallLogDirection.OUTGOING -> "Keluar"
        CallLogDirection.MISSED -> "Tak terjawab (Misscall)"
    }
    val isVideoEntry = entry.callType == VoipCallType.VIDEO
    val typeLabel = if (isVideoEntry) "Video Call" else "Voice Call"
    val durationLabel = if (entry.durationSec > 0) {
        val m = entry.durationSec / 60
        val s = entry.durationSec % 60
        String.format("%02d:%02d", m, s)
    } else {
        null
    }
    val timeText = remember(entry.timestampMillis) {
        if (entry.timestampMillis <= 0L) {
            "--:--"
        } else {
            val fmt = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault())
            fmt.format(java.util.Date(entry.timestampMillis))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isSelected) {
                    Modifier.background(TellmeSendGreen.copy(alpha = 0.14f))
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) onToggleSelect()
                },
                onLongClick = onLongClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("call_log_row_${entry.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (isSelected) "Terpilih" else "Pilih log",
                tint = if (isSelected) TellmeSendGreen else TellmeThemeColors.textSecondary,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(22.dp)
                    .testTag("call_log_checkbox_${entry.id}")
            )
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onAvatarClick)
                .testTag("call_log_avatar_${entry.id}")
        ) {
            TellmeUserAvatar(
                photoUrl = entry.peerFoto,
                displayName = entry.peerName,
                size = 46.dp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.peerName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isMissed) TellmeErrorRed else TellmeThemeColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = TellmeThemeColors.softMint
                ) {
                    Text(
                        text = typeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TellmeThemeColors.accentDarkOrMint,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = dirIcon,
                    contentDescription = dirLabel,
                    tint = dirColor,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                val detail = buildString {
                    append(dirLabel)
                    if (durationLabel != null) {
                        append(" • ")
                        append(durationLabel)
                    }
                    append(" • ")
                    append(timeText)
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isMissed) TellmeErrorRed else TellmeThemeColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!isSelectionMode) {
            IconButton(
                onClick = onCallback,
                modifier = Modifier.testTag("call_log_callback_${entry.id}")
            ) {
                Icon(
                    imageVector = if (isVideoEntry) Icons.Rounded.Videocam else Icons.Rounded.Call,
                    contentDescription = if (isVideoEntry) "Panggil balik Video Call" else "Panggil balik suara",
                    tint = if (isVideoEntry) TellmeTealGreen else TellmeSendGreen,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Hapus log",
                    tint = TellmeThemeColors.textSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FriendChatListRow(
    friend: TellmeUser,
    unreadCount: Int = 0,
    isPinned: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isHighlighted: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onAvatarClick: () -> Unit,
    onTogglePin: () -> Unit = {},
    onDeleteSingle: () -> Unit = {},
    onEnterSelectMode: () -> Unit = {}
) {
    val friendOnline = friend.isVisibleOnline
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isSelected || isHighlighted) {
                    Modifier.background(TellmeSendGreen.copy(alpha = 0.16f))
                } else {
                    Modifier
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
            .testTag("friend_row_${friend.username}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (isSelected) "Terpilih" else "Pilih chat",
                tint = if (isSelected) TellmeSendGreen else TellmeThemeColors.textSecondary,
                modifier = Modifier
                    .padding(end = 10.dp)
                    .size(22.dp)
                    .testTag("recent_select_indicator_${friend.username}")
            )
        }
        Box(
            contentAlignment = Alignment.BottomEnd,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onAvatarClick)
                .testTag("friend_avatar_${friend.username}")
        ) {
            TellmeUserAvatar(
                photoUrl = friend.foto,
                displayName = friend.username.ifBlank { friend.nama },
                size = 50.dp
            )
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(if (friendOnline) TellmeMintOnline else TellmeOfflineGray)
                    .border(2.dp, Color.White, CircleShape)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = friend.username,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = TellmeThemeColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isPinned) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Disematkan",
                        tint = TellmeSendGreen,
                        modifier = Modifier.size(14.dp)
                    )
                }
                if (unreadCount > 0) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = TellmeErrorRed,
                        modifier = Modifier
                            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                            .testTag("unread_badge_${friend.username}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${friend.nama.ifBlank { friend.username }} • ${if (friendOnline) "Online" else "Offline"}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (friendOnline) TellmeTealGreen else TellmeThemeColors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (friend.statusText.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = friend.statusText,
                    style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                    color = TellmeThemeColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!isSelectionMode) {
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.testTag("recent_chat_menu_${friend.username}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Opsi chat",
                        tint = TellmeTealGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(if (isPinned) "Lepas Sematan" else "Pin Chat") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = null,
                                tint = TellmeSendGreen
                            )
                        },
                        onClick = {
                            showMenu = false
                            onTogglePin()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(id = R.string.recent_chat_select_multiple)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = TellmeSendGreen
                            )
                        },
                        onClick = {
                            showMenu = false
                            onEnterSelectMode()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(id = R.string.recent_chat_delete_single),
                                color = TellmeErrorRed
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = TellmeErrorRed
                            )
                        },
                        onClick = {
                            showMenu = false
                            onDeleteSingle()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupsTabContent(
    groups: List<TellmeGroup>,
    incomingInvites: List<GroupInvite>,
    friends: List<TellmeUser>,
    isCreatingGroup: Boolean,
    onCreateGroup: (String, List<String>) -> Unit,
    onAcceptInvite: (GroupInvite) -> Unit,
    onDeclineInvite: (GroupInvite) -> Unit,
    onOpenGroupChat: (TellmeGroup) -> Unit
) {
    var showCreateGroupDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TellmeThemeColors.listBgBrush)
            .navigationBarsPadding()
            .testTag("groups_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "create_group_action") {
            Surface(
                onClick = { if (!isCreatingGroup) showCreateGroupDialog = true },
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(TellmeThemeColors.actionBrush)
                    .border(1.dp, TellmeThemeColors.glassHighlight, RoundedCornerShape(22.dp))
                    .testTag("create_group_open_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (isCreatingGroup) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Membuat Grup…",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(id = R.string.create_group_button),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }
            }
        }

        if (incomingInvites.isNotEmpty()) {
            item(key = "group_invites_header") {
                Text(
                    text = "${stringResource(id = R.string.group_invites_title)} (${incomingInvites.size})",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = TellmeSendGreen,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            items(items = incomingInvites, key = { "ginv_${it.groupId}" }) { invite ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeSendGreen.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                        .testTag("group_invite_card_${invite.groupId}")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = TellmeThemeColors.softMint,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.GroupAdd,
                                        contentDescription = null,
                                        tint = TellmeSendGreen,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = invite.groupName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Text(
                                    text = "Diundang oleh ${invite.inviterName} • ${invite.memberCount} anggota",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeThemeColors.textSecondary
                                )
                                Text(
                                    text = "Anda hanya dapat masuk ke grup setelah menekan Terima.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TellmeTealGreen
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onDeclineInvite(invite) },
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("decline_group_invite_${invite.groupId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = TellmeErrorRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(id = R.string.friend_request_decline),
                                    color = TellmeErrorRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = { onAcceptInvite(invite) },
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TellmeSendGreen,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("accept_group_invite_${invite.groupId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(id = R.string.friend_request_accept),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "my_groups_header") {
            Text(
                text = "${stringResource(id = R.string.groups_section_title)} (${groups.size})",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                ),
                color = TellmeTealGreen,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
            )
        }

        if (groups.isEmpty()) {
            item(key = "groups_empty") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier.size(58.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Group,
                                    contentDescription = null,
                                    tint = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Belum ada grup aktif",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TellmeThemeColors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Buat grup baru dan undang teman dari friendlist. Teman harus menerima undangan sebelum masuk.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeThemeColors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(items = groups, key = { "grp_${it.groupId}" }) { group ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onOpenGroupChat(group) }
                        .testTag("group_card_${group.groupId}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Group,
                                    contentDescription = group.name,
                                    tint = TellmeSendGreen,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TellmeThemeColors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val detail = buildString {
                                append("${group.memberUids.size} anggota")
                                if (group.pendingInviteUids.isNotEmpty()) {
                                    append(" • ${group.pendingInviteUids.size} diundang")
                                }
                            }
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.labelMedium,
                                color = TellmeThemeColors.textSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Chat,
                            contentDescription = "Buka grup",
                            tint = TellmeTealGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            friends = friends,
            onDismiss = { showCreateGroupDialog = false },
            onConfirmCreate = { groupName, selectedFriendUids ->
                showCreateGroupDialog = false
                onCreateGroup(groupName, selectedFriendUids)
            }
        )
    }
}

@Composable
private fun CreateGroupDialog(
    friends: List<TellmeUser>,
    onDismiss: () -> Unit,
    onConfirmCreate: (String, List<String>) -> Unit
) {
    var groupName by remember { mutableStateOf("") }
    var selectedUids by remember { mutableStateOf(setOf<String>()) }
    val allSelected = friends.isNotEmpty() && selectedUids.size == friends.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(id = R.string.create_group_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it.take(40) },
                    label = { Text("Nama Grup") },
                    placeholder = { Text("Misal: Keluarga Besar") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_name_input")
                )

                Text(
                    text = "Undang Teman dari Friendlist (${friends.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = TellmeTealGreen
                )

                if (friends.isEmpty()) {
                    Text(
                        text = "Friendlist masih kosong. Anda tetap bisa membuat grup dan mengundang teman nanti.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TellmeThemeColors.textSecondary
                    )
                } else {
                    Surface(
                        onClick = {
                            selectedUids = if (allSelected) emptySet()
                            else friends.map { it.uid }.toSet()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = TellmeThemeColors.softMint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(12.dp))
                            .testTag("select_all_friends_checkbox")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = allSelected,
                                onCheckedChange = { checked ->
                                    selectedUids = if (checked) friends.map { it.uid }.toSet() else emptySet()
                                },
                                colors = CheckboxDefaults.colors(checkedColor = TellmeSendGreen)
                            )
                            Text(
                                text = "Pilih Semua Teman (${friends.size})",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = TellmeThemeColors.textPrimary
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(items = friends, key = { it.uid }) { friend ->
                            val isChecked = friend.uid in selectedUids
                            Surface(
                                onClick = {
                                    selectedUids = if (isChecked) selectedUids - friend.uid else selectedUids + friend.uid
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = TellmeThemeColors.glassCard,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(12.dp))
                                    .testTag("invite_friend_checkbox_${friend.username}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            selectedUids = if (checked) selectedUids + friend.uid else selectedUids - friend.uid
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = TellmeSendGreen)
                                    )
                                    TellmeUserAvatar(
                                        photoUrl = friend.foto,
                                        displayName = friend.username.ifBlank { friend.nama },
                                        size = 32.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = friend.username.ifBlank { friend.nama },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TellmeThemeColors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmCreate(groupName.trim(), selectedUids.toList()) },
                enabled = groupName.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = TellmeSendGreen),
                modifier = Modifier.testTag("confirm_create_group_button")
            ) {
                Text(
                    text = if (selectedUids.isEmpty()) "Buat Grup" else "Buat & Undang (${selectedUids.size})",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(id = R.string.confirm_cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FriendsTabContent(
    currentUser: TellmeUser,
    friends: List<TellmeUser>,
    incomingRequests: List<FriendRequest>,
    outgoingRequests: List<OutgoingFriendRequest> = emptyList(),
    blockedUsers: List<TellmeUser>,
    addFriendInput: String,
    isAddingFriend: Boolean,
    isRefreshing: Boolean = false,
    addFriendFeedback: String?,
    addFriendIsError: Boolean,
    addFriendBlockedTarget: TellmeUser? = null,
    onRefresh: () -> Unit = {},
    onInputChanged: (String) -> Unit,
    onAddFriendClick: () -> Unit,
    onAcceptRequest: (FriendRequest) -> Unit,
    onDeclineRequest: (FriendRequest) -> Unit,
    onCancelOutgoingRequest: (OutgoingFriendRequest) -> Unit = {},
    onBlockFriend: (TellmeUser) -> Unit,
    onUnfriendFriend: (TellmeUser) -> Unit = {},
    onUnblockUser: (TellmeUser) -> Unit,
    onFriendClick: (TellmeUser) -> Unit,
    onInspectFriendProfile: (TellmeUser) -> Unit
) {
    val context = LocalContext.current
    var copiedBanner by remember { mutableStateOf(false) }
    var friendPendingBlock by remember { mutableStateOf<TellmeUser?>(null) }
    var friendPendingUnfriend by remember { mutableStateOf<TellmeUser?>(null) }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .testTag("friends_pull_to_refresh")
    ) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TellmeThemeColors.listBgBrush)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "my_pin_banner") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                shadowElevation = 5.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(TellmeThemeColors.headerBrush)
                    .border(1.dp, TellmeThemeColors.glassHighlight, RoundedCornerShape(22.dp))
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${stringResource(id = R.string.my_pin_banner_label)} • ${currentUser.username}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = currentUser.pin,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 4.sp
                            ),
                            color = Color.White
                        )
                        if (copiedBanner) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(id = R.string.pin_copied_message),
                                style = MaterialTheme.typography.labelSmall,
                                color = TellmeMintOnline
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            copyPinToClipboard(context, currentUser.pin)
                            copiedBanner = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Salin PIN",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            sharePinIntent(context, currentUser.username, currentUser.pin)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Bagikan PIN",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        item(key = "add_friend_card") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = TellmeThemeColors.glassCard,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(id = R.string.add_friend_title),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = TellmeThemeColors.accentDarkOrMint
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = addFriendInput,
                        onValueChange = onInputChanged,
                        placeholder = {
                            Text(stringResource(id = R.string.add_friend_placeholder))
                        },
                        singleLine = true,
                        enabled = !isAddingFriend,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { onAddFriendClick() }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TellmeThemeColors.accentDarkOrMint,
                            cursorColor = TellmeThemeColors.accentDarkOrMint
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_friend_input")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        onClick = { if (!isAddingFriend) onAddFriendClick() },
                        enabled = !isAddingFriend,
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Transparent,
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(TellmeThemeColors.actionBrush)
                            .border(1.dp, TellmeThemeColors.glassHighlight, RoundedCornerShape(24.dp))
                            .testTag("add_friend_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            if (isAddingFriend) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Mengirim Permintaan…", color = Color.White)
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(id = R.string.add_friend_button),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    if (!addFriendFeedback.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (addFriendIsError) {
                                TellmeErrorRed.copy(alpha = 0.1f)
                            } else {
                                TellmeThemeColors.softMint
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (addFriendIsError) {
                                            Icons.Rounded.ErrorOutline
                                        } else {
                                            Icons.Rounded.CheckCircle
                                        },
                                        contentDescription = null,
                                        tint = if (addFriendIsError) TellmeErrorRed else TellmeSendGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = addFriendFeedback,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (addFriendIsError) {
                                            TellmeErrorRed
                                        } else {
                                            TellmeThemeColors.accentDarkOrMint
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (addFriendBlockedTarget != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Button(
                                        onClick = { onUnblockUser(addFriendBlockedTarget) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = TellmeSendGreen,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("add_friend_inline_unblock_button")
                                    ) {
                                        Text(
                                            text = "Unblock",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Incoming Friend Requests requiring Recipient Approval
        if (incomingRequests.isNotEmpty()) {
            item(key = "friend_requests_label") {
                Text(
                    text = "${stringResource(id = R.string.friend_requests_title)} (${incomingRequests.size})",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = TellmeSendGreen,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            items(items = incomingRequests, key = { "req_${it.fromUid}" }) { req ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeSendGreen.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                        .testTag("friend_request_card_${req.fromUsername}")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TellmeUserAvatar(
                                photoUrl = req.fromFoto,
                                displayName = req.fromUsername.ifBlank { req.fromNama },
                                size = 44.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = req.fromUsername,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Text(
                                    text = "${req.fromNama} • PIN: ${req.fromPin}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onDeclineRequest(req) },
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("decline_req_${req.fromUsername}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = TellmeErrorRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(id = R.string.friend_request_decline),
                                    color = TellmeErrorRed,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Button(
                                onClick = { onAcceptRequest(req) },
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TellmeSendGreen,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("accept_req_${req.fromUsername}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(id = R.string.friend_request_accept),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Outgoing Pending Friend Requests sent by current user awaiting recipient approval
        if (outgoingRequests.isNotEmpty()) {
            item(key = "pending_friend_requests_label") {
                Text(
                    text = "${stringResource(id = R.string.pending_friend_requests_title)} (${outgoingRequests.size})",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = Color(0xFFD97706),
                    modifier = Modifier
                        .padding(top = 4.dp, start = 4.dp)
                        .testTag("pending_friend_requests_header")
                )
            }

            items(items = outgoingRequests, key = { "pending_req_${it.toUid}" }) { req ->
                val pendingAmber = Color(0xFFD97706)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, pendingAmber.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        .testTag("pending_request_card_${req.toUsername}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TellmeUserAvatar(
                            photoUrl = req.toFoto,
                            displayName = req.toUsername.ifBlank { req.toNama },
                            size = 44.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = req.toUsername,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TellmeThemeColors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subInfo = buildString {
                                if (req.toNama.isNotBlank()) append(req.toNama)
                                if (req.toPin.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append("PIN: ${req.toPin}")
                                }
                            }
                            if (subInfo.isNotBlank()) {
                                Text(
                                    text = subInfo,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeThemeColors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = pendingAmber.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = pendingAmber,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(id = R.string.pending_friend_request_badge),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = pendingAmber
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = { onCancelOutgoingRequest(req) },
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cancel_pending_req_${req.toUsername}")
                        ) {
                            Text(
                                text = stringResource(id = R.string.pending_friend_request_cancel),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TellmeErrorRed
                            )
                        }
                    }
                }
            }
        }

        if (friends.isNotEmpty()) {
            item(key = "friends_list_label") {
                Text(
                    text = "${stringResource(id = R.string.friends_section_title)} (${friends.size})",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = TellmeTealGreen,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                )
            }

            items(items = friends, key = { "friend_card_${it.uid}" }) { friend ->
                val friendOnline = friend.isVisibleOnline
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onFriendClick(friend) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                contentAlignment = Alignment.BottomEnd,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onInspectFriendProfile(friend) }
                            ) {
                                TellmeUserAvatar(
                                    photoUrl = friend.foto,
                                    displayName = friend.username.ifBlank { friend.nama },
                                    size = 56.dp
                                )
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (friendOnline) TellmeMintOnline else TellmeOfflineGray
                                        )
                                        .border(2.dp, Color.White, CircleShape)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = friend.username.ifBlank { friend.nama },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TellmeThemeColors.textPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = formatLastSeenWhatsApp(
                                    isOnline = friend.isOnline,
                                    lastSeenMillis = friend.lastSeen,
                                    stealthMode = friend.stealthMode
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 12.sp,
                                    fontWeight = if (friendOnline) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (friendOnline) TellmeMintOnline else TellmeThemeColors.textSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                softWrap = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp)
                            )
                            val subInfo = buildString {
                                if (friend.nama.isNotBlank()) append(friend.nama)
                                if (friend.pin.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append("PIN: ${friend.pin}")
                                }
                            }
                            if (subInfo.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = subInfo,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeThemeColors.textSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                )
                            }
                            if (friend.statusText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = friend.statusText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                                    color = TellmeThemeColors.textSecondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = TellmeThemeColors.divider)
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = { onFriendClick(friend) },
                                shape = RoundedCornerShape(12.dp),
                                color = TellmeThemeColors.softMint,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("friend_chat_${friend.username}")
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Chat,
                                        contentDescription = "Chat",
                                        tint = TellmeThemeColors.accentDarkOrMint,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Chat",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = TellmeThemeColors.accentDarkOrMint,
                                        maxLines = 1
                                    )
                                }
                            }

                            Surface(
                                onClick = { friendPendingUnfriend = friend },
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFD97706).copy(alpha = 0.14f),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("friend_unfriend_${friend.username}")
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonRemove,
                                        contentDescription = "Hapus Pertemanan",
                                        tint = Color(0xFFD97706),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Unfriend",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color(0xFFD97706),
                                        maxLines = 1
                                    )
                                }
                            }

                            Surface(
                                onClick = { friendPendingBlock = friend },
                                shape = RoundedCornerShape(12.dp),
                                color = TellmeErrorRed.copy(alpha = 0.13f),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("friend_block_${friend.username}")
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Block,
                                        contentDescription = stringResource(id = R.string.block_user_action),
                                        tint = TellmeErrorRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Blokir",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = TellmeErrorRed,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Blocked Users Management
        if (blockedUsers.isNotEmpty()) {
            item(key = "blocked_users_label") {
                Text(
                    text = "${stringResource(id = R.string.blocked_users_title)} (${blockedUsers.size})",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = TellmeErrorRed,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                )
            }

            items(items = blockedUsers, key = { "blocked_${it.uid}" }) { blocked ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeErrorRed.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = null,
                            tint = TellmeErrorRed,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = blocked.username.ifBlank { blocked.nama },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TellmeThemeColors.textPrimary
                            )
                            Text(
                                text = "Diblokir",
                                style = MaterialTheme.typography.labelSmall,
                                color = TellmeErrorRed
                            )
                        }
                        TextButton(
                            onClick = { onUnblockUser(blocked) },
                            modifier = Modifier.testTag("unblock_${blocked.username}")
                        ) {
                            Text(
                                text = stringResource(id = R.string.unblock_user_action),
                                color = TellmeSendGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
    }

    val targetToBlock = friendPendingBlock
    if (targetToBlock != null) {
        AlertDialog(
            onDismissRequest = { friendPendingBlock = null },
            title = { Text("Blokir ${targetToBlock.username}?") },
            text = {
                Text("Pengguna ini akan dipindahkan ke daftar blokir. Status pertemanan tetap tersimpan dan otomatis kembali saat blokir dibuka.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        friendPendingBlock = null
                        onBlockFriend(targetToBlock)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed)
                ) {
                    Text(stringResource(id = R.string.block_user_action), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { friendPendingBlock = null }) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }

    val targetToUnfriend = friendPendingUnfriend
    if (targetToUnfriend != null) {
        AlertDialog(
            onDismissRequest = { friendPendingUnfriend = null },
            title = { Text("Hapus pertemanan dengan ${targetToUnfriend.username}?") },
            text = {
                Text("Pertemanan akan dihapus dari daftar temanmu dan juga dari daftar teman ${targetToUnfriend.username}.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        friendPendingUnfriend = null
                        onUnfriendFriend(targetToUnfriend)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                    modifier = Modifier.testTag("confirm_unfriend_btn")
                ) {
                    Text("Unfriend", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { friendPendingUnfriend = null }) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }
}
