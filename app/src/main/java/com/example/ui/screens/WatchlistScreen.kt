package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.alerts.NetflixAlertNotifier
import com.example.data.firebase.onGoogleSignInClicked
import com.example.data.model.AppDisplayPreferences
import com.example.data.model.CustomWatchlist
import com.example.data.model.CustomWatchlistKind
import com.example.data.model.MediaType
import com.example.data.model.NetflixCountryCatalog
import com.example.data.model.RottenTomatoesRating
import com.example.data.model.SharedWatchlistPayload
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.example.data.model.WatchlistMediaScope
import com.example.data.model.WatchlistSortMode
import com.example.data.repository.WatchlistStorageMode
import com.example.ui.components.AssignCustomListsDialog
import com.example.ui.components.CreateWatchlistDialog
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.ImdbRatingPill
import com.example.ui.components.MediaTypeBadge
import com.example.ui.components.NextWatchSection
import com.example.ui.components.PasteWatchlistLinkDialog
import com.example.ui.components.PersonalizedRecommendationsSection
import com.example.ui.components.RateTitleDialog
import com.example.ui.components.RottenTomatoesPill
import com.example.ui.components.ShareWatchlistDialog
import com.example.ui.components.TitleListSkeleton
import com.example.ui.components.TitlePosterThumbnail
import com.example.ui.components.luxuryHairlineBorder
import com.example.ui.components.sPenHoverGlow
import com.example.ui.viewmodel.NextWatchUiState
import com.example.ui.viewmodel.RecommendationsUiState
import com.example.ui.viewmodel.WatchlistCollectionSelection
import com.example.ui.viewmodel.WatchlistFilter
import com.example.ui.viewmodel.WatchlistUiState

