package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.*
import com.example.ui.*
import com.example.ui.theme.ServiceMarketplaceTheme
import com.example.viewmodel.MarketplaceViewModel
import com.example.viewmodel.WorkspaceMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)
        com.example.core.NigeriaLocations.loadStates(this)
        enableEdgeToEdge()

        setContent {
            ServiceMarketplaceTheme {
                AppRoot()
            }
        }
    }
}

private enum class AppTab(val label: String, val icon: ImageVector, val testTag: String) {
    HOME("Home", Icons.Default.Home, "nav_home"),
    EXPLORE("Explore", Icons.Default.Search, "nav_explore"),
    REQUESTS("Requests", Icons.AutoMirrored.Filled.Assignment, "nav_requests"),
    MESSAGES("Messages", Icons.AutoMirrored.Filled.Chat, "nav_messages"),
    PROFILE("Profile", Icons.Default.Person, "nav_profile"),
}

private enum class OverlayModule { NONE, FOOD, DELIVERY, MAP }

@Composable
private fun AppRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    var pendingSignup by remember { mutableStateOf<PendingSignupProfile?>(null) }

    if (user == null) {
        AuthScreen(
            onPrepareSignup = { signup -> pendingSignup = signup },
            onAuthSuccess = {},
            onAuthReset = { pendingSignup = null },
        )
    } else {
        key(user.uid) {
            val capturedSignup = remember(user.uid) { pendingSignup }
            LaunchedEffect(user.uid) {
                pendingSignup = null
            }
            val vm: MarketplaceViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        MarketplaceViewModel(
                            currentUserId = user.uid,
                            userEmail = user.email.orEmpty(),
                            isEmailVerified = user.isEmailVerified,
                            repo = MarketplaceRepository(db, Firebase.auth),
                            opsRepo = OperationsRepository(db, Firebase.auth),
                            adminRepo = AdminRepository(db, Firebase.auth),
                            aiRepo = AiDiscoveryRepository(),
                            initialSignup = capturedSignup,
                        )
                    }
                }
            )
            MarketplaceShell(viewModel = vm)
        }
    }
}

