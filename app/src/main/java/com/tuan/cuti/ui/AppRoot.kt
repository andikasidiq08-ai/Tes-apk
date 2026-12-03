@file:OptIn(ExperimentalMaterial3Api::class)

package com.tuan.cuti.ui

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreTime
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tuan.cuti.AppViewModel
import com.tuan.cuti.Screen
import com.tuan.cuti.UiState
import com.tuan.cuti.data.AppData
import kotlinx.coroutines.launch

@Composable
fun AppRoot(vm: AppViewModel, activity: Activity, onUnlock: () -> Unit) {
    when {
        vm.locked -> LockScreen(vm.lockError, onUnlock)
        else -> when (val s = vm.state) {
            UiState.NotConfigured -> CenterMessage(
                "Aplikasi belum dikonfigurasi",
                "APK ini dibuat tanpa pengaturan Microsoft 365 / SharePoint. " +
                    "Isi GitHub Variables sesuai PANDUAN-SETUP.md lalu build ulang.",
            )
            UiState.Loading -> CenterLoading()
            UiState.SignedOut ->
                if (vm.isDemo) DemoLoginScreen(vm) else LoginScreen(vm.busy) { vm.signIn(activity) }
            is UiState.Error -> ErrorScreen(s, vm, activity)
            is UiState.Ready -> MainScaffold(vm, s.data, activity)
        }
    }
}

@Composable
private fun LockScreen(error: String?, onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Lock, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Sistem Cuti terkunci", style = MaterialTheme.typography.headlineSmall)
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlock) { Text("Buka kunci") }
    }
}

@Composable
private fun LoginScreen(busy: Boolean, onSignIn: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.EventNote, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Sistem Cuti", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "Masuk dengan akun Microsoft 365 kantor Anda.",
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = onSignIn, enabled = !busy, modifier = Modifier.widthIn(min = 240.dp)) {
            Text(if (busy) "Memproses…" else "Masuk dengan Microsoft")
        }
    }
}

@Composable
private fun DemoLoginScreen(vm: AppViewModel) {
    var user by rememberSaveable { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let { snackbar.showSnackbar(it); vm.message = null }
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(32.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.EventNote, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text("Sistem Cuti", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("MODE DEMO", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            Text(
                "Data contoh di tablet ini saja. Tidak terhubung ke Microsoft 365 / SharePoint.",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(24.dp))
            Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    user, { user = it.take(40) },
                    label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    pass, { pass = it.take(64) },
                    label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { vm.demoSignIn(user, pass); pass = "" },
                    enabled = user.isNotBlank() && pass.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Masuk") }
                Text("Akun demo tersedia:", style = MaterialTheme.typography.labelLarge)
                vm.demo?.accounts?.forEach {
                    Text("• ${it.username} — ${it.role}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun ErrorScreen(s: UiState.Error, vm: AppViewModel, activity: Activity) {
    Column(
        Modifier.fillMaxSize().padding(32.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Tidak dapat memuat data", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(s.message, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        if (s.needsReauth) {
            Button(onClick = { vm.reauth(activity) }, enabled = !vm.busy) { Text("Masuk ulang") }
        } else {
            Button(onClick = { vm.refresh() }, enabled = !vm.busy) { Text("Coba lagi") }
        }
        Spacer(Modifier.height(24.dp))
        HorizontalDivider()
        Spacer(Modifier.height(16.dp))
        Text("Khusus admin: jika daftar SharePoint belum dibuat", style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { vm.provision(activity) }, enabled = !vm.busy) { Text("Siapkan SharePoint") }
        vm.setupLog.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { vm.signOut() }) { Text("Keluar") }
    }
}

@Composable
fun CenterLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun CenterMessage(title: String, body: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, textAlign = TextAlign.Center)
    }
}

private fun Screen.icon(): ImageVector = when (this) {
    Screen.HOME -> Icons.Filled.Home
    Screen.PLAN -> Icons.Filled.EditCalendar
    Screen.REQUEST_LEAVE -> Icons.Filled.EventNote
    Screen.REQUEST_COMP -> Icons.Filled.Schedule
    Screen.INPUT_COMP -> Icons.Filled.MoreTime
    Screen.APPROVAL -> Icons.Filled.CheckCircle
    Screen.HISTORY -> Icons.Filled.History
    Screen.CALENDAR -> Icons.Filled.CalendarMonth
    Screen.HOLIDAYS -> Icons.Filled.Celebration
    Screen.SETTINGS -> Icons.Filled.Settings
}

@Composable
private fun MainScaffold(vm: AppViewModel, data: AppData, activity: Activity) {
    val wide = LocalConfiguration.current.screenWidthDp >= 840
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    val menu: @Composable () -> Unit = {
        DrawerContent(vm, data) { target ->
            vm.screen = target
            scope.launch { drawerState.close() }
        }
    }

    val body: @Composable () -> Unit = {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(if (vm.isDemo) "${vm.screen.title} · DEMO" else vm.screen.title) },
                    navigationIcon = {
                        if (!wide) {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Filled.Menu, "Menu")
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { vm.refresh() }, enabled = !vm.busy) {
                            Icon(Icons.Filled.Refresh, "Muat ulang")
                        }
                        IconButton(onClick = { vm.lock() }) { Icon(Icons.Filled.Lock, "Kunci") }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Box(Modifier.fillMaxSize()) {
                    ScreenContent(vm, data, activity)
                }
            }
        }
    }

    if (wide) {
        PermanentNavigationDrawer(drawerContent = { PermanentDrawerSheet(Modifier.widthIn(max = 300.dp)) { menu() } }) {
            body()
        }
    } else {
        ModalNavigationDrawer(drawerState = drawerState, drawerContent = { ModalDrawerSheet { menu() } }) {
            body()
        }
    }
}

@Composable
private fun DrawerContent(vm: AppViewModel, data: AppData, onSelect: (Screen) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
        Text("Sistem Cuti", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(12.dp))
        Text(
            data.me.name,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(12.dp))
        Screen.entries.filter { !it.approverOnly || data.isApprover }.forEach { sc ->
            if (sc == Screen.CALENDAR) HorizontalDivider(Modifier.padding(vertical = 8.dp))
            NavigationDrawerItem(
                label = { Text(sc.title) },
                icon = { Icon(sc.icon(), null) },
                selected = vm.screen == sc,
                onClick = { onSelect(sc) },
                badge = {
                    if (sc == Screen.APPROVAL && data.toApprove.isNotEmpty()) {
                        Badge { Text("${data.toApprove.size}") }
                    }
                },
            )
        }
    }
}

@Composable
private fun ScreenContent(vm: AppViewModel, data: AppData, activity: Activity) {
    when (vm.screen) {
        Screen.HOME -> HomeScreen(vm, data)
        Screen.PLAN -> PlanScreen(vm, data)
        Screen.REQUEST_LEAVE -> RequestLeaveScreen(vm, data)
        Screen.REQUEST_COMP -> RequestCompScreen(vm, data)
        Screen.INPUT_COMP -> InputCompScreen(vm, data)
        Screen.APPROVAL -> ApprovalScreen(vm, data)
        Screen.HISTORY -> HistoryScreen(vm, data)
        Screen.CALENDAR -> CalendarScreen(data)
        Screen.HOLIDAYS -> HolidaysScreen(data)
        Screen.SETTINGS -> SettingsScreen(vm, data, activity)
    }
}

@Composable
fun ScreenColumn(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) { content() }
    }
}

@Composable
fun KeyValue(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
        Text(v, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
