package com.example.ui

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AdminRepository
import com.example.data.NotificationHubRepository
import com.example.ui.admin.AdminWorkspaceContent
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.VerificationGateScreen
import com.example.ui.auth.signOutHub
import com.example.ui.components.StatusBadge
import com.example.ui.theme.*
import com.example.ui.user.UserWorkspaceContent
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun NotificationHubApp(
    incomingSharedText: String? = null,
    onIncomingShareConsumed: () -> Unit = {}
) {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            val vm: HubViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) as Application
                        val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                        val hubRepo = NotificationHubRepository(db)
                        val adminRepo = AdminRepository(db, hubRepo)
                        HubViewModel(hubRepo, adminRepo, user.uid)
                    }
                }
            )

            LaunchedEffect(incomingSharedText) {
                if (!incomingSharedText.isNullOrBlank()) {
                    vm.setIncomingShare(incomingSharedText)
                    onIncomingShareConsumed()
                }
            }

            val isSessionVerified by vm.isSessionVerified.collectAsStateWithLifecycle()
            if (!isSessionVerified) {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val credentialManager = remember(context) { CredentialManager.create(context) }
                VerificationGateScreen(
                    vm = vm,
                    onSignOut = { signOutHub(credentialManager, scope) }
                )
            } else {
                HubScaffoldShell(vm = vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HubScaffoldShell(vm: HubViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    val workspace by vm.workspace.collectAsStateWithLifecycle()
    val userTab by vm.userTab.collectAsStateWithLifecycle()
    val adminTab by vm.adminTab.collectAsStateWithLifecycle()
    val isAdmin by vm.isAdmin.collectAsStateWithLifecycle()
    val isSuperAdmin by vm.isSuperAdmin.collectAsStateWithLifecycle()
    val banner by vm.bannerMessage.collectAsStateWithLifecycle()
    val isBannerError by vm.isBannerError.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    val onSignOut: () -> Unit = {
        signOutHub(credentialManager, scope)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(HubBackground)
    ) {
        val isWide = maxWidth >= 840.dp

        val drawerContent: @Composable () -> Unit = {
            ModalDrawerSheet(
                drawerContainerColor = HubSidebar,
                drawerContentColor = HubTextWhite,
                modifier = Modifier.width(280.dp)
            ) {
                SidebarNavigationContent(
                    workspace = workspace,
                    userTab = userTab,
                    adminTab = adminTab,
                    isAdmin = isAdmin,
                    isSuperAdmin = isSuperAdmin,
                    onSwitchWorkspace = {
                        vm.switchWorkspace(it)
                        scope.launch { drawerState.close() }
                    },
                    onSelectUserTab = {
                        vm.selectUserTab(it)
                        scope.launch { drawerState.close() }
                    },
                    onSelectAdminTab = {
                        vm.selectAdminTab(it)
                        scope.launch { drawerState.close() }
                    },
                    onSignOut = {
                        scope.launch { drawerState.close() }
                        onSignOut()
                    }
                )
            }
        }

        if (isWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = HubSidebar,
                    border = BorderStroke(1.dp, HubBorder),
                    modifier = Modifier.width(260.dp).fillMaxHeight()
                ) {
                    SidebarNavigationContent(
                        workspace = workspace,
                        userTab = userTab,
                        adminTab = adminTab,
                        isAdmin = isAdmin,
                        isSuperAdmin = isSuperAdmin,
                        onSwitchWorkspace = { vm.switchWorkspace(it) },
                        onSelectUserTab = { vm.selectUserTab(it) },
                        onSelectAdminTab = { vm.selectAdminTab(it) },
                        onSignOut = onSignOut
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    HubMainArea(
                        vm = vm,
                        workspace = workspace,
                        userTab = userTab,
                        adminTab = adminTab,
                        isAdmin = isAdmin,
                        isWide = true,
                        banner = banner,
                        isBannerError = isBannerError,
                        busy = busy,
                        onOpenDrawer = {},
                        onSignOut = onSignOut
                    )
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = drawerContent
            ) {
                HubMainArea(
                    vm = vm,
                    workspace = workspace,
                    userTab = userTab,
                    adminTab = adminTab,
                    isAdmin = isAdmin,
                    isWide = false,
                    banner = banner,
                    isBannerError = isBannerError,
                    busy = busy,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onSignOut = onSignOut
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HubMainArea(
    vm: HubViewModel,
    workspace: HubWorkspace,
    userTab: UserTab,
    adminTab: AdminTab,
    isAdmin: Boolean,
    isWide: Boolean,
    banner: String?,
    isBannerError: Boolean,
    busy: Boolean,
    onOpenDrawer: () -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(
        enabled = (workspace == HubWorkspace.USER && userTab != UserTab.DASHBOARD) ||
            (workspace == HubWorkspace.ADMIN)
    ) {
        if (workspace == HubWorkspace.ADMIN && adminTab != AdminTab.OVERVIEW) {
            vm.selectAdminTab(AdminTab.OVERVIEW)
        } else if (workspace == HubWorkspace.ADMIN) {
            vm.switchWorkspace(HubWorkspace.USER)
        } else {
            vm.selectUserTab(UserTab.DASHBOARD)
        }
    }

    Scaffold(
        containerColor = HubBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = HubSidebar,
                    titleContentColor = HubTextWhite
                ),
                navigationIcon = {
                    if (!isWide) {
                        IconButton(onClick = onOpenDrawer, modifier = Modifier.testTag("open_menu_button")) {
                            Icon(Icons.Outlined.Menu, contentDescription = "Open navigation menu", tint = HubTextWhite)
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (workspace == HubWorkspace.ADMIN) adminTab.label else userTab.label,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (workspace == HubWorkspace.ADMIN) "Admin Console" else "Notification Hub",
                            style = MaterialTheme.typography.labelMedium,
                            color = HubPrimaryLight
                        )
                    }
                },
                actions = {
                    if (isAdmin) {
                        FilterChip(
                            selected = workspace == HubWorkspace.ADMIN,
                            onClick = {
                                vm.switchWorkspace(
                                    if (workspace == HubWorkspace.ADMIN) HubWorkspace.USER else HubWorkspace.ADMIN
                                )
                            },
                            label = { Text(if (workspace == HubWorkspace.ADMIN) "User View" else "Admin") },
                            modifier = Modifier.padding(end = 8.dp).testTag("workspace_switch_chip")
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (!isWide) {
                NavigationBar(containerColor = HubSidebar) {
                    if (workspace == HubWorkspace.USER) {
                        val tabs = listOf(
                            Triple(UserTab.DASHBOARD, "Home", Icons.Outlined.Dashboard),
                            Triple(UserTab.DEVICES, "Devices", Icons.Outlined.Devices),
                            Triple(UserTab.NOTIFICATIONS, "Alerts", Icons.Outlined.Notifications),
                            Triple(UserTab.PERMISSIONS, "Consent", Icons.Outlined.VerifiedUser)
                        )
                        tabs.forEach { (tab, label, icon) ->
                            NavigationBarItem(
                                selected = userTab == tab,
                                onClick = { vm.selectUserTab(tab) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1, softWrap = false) }
                            )
                        }
                    } else {
                        val tabs = listOf(
                            Triple(AdminTab.OVERVIEW, "Overview", Icons.Outlined.Dashboard),
                            Triple(AdminTab.USERS, "Users", Icons.Outlined.People),
                            Triple(AdminTab.DEVICES, "Devices", Icons.Outlined.Devices),
                            Triple(AdminTab.EMAIL_CENTER, "Email", Icons.Outlined.Email)
                        )
                        tabs.forEach { (tab, label, icon) ->
                            NavigationBarItem(
                                selected = adminTab == tab,
                                onClick = { vm.selectAdminTab(tab) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            val platformSettings by vm.platformSettings.collectAsStateWithLifecycle()
            if (platformSettings?.maintenanceMode == true) {
                Surface(
                    color = HubWarning.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, HubWarning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).testTag("maintenance_mode_banner"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Build, contentDescription = null, tint = HubWarning, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (workspace == HubWorkspace.ADMIN) {
                                "Maintenance mode is active across the platform."
                            } else {
                                "Platform maintenance is active — some sync actions may be paused."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = HubWarning
                        )
                    }
                }
            }
            if (busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = HubPrimary)
            }
            AnimatedVisibility(visible = banner != null) {
                banner?.let { msg ->
                    Surface(
                        color = if (isBannerError) HubDangerContainer else HubSuccessContainer,
                        border = BorderStroke(1.dp, if (isBannerError) HubDanger else HubSuccess),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isBannerError) HubDanger else HubSuccess,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { vm.clearBanner() }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Dismiss", tint = HubTextSlate, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            if (workspace == HubWorkspace.ADMIN && isAdmin) {
                AdminWorkspaceContent(vm, adminTab)
            } else {
                UserWorkspaceContent(vm, userTab, onSignOut)
            }
        }
    }
}

@Composable
private fun SidebarNavigationContent(
    workspace: HubWorkspace,
    userTab: UserTab,
    adminTab: AdminTab,
    isAdmin: Boolean,
    isSuperAdmin: Boolean,
    onSwitchWorkspace: (HubWorkspace) -> Unit,
    onSelectUserTab: (UserTab) -> Unit,
    onSelectAdminTab: (AdminTab) -> Unit,
    onSignOut: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Outlined.NotificationsActive, contentDescription = null, tint = HubPrimaryLight, modifier = Modifier.size(26.dp))
            Column {
                Text("Notification Hub", style = MaterialTheme.typography.titleMedium, color = HubTextWhite, fontWeight = FontWeight.Bold)
                Text("Connect. Monitor. Manage.", style = MaterialTheme.typography.labelSmall, color = HubPrimaryLight)
            }
        }

        if (isAdmin) {
            StatusBadge(if (isSuperAdmin) "Super Admin" else "Admin", modifier = Modifier.padding(start = 6.dp), color = HubSuccess)
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = workspace == HubWorkspace.USER, onClick = { onSwitchWorkspace(HubWorkspace.USER) }, label = { Text("User") }, modifier = Modifier.weight(1f).testTag("sidebar_user_workspace_chip"))
                FilterChip(selected = workspace == HubWorkspace.ADMIN, onClick = { onSwitchWorkspace(HubWorkspace.ADMIN) }, label = { Text("Admin") }, modifier = Modifier.weight(1f).testTag("sidebar_admin_workspace_chip"))
            }
        }

        HorizontalDivider(color = HubBorder, modifier = Modifier.padding(vertical = 4.dp))

        if (workspace == HubWorkspace.ADMIN && isAdmin) {
            AdminTab.entries.forEach { tab ->
                DrawerNavRow(tab.label, adminTab == tab, adminIcon(tab)) { onSelectAdminTab(tab) }
            }
        } else {
            UserTab.entries.forEach { tab ->
                DrawerNavRow(tab.label, userTab == tab, userIcon(tab)) { onSelectUserTab(tab) }
            }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = HubBorder)
        DrawerNavRow("Sign Out", false, Icons.Outlined.Logout, Modifier.testTag("sidebar_sign_out_item"), onSignOut)
    }
}

@Composable
private fun DrawerNavRow(
    label: String,
    selected: Boolean,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        icon = { Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp)) },
        selected = selected,
        onClick = onClick,
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = HubPrimaryContainer,
            selectedIconColor = HubPrimaryLight,
            selectedTextColor = HubTextWhite,
            unselectedIconColor = HubTextSlate,
            unselectedTextColor = HubTextSlate
        ),
        modifier = modifier.heightIn(min = 48.dp)
    )
}

private fun userIcon(tab: UserTab): ImageVector = when (tab) {
    UserTab.DASHBOARD -> Icons.Outlined.Dashboard
    UserTab.DEVICES -> Icons.Outlined.Devices
    UserTab.NOTIFICATIONS -> Icons.Outlined.Notifications
    UserTab.GMAIL -> Icons.Outlined.MailOutline
    UserTab.PERMISSIONS -> Icons.Outlined.VerifiedUser
    UserTab.ACTIVITY -> Icons.Outlined.History
    UserTab.SETTINGS -> Icons.Outlined.Settings
}

private fun adminIcon(tab: AdminTab): ImageVector = when (tab) {
    AdminTab.OVERVIEW -> Icons.Outlined.Dashboard
    AdminTab.USERS -> Icons.Outlined.People
    AdminTab.DEVICES -> Icons.Outlined.Devices
    AdminTab.NOTIFICATIONS -> Icons.Outlined.NotificationsActive
    AdminTab.EMAIL_CENTER -> Icons.Outlined.Email
    AdminTab.RESEND_API -> Icons.Outlined.CloudSync
    AdminTab.INTEGRATIONS -> Icons.Outlined.Hub
    AdminTab.PERMISSIONS -> Icons.Outlined.AdminPanelSettings
    AdminTab.ANALYTICS -> Icons.Outlined.BarChart
    AdminTab.SECURITY -> Icons.Outlined.Security
    AdminTab.AUDIT_LOGS -> Icons.Outlined.ReceiptLong
    AdminTab.SETTINGS -> Icons.Outlined.Settings
}
