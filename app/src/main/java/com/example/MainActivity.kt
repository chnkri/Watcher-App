package com.example

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.alerts.NetflixAlertNotifier
import com.example.alerts.WatchlistAlertScheduler
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOutUser
import com.example.data.model.RottenTomatoesRating
import com.example.data.model.SharedWatchlistPayload
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.example.data.model.WatchlistShareLinkCodec
import com.example.data.repository.CloudWatchlistDataSource
import com.example.data.repository.LocalWatchlistRepository
import com.example.data.repository.StreamingRepository
import com.example.data.repository.WatchlistRepository
import com.example.ui.components.DisplaySettingsDialog
import com.example.ui.components.HomeRegionPickerDialog
import com.example.ui.components.ImportSharedWatchlistDialog
import com.example.ui.components.LocalLiquidGlassIntensity
import com.example.ui.components.liquidGlassContainerColor
import com.example.ui.components.liquidGlassOverlay
import com.example.ui.components.luxuryHairlineBorder
import com.example.ui.components.sPenHoverGlow
import com.example.widget.WatchlistWidgetProvider
import com.example.widget.WatchlistWidgetStore
import kotlinx.coroutines.launch
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.screens.TitleDetailScreen
import com.example.ui.screens.WatchlistAuthScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.StreamAtlasTheme
import com.example.ui.viewmodel.MovieChatViewModel
import com.example.ui.viewmodel.RecommendationsUiState
import com.example.ui.viewmodel.StreamAtlasViewModel
import com.example.ui.viewmodel.WatchlistCollectionSelection
import com.example.ui.viewmodel.WatchlistFilter
import com.example.ui.viewmodel.WatchlistUiState
import com.example.ui.viewmodel.WatchlistViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.flowOf

private const val ROUTE_SEARCH = "search"
private const val ROUTE_WATCHLIST = "watchlist"
private const val ROUTE_STATS = "stats"
private const val ROUTE_AI_CHAT = "ai_chat"
private const val ROUTE_DETAIL = "title_detail"

class MainActivity : ComponentActivity() {
    private var incomingShareUri by mutableStateOf<Uri?>(null)
    private var openWatchlistRequest by mutableStateOf(false)
    private var incomingWidgetSourceKey by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        NetflixAlertNotifier.ensureChannel(this)
        val openWatchlistInitially =
            intent?.getBooleanExtra(NetflixAlertNotifier.EXTRA_OPEN_WATCHLIST, false) == true
        handleIncomingIntent(intent)

        setContent {
            StreamAtlasApp(
                openWatchlistInitially = openWatchlistInitially,
                incomingShareUri = incomingShareUri,
                onConsumeIncomingShareUri = { incomingShareUri = null },
                openWatchlistRequest = openWatchlistRequest,
                onConsumeOpenWatchlistRequest = { openWatchlistRequest = false },
                incomingWidgetSourceKey = incomingWidgetSourceKey,
                onConsumeIncomingWidgetSourceKey = { incomingWidgetSourceKey = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val dataUri = intent?.data
        if (WatchlistShareLinkCodec.isShareUri(dataUri)) {
            incomingShareUri = dataUri
        }
        val widgetSource = intent?.getStringExtra(WatchlistWidgetProvider.EXTRA_WIDGET_SOURCE_KEY)
        if (!widgetSource.isNullOrBlank()) {
            incomingWidgetSourceKey = widgetSource
            openWatchlistRequest = true
        } else if (intent?.getBooleanExtra(NetflixAlertNotifier.EXTRA_OPEN_WATCHLIST, false) == true) {
            openWatchlistRequest = true
        }
    }
}

@Composable
fun StreamAtlasApp(
    openWatchlistInitially: Boolean = false,
    incomingShareUri: Uri? = null,
    onConsumeIncomingShareUri: () -> Unit = {},
    openWatchlistRequest: Boolean = false,
    onConsumeOpenWatchlistRequest: () -> Unit = {},
    incomingWidgetSourceKey: String? = null,
    onConsumeIncomingWidgetSourceKey: () -> Unit = {},
    streamViewModel: StreamAtlasViewModel = viewModel(),
    movieChatViewModel: MovieChatViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val isFirebaseReady = remember(context) {
        FirebaseApp.getApps(context).isNotEmpty()
    }
    val authFlow = remember(isFirebaseReady) {
        if (isFirebaseReady) Firebase.auth.authStateFlow() else flowOf<FirebaseUser?>(null)
    }
    val currentUser by authFlow.collectAsStateWithLifecycle(
        initialValue = if (isFirebaseReady) Firebase.auth.currentUser else null
    )

    LaunchedEffect(isFirebaseReady) {
        if (isFirebaseReady) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope
            )
        }
    }

