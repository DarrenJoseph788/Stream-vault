package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.WatchlistEntity
import com.example.data.model.TmdbMediaItem
import com.example.ui.theme.AppleAmber
import com.example.ui.theme.AppleBlue
import com.example.ui.theme.AppleCardSurface
import com.example.ui.theme.AppleElevated
import com.example.ui.theme.AppleFrostedBorder
import com.example.ui.theme.AppleFrostedPill
import com.example.ui.theme.AppleHairline
import com.example.ui.theme.AppleMint
import com.example.ui.theme.AppleModalSurface
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.ApplePureWhite
import com.example.ui.theme.AppleRed
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary
import com.example.ui.theme.AppleTextTertiary
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

data class NavTabSpec(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun StreamVaultTopBar(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    hasApiKey: Boolean,
    onOpenSettings: () -> Unit,
    showInlineTabs: Boolean = false,
    tabs: List<NavTabSpec> = emptyList(),
    currentRoute: String? = null,
    onSelectTab: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(AppleObsidian.copy(alpha = 0.78f))
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Monochrome Apple TV+ style wordmark
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = ApplePureWhite,
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "SVTV logo",
                                tint = AppleObsidian,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.brand_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = AppleTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (showInlineTabs && tabs.isNotEmpty()) {
                    Surface(
                        color = AppleModalSurface.copy(alpha = 0.85f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, AppleFrostedBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                Surface(
                                    onClick = { onSelectTab(tab.route) },
                                    color = if (selected) ApplePureWhite else Color.Transparent,
                                    shape = CircleShape,
                                    modifier = Modifier.testTag("top_pill_tab_${tab.route}")
                                ) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) AppleObsidian else AppleTextSecondary,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = {
                            if (searchExpanded && searchQuery.isNotEmpty()) {
                                onClearSearch()
                            } else {
                                searchExpanded = !searchExpanded
                            }
                        },
                        color = AppleFrostedPill,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, AppleHairline),
                        modifier = Modifier
                            .size(42.dp)
                            .testTag("toggle_search_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = if (searchExpanded) "Close search" else "Search catalog",
                                tint = AppleTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Box {
                        Surface(
                            onClick = onOpenSettings,
                            color = AppleFrostedPill,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, AppleHairline),
                            modifier = Modifier
                                .size(42.dp)
                                .testTag("settings_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "Settings and AdMob Controls",
                                    tint = AppleTextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (!hasApiKey) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(AppleBlue)
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = searchExpanded || searchQuery.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clip(CircleShape)
                        .background(AppleModalSurface.copy(alpha = 0.90f))
                        .border(1.dp, AppleFrostedBorder, CircleShape)
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = AppleTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppleTextSecondary
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = AppleTextPrimary),
                            cursorBrush = SolidColor(ApplePureWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = onClearSearch,
                            modifier = Modifier
                                .size(28.dp)
                                .testTag("clear_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear search text",
                                tint = AppleTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = AppleHairline)
    }
}

@Composable
fun HeroBanner(
    items: List<TmdbMediaItem>,
    watchlistKeys: Set<String>,
    onWatchNow: (TmdbMediaItem) -> Unit,
    onToggleWatchlist: (TmdbMediaItem, Boolean) -> Unit,
    onDownloadClick: (TmdbMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val slides = remember(items) { items.take(10) }
    if (slides.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val coroutineScope = rememberCoroutineScope()
    val slideProgress = remember { Animatable(0f) }
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(pagerState.currentPage, isDragged, slides.size) {
        if (slides.size > 1 && !isDragged) {
            slideProgress.snapTo(0f)
            slideProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 4000, easing = LinearEasing)
            )
            val nextPage = (pagerState.currentPage + 1) % slides.size
            pagerState.animateScrollToPage(
                page = nextPage,
                animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing)
            )
        } else {
            slideProgress.snapTo(0f)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(498.dp)
            .background(AppleObsidian)
            .testTag("hero_carousel")
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = slides[page]
            val mediaType = item.resolvedMediaType()
            val itemKey = WatchlistEntity.keyFor(mediaType, item.id)
            val isInWatchlist = watchlistKeys.contains(itemKey)
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
            val contentAlpha = (1f - pageOffset * 1.35f).coerceIn(0f, 1f)
            val kenBurnsScale = if (pagerState.currentPage == page) {
                1.0f + (0.06f * slideProgress.value)
            } else {
                1.0f
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppleObsidian)
            ) {
                AsyncImage(
                    model = item.backdropUrl ?: item.posterUrl,
                    contentDescription = item.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = kenBurnsScale
                            scaleY = kenBurnsScale
                            alpha = (1f - pageOffset * 0.45f).coerceIn(0.45f, 1f)
                        }
                )

                // Seamless Apple TV+ multi-stop fade into pure #000000
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to AppleObsidian.copy(alpha = 0.16f),
                                0.40f to AppleObsidian.copy(alpha = 0.44f),
                                0.76f to AppleObsidian.copy(alpha = 0.92f),
                                1.0f to AppleObsidian
                            )
                        )
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to AppleObsidian.copy(alpha = 0.68f),
                                0.58f to Color.Transparent
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .widthIn(max = 620.dp)
                        .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 42.dp)
                        .graphicsLayer {
                            alpha = contentAlpha
                            translationY = pageOffset * 28f
                        },
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MetaBadge(text = "TOP 10 · #${page + 1}")
                        MetaBadge(text = if (mediaType == "tv") "SERIES" else "FILM")
                        MetaBadge(text = "4K · DOLBY VISION")
                        MetaBadge(text = item.releaseYear)
                        RatingBadge(rating = item.formattedRating)
                    }

                    Text(
                        text = item.displayTitle,
                        style = MaterialTheme.typography.displaySmall,
                        color = AppleTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!item.overview.isNullOrBlank()) {
                        Text(
                            text = item.overview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppleTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Crisp white Apple TV+ Play CTA pill
                        Button(
                            onClick = { onWatchNow(item) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ApplePureWhite,
                                contentColor = AppleObsidian
                            ),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("hero_watch_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Play",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Frosted secondary "+ Up Next" pill
                        Surface(
                            onClick = { onToggleWatchlist(item, isInWatchlist) },
                            color = AppleFrostedPill,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, AppleFrostedBorder),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("hero_watchlist_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isInWatchlist) Icons.Filled.Check else Icons.Filled.Add,
                                    contentDescription = null,
                                    tint = if (isInWatchlist) AppleMint else ApplePureWhite,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isInWatchlist) "In Up Next" else "Up Next",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ApplePureWhite
                                )
                            }
                        }

                        // Frosted Download icon pill
                        Surface(
                            onClick = { onDownloadClick(item) },
                            shape = CircleShape,
                            color = AppleFrostedPill,
                            border = BorderStroke(1.dp, AppleFrostedBorder),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("hero_download_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Download,
                                    contentDescription = "Download offline",
                                    tint = ApplePureWhite
                                )
                            }
                        }
                    }
                }
            }
        }

        if (slides.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                slides.forEachIndexed { index, _ ->
                    val isCurrent = pagerState.currentPage == index
                    val pillWidth by animateDpAsState(
                        targetValue = if (isCurrent) 24.dp else 6.dp,
                        animationSpec = spring(stiffness = 380f),
                        label = "hero_indicator_width"
                    )
                    Box(
                        modifier = Modifier
                            .width(pillWidth)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(ApplePureWhite.copy(alpha = if (isCurrent) 0.28f else 0.30f))
                            .clickable {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(index)
                                }
                            }
                            .testTag("hero_indicator_$index")
                    ) {
                        if (isCurrent) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(slideProgress.value.coerceIn(0.08f, 1f))
                                    .clip(CircleShape)
                                    .background(ApplePureWhite)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MediaCarouselRow(
    title: String,
    items: List<TmdbMediaItem>,
    onItemClick: (TmdbMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = AppleTextPrimary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = {
                        coroutineScope.launch {
                            val target = (listState.firstVisibleItemIndex - 2).coerceAtLeast(0)
                            listState.animateScrollToItem(target)
                        }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Scroll $title left",
                        tint = AppleTextSecondary
                    )
                }
                IconButton(
                    onClick = {
                        coroutineScope.launch {
                            val target = (listState.firstVisibleItemIndex + 2).coerceAtMost((items.size - 1).coerceAtLeast(0))
                            listState.animateScrollToItem(target)
                        }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Scroll $title right",
                        tint = AppleTextSecondary
                    )
                }
            }
        }

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(
                items = items,
                key = { "${it.resolvedMediaType()}_${it.id}" }
            ) { item ->
                MediaLandscapeCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    modifier = Modifier.width(236.dp)
                )
            }
        }
    }
}

