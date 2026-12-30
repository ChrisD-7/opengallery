package com.chris.metwallpaper

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import coil3.compose.AsyncImage
import com.chris.metwallpaper.data.ArtworkRepository
import com.chris.metwallpaper.model.ArtSource
import com.chris.metwallpaper.model.Artwork
import com.chris.metwallpaper.model.CURATED_THEMES
import com.chris.metwallpaper.model.RotationOrder
import com.chris.metwallpaper.model.WallpaperTarget
import com.chris.metwallpaper.network.OpenArtClient
import com.chris.metwallpaper.ui.theme.AntiqueGold
import com.chris.metwallpaper.ui.theme.DarkInk
import com.chris.metwallpaper.ui.theme.GalleryCard
import com.chris.metwallpaper.ui.theme.MetRenaissanceTheme
import com.chris.metwallpaper.ui.theme.MutedStone
import com.chris.metwallpaper.ui.theme.ObsidianBackground
import com.chris.metwallpaper.ui.theme.SubtleBorder
import com.chris.metwallpaper.ui.theme.WarmAlabaster
import com.chris.metwallpaper.worker.WallpaperScheduler
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            MetRenaissanceTheme {
                OpenGalleryScreen()
            }
        }
    }
}

private data class IntervalOption(val minutes: Long, val label: String)

private val INTERVAL_OPTIONS = listOf(
    IntervalOption(15L, "15m"),
    IntervalOption(60L, "1h"),
    IntervalOption(360L, "6h"),
    IntervalOption(720L, "12h"),
    IntervalOption(1440L, "24h"),
)

@Composable
private fun OpenGalleryScreen() {
    val context = LocalContext.current
    val repo = remember { ArtworkRepository(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var catalog by remember { mutableStateOf(repo.loadCatalog()) }
    var currentIndex by remember {
        mutableIntStateOf(repo.currentIndex.coerceIn(0, (catalog.size - 1).coerceAtLeast(0)))
    }
    var autoRotate by remember { mutableStateOf(repo.autoRotateEnabled) }
    var intervalMinutes by remember { mutableLongStateOf(repo.intervalMinutes) }
    var target by remember { mutableStateOf(repo.target) }
    var order by remember { mutableStateOf(repo.order) }
    var wifiOnly by remember { mutableStateOf(repo.wifiOnly) }

    var queryText by remember { mutableStateOf(repo.preferredQuery) }
    var selectedSources by remember { mutableStateOf(repo.enabledSources) }
    var isCurating by remember { mutableStateOf(false) }

    var activeWorkId by remember { mutableStateOf<UUID?>(null) }
    var isApplying by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        WallpaperScheduler.syncPeriodicSchedule(context, repo)
    }

    LaunchedEffect(activeWorkId) {
        val workId = activeWorkId ?: return@LaunchedEffect
        WorkManager.getInstance(context).getWorkInfoByIdFlow(workId).collectLatest { info ->
            if (info == null) return@collectLatest
            when (info.state) {
                WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED -> {
                    isApplying = true
                }
                WorkInfo.State.SUCCEEDED -> {
                    isApplying = false
                    currentIndex = repo.currentIndex.coerceIn(0, (catalog.size - 1).coerceAtLeast(0))
                    val title = catalog.getOrNull(currentIndex)?.title ?: "Artwork"
                    scope.launch {
                        snackbarHostState.showSnackbar("Wallpaper updated: $title")
                    }
                    activeWorkId = null
                }
                WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                    isApplying = false
                    scope.launch {
                        snackbarHostState.showSnackbar("Could not apply wallpaper. Check network connection.")
                    }
                    activeWorkId = null
                }
            }
        }
    }

    val currentArtwork = catalog.getOrNull(currentIndex)

    Scaffold(
        containerColor = ObsidianBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HeaderSection(
                count = catalog.size,
                sourceCount = catalog.map { it.source }.distinct().size,
            )

            if (currentArtwork != null) {
                HeroArtworkCard(
                    artwork = currentArtwork,
                    onOpenMetPage = {
                        if (currentArtwork.objectURL.isNotBlank()) {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(currentArtwork.objectURL))
                            )
                        }
                    },
                )
            }

            PrimaryControlsCard(
                isApplying = isApplying,
                autoRotate = autoRotate,
                intervalMinutes = intervalMinutes,
                target = target,
                wifiOnly = wifiOnly,
                onRotateNow = {
                    activeWorkId = WallpaperScheduler.rotateNow(context)
                },
                onToggleAutoRotate = { enabled ->
                    autoRotate = enabled
                    repo.autoRotateEnabled = enabled
                    WallpaperScheduler.syncPeriodicSchedule(context, repo)
                },
            )

            TasteCuratorCard(
                queryText = queryText,
                selectedSources = selectedSources,
                isCurating = isCurating,
                onQueryChange = { queryText = it },
                onToggleSource = { source ->
                    selectedSources = if (source in selectedSources && selectedSources.size > 1) {
                        selectedSources - source
                    } else {
                        selectedSources + source
                    }
                    repo.enabledSources = selectedSources
                },
                onCurate = {
                    scope.launch {
                        isCurating = true
                        repo.preferredQuery = queryText
                        repo.enabledSources = selectedSources
                        val curated = OpenArtClient.curate(queryText, selectedSources, maxResults = 24)
                        isCurating = false
                        if (curated.isEmpty()) {
                            snackbarHostState.showSnackbar("No open-access works found for \"$queryText\".")
                        } else {
                            repo.saveCustomCatalog(curated)
                            catalog = curated
                            currentIndex = 0
                            val museums = curated.map { it.source }.distinct().size
                            snackbarHostState.showSnackbar("Curated ${curated.size} works from $museums museums")
                        }
                    }
                },
                onResetStarter = {
                    val removed = repo.resetToStarterCatalog()
                    runCatching {
                        val loader = coil3.SingletonImageLoader.get(context)
                        loader.memoryCache?.clear()
                        loader.diskCache?.clear()
                    }
                    catalog = repo.loadCatalog()
                    currentIndex = 0
                    scope.launch {
                        val msg = if (removed > 0) {
                            "Gallery reset and $removed cached images deleted"
                        } else {
                            "Gallery reset and cached images deleted"
                        }
                        snackbarHostState.showSnackbar(msg)
                    }
                },
            )

            ScheduleSettingsCard(
                intervalMinutes = intervalMinutes,
                target = target,
                order = order,
                wifiOnly = wifiOnly,
                onSelectInterval = { mins ->
                    intervalMinutes = mins
                    repo.intervalMinutes = mins
                    WallpaperScheduler.syncPeriodicSchedule(context, repo)
                },
                onSelectTarget = { newTarget ->
                    target = newTarget
                    repo.target = newTarget
                    WallpaperScheduler.syncPeriodicSchedule(context, repo)
                },
                onSelectOrder = { newOrder ->
                    order = newOrder
                    repo.order = newOrder
                    WallpaperScheduler.syncPeriodicSchedule(context, repo)
                },
                onToggleWifiOnly = { wifi ->
                    wifiOnly = wifi
                    repo.wifiOnly = wifi
                    WallpaperScheduler.syncPeriodicSchedule(context, repo)
                },
            )

            if (catalog.isNotEmpty()) {
                CollectionStrip(
                    catalog = catalog,
                    currentIndex = currentIndex,
                    onSelectArtwork = { idx ->
                        activeWorkId = WallpaperScheduler.rotateNow(context, specificIndex = idx)
                    },
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun HeaderSection(count: Int, sourceCount: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = "OpenGallery",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = WarmAlabaster,
            )
            Text(
                text = "$count open-access works · $sourceCount museum sources",
                style = MaterialTheme.typography.bodySmall,
                color = MutedStone,
            )
        }
        Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = AntiqueGold,
        )
    }
}