    var pendingSharedPayload by remember { mutableStateOf<SharedWatchlistPayload?>(null) }
    var incomingShareError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(incomingShareUri) {
        val uri = incomingShareUri ?: return@LaunchedEffect
        WatchlistShareLinkCodec.decodeFromUri(uri)
            .onSuccess { payload ->
                pendingSharedPayload = payload
            }
            .onFailure { err ->
                incomingShareError = err.localizedMessage ?: "Couldn't open shared watchlist link."
            }
        onConsumeIncomingShareUri()
    }

    val user = currentUser
    val watchlistScopeKey = if (user != null) "cloud_${user.uid}" else "local_device_watchlist"

    key(watchlistScopeKey) {
        val watchlistViewModel: WatchlistViewModel = viewModel(
            key = watchlistScopeKey,
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY]) {
                        "APPLICATION_KEY missing from CreationExtras"
                    }
                    val localRepo = LocalWatchlistRepository(app.applicationContext)
                    if (user != null) {
                        val databaseId = com.example.data.firebase.resolveFirestoreDatabaseId(app)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        WatchlistViewModel(
                            watchlistDataSource = CloudWatchlistDataSource(
                                repository = WatchlistRepository(db),
                                userId = user.uid
                            ),
                            streamingRepository = StreamingRepository.shared,
                            appContext = app.applicationContext,
                            localMigrationSource = localRepo
                        )
                    } else {
                        WatchlistViewModel(
                            watchlistDataSource = localRepo,
                            streamingRepository = StreamingRepository.shared,
                            appContext = app.applicationContext
                        )
                    }
                }
            }
        )

        val activeDisplayPrefs by streamViewModel.displayPreferences.collectAsStateWithLifecycle()

        StreamAtlasTheme(colorTheme = activeDisplayPrefs.colorTheme) {
            StreamAtlasShell(
                streamViewModel = streamViewModel,
                movieChatViewModel = movieChatViewModel,
                currentUser = user,
                isFirebaseReady = isFirebaseReady,
                watchlistViewModel = watchlistViewModel,
                openWatchlistInitially = openWatchlistInitially,
                openWatchlistRequest = openWatchlistRequest,
                onConsumeOpenWatchlistRequest = onConsumeOpenWatchlistRequest,
                incomingWidgetSourceKey = incomingWidgetSourceKey,
                onConsumeIncomingWidgetSourceKey = onConsumeIncomingWidgetSourceKey,
                pendingSharedPayload = pendingSharedPayload,
                onShowSharedPayload = { pendingSharedPayload = it },
                onDismissSharedPayload = { pendingSharedPayload = null },
                incomingShareError = incomingShareError,
                onConsumeIncomingShareError = { incomingShareError = null },
                onSignOut = {
                    streamViewModel.setUseLocalWatchlist(true)
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }
    }
}

