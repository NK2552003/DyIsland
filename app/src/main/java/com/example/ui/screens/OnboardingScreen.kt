package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.R
import com.example.core.permissions.PermissionSnapshot
import com.example.core.permissions.PermissionStatusChecker
import com.example.ui.components.PreferenceDivider
import com.example.ui.components.PreferenceGroup
import com.example.ui.components.PreferenceSectionHeader
import com.example.ui.theme.EmeraldLive
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun OnboardingScreen(
    permissions: PermissionSnapshot,
    permissionChecker: PermissionStatusChecker,
    onRefreshPermissions: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val runtimePermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            add(Manifest.permission.READ_PHONE_STATE)
            add(Manifest.permission.ANSWER_PHONE_CALLS)
        }
    }
    val multiplePermissionsState = rememberMultiplePermissionsState(runtimePermissions)

    LaunchedEffect(multiplePermissionsState.allPermissionsGranted, multiplePermissionsState.revokedPermissions.size) {
        onRefreshPermissions()
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_island_hero_1798607439008)
    } else null

    val allRuntimeGranted = permissions.bluetoothConnectGranted &&
        permissions.phoneStateGranted &&
        permissions.answerCallsGranted &&
        permissions.postNotificationsGranted

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 26.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 8.5f)
                        .clip(RoundedCornerShape(22.dp))
                        .border(
                            width = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(22.dp)
                        )
                ) {
                    AsyncImage(
                        model = R.drawable.img_island_hero_1798607439008,
                        contentDescription = stringResource(R.string.cd_hero_banner),
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color(0xF0000000))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_title),
                            fontSize = 22.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.onboarding_subtitle),
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            item(key = "required_group") {
                Column {
                    PreferenceSectionHeader("Required Access")
                    PreferenceGroup {
                        PermissionCard(
                            icon = Icons.Rounded.AccessibilityNew,
                            title = stringResource(R.string.perm_accessibility_title),
                            description = stringResource(R.string.perm_accessibility_desc),
                            granted = permissions.accessibilityEnabled,
                            requiredBadge = "Required",
                            testTag = "perm_accessibility_btn",
                            onAction = {
                                context.startActivity(permissionChecker.accessibilitySettingsIntent())
                            }
                        )
                        PreferenceDivider(insetStart = 66.dp)
                        PermissionCard(
                            icon = Icons.Rounded.NotificationsActive,
                            title = stringResource(R.string.perm_notifications_title),
                            description = stringResource(R.string.perm_notifications_desc),
                            granted = permissions.notificationListenerEnabled,
                            requiredBadge = "Required",
                            testTag = "perm_notif_listener_btn",
                            onAction = {
                                context.startActivity(permissionChecker.notificationListenerSettingsIntent())
                            }
                        )
                    }
                }
            }

            item(key = "optional_group") {
                Column {
                    PreferenceSectionHeader("Enhanced Features")
                    PreferenceGroup {
                        PermissionCard(
                            icon = Icons.Rounded.Bluetooth,
                            title = "Bluetooth, Calls & Alerts",
                            description = "Enables headphone battery telemetry, live call controls, and timer alerts.",
                            granted = allRuntimeGranted,
                            requiredBadge = "Optional",
                            testTag = "perm_runtime_btn",
                            onAction = {
                                multiplePermissionsState.launchMultiplePermissionRequest()
                            }
                        )
                        PreferenceDivider(insetStart = 66.dp)
                        PermissionCard(
                            icon = Icons.Rounded.BatteryChargingFull,
                            title = stringResource(R.string.perm_battery_title),
                            description = stringResource(R.string.perm_battery_desc),
                            granted = permissions.batteryOptimizationIgnored,
                            requiredBadge = "Recommended",
                            testTag = "perm_battery_btn",
                            onAction = {
                                runCatching {
                                    context.startActivity(permissionChecker.batteryOptimizationIntent())
                                }
                            }
                        )
                    }
                }
            }

            item(key = "continue_cta") {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onComplete,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("onboarding_continue_button")
                ) {
                    Text(
                        text = if (permissions.corePermissionsReady) "Launch Island Studio" else stringResource(R.string.action_skip_to_studio),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    requiredBadge: String,
    testTag: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    if (granted) EmeraldLive.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                )
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = title,
                tint = if (granted) EmeraldLive else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (granted) EmeraldLive.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
            ) {
                Text(
                    text = if (granted) "Granted" else requiredBadge,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (granted) EmeraldLive else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
            Text(
                text = description,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        FilledTonalButton(
            onClick = onAction,
            enabled = !granted,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                disabledContainerColor = EmeraldLive.copy(alpha = 0.14f),
                disabledContentColor = EmeraldLive
            ),
            modifier = Modifier.testTag(testTag)
        ) {
            Text(
                text = if (granted) stringResource(R.string.action_granted) else stringResource(R.string.action_grant),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