@Composable
fun WatchlistAuthScreen(
    onUseOnThisPhone: () -> Unit,
    onAuthSuccess: () -> Unit,
    isGoogleSignInAvailable: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    val surfaceLow = MaterialTheme.colorScheme.surfaceContainerLow
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 112.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = surfaceLow,
                border = luxuryHairlineBorder(highlighted = true)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_atlas_hero_1796351580585),
                            contentDescription = stringResource(R.string.hero_banner_cd),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Black.copy(alpha = 0.45f),
                                            surfaceLow
                                        )
                                    )
                                )
                        )
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .padding(16.dp)
                                    .size(30.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.auth_watchlist_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.auth_watchlist_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        if (authError != null) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    text = authError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Button(
                            onClick = onUseOnThisPhone,
                            enabled = !isSigningIn,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("local_watchlist_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.watchlist_use_on_phone),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        if (isGoogleSignInAvailable) {
                            OutlinedButton(
                                onClick = {
                                    isSigningIn = true
                                    authError = null
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onAuthSuccess = {
                                            isSigningIn = false
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isSigningIn = false
                                            authError = msg
                                        },
                                        onAuthCancelled = {
                                            isSigningIn = false
                                            authError = context.getString(R.string.auth_cancelled_message)
                                        }
                                    )
                                },
                                enabled = !isSigningIn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("google_sign_in_button"),
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.secondary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudSync,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.auth_sign_in_google),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.watchlist_setup_footer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WatchlistScreen(
    uiState: WatchlistUiState,
    storageMode: WatchlistStorageMode,
    isGoogleSignInAvailable: Boolean,
    displayPreferences: AppDisplayPreferences,
    sortMode: WatchlistSortMode,
    nextWatchState: NextWatchUiState,
    customWatchlists: List<CustomWatchlist>,
    selectedCollection: WatchlistCollectionSelection,
    selectedFilter: WatchlistFilter,
    isCheckingAlerts: Boolean,
    checkProgressText: String?,
    homeCountryCode: String,
    watchlistRatings: Map<String, RottenTomatoesRating>,
    recommendationsState: RecommendationsUiState,
    savedTitleIds: Set<String>,
    userDisplayLabel: String?,
    onSelectCollection: (WatchlistCollectionSelection) -> Unit,
    onCreateGenreWatchlist: (String, WatchlistMediaScope, String) -> Unit,
    onCreateRatedWatchedWatchlist: (String, WatchlistMediaScope, Double?) -> Unit,
    onDeleteCustomWatchlist: (CustomWatchlist) -> Unit,
    onRateItem: (WatchlistItem, Double?, Boolean) -> Unit,
    onToggleItemInCustomList: (WatchlistItem, String) -> Unit,
    onFilterSelected: (WatchlistFilter) -> Unit,
    onSortModeSelected: (WatchlistSortMode) -> Unit,
    onLoadNextWatch: (WatchlistItem, Boolean) -> Unit,
    onOpenDisplaySettings: () -> Unit,
    onCheckAlertsNow: () -> Unit,
    onEnsureRecommendations: () -> Unit,
    onRefreshRecommendations: () -> Unit,
    onTitleClick: (WatchlistItem) -> Unit,
    onRecommendationClick: (StreamingTitle) -> Unit,
    onSaveRecommendation: (StreamingTitle) -> Unit,
    onToggleAlert: (WatchlistItem) -> Unit,
    onToggleWatched: (WatchlistItem) -> Unit,
    onRemoveItem: (WatchlistItem) -> Unit,
    onImportSharedList: (SharedWatchlistPayload) -> Unit,
    onSignOutClick: () -> Unit,
    onRetryWatchlist: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isSyncingGoogle by remember { mutableStateOf(false) }
    var googleSyncError by remember { mutableStateOf<String?>(null) }

    var showCreateListDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showPasteLinkDialog by remember { mutableStateOf(false) }
    var ratingTargetItem by remember { mutableStateOf<WatchlistItem?>(null) }
    var assignListsTargetItem by remember { mutableStateOf<WatchlistItem?>(null) }
    var selectedGenreFilter by remember { mutableStateOf<String?>(null) }
    var selectedNextWatchId by remember { mutableStateOf<String?>(null) }

    var hasNotificationPermission by remember {
        mutableStateOf(NetflixAlertNotifier.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    val allItems = (uiState as? WatchlistUiState.Success)?.items.orEmpty()
    val discoveredGenres = remember(allItems) {
        allItems.flatMap { it.genres }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sorted()
    }
    val watchedItems = remember(allItems) {
        allItems.filter { it.watched }
    }
    val activeNextWatchItem = remember(watchedItems, selectedNextWatchId) {
        watchedItems.firstOrNull { (it.id.ifBlank { it.titleId }) == selectedNextWatchId }
            ?: watchedItems.firstOrNull()
    }

    val watchlistSignature = remember(allItems) {
        allItems.map { it.titleId.ifBlank { it.id } }.sorted().joinToString("|")
    }
    LaunchedEffect(watchlistSignature, homeCountryCode, displayPreferences.effectiveWatchlistRecommendations) {
        if (allItems.isNotEmpty() && displayPreferences.effectiveWatchlistRecommendations) {
            onEnsureRecommendations()
        }
    }

    LaunchedEffect(activeNextWatchItem?.titleId, homeCountryCode, displayPreferences.effectiveNextWatchSuggestions) {
        val target = activeNextWatchItem
        if (target != null && displayPreferences.effectiveNextWatchSuggestions) {
            onLoadNextWatch(target, false)
        }
    }

    val activeCustomList: CustomWatchlist? = remember(selectedCollection, customWatchlists) {
        (selectedCollection as? WatchlistCollectionSelection.Custom)?.let { sel ->
            customWatchlists.firstOrNull { it.id == sel.listId }
        }
    }
    val assignableCustomWatchlists = remember(customWatchlists) {
        customWatchlists.filter { it.resolvedKind() != CustomWatchlistKind.RATED_WATCHED }
    }

    val collectionItems = remember(allItems, selectedCollection, activeCustomList) {
        when (selectedCollection) {
            WatchlistCollectionSelection.All -> allItems
            WatchlistCollectionSelection.Movies -> allItems.filter { it.resolvedMediaType() == MediaType.MOVIE }
            WatchlistCollectionSelection.Series -> allItems.filter { it.resolvedMediaType() == MediaType.SERIES }
            is WatchlistCollectionSelection.Custom -> {
                val list = activeCustomList ?: return@remember allItems
                allItems.filter { list.matches(it) }
            }
        }
    }

    val filteredItems = remember(
        collectionItems,
        selectedFilter,
        activeCustomList,
        selectedGenreFilter,
        sortMode,
        displayPreferences.showWatchlistAutoSort
    ) {
        val statusFiltered = if (activeCustomList?.resolvedKind() == CustomWatchlistKind.RATED_WATCHED) {
            collectionItems
        } else {
            when (selectedFilter) {
                WatchlistFilter.ALL -> collectionItems.filter { !it.watched }
                WatchlistFilter.ON_NETFLIX -> collectionItems.filter { it.availableCountryCodes.isNotEmpty() && !it.watched }
                WatchlistFilter.WAITING -> collectionItems.filter { it.availableCountryCodes.isEmpty() && !it.watched }
                WatchlistFilter.WATCHED -> collectionItems.filter { it.watched }
            }
        }

        val activeGenreTarget = if (displayPreferences.showWatchlistAutoSort) {
            selectedGenreFilter?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()
        } else {
            null
        }
        val genreFiltered = if (activeGenreTarget != null) {
            statusFiltered.filter { item ->
                item.genres.any { it.trim().equals(activeGenreTarget, ignoreCase = true) }
            }
        } else {
            statusFiltered
        }

        val effectiveSort = when {
            activeCustomList?.resolvedKind() == CustomWatchlistKind.RATED_WATCHED && sortMode == WatchlistSortMode.DEFAULT ->
                WatchlistSortMode.MY_RATING
            else -> sortMode
        }

        when (effectiveSort) {
            WatchlistSortMode.DEFAULT -> genreFiltered
            WatchlistSortMode.MY_RATING -> genreFiltered.sortedWith(
                compareByDescending<WatchlistItem> { it.resolvedUserRating() ?: -1.0 }
                    .thenByDescending { it.imdbScore ?: 0.0 }
                    .thenBy { it.title.lowercase() }
            )
            WatchlistSortMode.IMDB_RATING -> genreFiltered.sortedWith(
                compareByDescending<WatchlistItem> { it.imdbScore ?: -1.0 }
                    .thenByDescending { it.resolvedUserRating() ?: -1.0 }
                    .thenBy { it.title.lowercase() }
            )
            WatchlistSortMode.GENRE -> genreFiltered.sortedWith(
                compareBy<WatchlistItem> { it.genres.firstOrNull()?.trim()?.lowercase() ?: "zzz" }
                    .thenByDescending { it.resolvedUserRating() ?: -1.0 }
                    .thenByDescending { it.imdbScore ?: 0.0 }
                    .thenBy { it.title.lowercase() }
            )
        }
    }

    val activeListTitle = remember(selectedCollection, activeCustomList) {
        when (selectedCollection) {
            WatchlistCollectionSelection.All -> "My Watchlist"
            WatchlistCollectionSelection.Movies -> "Movies Watchlist"
            WatchlistCollectionSelection.Series -> "Series Watchlist"
            is WatchlistCollectionSelection.Custom -> activeCustomList?.name ?: "Custom Watchlist"
        }
    }
    val activeListSubtitle = remember(selectedCollection, activeCustomList) {
        when (selectedCollection) {
            WatchlistCollectionSelection.All -> "All saved movies & series"
            WatchlistCollectionSelection.Movies -> "Movies only"
            WatchlistCollectionSelection.Series -> "TV series only"
            is WatchlistCollectionSelection.Custom -> activeCustomList?.subtitleDescription()
        }
    }
    val activeListMediaScope = remember(selectedCollection, activeCustomList) {
        when (selectedCollection) {
            WatchlistCollectionSelection.All -> WatchlistMediaScope.ALL
            WatchlistCollectionSelection.Movies -> WatchlistMediaScope.MOVIE
            WatchlistCollectionSelection.Series -> WatchlistMediaScope.SERIES
            is WatchlistCollectionSelection.Custom -> activeCustomList?.resolvedMediaScope() ?: WatchlistMediaScope.ALL
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp),
            contentPadding = PaddingValues(bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header + Storage Mode / Account bar
            item(key = "watchlist_header") {
                val isCloudSynced = storageMode == WatchlistStorageMode.GOOGLE_CLOUD
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(start = 16.dp, end = 16.dp, top = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isCloudSynced) {
                                Icons.Rounded.CloudDone
                            } else {
                                Icons.Rounded.PhoneAndroid
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isCloudSynced) {
                                    R.string.watchlist_mode_cloud_eyebrow
                                } else {
                                    R.string.watchlist_mode_local_eyebrow
                                }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            letterSpacing = 1.8.sp
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.watchlist_header),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (isCloudSynced && !userDisplayLabel.isNullOrBlank()) {
                                    stringResource(R.string.auth_signed_in_as, userDisplayLabel)
                                } else {
                                    stringResource(R.string.watchlist_local_subtitle_label)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = onOpenDisplaySettings,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("watchlist_display_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = stringResource(R.string.display_settings_cd),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }

                            if (isCloudSynced) {
                                IconButton(
                                    onClick = onSignOutClick,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("watchlist_sign_out_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = stringResource(R.string.auth_sign_out_cd),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else if (isGoogleSignInAvailable) {
                                FilledTonalButton(
                                    onClick = {
                                        isSyncingGoogle = true
                                        googleSyncError = null
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onAuthSuccess = {
                                                isSyncingGoogle = false
                                            },
                                            onAuthError = { msg ->
                                                isSyncingGoogle = false
                                                googleSyncError = msg
                                            },
                                            onAuthCancelled = {
                                                isSyncingGoogle = false
                                                googleSyncError = context.getString(R.string.auth_cancelled_message)
                                            }
                                        )
                                    },
                                    enabled = !isSyncingGoogle,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("watchlist_connect_google_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface
                                    ),
                                    border = BorderStroke(
                                        0.85.dp,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    if (isSyncingGoogle) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = MaterialTheme.colorScheme.secondary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudSync,
                                            contentDescription = stringResource(R.string.watchlist_connect_google_cd),
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.watchlist_connect_google_cta),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (googleSyncError != null && !isCloudSynced) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = googleSyncError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.watchlist_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Notification Permission Prompt Banner (Android 13+)
            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item(key = "notification_permission_banner") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.watchlist_enable_notifications_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = stringResource(R.string.watchlist_enable_notifications_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Button(
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("request_notifications_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.watchlist_enable_notifications_cta),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            // Live Monitor + Manual Check Bar
            item(key = "alert_monitor_bar") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = luxuryHairlineBorder(highlighted = true)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = checkProgressText ?: stringResource(R.string.watchlist_background_active),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            FilledTonalButton(
                                onClick = onCheckAlertsNow,
                                enabled = !isCheckingAlerts && allItems.any { it.alertEnabled && !it.watched },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("watchlist_check_alerts_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                border = BorderStroke(
                                    0.75.dp,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)
                                ),
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 9.dp)
                            ) {
                                if (isCheckingAlerts) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = MaterialTheme.colorScheme.secondary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        if (isCheckingAlerts) R.string.watchlist_checking else R.string.watchlist_check_now
                                    ),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        if (isCheckingAlerts) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = MaterialTheme.colorScheme.secondary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        }
                    }
                }
            }

            // Watchlists & Genre/Rated Collections Bar + Share Action
            item(key = "watchlist_collections") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "col_all") {
                            val selected = selectedCollection == WatchlistCollectionSelection.All
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCollection(WatchlistCollectionSelection.All) },
                                label = {
                                    Text("${stringResource(R.string.watchlist_collection_all)} (${allItems.size})")
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("collection_all"),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            )
                        }
                        item(key = "col_movies") {
                            val selected = selectedCollection == WatchlistCollectionSelection.Movies
                            val count = allItems.count { it.resolvedMediaType() == MediaType.MOVIE }
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCollection(WatchlistCollectionSelection.Movies) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Movie, null, modifier = Modifier.size(16.dp))
                                },
                                label = {
                                    Text("${stringResource(R.string.watchlist_collection_movies)} ($count)")
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("collection_movies"),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            )
                        }
                        item(key = "col_series") {
                            val selected = selectedCollection == WatchlistCollectionSelection.Series
                            val count = allItems.count { it.resolvedMediaType() == MediaType.SERIES }
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCollection(WatchlistCollectionSelection.Series) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Tv, null, modifier = Modifier.size(16.dp))
                                },
                                label = {
                                    Text("${stringResource(R.string.watchlist_collection_series)} ($count)")
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("collection_series"),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            )
                        }
                        items(customWatchlists, key = { "custom_${it.id}" }) { customList ->
                            val selected = (selectedCollection as? WatchlistCollectionSelection.Custom)?.listId == customList.id
                            val matchCount = allItems.count { customList.matches(it) }
                            val icon = when (customList.resolvedKind()) {
                                CustomWatchlistKind.RATED_WATCHED -> Icons.Rounded.Star
                                CustomWatchlistKind.CUSTOM -> Icons.Rounded.Bookmark
                                CustomWatchlistKind.GENRE -> Icons.Rounded.Category
                            }
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCollection(WatchlistCollectionSelection.Custom(customList.id)) },
                                leadingIcon = {
                                    Icon(icon, null, modifier = Modifier.size(16.dp))
                                },
                                label = {
                                    Text("${customList.name} ($matchCount)")
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("collection_custom_${customList.id}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            )
                        }
                        item(key = "col_new_list") {
                            FilledTonalButton(
                                onClick = { showCreateListDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("watchlist_new_list_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.watchlist_new_list_cta),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                        item(key = "col_import_link") {
                            OutlinedButton(
                                onClick = { showPasteLinkDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                border = BorderStroke(
                                    0.85.dp,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("watchlist_import_link_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = stringResource(R.string.watchlist_import_link_cd),
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.watchlist_import_link_cta),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    // Active Collection Bar with Share + Delete Custom List
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = luxuryHairlineBorder()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeListTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                activeListSubtitle?.let { sub ->
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { showShareDialog = true },
                                    enabled = filteredItems.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    border = BorderStroke(
                                        0.85.dp,
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("watchlist_share_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = stringResource(R.string.watchlist_share_cd),
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.watchlist_share_cta),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                if (activeCustomList != null) {
                                    IconButton(
                                        onClick = { onDeleteCustomWatchlist(activeCustomList) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("watchlist_delete_custom_list")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.watchlist_delete_list_cd),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Status Filter Chips Row (hidden when viewing a Rated Watched list which is already watched-only)
            if (activeCustomList?.resolvedKind() != CustomWatchlistKind.RATED_WATCHED) {
                item(key = "watchlist_filters") {
                    val counts = mapOf(
                        WatchlistFilter.ALL to collectionItems.count { !it.watched },
                        WatchlistFilter.ON_NETFLIX to collectionItems.count { it.availableCountryCodes.isNotEmpty() && !it.watched },
                        WatchlistFilter.WAITING to collectionItems.count { it.availableCountryCodes.isEmpty() && !it.watched },
                        WatchlistFilter.WATCHED to collectionItems.count { it.watched }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(WatchlistFilter.entries, key = { it.name }) { filter ->
                            val isSelected = filter == selectedFilter
                            val labelRes = when (filter) {
                                WatchlistFilter.ALL -> R.string.watchlist_filter_all
                                WatchlistFilter.ON_NETFLIX -> R.string.watchlist_filter_available
                                WatchlistFilter.WAITING -> R.string.watchlist_filter_waiting
                                WatchlistFilter.WATCHED -> R.string.watchlist_filter_watched
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = { onFilterSelected(filter) },
                                label = {
                                    Text(
                                        text = "${stringResource(labelRes)} (${counts[filter] ?: 0})",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .sPenHoverGlow(shape = RoundedCornerShape(14.dp))
                                    .testTag("watchlist_filter_${filter.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                                    selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                                )
                            )
                        }
                    }
                }
            }

            // Auto-Sort & Quick Genre Filter Bar (toggleable via Minimal / Detailed view settings)
            if (displayPreferences.showWatchlistAutoSort && allItems.isNotEmpty()) {
                item(key = "watchlist_auto_sort_bar") {
                    WatchlistAutoSortBar(
                        sortMode = sortMode,
                        selectedGenre = selectedGenreFilter,
                        availableGenres = discoveredGenres,
                        onSortModeSelected = onSortModeSelected,
                        onGenreSelected = { selectedGenreFilter = it },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // Watchlist Content
            when (uiState) {
                is WatchlistUiState.Loading -> {
                    item(key = "watchlist_loading") {
                        TitleListSkeleton(
                            count = 4,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                is WatchlistUiState.Error -> {
                    item(key = "watchlist_error") {
                        ErrorStateCard(
                            message = uiState.message,
                            onRetry = onRetryWatchlist,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                is WatchlistUiState.Success -> {
                    if (filteredItems.isEmpty()) {
                        val allMovedToWatched = selectedFilter == WatchlistFilter.ALL &&
                            collectionItems.isNotEmpty() &&
                            collectionItems.all { it.watched }
                        item(key = "watchlist_empty") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = luxuryHairlineBorder()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (allMovedToWatched) {
                                            Icons.Rounded.CheckCircle
                                        } else {
                                            Icons.Rounded.BookmarkBorder
                                        },
                                        contentDescription = null,
                                        tint = if (allMovedToWatched) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = stringResource(
                                            if (allMovedToWatched) {
                                                R.string.watchlist_all_caught_up_title
                                            } else {
                                                R.string.watchlist_empty_title
                                            }
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(
                                            if (allMovedToWatched) {
                                                R.string.watchlist_all_caught_up_subtitle
                                            } else {
                                                R.string.watchlist_empty_subtitle
                                            }
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    if (allMovedToWatched) {
                                        FilledTonalButton(
                                            onClick = { onFilterSelected(WatchlistFilter.WATCHED) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("watchlist_jump_to_watched_button")
                                        ) {
                                            Text(text = stringResource(R.string.watchlist_view_watched_cta))
                                        }
                                    }
                                }
                            }
                        }
                    } else if (sortMode == WatchlistSortMode.GENRE) {
                        val grouped = filteredItems.groupBy { item ->
                            item.genres.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
                                ?.lowercase()
                                ?: ""
                        }
                        grouped.forEach { (genreKey, groupItems) ->
                            val displayGenre = groupItems.firstNotNullOfOrNull { item ->
                                item.genres.firstOrNull()?.trim()?.takeIf { it.isNotBlank() }
                            }.orEmpty()
                            val headerKey = genreKey.ifBlank { "__uncategorized__" }
                            item(key = "genre_hdr_$headerKey") {
                                Text(
                                    text = (displayGenre.ifBlank { stringResource(R.string.watchlist_other_genre) }).uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    letterSpacing = 1.5.sp,
                                    modifier = Modifier.padding(start = 18.dp, end = 16.dp, top = 4.dp)
                                )
                            }
                            items(
                                items = groupItems,
                                key = { it.id.ifBlank { it.titleId } }
                            ) { item ->
                                WatchlistItemCard(
                                    item = item,
                                    rottenTomatoesRating = watchlistRatings[item.titleId.ifBlank { item.id }],
                                    hasCustomLists = assignableCustomWatchlists.isNotEmpty(),
                                    showNextWatchAction = displayPreferences.effectiveNextWatchSuggestions,
                                    onClick = { onTitleClick(item) },
                                    onToggleAlert = { onToggleAlert(item) },
                                    onToggleWatched = {
                                        if (!item.watched) {
                                            onToggleWatched(item)
                                            selectedNextWatchId = item.id.ifBlank { item.titleId }
                                            ratingTargetItem = item.copy(watched = true)
                                        } else {
                                            onToggleWatched(item)
                                        }
                                    },
                                    onRateClick = { ratingTargetItem = item },
                                    onNextWatchClick = {
                                        selectedNextWatchId = item.id.ifBlank { item.titleId }
                                        onLoadNextWatch(item, false)
                                    },
                                    onAssignListsClick = { assignListsTargetItem = item },
                                    onRemove = { onRemoveItem(item) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    } else {
                        items(
                            items = filteredItems,
                            key = { it.id.ifBlank { it.titleId } }
                        ) { item ->
                            WatchlistItemCard(
                                item = item,
                                rottenTomatoesRating = watchlistRatings[item.titleId.ifBlank { item.id }],
                                hasCustomLists = assignableCustomWatchlists.isNotEmpty(),
                                showNextWatchAction = displayPreferences.effectiveNextWatchSuggestions,
                                onClick = { onTitleClick(item) },
                                onToggleAlert = { onToggleAlert(item) },
                                onToggleWatched = {
                                    if (!item.watched) {
                                        onToggleWatched(item)
                                        selectedNextWatchId = item.id.ifBlank { item.titleId }
                                        ratingTargetItem = item.copy(watched = true)
                                    } else {
                                        onToggleWatched(item)
                                    }
                                },
                                onRateClick = { ratingTargetItem = item },
                                onNextWatchClick = {
                                    selectedNextWatchId = item.id.ifBlank { item.titleId }
                                    onLoadNextWatch(item, false)
                                },
                                onAssignListsClick = { assignListsTargetItem = item },
                                onRemove = { onRemoveItem(item) },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    // Suggested Next Watch Section for Completed (Watched) Movies & Series
                    if (displayPreferences.effectiveNextWatchSuggestions && activeNextWatchItem != null) {
                        item(key = "watchlist_next_watch") {
                            Spacer(modifier = Modifier.height(4.dp))
                            NextWatchSection(
                                state = nextWatchState,
                                selectedSourceName = activeNextWatchItem.title,
                                watchedChoices = watchedItems,
                                savedTitleIds = savedTitleIds,
                                onSelectWatchedSource = { chosen ->
                                    selectedNextWatchId = chosen.id.ifBlank { chosen.titleId }
                                    onLoadNextWatch(chosen, false)
                                },
                                onRefresh = { onLoadNextWatch(activeNextWatchItem, true) },
                                onPickClick = onRecommendationClick,
                                onSavePick = onSaveRecommendation,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    // Personalized AI Watchlist Recommendations Section
                    if (displayPreferences.effectiveWatchlistRecommendations) {
                        item(key = "watchlist_recommendations") {
                            Spacer(modifier = Modifier.height(6.dp))
                            PersonalizedRecommendationsSection(
                                state = recommendationsState,
                                hasWatchlistItems = allItems.isNotEmpty(),
                                savedTitleIds = savedTitleIds,
                                onRefresh = onRefreshRecommendations,
                                onRecommendationClick = onRecommendationClick,
                                onSaveRecommendation = onSaveRecommendation
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateListDialog) {
        CreateWatchlistDialog(
            discoveredGenres = discoveredGenres,
            onCreateGenreList = onCreateGenreWatchlist,
            onCreateRatedWatchedList = onCreateRatedWatchedWatchlist,
            onDismiss = { showCreateListDialog = false }
        )
    }

    if (showShareDialog) {
        ShareWatchlistDialog(
            listTitle = activeListTitle,
            subtitle = activeListSubtitle,
            mediaScope = activeListMediaScope,
            items = filteredItems,
            onDismiss = { showShareDialog = false }
        )
    }

    if (showPasteLinkDialog) {
        PasteWatchlistLinkDialog(
            onDecoded = { payload ->
                showPasteLinkDialog = false
                onImportSharedList(payload)
            },
            onDismiss = { showPasteLinkDialog = false }
        )
    }

    ratingTargetItem?.let { item ->
        RateTitleDialog(
            titleName = item.title,
            initialRating = item.resolvedUserRating(),
            initialWatched = item.watched,
            onSave = { rating, watched ->
                onRateItem(item, rating, watched)
            },
            onDismiss = { ratingTargetItem = null }
        )
    }

    assignListsTargetItem?.let { target ->
        val freshTarget = allItems.firstOrNull { it.id == target.id } ?: target
        AssignCustomListsDialog(
            item = freshTarget,
            customLists = assignableCustomWatchlists,
            onToggleList = { listId -> onToggleItemInCustomList(freshTarget, listId) },
            onDismiss = { assignListsTargetItem = null }
        )
    }
}

@Composable
private fun WatchlistAutoSortBar(
    sortMode: WatchlistSortMode,
    selectedGenre: String?,
    availableGenres: List<String>,
    onSortModeSelected: (WatchlistSortMode) -> Unit,
    onGenreSelected: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var genreMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("watchlist_auto_sort_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            val shape = RoundedCornerShape(12.dp)
            val isActive = sortMode != WatchlistSortMode.DEFAULT
            Surface(
                modifier = Modifier
                    .clip(shape)
                    .clickable { sortMenuExpanded = true }
                    .minimumInteractiveComponentSize()
                    .testTag("watchlist_sort_dropdown"),
                shape = shape,
                color = if (isActive) {
                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    width = if (isActive) 0.9.dp else 0.75.dp,
                    color = if (isActive) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.watchlist_sort_prefix, sortMode.label),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                    )
                    Icon(
                        imageVector = Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                WatchlistSortMode.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = { Text(text = mode.label) },
                        onClick = {
                            sortMenuExpanded = false
                            onSortModeSelected(mode)
                        }
                    )
                }
            }
        }

        if (availableGenres.isNotEmpty()) {
            Box {
                val shape = RoundedCornerShape(12.dp)
                val isActive = !selectedGenre.isNullOrBlank()
                Surface(
                    modifier = Modifier
                        .clip(shape)
                        .clickable { genreMenuExpanded = true }
                        .minimumInteractiveComponentSize()
                        .testTag("watchlist_genre_filter_dropdown"),
                    shape = shape,
                    color = if (isActive) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = if (isActive) 0.9.dp else 0.75.dp,
                        color = if (isActive) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = selectedGenre ?: stringResource(R.string.watchlist_genre_all),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = genreMenuExpanded,
                    onDismissRequest = { genreMenuExpanded = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.watchlist_genre_all)) },
                        onClick = {
                            genreMenuExpanded = false
                            onGenreSelected(null)
                        }
                    )
                    availableGenres.forEach { genre ->
                        DropdownMenuItem(
                            text = { Text(text = genre) },
                            onClick = {
                                genreMenuExpanded = false
                                onGenreSelected(genre)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WatchlistItemCard(
    item: WatchlistItem,
    rottenTomatoesRating: RottenTomatoesRating?,
    hasCustomLists: Boolean,
    showNextWatchAction: Boolean,
    onClick: () -> Unit,
    onToggleAlert: () -> Unit,
    onToggleWatched: () -> Unit,
    onRateClick: () -> Unit,
    onNextWatchClick: () -> Unit,
    onAssignListsClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasNewAlert = item.newlyAvailableCountryCodes.isNotEmpty()
    val availableCount = item.availableCountryCodes.size
    val flagPreview = remember(item.availableCountryCodes) {
        item.availableCountryCodes
            .take(5)
            .joinToString(" ") { NetflixCountryCatalog.findByCode(it).flag }
    }
    val newCountriesLabel = remember(item.newlyAvailableCountryCodes) {
        item.newlyAvailableCountryCodes
            .take(3)
            .joinToString(", ") { code ->
                val c = NetflixCountryCatalog.findByCode(code)
                "${c.flag} ${c.name}"
            }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .sPenHoverGlow(
                shape = MaterialTheme.shapes.medium,
                accentColor = if (hasNewAlert) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
            )
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("watchlist_card_${item.id.ifBlank { item.titleId }}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = luxuryHairlineBorder(highlighted = hasNewAlert)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hasNewAlert) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${stringResource(R.string.watchlist_new_alert_badge)} • $newCountriesLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                TitlePosterThumbnail(
                    posterUrl = item.posterUrl,
                    title = item.title,
                    mediaType = item.resolvedMediaType(),
                    modifier = Modifier
                        .width(68.dp)
                        .aspectRatio(2f / 3f)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        MediaTypeBadge(mediaType = item.resolvedMediaType())
                        item.releaseYear?.let { year ->
                            Text(
                                text = year.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        item.imdbScore?.let { score ->
                            ImdbRatingPill(score = score)
                        }
                        rottenTomatoesRating?.tomatometerPercent?.let { rtScore ->
                            RottenTomatoesPill(
                                scorePercent = rtScore,
                                isCertifiedFresh = rottenTomatoesRating.isCertifiedFresh
                            )
                        }
                        if (item.watched) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer
                            ) {
                                Text(
                                    text = stringResource(R.string.watchlist_watched_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        item.resolvedUserRating()?.let { rating ->
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.watchlist_rated_badge,
                                        WatchlistItem.formatStarRating(rating)
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (item.genres.isNotEmpty()) {
                        Text(
                            text = item.genres.take(3).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Availability Summary Badge
                    if (availableCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.watchlist_streaming_in, availableCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                if (flagPreview.isNotBlank()) {
                                    Text(
                                        text = flagPreview,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.watchlist_not_yet_streaming),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Action Controls Row 1: Alerts + Watched
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onToggleAlert,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("watchlist_alert_toggle_${item.id.ifBlank { item.titleId }}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (item.alertEnabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (item.alertEnabled) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            Color.Transparent
                        },
                        contentColor = if (item.alertEnabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                ) {
                    Icon(
                        imageVector = if (item.alertEnabled) {
                            Icons.Rounded.NotificationsActive
                        } else {
                            Icons.Rounded.NotificationsOff
                        },
                        contentDescription = stringResource(R.string.watchlist_toggle_alert_cd),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (item.alertEnabled) R.string.watchlist_alerts_on else R.string.watchlist_alerts_paused
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onToggleWatched,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("watchlist_watched_toggle_${item.id.ifBlank { item.titleId }}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (item.watched) {
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (item.watched) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)
                        } else {
                            Color.Transparent
                        },
                        contentColor = if (item.watched) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                ) {
                    Icon(
                        imageVector = if (item.watched) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.RadioButtonUnchecked
                        },
                        contentDescription = stringResource(R.string.watchlist_toggle_watched_cd),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (item.watched) R.string.watchlist_watched_badge else R.string.watchlist_mark_watched
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }

            // Action Controls Row 2: Personal Rating + Custom Lists + Remove
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val resolvedRating = item.resolvedUserRating()
                OutlinedButton(
                    onClick = onRateClick,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("watchlist_rate_button_${item.id.ifBlank { item.titleId }}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (resolvedRating != null) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (resolvedRating != null) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                        } else {
                            Color.Transparent
                        },
                        contentColor = if (resolvedRating != null) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = resolvedRating?.let {
                            stringResource(
                                R.string.detail_your_rating_value,
                                WatchlistItem.formatStarRating(it)
                            )
                        } ?: stringResource(R.string.watchlist_rate_cta),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }

                if (item.watched && showNextWatchAction) {
                    IconButton(
                        onClick = onNextWatchClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("watchlist_next_watch_${item.id.ifBlank { item.titleId }}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = stringResource(R.string.next_watch_button_cta),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                if (hasCustomLists) {
                    IconButton(
                        onClick = onAssignListsClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("watchlist_assign_lists_${item.id.ifBlank { item.titleId }}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = stringResource(R.string.watchlist_assign_lists_cd),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("watchlist_remove_${item.id.ifBlank { item.titleId }}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.watchlist_remove_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
