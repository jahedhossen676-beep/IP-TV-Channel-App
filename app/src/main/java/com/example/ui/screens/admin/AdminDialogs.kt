package com.example.ui.screens.admin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.graphics.scale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Category
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.Country
import com.example.data.model.DuplicateGroup
import com.example.data.model.PlaybackMethod
import com.example.data.model.StreamFormat
import com.example.data.network.StreamHealthCheckResult
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import com.example.ui.components.ChannelLogoAvatar
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private fun encodePickedLogoToDataUri(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        val original = BitmapFactory.decodeStream(stream) ?: return null
        var resized: Bitmap? = null
        try {
            val maxDim = 160
            val scale = minOf(maxDim.toFloat() / original.width, maxDim.toFloat() / original.height, 1f)
            val w = (original.width * scale).toInt().coerceAtLeast(1)
            val h = (original.height * scale).toInt().coerceAtLeast(1)
            resized = original.scale(w, h)
            val out = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, 82, out)
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64"
        } finally {
            if (resized != null && resized !== original) {
                resized.recycle()
            }
            original.recycle()
        }
    }
}.getOrNull()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelEditorDialog(
    initialChannel: Channel?,
    countries: List<Country>,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onTestStreamUrl: (suspend (channelId: String, name: String, url: String, format: String, ytChannelId: String, ytVideoId: String) -> StreamHealthCheckResult)? = null,
    onSave: (Channel, Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEdit = initialChannel != null
    val effectiveCountries = remember(countries) {
        countries.ifEmpty { WorldCountriesCatalog.allCountries }
    }
    val effectiveCategories = remember(categories) {
        categories.ifEmpty { CatalogSeeder.defaultCategories }
    }

    var name by remember { mutableStateOf(initialChannel?.name ?: "") }
    var logoUrl by remember { mutableStateOf(initialChannel?.logoUrl ?: "") }
    var streamUrl by remember { mutableStateOf(initialChannel?.streamUrl ?: "") }
    var officialWebsite by remember { mutableStateOf(initialChannel?.officialWebsite ?: "") }
    var description by remember { mutableStateOf(initialChannel?.description ?: "") }
    var countrySearch by remember { mutableStateOf("") }
    var isUploadingLogo by remember { mutableStateOf(false) }
    var selectedCountry by remember {
        mutableStateOf(
            effectiveCountries.firstOrNull { it.code.equals(initialChannel?.countryCode, ignoreCase = true) }
                ?: initialChannel?.takeIf { it.countryCode.isNotBlank() }?.let { ch ->
                    Country(
                        code = ch.countryCode.uppercase(),
                        name = ch.countryName.ifBlank { ch.countryCode.uppercase() },
                        flagEmoji = ch.countryFlag.ifBlank { WorldCountriesCatalog.isoToFlagEmoji(ch.countryCode) }
                    )
                }
                ?: effectiveCountries.firstOrNull()
                ?: Country(code = "BD", name = "Bangladesh", flagEmoji = "🇧🇩")
        )
    }
    var selectedCategory by remember {
        mutableStateOf(
            initialChannel?.category?.takeIf { it.isNotBlank() }
                ?: effectiveCategories.firstOrNull()?.name
                ?: "News TV"
        )
    }
    var language by remember { mutableStateOf(initialChannel?.language ?: "Bengali") }
    var networkType by remember { mutableStateOf(initialChannel?.networkType ?: "Public") }
    var playbackMethod by remember { mutableStateOf(initialChannel?.effectivePlaybackMethod() ?: PlaybackMethod.DIRECT_HLS) }
    var youtubeChannelId by remember { mutableStateOf(initialChannel?.youtubeChannelId ?: "") }
    var youtubeVideoId by remember { mutableStateOf(initialChannel?.youtubeVideoId ?: "") }
    var streamFormat by remember { mutableStateOf(initialChannel?.streamFormat ?: "HLS") }
    var selectedStatus by remember {
        mutableStateOf(ChannelStatus.fromRaw(initialChannel?.status ?: ChannelStatus.ACTIVE.value))
    }
    var featured by remember { mutableStateOf(initialChannel?.featured ?: false) }
    var popular by remember { mutableStateOf(initialChannel?.popular ?: false) }
    var trending by remember { mutableStateOf(initialChannel?.trending ?: false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isTestingStream by remember { mutableStateOf(false) }
    var streamTestResult by remember { mutableStateOf<StreamHealthCheckResult?>(null) }

    var countryExpanded by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var methodExpanded by remember { mutableStateOf(false) }
    var formatExpanded by remember { mutableStateOf(false) }
    var statusExpanded by remember { mutableStateOf(false) }

    val filteredCountries = remember(effectiveCountries, countrySearch) {
        val q = countrySearch.trim()
        if (q.isBlank()) effectiveCountries
        else effectiveCountries.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.code.contains(q, ignoreCase = true) ||
                it.nativeName.contains(q, ignoreCase = true)
        }
    }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isUploadingLogo = true
            validationError = null
            scope.launch {
                val encoded = withContext(Dispatchers.IO) {
                    encodePickedLogoToDataUri(context, uri)
                }
                isUploadingLogo = false
                if (encoded != null && encoded.length <= 95000) {
                    logoUrl = encoded
                } else {
                    validationError = "Logo image too large; please choose a smaller image or enter a URL."
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Edit Channel" else "Add TV Channel") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ChannelLogoAvatar(logoUrl = logoUrl, channelName = name.ifBlank { "TV" }, size = 56.dp)
                    OutlinedButton(
                        enabled = !isUploadingLogo,
                        onClick = {
                            logoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isUploadingLogo) "Encoding..." else "Upload Logo")
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Channel Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = logoUrl,
                    onValueChange = { logoUrl = it },
                    label = { Text("Logo URL (or uploaded)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Status Dropdown
                ExposedDropdownMenuBox(
                    expanded = statusExpanded,
                    onExpandedChange = { statusExpanded = !statusExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedStatus.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Channel Status") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusExpanded) },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = statusExpanded,
                        onDismissRequest = { statusExpanded = false }
                    ) {
                        ChannelStatus.entries.forEach { st ->
                            DropdownMenuItem(
                                text = { Text(st.label) },
                                onClick = {
                                    selectedStatus = st
                                    statusExpanded = false
                                }
                            )
                        }
                    }
                }

                // Playback Method Dropdown
                ExposedDropdownMenuBox(
                    expanded = methodExpanded,
                    onExpandedChange = { methodExpanded = !methodExpanded }
                ) {
                    OutlinedTextField(
                        value = playbackMethod.displayLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Playback Method") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = methodExpanded) },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = methodExpanded,
                        onDismissRequest = { methodExpanded = false }
                    ) {
                        PlaybackMethod.entries.forEach { method ->
                            DropdownMenuItem(
                                text = { Text(method.displayLabel) },
                                onClick = {
                                    playbackMethod = method
                                    if (method == PlaybackMethod.YOUTUBE_EMBED) {
                                        streamFormat = StreamFormat.YOUTUBE.label
                                    } else if (streamFormat == StreamFormat.YOUTUBE.label) {
                                        streamFormat = StreamFormat.HLS.label
                                    }
                                    methodExpanded = false
                                }
                            )
                        }
                    }
                }

                if (playbackMethod == PlaybackMethod.YOUTUBE_EMBED || youtubeChannelId.isNotBlank() || youtubeVideoId.isNotBlank()) {
                    OutlinedTextField(
                        value = youtubeChannelId,
                        onValueChange = {
                            youtubeChannelId = it.trim()
                            streamTestResult = null
                        },
                        label = { Text("Official YouTube Channel ID (UC...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = youtubeVideoId,
                        onValueChange = {
                            youtubeVideoId = it.trim()
                            streamTestResult = null
                        },
                        label = { Text("Official YouTube Live Video ID (11 chars)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = {
                        streamUrl = it
                        streamTestResult = null
                        val trimmed = it.trim().lowercase()
                        if ((trimmed.startsWith("http://") || trimmed.startsWith("https://")) &&
                            selectedStatus == ChannelStatus.PENDING_STREAM
                        ) {
                            selectedStatus = ChannelStatus.ACTIVE
                        }
                    },
                    label = {
                        Text(
                            if (playbackMethod == PlaybackMethod.YOUTUBE_EMBED) {
                                "YouTube Watch URL (auto-built from ID if blank)"
                            } else if (selectedStatus == ChannelStatus.PENDING_STREAM) {
                                "Streaming URL (optional while pending)"
                            } else {
                                "Streaming URL (https://...m3u8) *"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (onTestStreamUrl != null) {
                    val canTest = !isTestingStream && (
                        streamUrl.isNotBlank() ||
                            youtubeVideoId.isNotBlank() ||
                            youtubeChannelId.isNotBlank()
                        )
                    OutlinedButton(
                        enabled = canTest,
                        onClick = {
                            isTestingStream = true
                            streamTestResult = null
                            scope.launch {
                                val res = onTestStreamUrl(
                                    initialChannel?.id.orEmpty(),
                                    name,
                                    streamUrl,
                                    streamFormat,
                                    youtubeChannelId,
                                    youtubeVideoId
                                )
                                streamTestResult = res
                                selectedStatus = when {
                                    res.isHealthy -> ChannelStatus.ACTIVE
                                    res.statusCategory == "auth_required" -> ChannelStatus.AUTH_REQUIRED
                                    res.statusCategory == "invalid_url" -> ChannelStatus.INVALID_URL
                                    else -> ChannelStatus.BROKEN
                                }
                                isTestingStream = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isTestingStream) "Testing Stream / YouTube Live..." else "Test Stream / YouTube Now")
                    }
                }

                streamTestResult?.let { tr ->
                    val tint = when {
                        tr.isHealthy -> EmeraldOnline
                        tr.statusCategory == "auth_required" -> AmberWarning
                        else -> LivePulseRed
                    }
                    val proto = if (tr.isHttps) "HTTPS" else "HTTP"
                    val cors = if (tr.hasCorsHeader) "CORS" else "No CORS"
                    val summary = when {
                        tr.isHealthy ->
                            "WORKING • HTTP ${tr.httpCode ?: 200} • ${tr.detectedFormat.ifBlank { streamFormat }} • $proto • $cors • ${tr.responseTimeMs}ms"
                        tr.statusCategory == "auth_required" ->
                            "AUTH REQUIRED • ${tr.errorMessage}"
                        tr.statusCategory == "invalid_url" ->
                            "INVALID URL • ${tr.errorMessage}"
                        else ->
                            "UNAVAILABLE • ${tr.errorMessage}"
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = tint.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, tint)
                    ) {
                        Text(
                            text = summary,
                            color = tint,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = officialWebsite,
                    onValueChange = { officialWebsite = it },
                    label = { Text("Official Website (https://...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(600) },
                    label = { Text("Description (optional, max 600 chars)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = countrySearch,
                    onValueChange = { countrySearch = it },
                    label = { Text("Quick filter country list...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Country Dropdown
                ExposedDropdownMenuBox(
                    expanded = countryExpanded,
                    onExpandedChange = { countryExpanded = !countryExpanded }
                ) {
                    OutlinedTextField(
                        value = "${selectedCountry.flagEmoji} ${selectedCountry.name} (${selectedCountry.code})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Country (${filteredCountries.size} shown)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryExpanded) },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = countryExpanded,
                        onDismissRequest = { countryExpanded = false },
                        modifier = Modifier.heightIn(max = 260.dp)
                    ) {
                        if (filteredCountries.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No matching country found") },
                                enabled = false,
                                onClick = { countryExpanded = false }
                            )
                        } else {
                            filteredCountries.forEach { country ->
                                DropdownMenuItem(
                                    text = { Text("${country.flagEmoji} ${country.name} (${country.code})") },
                                    onClick = {
                                        selectedCountry = country
                                        countryExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Category Dropdown
                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = !categoryExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedCategory,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false },
                        modifier = Modifier.heightIn(max = 260.dp)
                    ) {
                        effectiveCategories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.name) },
                                onClick = {
                                    selectedCategory = cat.name
                                    categoryExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = language,
                    onValueChange = { language = it },
                    label = { Text("Language (Bengali, Hindi, English, Arabic...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = networkType,
                    onValueChange = { networkType = it },
                    label = { Text("Network Type (Public, Private, Government...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Stream Format Dropdown
                ExposedDropdownMenuBox(
                    expanded = formatExpanded,
                    onExpandedChange = { formatExpanded = !formatExpanded }
                ) {
                    OutlinedTextField(
                        value = streamFormat,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Stream Format") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = formatExpanded) },
                        modifier = Modifier
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = formatExpanded,
                        onDismissRequest = { formatExpanded = false }
                    ) {
                        StreamFormat.entries.forEach { fmt ->
                            DropdownMenuItem(
                                text = { Text(fmt.label) },
                                onClick = {
                                    streamFormat = fmt.label
                                    formatExpanded = false
                                }
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = featured, onCheckedChange = { featured = it })
                    Text("Featured")
                    Spacer(modifier = Modifier.width(8.dp))
                    Checkbox(checked = popular, onCheckedChange = { popular = it })
                    Text("Popular")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = trending, onCheckedChange = { trending = it })
                    Text("Trending")
                }

                if (validationError != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Text(
                            text = validationError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val cleanName = name.trim()
                val cleanYtChannel = youtubeChannelId.trim()
                val cleanYtVideo = youtubeVideoId.trim()
                val derivedYtUrl = when {
                    cleanYtVideo.isNotBlank() -> "https://www.youtube.com/watch?v=$cleanYtVideo"
                    cleanYtChannel.isNotBlank() -> "https://www.youtube.com/channel/$cleanYtChannel/live"
                    else -> ""
                }
                val cleanUrl = streamUrl.trim().ifBlank {
                    if (playbackMethod == PlaybackMethod.YOUTUBE_EMBED) derivedYtUrl else ""
                }
                val cleanWebsite = officialWebsite.trim()
                if (cleanName.isEmpty()) {
                    validationError = "Channel name is required."
                    return@Button
                }
                if (selectedStatus == ChannelStatus.ACTIVE &&
                    !cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")
                ) {
                    validationError = "Live Active channels require an http(s) stream URL or YouTube Live ID."
                    return@Button
                }
                if (cleanUrl.isNotEmpty() &&
                    !cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")
                ) {
                    validationError = "Stream URL must start with http:// or https://"
                    return@Button
                }
                if (cleanWebsite.isNotEmpty() &&
                    (!cleanWebsite.startsWith("http://") && !cleanWebsite.startsWith("https://") || cleanWebsite.length > 300)
                ) {
                    validationError = "Official website must be a valid http:// or https:// URL (max 300 chars)."
                    return@Button
                }
                val effectiveFormat = if (playbackMethod == PlaybackMethod.YOUTUBE_EMBED) {
                    StreamFormat.YOUTUBE.label
                } else {
                    streamFormat
                }
                val model = (initialChannel ?: Channel()).copy(
                    name = cleanName,
                    logoUrl = logoUrl.trim(),
                    countryCode = selectedCountry.code,
                    countryName = selectedCountry.name,
                    countryFlag = selectedCountry.flagEmoji,
                    category = selectedCategory,
                    language = language.trim().ifBlank { "English" },
                    networkType = networkType.trim().ifBlank { "Public" },
                    description = description.trim().take(600),
                    streamUrl = cleanUrl,
                    officialWebsite = cleanWebsite,
                    streamFormat = effectiveFormat,
                    playbackMethod = playbackMethod.value,
                    youtubeChannelId = cleanYtChannel,
                    youtubeVideoId = cleanYtVideo,
                    status = selectedStatus.value,
                    healthStatus = streamTestResult?.statusCategory ?: (initialChannel?.healthStatus ?: "unknown"),
                    healthError = streamTestResult?.let { if (it.isHealthy) "" else it.errorMessage }
                        ?: (initialChannel?.healthError.orEmpty()),
                    isPermanentError = streamTestResult?.isPermanent ?: (initialChannel?.isPermanentError ?: false),
                    featured = featured,
                    popular = popular,
                    trending = trending
                )
                onSave(model, isEdit)
                onDismiss()
            }) {
                Text(if (isEdit) "Update" else "Save Channel")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun M3uImportDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import Public M3U Playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste a public M3U/M3U8 playlist URL (https://...) or raw #EXTM3U content to import up to 5,000 authorized channels in bulk.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("M3U URL or #EXTM3U text") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = input.isNotBlank(),
                onClick = {
                    onImport(input)
                    onDismiss()
                }
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CategoryEditorDialog(
    initialCategory: Category?,
    onDismiss: () -> Unit,
    onSave: (Category, Boolean) -> Unit
) {
    val isEdit = initialCategory != null
    var name by remember { mutableStateOf(initialCategory?.name ?: "") }
    var bengaliName by remember { mutableStateOf(initialCategory?.bengaliName ?: "") }
    var iconKey by remember { mutableStateOf(initialCategory?.iconKey ?: "tv") }
    var accentHex by remember { mutableStateOf(initialCategory?.accentHex ?: "#1E88FF") }
    var active by remember { mutableStateOf(initialCategory?.status != "disabled") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Edit Category" else "Add Category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text("Category Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bengaliName,
                    onValueChange = { bengaliName = it },
                    label = { Text("Bengali Name (বাংলা নাম)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = iconKey,
                    onValueChange = { iconKey = it },
                    label = { Text("Icon Key (news, sports, movies, islamic...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = accentHex,
                    onValueChange = {
                        accentHex = it
                        validationError = null
                    },
                    label = { Text("Accent Hex (#1E88FF)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { active = !active }
                ) {
                    Checkbox(checked = active, onCheckedChange = { active = it })
                    Text("Active")
                }
                if (validationError != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Text(
                            text = validationError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    val cleanHex = accentHex.trim().ifBlank { "#1E88FF" }
                    val hexRegex = Regex("^#([0-9A-Fa-f]{3}|[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
                    when {
                        cleanName.isBlank() -> {
                            validationError = "Category name is required."
                        }
                        !hexRegex.matches(cleanHex) -> {
                            validationError = "Accent color must be a valid hex code like #1E88FF."
                        }
                        else -> {
                            onSave(
                                (initialCategory ?: Category()).copy(
                                    name = cleanName,
                                    bengaliName = bengaliName.trim(),
                                    iconKey = iconKey.trim().ifBlank { "tv" },
                                    accentHex = cleanHex,
                                    status = if (active) "active" else "disabled"
                                ),
                                isEdit
                            )
                            onDismiss()
                        }
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CountryEditorDialog(
    initialCountry: Country?,
    onDismiss: () -> Unit,
    onSave: (Country, Boolean) -> Unit
) {
    val isEdit = initialCountry != null
    var code by remember { mutableStateOf(initialCountry?.code ?: "") }
    var name by remember { mutableStateOf(initialCountry?.name ?: "") }
    var nativeName by remember { mutableStateOf(initialCountry?.nativeName ?: "") }
    var flagEmoji by remember { mutableStateOf(initialCountry?.flagEmoji ?: "🏳️") }
    var region by remember { mutableStateOf(initialCountry?.region ?: "Asia") }
    var popular by remember { mutableStateOf(initialCountry?.popular ?: false) }
    var specialSection by remember { mutableStateOf(initialCountry?.specialSection ?: false) }
    var active by remember { mutableStateOf(initialCountry?.status != "disabled") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Edit Country" else "Add Country") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it.uppercase()
                        validationError = null
                    },
                    label = { Text("ISO Code (e.g. BD, IN, US) *") },
                    singleLine = true,
                    enabled = !isEdit,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text("Country Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nativeName,
                    onValueChange = { nativeName = it },
                    label = { Text("Native Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = flagEmoji,
                    onValueChange = { flagEmoji = it },
                    label = { Text("Flag Emoji") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = region,
                    onValueChange = { region = it },
                    label = { Text("Region") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = popular, onCheckedChange = { popular = it })
                    Text("Popular")
                    Spacer(modifier = Modifier.width(8.dp))
                    Checkbox(checked = specialSection, onCheckedChange = { specialSection = it })
                    Text("Special Hub")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = active, onCheckedChange = { active = it })
                    Text("Active")
                }
                if (validationError != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Text(
                            text = validationError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val cleanCode = code.trim().uppercase()
                val cleanName = name.trim()
                when {
                    cleanCode.length < 2 -> {
                        validationError = "ISO code must be at least 2 characters (e.g. BD, IN, US)."
                    }
                    cleanName.isBlank() -> {
                        validationError = "Country name is required."
                    }
                    else -> {
                        onSave(
                            (initialCountry ?: Country()).copy(
                                code = cleanCode,
                                name = cleanName,
                                nativeName = nativeName.trim(),
                                flagEmoji = flagEmoji.trim().ifBlank { "🏳️" },
                                region = region.trim().ifBlank { "International" },
                                popular = popular,
                                specialSection = specialSection,
                                status = if (active) "active" else "disabled"
                            ),
                            isEdit
                        )
                        onDismiss()
                    }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun BulkCsvJsonImportDialog(
    onDismiss: () -> Unit,
    onImport: (rawText: String, skipDuplicates: Boolean) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var skipDuplicates by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bulk CSV / JSON Import") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Paste CSV (header row required) or JSON array / {\"channels\": [...]} to import up to 10,000 metadata records per batch. Channels without a valid stream URL are safely stored as Unverified.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "CSV columns: name, country_code, language, category, logo_url, description, stream_url, website\nJSON keys: same names (array or {\"channels\":[...]})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Paste CSV or JSON here") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Skip duplicate channels automatically",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = skipDuplicates, onCheckedChange = { skipDuplicates = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = input.isNotBlank(),
                onClick = {
                    onImport(input, skipDuplicates)
                    onDismiss()
                }
            ) {
                Text("Import Batch")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DuplicateScannerDialog(
    groups: List<DuplicateGroup>,
    onDismiss: () -> Unit,
    onRemoveExtras: (List<String>) -> Unit
) {
    val idsToRemove = remember(groups) {
        groups.flatMap { group ->
            val keep = group.channels.maxByOrNull { ch ->
                var score = 0
                if (ch.isVerifiedLive) score += 100
                if (ch.isLivePlayable) score += 50
                if (ch.source == "manual") score += 40
                if (ch.logoUrl.isNotBlank()) score += 10
                if (ch.description.isNotBlank()) score += 5
                score
            } ?: group.channels.first()
            group.channels.filter { it.id != keep.id }.map { it.id }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (groups.isEmpty()) "Duplicate Scan Complete"
                else "${groups.size} Duplicate Group(s) Found"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (groups.isEmpty()) {
                    Text(
                        text = "No duplicate channel records were detected in the scanned catalog window.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Will keep the best record per group (verified live / manual / complete metadata) and remove ${idsToRemove.size} extra copy/copies.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    groups.take(30).forEach { grp ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${grp.displayTitle} (${grp.countryCode})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${grp.channels.size} matching records • key: ${grp.duplicateKey.take(36)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (groups.size > 30) {
                        Text(
                            text = "...and ${groups.size - 30} more duplicate group(s).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (idsToRemove.isNotEmpty()) {
                Button(onClick = {
                    onRemoveExtras(idsToRemove)
                    onDismiss()
                }) {
                    Text("Remove Extras (${idsToRemove.size})")
                }
            } else {
                Button(onClick = onDismiss) { Text("Done") }
            }
        },
        dismissButton = {
            if (idsToRemove.isNotEmpty()) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
fun BackupRestoreDialog(
    onDismiss: () -> Unit,
    onRestore: (rawJson: String) -> Unit
) {
    var jsonInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restore Backup JSON (Conflict-Safe)") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = "Safety guarantee: Existing channels and verified streams are strictly preserved. Duplicates and conflicting IDs/URLs are skipped automatically; only missing records are restored.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = {
                        jsonInput = it
                        validationError = null
                    },
                    label = { Text("Paste Exported Backup JSON") },
                    placeholder = { Text("{\"channels\": [...]}") },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_restore_backup_input")
                )
                if (validationError != null) {
                    Text(
                        text = validationError ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = jsonInput.isNotBlank(),
                onClick = {
                    val trimmed = jsonInput.trim()
                    if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
                        validationError = "Please paste valid JSON starting with { or [."
                    } else {
                        onRestore(trimmed)
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag("admin_restore_backup_confirm_button")
            ) {
                Text("Restore Missing Only")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