@Composable
private fun HeroArtworkCard(
    artwork: Artwork,
    onOpenMetPage: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = GalleryCard),
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f),
        ) {
            AsyncImage(
                model = artwork.imageUrl,
                contentDescription = artwork.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xB80D0C0B))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = artwork.sourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = AntiqueGold,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xCC0D0C0B),
                                Color(0xF20D0C0B),
                            )
                        )
                    )
                    .padding(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artwork.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = WarmAlabaster,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = listOfNotNull(
                                artwork.artist.takeIf { it.isNotBlank() },
                                artwork.date.takeIf { it.isNotBlank() },
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = AntiqueGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (artwork.objectURL.isNotBlank()) {
                        IconButton(onClick = onOpenMetPage) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "View museum record",
                                tint = WarmAlabaster,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasteCuratorCard(
    queryText: String,
    selectedSources: Set<ArtSource>,
    isCurating: Boolean,
    onQueryChange: (String) -> Unit,
    onToggleSource: (ArtSource) -> Unit,
    onCurate: () -> Unit,
    onResetStarter: () -> Unit,
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = AntiqueGold,
        selectedLabelColor = DarkInk,
        labelColor = WarmAlabaster,
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GalleryCard),
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Curate Your Taste",
                style = MaterialTheme.typography.titleSmall,
                color = WarmAlabaster,
            )
            OutlinedTextField(
                value = queryText,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text("Raphael, Vermeer, Hokusai, Botanical...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = AntiqueGold,
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AntiqueGold,
                    unfocusedBorderColor = SubtleBorder,
                    focusedTextColor = WarmAlabaster,
                    unfocusedTextColor = WarmAlabaster,
                    cursorColor = AntiqueGold,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CURATED_THEMES.forEach { theme ->
                    FilterChip(
                        selected = queryText.equals(theme, ignoreCase = true),
                        onClick = { onQueryChange(theme) },
                        label = { Text(theme) },
                        colors = chipColors,
                    )
                }
            }

            Text(
                text = "Museum & Library Sources",
                style = MaterialTheme.typography.labelLarge,
                color = MutedStone,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ArtSource.entries.forEach { src ->
                    FilterChip(
                        selected = src in selectedSources,
                        onClick = { onToggleSource(src) },
                        label = { Text(src.label) },
                        colors = chipColors,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onCurate,
                    enabled = !isCurating,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AntiqueGold,
                        contentColor = DarkInk,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                ) {
                    if (isCurating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = DarkInk,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Curating…", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("Curate Gallery", fontWeight = FontWeight.SemiBold)
                    }
                }
                OutlinedButton(
                    onClick = onResetStarter,
                    enabled = !isCurating,
                    border = BorderStroke(1.dp, SubtleBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(44.dp),
                ) {
                    Text("Reset", color = WarmAlabaster)
                }
            }
        }
    }
}

@Composable
private fun PrimaryControlsCard(
    isApplying: Boolean,
    autoRotate: Boolean,
    intervalMinutes: Long,
    target: WallpaperTarget,
    wifiOnly: Boolean,
    onRotateNow: () -> Unit,
    onToggleAutoRotate: (Boolean) -> Unit,
) {
    val intervalLabel = INTERVAL_OPTIONS.firstOrNull { it.minutes == intervalMinutes }?.label
        ?: "${intervalMinutes}m"
    val statusText = if (autoRotate) {
        "Every $intervalLabel · ${target.label} · ${if (wifiOnly) "Wi-Fi" else "Any network"}"
    } else {
        "Paused"
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GalleryCard),
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Button(
                onClick = onRotateNow,
                enabled = !isApplying,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AntiqueGold,
                    contentColor = DarkInk,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                if (isApplying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = DarkInk,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Applying Wallpaper…", fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Next Painting", fontWeight = FontWeight.SemiBold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Rotate",
                        style = MaterialTheme.typography.titleSmall,
                        color = WarmAlabaster,
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedStone,
                    )
                }
                Switch(
                    checked = autoRotate,
                    onCheckedChange = onToggleAutoRotate,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = DarkInk,
                        checkedTrackColor = AntiqueGold,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleSettingsCard(
    intervalMinutes: Long,
    target: WallpaperTarget,
    order: RotationOrder,
    wifiOnly: Boolean,
    onSelectInterval: (Long) -> Unit,
    onSelectTarget: (WallpaperTarget) -> Unit,
    onSelectOrder: (RotationOrder) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = AntiqueGold,
        selectedLabelColor = DarkInk,
        labelColor = WarmAlabaster,
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GalleryCard),
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Interval",
                style = MaterialTheme.typography.labelLarge,
                color = MutedStone,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                INTERVAL_OPTIONS.forEach { option ->
                    FilterChip(
                        selected = intervalMinutes == option.minutes,
                        onClick = { onSelectInterval(option.minutes) },
                        label = { Text(option.label) },
                        colors = chipColors,
                    )
                }
            }

            Text(
                text = "Apply To",
                style = MaterialTheme.typography.labelLarge,
                color = MutedStone,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WallpaperTarget.entries.forEach { item ->
                    FilterChip(
                        selected = target == item,
                        onClick = { onSelectTarget(item) },
                        label = { Text(item.label) },
                        colors = chipColors,
                    )
                }
            }

            Text(
                text = "Order",
                style = MaterialTheme.typography.labelLarge,
                color = MutedStone,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RotationOrder.entries.forEach { item ->
                    FilterChip(
                        selected = order == item,
                        onClick = { onSelectOrder(item) },
                        label = { Text(item.label) },
                        colors = chipColors,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Wi-Fi only",
                        style = MaterialTheme.typography.titleSmall,
                        color = WarmAlabaster,
                    )
                    Text(
                        text = "Wait for unmetered Wi-Fi during scheduled swaps",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedStone,
                    )
                }
                Switch(
                    checked = wifiOnly,
                    onCheckedChange = onToggleWifiOnly,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = DarkInk,
                        checkedTrackColor = AntiqueGold,
                    ),
                )
            }
        }
    }
}

@Composable
private fun CollectionStrip(
    catalog: List<Artwork>,
    currentIndex: Int,
    onSelectArtwork: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Curated Collection",
            style = MaterialTheme.typography.titleSmall,
            color = WarmAlabaster,
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(end = 8.dp),
        ) {
            itemsIndexed(catalog, key = { _, item -> "${item.source}_${item.id}" }) { index, item ->
                val isSelected = index == currentIndex
                val borderModifier = if (isSelected) {
                    Modifier.border(2.dp, AntiqueGold, RoundedCornerShape(12.dp))
                } else {
                    Modifier.border(1.dp, SubtleBorder, RoundedCornerShape(12.dp))
                }
                Column(
                    modifier = Modifier
                        .width(114.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(GalleryCard)
                        .then(borderModifier)
                        .clickable { onSelectArtwork(index) },
                ) {
                    AsyncImage(
                        model = item.imageUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.75f),
                    )
                    Text(
                        text = item.artist,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) AntiqueGold else WarmAlabaster,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp),
                    )
                    Text(
                        text = item.sourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedStone,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                    )
                }
            }
        }
    }
}