@Composable
fun Top10CarouselRow(
    title: String,
    items: List<TmdbMediaItem>,
    onItemClick: (TmdbMediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val top10 = remember(items) { items.take(10) }
    if (top10.isEmpty()) return

    val listState = rememberLazyListState()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = AppleTextPrimary,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            itemsIndexed(
                items = top10,
                key = { _, item -> "top10_${item.resolvedMediaType()}_${item.id}" }
            ) { index, item ->
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${index + 1}",
                        fontSize = 54.sp,
                        lineHeight = 54.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-2).sp,
                        color = ApplePureWhite.copy(alpha = 0.24f),
                        modifier = Modifier.padding(bottom = 20.dp)
                    )
                    MediaLandscapeCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        modifier = Modifier.width(214.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MediaLandscapeCard(
    item: TmdbMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = spring(stiffness = 420f),
        label = "landscape_card_scale"
    )
    val mediaType = item.resolvedMediaType()

    Column(
        modifier = modifier
            .scale(scale)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = ApplePureWhite),
                onClick = onClick
            )
            .testTag("media_card_${mediaType}_${item.id}"),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Pure clean 16:9 widescreen artwork without overlay clutter
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(AppleCardSurface)
                .border(0.75.dp, AppleHairline, RoundedCornerShape(14.dp))
        ) {
            val imageUrl = item.backdropUrl ?: item.posterUrl
            if (imageUrl != null) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = item.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Movie,
                        contentDescription = null,
                        tint = AppleTextSecondary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }

        // Clean metadata strictly below the 16:9 thumbnail
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.displayTitle,
                style = MaterialTheme.typography.titleMedium,
                color = AppleTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (mediaType == "tv") "TV Show" else "Movie",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppleTextSecondary
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppleTextTertiary
                )
                Text(
                    text = item.releaseYear,
                    style = MaterialTheme.typography.labelMedium,
                    color = AppleTextSecondary
                )
                if (item.voteAverage > 0) {
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppleTextTertiary
                    )
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = AppleAmber,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = item.formattedRating,
                        style = MaterialTheme.typography.labelMedium,
                        color = AppleTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun RatingBadge(rating: String) {
    Surface(
        color = AppleFrostedPill,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(0.5.dp, AppleFrostedBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = AppleAmber,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = rating,
                style = MaterialTheme.typography.labelSmall,
                color = AppleTextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun MetaBadge(text: String) {
    Surface(
        color = AppleFrostedPill,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(0.5.dp, AppleFrostedBorder)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = AppleTextPrimary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ApiKeyOnboardingCard(
    onConfigureKey: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(AppleCardSurface)
            .border(1.dp, AppleFrostedBorder, RoundedCornerShape(24.dp))
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_cinema_backdrop_1795952623537),
            contentDescription = "Cinema vault backdrop",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to AppleObsidian.copy(alpha = 0.38f),
                        0.52f to AppleObsidian.copy(alpha = 0.85f),
                        1.0f to AppleCardSurface
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = AppleFrostedPill,
                shape = CircleShape,
                border = BorderStroke(1.dp, AppleFrostedBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = null,
                        tint = ApplePureWhite,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "TMDB CATALOG SETUP",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApplePureWhite,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = "Connect TMDB Without Keys in APK",
                style = MaterialTheme.typography.headlineMedium,
                color = AppleTextPrimary
            )

            Text(
                text = "No TMDB key is compiled into SVTV. Point Settings to your backend proxy URL (tmdb-proxy/) or enter a personal TMDB key stored only on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = AppleTextSecondary
            )

            Button(
                onClick = onConfigureKey,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApplePureWhite,
                    contentColor = AppleObsidian
                ),
                shape = CircleShape,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("onboarding_configure_key_button")
            ) {
                Icon(imageVector = Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Configure TMDB Connection", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun LoadingStateView(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 84.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(color = ApplePureWhite, strokeWidth = 2.5.dp)
            Text(
                text = "Loading catalog…",
                style = MaterialTheme.typography.bodyMedium,
                color = AppleTextSecondary
            )
        }
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    isAuthError: Boolean,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = AppleModalSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, AppleFrostedBorder),
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isAuthError) "TMDB Key Required" else "Unable to Load Catalog",
                style = MaterialTheme.typography.titleLarge,
                color = AppleTextPrimary
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = AppleTextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApplePureWhite,
                        contentColor = AppleObsidian
                    ),
                    shape = CircleShape,
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry", fontWeight = FontWeight.SemiBold)
                }
                if (isAuthError) {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        border = BorderStroke(1.dp, AppleFrostedBorder),
                        shape = CircleShape,
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, tint = AppleTextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Settings", color = AppleTextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = AppleModalSurface,
            shape = CircleShape,
            border = BorderStroke(1.dp, AppleHairline),
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AppleTextSecondary,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = AppleTextPrimary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = AppleTextSecondary
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApplePureWhite,
                    contentColor = AppleObsidian
                ),
                shape = CircleShape,
                modifier = Modifier.height(48.dp)
            ) {
                Text(actionLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
