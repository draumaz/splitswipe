package com.splitswipe.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.splitswipe.app.shizuku.ShizukuShell
import com.splitswipe.app.shizuku.ShizukuState
import com.splitswipe.app.splitscreen.SplitScreenController
import com.splitswipe.app.ui.theme.SplitSwipeTheme
import com.splitswipe.app.util.HapticFeedback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SplitSwipeTheme {
                SplitSwipeScreen()
            }
        }
    }
}

@Composable
private fun SplitSwipeScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val shizukuState by ShizukuShell.state.collectAsState()
    var gestureEnabled by remember { mutableStateOf(false) }
    var isUpdatingGesture by remember { mutableStateOf(false) }
    var hapticsEnabled by remember { mutableStateOf(HapticFeedback.isEnabled(context)) }
    var hasAutoPrompted by remember { mutableStateOf(false) }

    fun refreshGestureState() {
        scope.launch {
            val enabled = withContext(Dispatchers.IO) { SplitScreenController.isGestureEnabled(context) }
            if (enabled != null) {
                gestureEnabled = enabled
            }
        }
    }

    // Refresh Shizuku and gesture state whenever the user returns to the app.
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    ShizukuShell.refreshState()
                    refreshGestureState()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Prompt for Shizuku access automatically on launch if Shizuku is running without permission.
    LaunchedEffect(shizukuState) {
        when (shizukuState) {
            ShizukuState.PERMISSION_REQUIRED -> {
                if (!hasAutoPrompted) {
                    hasAutoPrompted = true
                    ShizukuShell.requestPermission()
                }
            }
            ShizukuState.READY -> {
                refreshGestureState()
            }
            else -> Unit
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Minimalist header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(56.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.ic_splitscreen),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.app_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Shizuku backbone status card
            ShizukuStatusCard(
                state = shizukuState,
                onRequestPermission = { ShizukuShell.requestPermission() },
                onOpenShizuku = { ShizukuShell.openShizukuApp(context) },
            )

            // Primary split-screen gesture toggle card
            val canToggle = shizukuState == ShizukuState.READY && !isUpdatingGesture
            Card(
                shape = RoundedCornerShape(24.dp),
                colors =
                    CardDefaults.cardColors(
                        containerColor =
                            if (gestureEnabled && shizukuState == ShizukuState.READY) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .clickable {
                            when {
                                shizukuState == ShizukuState.PERMISSION_REQUIRED -> {
                                    ShizukuShell.requestPermission()
                                }
                                shizukuState != ShizukuState.READY -> {
                                    ShizukuShell.openShizukuApp(context)
                                }
                                !isUpdatingGesture -> {
                                    val target = !gestureEnabled
                                    gestureEnabled = target
                                    isUpdatingGesture = true
                                    scope.launch {
                                        val ok =
                                            withContext(Dispatchers.IO) {
                                                SplitScreenController.setGestureEnabled(context, target)
                                            }
                                        if (!ok) {
                                            refreshGestureState()
                                        }
                                        isUpdatingGesture = false
                                    }
                                }
                            }
                        },
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.split_gesture_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.split_gesture_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Switch(
                        checked = gestureEnabled,
                        enabled = canToggle,
                        onCheckedChange = { target ->
                            gestureEnabled = target
                            isUpdatingGesture = true
                            scope.launch {
                                val ok =
                                    withContext(Dispatchers.IO) {
                                        SplitScreenController.setGestureEnabled(context, target)
                                    }
                                if (!ok) {
                                    refreshGestureState()
                                }
                                isUpdatingGesture = false
                            }
                        },
                    )
                }
            }

            // Secondary haptics toggle
            Card(
                shape = RoundedCornerShape(20.dp),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            val next = !hapticsEnabled
                            hapticsEnabled = next
                            HapticFeedback.setEnabled(context, next)
                        },
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.haptics_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.haptics_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Switch(
                        checked = hapticsEnabled,
                        onCheckedChange = { next ->
                            hapticsEnabled = next
                            HapticFeedback.setEnabled(context, next)
                        },
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Subtle usage note
            Text(
                text = stringResource(R.string.usage_footnote),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun ShizukuStatusCard(
    state: ShizukuState,
    onRequestPermission: () -> Unit,
    onOpenShizuku: () -> Unit,
) {
    val isReady = state == ShizukuState.READY
    val containerColor =
        when (state) {
            ShizukuState.READY -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
            ShizukuState.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
            ShizukuState.NOT_RUNNING, ShizukuState.NOT_INSTALLED ->
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
        }
    val dotColor =
        when (state) {
            ShizukuState.READY -> MaterialTheme.colorScheme.primary
            ShizukuState.PERMISSION_REQUIRED -> MaterialTheme.colorScheme.tertiary
            ShizukuState.NOT_RUNNING, ShizukuState.NOT_INSTALLED -> MaterialTheme.colorScheme.error
        }
    val titleRes =
        when (state) {
            ShizukuState.READY -> R.string.shizuku_ready_title
            ShizukuState.PERMISSION_REQUIRED -> R.string.shizuku_permission_title
            ShizukuState.NOT_RUNNING -> R.string.shizuku_not_running_title
            ShizukuState.NOT_INSTALLED -> R.string.shizuku_not_installed_title
        }
    val descRes =
        when (state) {
            ShizukuState.READY -> R.string.shizuku_ready_desc
            ShizukuState.PERMISSION_REQUIRED -> R.string.shizuku_permission_desc
            ShizukuState.NOT_RUNNING -> R.string.shizuku_not_running_desc
            ShizukuState.NOT_INSTALLED -> R.string.shizuku_not_installed_desc
        }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                )
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                text = stringResource(descRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            AnimatedVisibility(visible = !isReady) {
                when (state) {
                    ShizukuState.PERMISSION_REQUIRED -> {
                        Button(onClick = onRequestPermission) {
                            Text(stringResource(R.string.action_grant_shizuku))
                        }
                    }
                    ShizukuState.NOT_RUNNING -> {
                        FilledTonalButton(onClick = onOpenShizuku) {
                            Text(stringResource(R.string.action_open_shizuku))
                        }
                    }
                    ShizukuState.NOT_INSTALLED -> {
                        FilledTonalButton(onClick = onOpenShizuku) {
                            Text(stringResource(R.string.action_get_shizuku))
                        }
                    }
                    ShizukuState.READY -> Unit
                }
            }
        }
    }
}