@Composable
private fun StreamAtlasShell(
    streamViewModel: StreamAtlasViewModel,
    movieChatViewModel: MovieChatViewModel,
    currentUser: FirebaseUser?,
    isFirebaseReady: Boolean,
    watchlistViewModel: WatchlistViewModel,
    openWatchlistInitially: Boolean,
    openWatchlistRequest: Boolean,
    onConsumeOpenWatchlistRequest: () -> Unit,
    incomingWidgetSourceKey: String?,
    onConsumeIncomingWidgetSourceKey: () -> Unit,
    pendingSharedPayload: SharedWatchlistPayload?,
    onShowSharedPayload: (SharedWatchlistPayload) -> Unit,
    onDismissSharedPayload: () -> Unit,
    incomingShareError: String?,
    onConsumeIncomingShareError: () -> Unit,
    onSignOut: () -> Unit
) {
    val shellContext = LocalContext.current
    val shellScope = rememberCoroutineScope()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_SEARCH

    val searchState by streamViewModel.searchTabState.collectAsStateWithLifecycle()
    val detailState by streamViewModel.detailState.collectAsStateWithLifecycle()
    val homeCountry by streamViewModel.homeCountry.collectAsStateWithLifecycle()
    val recentSearches by streamViewModel.recentSearches.collectAsStateWithLifecycle()
    val useLocalWatchlist by streamViewModel.useLocalWatchlist.collectAsStateWithLifecycle()
    val watchlistSortMode by streamViewModel.watchlistSortMode.collectAsStateWithLifecycle()
    val displayPreferences by streamViewModel.displayPreferences.collectAsStateWithLifecycle()

    val watchlistState by watchlistViewModel.watchlistState.collectAsStateWithLifecycle()
    val customWatchlists by watchlistViewModel.customWatchlists.collectAsStateWithLifecycle()
    val selectedCollection by watchlistViewModel.selectedCollection.collectAsStateWithLifecycle()
    val watchlistFilter by watchlistViewModel.selectedFilter.collectAsStateWithLifecycle()
    val isCheckingAlerts by watchlistViewModel.isCheckingAlerts.collectAsStateWithLifecycle()
    val checkProgressText by watchlistViewModel.checkProgressText.collectAsStateWithLifecycle()
    val feedbackMessage by watchlistViewModel.feedbackMessage.collectAsStateWithLifecycle()
    val isImportingSharedList by watchlistViewModel.isImportingSharedList.collectAsStateWithLifecycle()
    val watchlistRatings by watchlistViewModel.watchlistRatings.collectAsStateWithLifecycle()
    val recommendationsState by watchlistViewModel.recommendationsState.collectAsStateWithLifecycle()
    val nextWatchState by watchlistViewModel.nextWatchState.collectAsStateWithLifecycle()
    val movieChatState by movieChatViewModel.uiState.collectAsStateWithLifecycle()

    val savedTitleIds: Set<String> = remember(watchlistState) {
        val items = (watchlistState as? WatchlistUiState.Success)?.items.orEmpty()
        buildSet {
            items.forEach { item ->
                if (item.titleId.isNotBlank()) add(item.titleId)
                if (item.id.isNotBlank()) add(item.id)
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            snackbarHostState.showSnackbar(feedbackMessage.orEmpty())
            watchlistViewModel.consumeFeedbackMessage()
        }
    }
    LaunchedEffect(incomingShareError) {
        if (incomingShareError != null) {
            snackbarHostState.showSnackbar(incomingShareError)
            onConsumeIncomingShareError()
        }
    }

    var showHomeRegionDialog by rememberSaveable { mutableStateOf(false) }
    var showDisplaySettingsDialog by rememberSaveable { mutableStateOf(false) }

    val unreadAlertCount = remember(watchlistState) {
        (watchlistState as? WatchlistUiState.Success)
            ?.items
            ?.count { it.newlyAvailableCountryCodes.isNotEmpty() }
            ?: 0
    }

    val showBottomBarChrome = currentRoute == ROUTE_SEARCH ||
        currentRoute == ROUTE_WATCHLIST ||
        currentRoute == ROUTE_STATS

    val showRailChrome = showBottomBarChrome || currentRoute == ROUTE_AI_CHAT

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(openWatchlistRequest, incomingWidgetSourceKey) {
        if (!incomingWidgetSourceKey.isNullOrBlank()) {
            when {
                incomingWidgetSourceKey == WatchlistWidgetStore.SOURCE_MOVIES -> {
                    watchlistViewModel.selectCollection(WatchlistCollectionSelection.Movies)
                    watchlistViewModel.setFilter(WatchlistFilter.ALL)
                }
                incomingWidgetSourceKey == WatchlistWidgetStore.SOURCE_SERIES -> {
                    watchlistViewModel.selectCollection(WatchlistCollectionSelection.Series)
                    watchlistViewModel.setFilter(WatchlistFilter.ALL)
                }
                incomingWidgetSourceKey == WatchlistWidgetStore.SOURCE_STREAMING -> {
                    watchlistViewModel.selectCollection(WatchlistCollectionSelection.All)
                    watchlistViewModel.setFilter(WatchlistFilter.ON_NETFLIX)
                }
                incomingWidgetSourceKey == WatchlistWidgetStore.SOURCE_WAITING -> {
                    watchlistViewModel.selectCollection(WatchlistCollectionSelection.All)
                    watchlistViewModel.setFilter(WatchlistFilter.WAITING)
                }
                incomingWidgetSourceKey == WatchlistWidgetStore.SOURCE_WATCHED -> {
                    watchlistViewModel.selectCollection(WatchlistCollectionSelection.All)
                    watchlistViewModel.setFilter(WatchlistFilter.WATCHED)
                }
                incomingWidgetSourceKey.startsWith(WatchlistWidgetStore.CUSTOM_PREFIX) -> {
                    val listId = incomingWidgetSourceKey.removePrefix(WatchlistWidgetStore.CUSTOM_PREFIX)
                    if (listId.isNotBlank()) {
                        watchlistViewModel.selectCollection(WatchlistCollectionSelection.Custom(listId))
                        watchlistViewModel.setFilter(WatchlistFilter.ALL)
                    }
                }
                else -> {
                    watchlistViewModel.selectCollection(WatchlistCollectionSelection.All)
                    watchlistViewModel.setFilter(WatchlistFilter.ALL)
                }
            }
            onConsumeIncomingWidgetSourceKey()
        }
        if (openWatchlistRequest) {
            navigateToTab(ROUTE_WATCHLIST)
            onConsumeOpenWatchlistRequest()
        }
    }

    val openTitle: (StreamingTitle) -> Unit = { title ->
        streamViewModel.openTitleDetail(title)
        navController.navigate(ROUTE_DETAIL) {
            launchSingleTop = true
        }
    }

    val startRoute = if (openWatchlistInitially) ROUTE_WATCHLIST else ROUTE_SEARCH

    CompositionLocalProvider(
        LocalLiquidGlassIntensity provides displayPreferences.clampedGlassIntensity
    ) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(
                            bottom = if (showBottomBarChrome && !useNavigationRail) 92.dp else 16.dp,
                            start = 16.dp,
                            end = 16.dp
                        )
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        actionColor = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showRailChrome && useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding()
                                .displayCutoutPadding()
                                .navigationBarsPadding()
                        ) {
                            Spacer(modifier = Modifier.size(12.dp))
                            NavigationRailItem(
                                selected = currentRoute == ROUTE_SEARCH,
                                onClick = { navigateToTab(ROUTE_SEARCH) },
                                icon = {
                                    Icon(
                                        imageVector = if (currentRoute == ROUTE_SEARCH) {
                                            Icons.Rounded.Search
                                        } else {
                                            Icons.Outlined.Search
                                        },
                                        contentDescription = stringResource(R.string.nav_search)
                                    )
                                },
                                label = { Text(text = stringResource(R.string.nav_search)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.secondary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_tab_search")
                            )
                            NavigationRailItem(
                                selected = currentRoute == ROUTE_WATCHLIST,
                                onClick = { navigateToTab(ROUTE_WATCHLIST) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (unreadAlertCount > 0) {
                                                Badge(
                                                    containerColor = MaterialTheme.colorScheme.secondary,
                                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                                ) {
                                                    Text(text = unreadAlertCount.toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (currentRoute == ROUTE_WATCHLIST) {
                                                Icons.Rounded.Bookmark
                                            } else {
                                                Icons.Outlined.BookmarkBorder
                                            },
                                            contentDescription = stringResource(R.string.nav_watchlist)
                                        )
                                    }
                                },
                                label = { Text(text = stringResource(R.string.nav_watchlist)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.secondary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_tab_watchlist")
                            )
                            NavigationRailItem(
                                selected = currentRoute == ROUTE_STATS,
                                onClick = { navigateToTab(ROUTE_STATS) },
                                icon = {
                                    Icon(
                                        imageVector = if (currentRoute == ROUTE_STATS) {
                                            Icons.Rounded.Insights
                                        } else {
                                            Icons.Outlined.Insights
                                        },
                                        contentDescription = stringResource(R.string.nav_stats)
                                    )
                                },
                                label = { Text(text = stringResource(R.string.nav_stats)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.secondary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("rail_tab_stats")
                            )
                            if (displayPreferences.aiAssistantEnabled || currentRoute == ROUTE_AI_CHAT) {
                                NavigationRailItem(
                                    selected = currentRoute == ROUTE_AI_CHAT,
                                    onClick = {
                                        navController.navigate(ROUTE_AI_CHAT) {
                                            launchSingleTop = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (currentRoute == ROUTE_AI_CHAT) {
                                                Icons.Rounded.AutoAwesome
                                            } else {
                                                Icons.Outlined.AutoAwesome
                                            },
                                            contentDescription = stringResource(R.string.nav_ai_chat)
                                        )
                                    },
                                    label = { Text(text = stringResource(R.string.nav_ai_chat)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                        selectedTextColor = MaterialTheme.colorScheme.secondary,
                                        indicatorColor = MaterialTheme.colorScheme.primary,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("rail_tab_ai_chat")
                                )
                            }
                        }
                        VerticalDivider(
                            thickness = 0.75.dp,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = startRoute,
                        enterTransition = { fadeIn(animationSpec = tween(180)) },
                        exitTransition = { fadeOut(animationSpec = tween(140)) },
                        popEnterTransition = { fadeIn(animationSpec = tween(180)) },
                        popExitTransition = { fadeOut(animationSpec = tween(140)) },
                        modifier = Modifier.weight(1f)
                    ) {
                    composable(ROUTE_SEARCH) {
                        SearchScreen(
                            state = searchState,
                            homeCountry = homeCountry,
                            recentSearches = recentSearches,
                            displayPreferences = displayPreferences,
                            savedTitleIds = savedTitleIds,
                            onQueryChanged = streamViewModel::onQueryChanged,
                            onSearchSubmitted = streamViewModel::onSearchSubmitted,
                            onClearSearch = streamViewModel::onClearSearch,
                            onMediaFilterChanged = streamViewModel::onSearchMediaFilterChanged,
                            onGenreChanged = streamViewModel::onSearchGenreChanged,
                            onMinRatingChanged = streamViewModel::onSearchMinRatingChanged,
                            onServiceChanged = streamViewModel::onSearchServiceChanged,
                            onContentSafetyFilterChanged = streamViewModel::onSearchContentSafetyChanged,
                            onClearDiscoveryFilters = streamViewModel::onClearDiscoveryFilters,
                            onClearRecentSearches = streamViewModel::clearRecentSearches,
                            onOpenHomeRegionPicker = { showHomeRegionDialog = true },
                            onOpenDisplaySettings = { showDisplaySettingsDialog = true },
                            onOpenAiChat = {
                                navController.navigate(ROUTE_AI_CHAT) {
                                    launchSingleTop = true
                                }
                            },
                            onTitleClick = openTitle,
                            onToggleWatchlist = { title ->
                                if (currentUser == null) {
                                    streamViewModel.setUseLocalWatchlist(true)
                                }
                                watchlistViewModel.toggleWatchlist(
                                    title = title,
                                    currentAvailableCodes = emptyList(),
                                    hasScanned = false
                                )
                            },
                            onRetry = streamViewModel::retrySearchOrTrending
                        )
                    }

                    composable(ROUTE_WATCHLIST) {
                        val showSetupChoice = currentUser == null &&
                            !useLocalWatchlist &&
                            watchlistState is WatchlistUiState.Success &&
                            savedTitleIds.isEmpty()

                        if (showSetupChoice) {
                            WatchlistAuthScreen(
                                onUseOnThisPhone = {
                                    streamViewModel.setUseLocalWatchlist(true)
                                },
                                onAuthSuccess = { },
                                isGoogleSignInAvailable = isFirebaseReady
                            )
                        } else {
                            WatchlistScreen(
                                uiState = watchlistState,
                                storageMode = watchlistViewModel.storageMode,
                                isGoogleSignInAvailable = isFirebaseReady,
                                displayPreferences = displayPreferences,
                                sortMode = watchlistSortMode,
                                nextWatchState = nextWatchState,
                                customWatchlists = customWatchlists,
                                selectedCollection = selectedCollection,
                                selectedFilter = watchlistFilter,
                                isCheckingAlerts = isCheckingAlerts,
                                checkProgressText = checkProgressText,
                                homeCountryCode = homeCountry.code,
                                watchlistRatings = watchlistRatings,
                                recommendationsState = recommendationsState,
                                savedTitleIds = savedTitleIds,
                                userDisplayLabel = currentUser?.displayName
                                    ?.takeIf { it.isNotBlank() }
                                    ?: currentUser?.email,
                                onSelectCollection = watchlistViewModel::selectCollection,
                                onCreateGenreWatchlist = watchlistViewModel::createGenreWatchlist,
                                onCreateRatedWatchedWatchlist = watchlistViewModel::createRatedWatchedWatchlist,
                                onDeleteCustomWatchlist = watchlistViewModel::deleteCustomWatchlist,
                                onRateItem = watchlistViewModel::rateItem,
                                onToggleItemInCustomList = watchlistViewModel::toggleItemInCustomList,
                                onFilterSelected = watchlistViewModel::setFilter,
                                onSortModeSelected = streamViewModel::setWatchlistSortMode,
                                onLoadNextWatch = { item, forceRefresh ->
                                    watchlistViewModel.loadNextWatchForTitle(
                                        completedTitle = item.toStreamingTitle(),
                                        userRating = item.resolvedUserRating(),
                                        countryCode = homeCountry.code,
                                        forceRefresh = forceRefresh
                                    )
                                },
                                onOpenDisplaySettings = { showDisplaySettingsDialog = true },
                                onCheckAlertsNow = watchlistViewModel::checkAllWatchlistAlertsNow,
                                onEnsureRecommendations = {
                                    watchlistViewModel.ensureRecommendationsLoaded(homeCountry.code)
                                },
                                onRefreshRecommendations = {
                                    watchlistViewModel.refreshRecommendations(homeCountry.code)
                                },
                                onTitleClick = { item ->
                                    watchlistViewModel.dismissNewAlert(item)
                                    val cachedRt = watchlistRatings[item.titleId.ifBlank { item.id }]
                                    val baseTitle = item.toStreamingTitle()
                                    openTitle(
                                        if (cachedRt != null) baseTitle.withRottenTomatoes(cachedRt) else baseTitle
                                    )
                                },
                                onRecommendationClick = openTitle,
                                onSaveRecommendation = { recTitle ->
                                    if (currentUser == null) {
                                        streamViewModel.setUseLocalWatchlist(true)
                                    }
                                    watchlistViewModel.toggleWatchlist(
                                        title = recTitle,
                                        currentAvailableCodes = emptyList(),
                                        hasScanned = false
                                    )
                                },
                                onToggleAlert = watchlistViewModel::toggleAlert,
                                onToggleWatched = watchlistViewModel::toggleWatched,
                                onRemoveItem = watchlistViewModel::removeItem,
                                onImportSharedList = onShowSharedPayload,
                                onSignOutClick = onSignOut,
                                onRetryWatchlist = watchlistViewModel::retryLoadWatchlist
                            )
                        }
                    }

                    composable(ROUTE_STATS) {
                        StatsScreen(
                            uiState = watchlistState,
                            onTitleClick = { item ->
                                watchlistViewModel.dismissNewAlert(item)
                                val cachedRt = watchlistRatings[item.titleId.ifBlank { item.id }]
                                val baseTitle = item.toStreamingTitle()
                                openTitle(
                                    if (cachedRt != null) baseTitle.withRottenTomatoes(cachedRt) else baseTitle
                                )
                            },
                            onNavigateToSearch = { navigateToTab(ROUTE_SEARCH) },
                            onNavigateToWatchlist = { navigateToTab(ROUTE_WATCHLIST) },
                            onRetryWatchlist = watchlistViewModel::retryLoadWatchlist
                        )
                    }

                    composable(ROUTE_AI_CHAT) {
                        val watchlistItems = (watchlistState as? WatchlistUiState.Success)?.items.orEmpty()
                        AiChatScreen(
                            uiState = movieChatState,
                            isAiEnabled = displayPreferences.aiAssistantEnabled,
                            savedTitleIds = savedTitleIds,
                            homeCountry = homeCountry,
                            watchlistCount = watchlistItems.size,
                            onSetAiEnabled = { enabled ->
                                if (!enabled) {
                                    movieChatViewModel.cancelActiveRequest()
                                }
                                streamViewModel.updateDisplayPreferences(
                                    displayPreferences.copy(aiAssistantEnabled = enabled)
                                )
                            },
                            onSendMessage = { messageText ->
                                movieChatViewModel.sendMessage(
                                    rawMessage = messageText,
                                    watchlistItems = watchlistItems,
                                    customWatchlists = customWatchlists,
                                    homeCountry = homeCountry,
                                    isFirebaseReady = isFirebaseReady,
                                    onExecuteWatchlistCommands = { batch ->
                                        if (currentUser == null) {
                                            streamViewModel.setUseLocalWatchlist(true)
                                        }
                                        watchlistViewModel.executeAiWatchlistCommands(batch)
                                    }
                                )
                            },
                            onRetryLastMessage = {
                                movieChatViewModel.retryLastFailedMessage(
                                    watchlistItems = watchlistItems,
                                    customWatchlists = customWatchlists,
                                    homeCountry = homeCountry,
                                    isFirebaseReady = isFirebaseReady,
                                    onExecuteWatchlistCommands = { batch ->
                                        if (currentUser == null) {
                                            streamViewModel.setUseLocalWatchlist(true)
                                        }
                                        watchlistViewModel.executeAiWatchlistCommands(batch)
                                    }
                                )
                            },
                            onToggleWatchlistContext = movieChatViewModel::toggleWatchlistContext,
                            onClearConversation = movieChatViewModel::clearConversation,
                            onDismissError = movieChatViewModel::dismissError,
                            onTitleClick = openTitle,
                            onToggleWatchlist = { title ->
                                if (currentUser == null) {
                                    streamViewModel.setUseLocalWatchlist(true)
                                }
                                watchlistViewModel.toggleWatchlist(
                                    title = title,
                                    currentAvailableCodes = emptyList(),
                                    hasScanned = false
                                )
                            },
                            onOpenCustomWatchlist = { listId ->
                                watchlistViewModel.selectCollection(
                                    WatchlistCollectionSelection.Custom(listId)
                                )
                                watchlistViewModel.setFilter(WatchlistFilter.ALL)
                                navigateToTab(ROUTE_WATCHLIST)
                            },
                            onBackClick = { navController.popBackStack() }
                        )
                    }

                    composable(ROUTE_DETAIL) {
                        val activeTitleId = detailState.title?.id
                        val savedItem: WatchlistItem? = remember(watchlistState, activeTitleId) {
                            if (activeTitleId == null) return@remember null
                            val items = (watchlistState as? WatchlistUiState.Success)?.items.orEmpty()
                            val sanitized = WatchlistItem.sanitizeDocId(activeTitleId)
                            items.firstOrNull { it.id == sanitized || it.titleId == activeTitleId }
                        }

                        TitleDetailScreen(
                            state = detailState,
                            homeCountry = homeCountry,
                            displayPreferences = displayPreferences,
                            nextWatchState = nextWatchState,
                            savedTitleIds = savedTitleIds,
                            isInWatchlist = savedItem != null,
                            isAlertEnabled = savedItem?.alertEnabled == true,
                            isWatched = savedItem?.watched == true,
                            userRating = savedItem?.resolvedUserRating(),
                            onToggleWatchlist = { title, availableCodes, hasScanned ->
                                if (currentUser == null) {
                                    streamViewModel.setUseLocalWatchlist(true)
                                }
                                watchlistViewModel.toggleWatchlist(
                                    title = title,
                                    currentAvailableCodes = availableCodes,
                                    hasScanned = hasScanned
                                )
                            },
                            onToggleAlert = {
                                if (savedItem != null) {
                                    watchlistViewModel.toggleAlert(savedItem)
                                }
                            },
                            onSaveWatchedAndRating = { title, availableCodes, hasScanned, watched, rating ->
                                if (currentUser == null) {
                                    streamViewModel.setUseLocalWatchlist(true)
                                }
                                watchlistViewModel.saveOrUpdateWatchedAndRating(
                                    title = title,
                                    currentAvailableCodes = availableCodes,
                                    hasScanned = hasScanned,
                                    watched = watched,
                                    rating = rating
                                )
                            },
                            onSyncLoadedAvailability = { titleId, availableCodes ->
                                watchlistViewModel.syncScannedAvailability(titleId, availableCodes)
                            },
                            onEnsureNextWatch = { completedTitle, rating ->
                                watchlistViewModel.loadNextWatchForTitle(
                                    completedTitle = completedTitle,
                                    userRating = rating,
                                    countryCode = homeCountry.code,
                                    forceRefresh = false,
                                    isWatched = savedItem?.watched == true,
                                    excludeWatchlist = false
                                )
                            },
                            onRefreshNextWatch = { completedTitle, rating ->
                                watchlistViewModel.loadNextWatchForTitle(
                                    completedTitle = completedTitle,
                                    userRating = rating,
                                    countryCode = homeCountry.code,
                                    forceRefresh = true,
                                    isWatched = savedItem?.watched == true,
                                    excludeWatchlist = false
                                )
                            },
                            onNextWatchTitleClick = openTitle,
                            onSaveNextWatchTitle = { recTitle ->
                                if (currentUser == null) {
                                    streamViewModel.setUseLocalWatchlist(true)
                                }
                                watchlistViewModel.toggleWatchlist(
                                    title = recTitle,
                                    currentAvailableCodes = emptyList(),
                                    hasScanned = false
                                )
                            },
                            onOpenDisplaySettings = { showDisplaySettingsDialog = true },
                            onSeasonCountrySelected = streamViewModel::onDetailSeasonCountrySelected,
                            onRetrySeasons = streamViewModel::retrySeasonAvailability,
                            onBackClick = { navController.popBackStack() },
                            onProviderSelected = streamViewModel::onDetailProviderSelected,
                            onRegionSelected = streamViewModel::onDetailRegionSelected,
                            onCountrySearchChanged = streamViewModel::onDetailCountrySearchChanged,
                            onToggleAvailableCountries = streamViewModel::toggleAvailableCountriesSection,
                            onToggleUnavailable = streamViewModel::toggleUnavailableSection,
                            onRetryScan = streamViewModel::retryAvailabilityScan
                        )
                    }
                    }
                }

                if (showBottomBarChrome && !useNavigationRail) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        ComposeColor.Transparent,
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.90f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        FloatingOledNavBar(
                            currentRoute = currentRoute,
                            unreadAlertCount = unreadAlertCount,
                            onNavigate = navigateToTab
                        )
                    }
                }
            }
        }
    }

    if (showHomeRegionDialog) {
        HomeRegionPickerDialog(
            currentHome = homeCountry,
            onSelect = { selected ->
                streamViewModel.setHomeCountry(selected)
            },
            onDismiss = { showHomeRegionDialog = false }
        )
    }

    if (showDisplaySettingsDialog) {
        DisplaySettingsDialog(
            preferences = displayPreferences,
            onUpdatePreferences = { updated ->
                if (!updated.aiAssistantEnabled) {
                    movieChatViewModel.cancelActiveRequest()
                }
                streamViewModel.updateDisplayPreferences(updated)
            },
            onApplyMinimal = streamViewModel::applyMinimalMode,
            onApplyDetailed = streamViewModel::applyDetailedMode,
            onAddHomeWidget = {
                val pinned = WatchlistWidgetProvider.requestPinWidget(shellContext)
                showDisplaySettingsDialog = false
                shellScope.launch {
                    snackbarHostState.showSnackbar(
                        if (pinned) {
                            shellContext.getString(R.string.widget_pin_requested_toast)
                        } else {
                            shellContext.getString(R.string.widget_pin_manual_hint)
                        }
                    )
                }
            },
            onDismiss = { showDisplaySettingsDialog = false }
        )
    }

    pendingSharedPayload?.let { payload ->
        ImportSharedWatchlistDialog(
            payload = payload,
            savedTitleIds = savedTitleIds,
            isImporting = isImportingSharedList,
            onConfirmImport = { customName ->
                if (currentUser == null) {
                    streamViewModel.setUseLocalWatchlist(true)
                }
                watchlistViewModel.importSharedWatchlist(
                    customName = customName,
                    payload = payload,
                    onImported = {
                        onDismissSharedPayload()
                        navigateToTab(ROUTE_WATCHLIST)
                    }
                )
            },
            onDismiss = onDismissSharedPayload
        )
    }
    }
}

@Composable
private fun FloatingOledNavBar(
    currentRoute: String,
    unreadAlertCount: Int,
    onNavigate: (String) -> Unit
) {
    val barShape = RoundedCornerShape(30.dp)
    Surface(
        modifier = Modifier
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .liquidGlassOverlay(shape = barShape, highlighted = true),
        shape = barShape,
        color = liquidGlassContainerColor(
            baseColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            elevated = true
        ),
        border = luxuryHairlineBorder(highlighted = true),
        shadowElevation = 16.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FloatingNavTabItem(
                label = stringResource(R.string.nav_search),
                selected = currentRoute == ROUTE_SEARCH,
                selectedIcon = Icons.Rounded.Search,
                unselectedIcon = Icons.Outlined.Search,
                badgeCount = 0,
                testTagName = "nav_tab_search",
                onClick = { onNavigate(ROUTE_SEARCH) },
                modifier = Modifier.weight(1f)
            )
            FloatingNavTabItem(
                label = stringResource(R.string.nav_watchlist),
                selected = currentRoute == ROUTE_WATCHLIST,
                selectedIcon = Icons.Rounded.Bookmark,
                unselectedIcon = Icons.Outlined.BookmarkBorder,
                badgeCount = unreadAlertCount,
                testTagName = "nav_tab_watchlist",
                onClick = { onNavigate(ROUTE_WATCHLIST) },
                modifier = Modifier.weight(1f)
            )
            FloatingNavTabItem(
                label = stringResource(R.string.nav_stats),
                selected = currentRoute == ROUTE_STATS,
                selectedIcon = Icons.Rounded.Insights,
                unselectedIcon = Icons.Outlined.Insights,
                badgeCount = 0,
                testTagName = "nav_tab_stats",
                onClick = { onNavigate(ROUTE_STATS) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun FloatingNavTabItem(
    label: String,
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    badgeCount: Int,
    testTagName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(24.dp)
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "nav_content_color"
    )
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
        } else {
            ComposeColor.Transparent
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "nav_container_color"
    )

    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .sPenHoverGlow(shape = pillShape)
            .clip(pillShape)
            .clickable {
                if (!selected) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
            .testTag(testTagName),
        shape = pillShape,
        color = containerColor,
        border = if (selected) {
            BorderStroke(
                width = 0.85.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            )
        } else {
            null
        }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            BadgedBox(
                badge = {
                    if (badgeCount > 0) {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ) {
                            Text(text = badgeCount.toString())
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = if (selected) selectedIcon else unselectedIcon,
                    contentDescription = label,
                    tint = if (selected) MaterialTheme.colorScheme.secondary else contentColor,
                    modifier = Modifier.size(21.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onSurface else contentColor,
                maxLines = 1
            )
        }
    }
}
