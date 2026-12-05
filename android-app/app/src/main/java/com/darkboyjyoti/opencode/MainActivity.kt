package com.darkboyjyoti.opencode

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.darkboyjyoti.opencode.data.TermuxBridge
import com.darkboyjyoti.opencode.ui.AppScreen
import com.darkboyjyoti.opencode.ui.MainViewModel
import com.darkboyjyoti.opencode.ui.screens.AgentPickerSheet
import com.darkboyjyoti.opencode.ui.screens.ChatScreen
import com.darkboyjyoti.opencode.ui.screens.DiffViewerSheet
import com.darkboyjyoti.opencode.ui.screens.McpScreen
import com.darkboyjyoti.opencode.ui.screens.ModelPickerSheet
import com.darkboyjyoti.opencode.ui.screens.PermissionSheet
import com.darkboyjyoti.opencode.ui.screens.SessionDrawerContent
import com.darkboyjyoti.opencode.ui.screens.SettingsScreen
import com.darkboyjyoti.opencode.ui.screens.SkillsScreen
import com.darkboyjyoti.opencode.ui.theme.OpenCodeTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.state.collectAsStateWithLifecycle()
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            val snackbarHostState = remember { SnackbarHostState() }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) {
                vm.refreshTermuxStatus()
                if (it) vm.startTermuxServer()
            }

            val requestTermuxPermission = {
                permissionLauncher.launch(TermuxBridge.RUN_COMMAND_PERMISSION)
            }

            LaunchedEffect(state.toastMessage) {
                state.toastMessage?.let {
                    snackbarHostState.showSnackbar(it)
                    vm.dismissToast()
                }
            }

            LaunchedEffect(state.errorMessage) {
                state.errorMessage?.let {
                    snackbarHostState.showSnackbar("Error: $it")
                    vm.dismissError()
                }
            }

            OpenCodeTheme(dynamicColor = state.settings.dynamicColor) {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        SessionDrawerContent(
                            state = state,
                            vm = vm,
                            onCloseDrawer = { scope.launch { drawerState.close() } },
                        )
                    },
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val openDrawer = { scope.launch { drawerState.open() }; Unit }
                        when (state.screen) {
                            AppScreen.CHAT -> ChatScreen(
                                state = state,
                                vm = vm,
                                onOpenDrawer = openDrawer,
                                onRequestTermuxPermission = requestTermuxPermission,
                            )
                            AppScreen.MCPS -> McpScreen(
                                state = state,
                                vm = vm,
                                onOpenDrawer = openDrawer,
                            )
                            AppScreen.SKILLS -> SkillsScreen(
                                state = state,
                                vm = vm,
                                onOpenDrawer = openDrawer,
                            )
                            AppScreen.SETTINGS -> SettingsScreen(
                                state = state,
                                vm = vm,
                                onOpenDrawer = openDrawer,
                                onRequestTermuxPermission = requestTermuxPermission,
                            )
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 76.dp, start = 12.dp, end = 12.dp),
                        )
                    }
                }

                if (state.showModelPicker) {
                    ModelPickerSheet(state = state, vm = vm)
                }
                if (state.showAgentPicker) {
                    AgentPickerSheet(state = state, vm = vm)
                }
                if (state.showDiffSheet) {
                    DiffViewerSheet(state = state, vm = vm)
                }
                state.pendingPermissions.firstOrNull()?.let { pending ->
                    PermissionSheet(req = pending, vm = vm)
                }
            }
        }
    }
}
