package com.example.ui.screens.profile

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.data.model.Channel
import com.example.data.model.FavoriteChannel
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.toChannel
import com.example.data.repository.resolveDisplayName
import com.example.data.repository.resolveEmailAddress
import com.example.data.repository.resolvePhotoUrlString
import com.example.data.repository.signOutUser
import com.example.ui.components.ChannelCard
import com.example.ui.components.SectionHeader
import com.example.ui.screens.auth.AuthFormValidator
import com.example.ui.strings.AppLanguage
import com.example.ui.strings.LocalizedText
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import androidx.compose.ui.res.stringResource
import com.example.R
import com.google.firebase.auth.FirebaseUser

@Composable
fun ProfileScreen(
    strings: LocalizedText,
    firebaseUser: FirebaseUser,
    userProfile: UserProfile?,
    isAdmin: Boolean,
    darkMode: Boolean,
    language: AppLanguage,
    favorites: List<FavoriteChannel>,
    watchHistory: List<WatchHistoryEntry>,
    onToggleDarkMode: (Boolean) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onUpdateDisplayName: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAdminDashboard: () -> Unit,
    onBeforeSignOut: (suspend () -> Unit)? = null,
    onClaimAdmin: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val displayName = userProfile?.displayName?.takeIf { it.isNotBlank() }
        ?: firebaseUser.resolveDisplayName()
    val email = userProfile?.email?.takeIf { it.isNotBlank() }
        ?: firebaseUser.resolveEmailAddress()
    val photoUrl = userProfile?.photoUrl?.takeIf { it.isNotBlank() }
        ?: firebaseUser.resolvePhotoUrlString()

    var showEditNameDialog by remember { mutableStateOf(false) }
    var editedName by remember(displayName) { mutableStateOf(displayName) }
    var editNameError by remember { mutableStateOf<String?>(null) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    val providerIds = remember(firebaseUser) {
        firebaseUser.providerData
            .map { it.providerId }
            .filter { it != "firebase" }
            .distinct()
    }
    val accountTypeLabel = remember(providerIds, isAdmin) {
        AuthFormValidator.resolveAccountTypeLabel(providerIds, isAdmin)
    }
    val providerBadgeLabel = remember(providerIds) {
        AuthFormValidator.resolveProviderBadgeLabel(providerIds)
    }
    val isEmailVerified = firebaseUser.isEmailVerified

    val favoriteIds = remember(favorites) { favorites.map { it.channelId }.toSet() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("profile_screen"),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Profile Header Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(68.dp),
                        shape = CircleShape,
                        color = ElectricBlue,
                        border = BorderStroke(2.dp, ElectricBlueBright.copy(alpha = 0.75f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                        val avatarRequest = remember(context, photoUrl) {
                            if (photoUrl.isBlank()) null
                            else ImageRequest.Builder(context)
                                .data(photoUrl)
                                .size(192)
                                .crossfade(false)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .build()
                        }
                        Text(
                            text = displayName.take(1).uppercase(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = CrispWhite
                        )
                        if (avatarRequest != null) {
                            AsyncImage(
                                model = avatarRequest,
                                contentDescription = "$displayName avatar",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isAdmin) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = SoftPurple.copy(alpha = 0.22f),
                                    border = BorderStroke(1.dp, SoftPurple)
                                ) {
                                    Text(
                                        text = "ADMIN",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftPurple,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        val subtitleContact = email.ifBlank {
                            firebaseUser.phoneNumber?.takeIf { it.isNotBlank() } ?: "No Gmail linked"
                        }
                        Text(
                            text = subtitleContact,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("profile_email_text")
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${favorites.size} Favorites • ${watchHistory.size} Watched",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricBlueBright
                        )
                    }

                    IconButton(
                        onClick = {
                            editedName = displayName
                            editNameError = null
                            showEditNameDialog = true
                        },
                        modifier = Modifier.testTag("edit_profile_name_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit display name",
                            tint = ElectricBlueBright
                        )
                    }
                }
            }
        }

        // Account Type & Authentication Details Card
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_account_details_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.profile_account_details),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = (if (isEmailVerified) EmeraldOnline else AmberWarning).copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                (if (isEmailVerified) EmeraldOnline else AmberWarning).copy(alpha = 0.55f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (isEmailVerified) EmeraldOnline else AmberWarning,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isEmailVerified) "Verified" else "Pending",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isEmailVerified) EmeraldOnline else AmberWarning
                                )
                            }
                        }
                    }

                    AccountDetailRow(
                        icon = Icons.Filled.Badge,
                        label = stringResource(R.string.profile_account_type),
                        value = accountTypeLabel
                    )
                    AccountDetailRow(
                        icon = Icons.Filled.Security,
                        label = stringResource(R.string.profile_sign_in_provider),
                        value = providerBadgeLabel
                    )
                }
            }
        }

        // Admin Dashboard Entry or Claim Admin Card
        if (isAdmin) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_admin_dashboard_card")
                        .clickable { onOpenAdminDashboard() },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = SoftPurple.copy(alpha = 0.16f)),
                    border = BorderStroke(1.dp, SoftPurple.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = strings.adminDashboard,
                            tint = SoftPurple,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.adminDashboard,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Live activity monitor, channels, countries, categories & users",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null
                        )
                    }
                }
            }
        } else {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("claim_admin_card")
                        .clickable { onClaimAdmin() },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = LivePulseRed.copy(alpha = 0.14f)),
                    border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = "Claim Admin",
                            tint = LivePulseRed,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Claim Admin Access (No Reinstall)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tap here to instantly promote account to admin (jahedhossen676@gmail.com)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Personal Quick Settings
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = strings.darkModeLabel, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (darkMode) "Dark Navy & Obsidian" else "Clean Light Surface",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = darkMode,
                            onCheckedChange = onToggleDarkMode,
                            modifier = Modifier.testTag("profile_dark_mode_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = strings.languageLabel, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                val selected = lang == language
                                Surface(
                                    onClick = { onSelectLanguage(lang) },
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = lang.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) CrispWhite else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSettings() }
                            .padding(vertical = 12.dp)
                            .testTag("profile_open_settings"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = null, tint = ElectricBlueBright)
                            Text(
                                text = "${strings.settingsTitle} • Privacy, Terms & About",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    }
                }
            }
        }

        // Watch History Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(title = strings.watchHistoryTitle, modifier = Modifier.weight(1f))
                if (watchHistory.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Clear")
                    }
                }
            }
        }

        if (watchHistory.isEmpty()) {
            item {
                Text(
                    text = "Channels you watch will appear here for one-tap continuation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(watchHistory.take(8), key = { "wh_${it.channelId}" }) { entry ->
                val ch = entry.toChannel()
                ChannelCard(
                    channel = ch,
                    isFavorite = ch.id in favoriteIds,
                    onPlay = onPlayChannel,
                    onToggleFavorite = onToggleFavorite
                )
            }
        }

        // Sign Out Button
        item {
            OutlinedButton(
                onClick = { showSignOutDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = LivePulseRed),
                border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.6f))
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text(text = "${strings.signOut} / Switch Gmail", style = MaterialTheme.typography.titleSmall)
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text(stringResource(R.string.profile_edit_profile)) },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = {
                        editedName = it.take(AuthFormValidator.MAX_NAME_LENGTH)
                        editNameError = null
                    },
                    label = { Text("Display Name") },
                    isError = editNameError != null,
                    supportingText = editNameError?.let { err -> { Text(err) } },
                    singleLine = true,
                    modifier = Modifier.testTag("edit_profile_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = editedName.trim()
                        if (trimmed.length < 2) {
                            editNameError = "Display name must be at least 2 characters."
                        } else {
                            onUpdateDisplayName(trimmed)
                            showEditNameDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_profile_name_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(stringResource(R.string.profile_sign_out_confirm_title)) },
            text = { Text(stringResource(R.string.profile_sign_out_confirm_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        signOutUser(
                            credentialManager = credentialManager,
                            scope = scope,
                            onBeforeSignOut = onBeforeSignOut
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LivePulseRed,
                        contentColor = CrispWhite
                    ),
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text(strings.signOut)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AccountDetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ElectricBlueBright,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