@Composable
private fun MarketplaceShell(viewModel: MarketplaceViewModel) {
    val workspaceMode by viewModel.workspaceMode.collectAsStateWithLifecycle()
    var activeTab by remember { mutableStateOf(AppTab.HOME) }
    var overlay by remember { mutableStateOf(OverlayModule.NONE) }
    var prefillDiscovery by remember { mutableStateOf<SmartDiscoveryResult?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.toastMessage.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (overlay != OverlayModule.NONE) {
        BackHandler { overlay = OverlayModule.NONE }
    }

    val navItems = remember(workspaceMode) {
        when (workspaceMode) {
            WorkspaceMode.CUSTOMER -> listOf(
                Triple(AppTab.HOME, "Home", Icons.Default.Home),
                Triple(AppTab.EXPLORE, "Explore", Icons.Default.Search),
                Triple(AppTab.REQUESTS, "Requests", Icons.AutoMirrored.Filled.Assignment),
                Triple(AppTab.MESSAGES, "Messages", Icons.AutoMirrored.Filled.Chat),
                Triple(AppTab.PROFILE, "Profile", Icons.Default.Person),
            )
            WorkspaceMode.PROVIDER -> listOf(
                Triple(AppTab.HOME, "Dashboard", Icons.Default.Dashboard),
                Triple(AppTab.EXPLORE, "Explore", Icons.Default.Search),
                Triple(AppTab.REQUESTS, "Jobs", Icons.Default.Work),
                Triple(AppTab.MESSAGES, "Messages", Icons.AutoMirrored.Filled.Chat),
                Triple(AppTab.PROFILE, "Profile", Icons.Default.Person),
            )
            WorkspaceMode.BUSINESS -> listOf(
                Triple(AppTab.HOME, "Business", Icons.Default.Business),
                Triple(AppTab.EXPLORE, "Services", Icons.Default.Storefront),
                Triple(AppTab.REQUESTS, "Requests", Icons.AutoMirrored.Filled.Assignment),
                Triple(AppTab.MESSAGES, "Messages", Icons.AutoMirrored.Filled.Chat),
                Triple(AppTab.PROFILE, "Profile", Icons.Default.Person),
            )
            WorkspaceMode.ADMIN -> listOf(
                Triple(AppTab.HOME, "Admin", Icons.Default.AdminPanelSettings),
                Triple(AppTab.EXPLORE, "Explore", Icons.Default.Search),
                Triple(AppTab.REQUESTS, "Jobs", Icons.AutoMirrored.Filled.Assignment),
                Triple(AppTab.MESSAGES, "Messages", Icons.AutoMirrored.Filled.Chat),
                Triple(AppTab.PROFILE, "Profile", Icons.Default.Person),
            )
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (overlay == OverlayModule.NONE) {
                NavigationBar(windowInsets = WindowInsets.navigationBars) {
                    navItems.forEach { (tab, label, icon) ->
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag(tab.testTag),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (overlay) {
                OverlayModule.FOOD -> FoodScreen(viewModel = viewModel, onBack = { overlay = OverlayModule.NONE })
                OverlayModule.DELIVERY -> DeliveryScreen(
                    viewModel = viewModel,
                    onBack = { overlay = OverlayModule.NONE },
                    onOpenMap = { overlay = OverlayModule.MAP },
                )
                OverlayModule.MAP -> MapDiscoveryScreen(viewModel = viewModel, onBack = { overlay = OverlayModule.NONE })
                OverlayModule.NONE -> when (activeTab) {
                    AppTab.HOME -> when (workspaceMode) {
                        WorkspaceMode.CUSTOMER -> HomeScreen(
                            viewModel = viewModel,
                            onOpenExplore = { cat ->
                                viewModel.setCategoryFilter(cat)
                                activeTab = AppTab.EXPLORE
                            },
                            onOpenFood = { overlay = OverlayModule.FOOD },
                            onOpenDelivery = { overlay = OverlayModule.DELIVERY },
                            onOpenMap = { overlay = OverlayModule.MAP },
                            onOpenPostJob = { discovery ->
                                prefillDiscovery = discovery
                                activeTab = AppTab.REQUESTS
                            },
                            onOpenMessages = { activeTab = AppTab.MESSAGES },
                            onOpenNotifications = { activeTab = AppTab.PROFILE },
                        )
                        WorkspaceMode.PROVIDER -> ProviderScreen(viewModel)
                        WorkspaceMode.BUSINESS -> BusinessScreen(viewModel)
                        WorkspaceMode.ADMIN -> AdminScreen(viewModel)
                    }
                    AppTab.EXPLORE -> ExploreScreen(
                        viewModel = viewModel,
                        onOpenMessages = { activeTab = AppTab.MESSAGES },
                        onOpenFood = { overlay = OverlayModule.FOOD },
                        onOpenDelivery = { overlay = OverlayModule.DELIVERY },
                        onOpenMap = { overlay = OverlayModule.MAP },
                    )
                    AppTab.REQUESTS -> when (workspaceMode) {
                        WorkspaceMode.PROVIDER -> ProviderScreen(viewModel)
                        else -> RequestsScreen(
                            viewModel = viewModel,
                            prefillDiscovery = prefillDiscovery,
                            onClearPrefill = { prefillDiscovery = null },
                        )
                    }
                    AppTab.MESSAGES -> MessagesScreen(viewModel)
                    AppTab.PROFILE -> ProfileScreen(
                        viewModel = viewModel,
                        onSignedOut = {
                            activeTab = AppTab.HOME
                            overlay = OverlayModule.NONE
                        },
                    )
                }
            }
        }
    }
}
