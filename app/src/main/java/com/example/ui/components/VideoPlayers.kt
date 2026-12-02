package com.example.ui.components

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.model.CustomHeaderConfig
import com.example.data.remote.StreamKind
import com.example.data.remote.StreamUrlClassifier
import com.example.ui.theme.AppleMint
import com.example.ui.theme.AppleModalSurface
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.ApplePureWhite
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StreamEmbedWebView(
    embedUrl: String,
    reloadToken: Int,
    onStreamIntercepted: (url: String, headers: CustomHeaderConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isLoading by remember(embedUrl, reloadToken) { mutableStateOf(true) }
    var rendererCrashed by remember(embedUrl, reloadToken) { mutableStateOf(false) }
    var pageError by remember(embedUrl, reloadToken) { mutableStateOf<String?>(null) }
    var localRetryToken by remember(embedUrl, reloadToken) { mutableIntStateOf(0) }

    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val allowedHostHints = remember {
        listOf(
            "vidlink.pro",
            "vidsrc.xyz",
            "vidsrc.to",
            "vidsrc.me",
            "embed.su",
            "cloudflare",
            "bunny",
            "akamai",
            "fastly"
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (rendererCrashed || pageError != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = AppleTextSecondary,
                    modifier = Modifier.size(38.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (rendererCrashed) "Player Renderer Interrupted" else "Unable to Load Stream",
                    style = MaterialTheme.typography.titleMedium,
                    color = AppleTextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = pageError ?: "The embedded video renderer stopped. Tap Retry or switch stream server above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppleTextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        rendererCrashed = false
                        pageError = null
                        isLoading = true
                        localRetryToken++
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApplePureWhite,
                        contentColor = AppleObsidian
                    ),
                    shape = CircleShape,
                    modifier = Modifier.testTag("retry_webview_player_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry", fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            key(embedUrl, reloadToken, localRetryToken) {
                var webViewRef by remember { mutableStateOf<WebView?>(null) }

                DisposableEffect(embedUrl, reloadToken, localRetryToken) {
                    onDispose {
                        customViewCallback?.onCustomViewHidden()
                        customViewCallback = null
                        customFullscreenView = null
                        webViewRef?.apply {
                            stopLoading()
                            onPause()
                            webChromeClient = null
                            loadUrl("about:blank")
                            removeAllViews()
                            destroy()
                        }
                        webViewRef = null
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(android.graphics.Color.BLACK)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                            }
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                mediaPlaybackRequiresUserGesture = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                userAgentString = CustomHeaderConfig.MOBILE_CHROME_UA
                                setSupportMultipleWindows(false)
                                javaScriptCanOpenWindowsAutomatically = false
                                loadWithOverviewMode = true
                                useWideViewPort = true
                            }
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            webChromeClient = object : WebChromeClient() {
                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    // Never grant protected media ID / Widevine HAL on emulators to avoid DrmHalHidl crashes
                                    val filtered = request?.resources
                                        ?.filter { it != PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
                                        ?.toTypedArray()
                                    if (!filtered.isNullOrEmpty()) {
                                        request.grant(filtered)
                                    } else {
                                        request?.deny()
                                    }
                                }

                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    customFullscreenView = view
                                    customViewCallback = callback
                                }

                                override fun onHideCustomView() {
                                    customFullscreenView = null
                                    customViewCallback = null
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoading = true
                                    pageError = null
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString().orEmpty()
                                    val kind = StreamUrlClassifier.classifyStreamUrl(reqUrl)
                                    if (kind != StreamKind.NONE) {
                                        val reqHeaders = request?.requestHeaders.orEmpty()
                                        val referer = reqHeaders["Referer"]
                                            ?: reqHeaders["referer"]
                                            ?: embedUrl
                                        val ua = reqHeaders["User-Agent"]
                                            ?: reqHeaders["user-agent"]
                                            ?: CustomHeaderConfig.MOBILE_CHROME_UA
                                        val cookie = runCatching {
                                            CookieManager.getInstance().getCookie(reqUrl)
                                                ?: CookieManager.getInstance().getCookie(embedUrl)
                                        }.getOrNull().orEmpty()
                                        val origin = reqHeaders["Origin"] ?: reqHeaders["origin"]
                                        val extraLines = buildList {
                                            if (!origin.isNullOrBlank()) {
                                                add("Origin: $origin")
                                            } else {
                                                val refUri = runCatching { Uri.parse(referer) }.getOrNull()
                                                if (refUri != null && !refUri.scheme.isNullOrBlank() && !refUri.host.isNullOrBlank()) {
                                                    add("Origin: ${refUri.scheme}://${refUri.host}")
                                                }
                                            }
                                            if (cookie.isNotBlank()) {
                                                add("Cookie: $cookie")
                                            }
                                        }.joinToString("\n")
                                        onStreamIntercepted(
                                            reqUrl,
                                            CustomHeaderConfig(
                                                referer = referer,
                                                userAgent = ua,
                                                extraHeadersRaw = extraLines
                                            )
                                        )
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val target = request?.url?.toString().orEmpty()
                                    val host = runCatching { Uri.parse(target).host.orEmpty().lowercase() }.getOrDefault("")
                                    val embedHost = runCatching { Uri.parse(embedUrl).host.orEmpty().lowercase() }.getOrDefault("")
                                    if (host.isEmpty()) return false
                                    if (host == embedHost || host.endsWith(".$embedHost")) return false
                                    if (allowedHostHints.any { host.contains(it) }) return false
                                    // Block ad popups / external redirects
                                    return true
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        pageError = error?.description?.toString()
                                            ?: "Unable to load stream embed page."
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    Log.w("SVTVWebPlayer", "Renderer gone (didCrash=${detail?.didCrash()})")
                                    view?.let { v ->
                                        (v.parent as? ViewGroup)?.removeView(v)
                                        runCatching { v.destroy() }
                                    }
                                    webViewRef = null
                                    isLoading = false
                                    rendererCrashed = true
                                    return true
                                }
                            }

                            loadUrl(embedUrl, mapOf("Referer" to embedUrl))
                            webViewRef = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("stream_embed_webview")
                )
            }
        }

        customFullscreenView?.let { fsView ->
            AndroidView(
                factory = { fsView },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isLoading && !rendererCrashed && pageError == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = ApplePureWhite, strokeWidth = 2.5.dp)
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun OfflineMediaPlayer(
    title: String,
    subtitle: String,
    fileUri: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var showOverlayControls by remember { mutableStateOf(true) }
    var playbackError by remember(fileUri) { mutableStateOf<String?>(null) }
    var retryGeneration by remember(fileUri) { mutableIntStateOf(0) }

    BackHandler(onBack = onClose)

    DisposableEffect(activity) {
        val prevOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (activity != null) {
                val window = activity.window
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = prevOrientation
            }
        }
    }

    key(fileUri, retryGeneration) {
        val exoPlayer = remember(fileUri, retryGeneration) {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build()
            ExoPlayer.Builder(context)
                .setAudioAttributes(audioAttributes, true)
                .build()
                .apply {
                    volume = 1.0f
                    addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            playbackError = error.localizedMessage
                                ?: "Unable to play local video (${error.errorCodeName})."
                        }
                    })
                    setMediaItem(MediaItem.fromUri(fileUri))
                    prepare()
                    playWhenReady = true
                    play()
                }
        }

        DisposableEffect(exoPlayer) {
            onDispose {
                exoPlayer.release()
            }
        }

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (playbackError != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = AppleTextSecondary,
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Unable to Play Offline Video",
                        style = MaterialTheme.typography.titleMedium,
                        color = AppleTextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = playbackError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = AppleTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                playbackError = null
                                retryGeneration++
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ApplePureWhite,
                                contentColor = AppleObsidian
                            ),
                            shape = CircleShape,
                            modifier = Modifier.testTag("retry_media3_player_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Retry", fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = onClose,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppleModalSurface,
                                contentColor = ApplePureWhite
                            ),
                            shape = CircleShape
                        ) {
                            Text("Close")
                        }
                    }
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                            controllerShowTimeoutMs = 3000
                            controllerHideOnTouch = true
                            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                            setControllerVisibilityListener(
                                PlayerView.ControllerVisibilityListener { visibility ->
                                    showOverlayControls = (visibility == View.VISIBLE)
                                }
                            )
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { playerView ->
                        playerView.player = exoPlayer
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("offline_exo_player")
                )

                AnimatedVisibility(
                    visible = showOverlayControls,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .displayCutoutPadding()
                ) {
                    Surface(
                        color = AppleModalSurface.copy(alpha = 0.84f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.OfflinePin,
                                    contentDescription = null,
                                    tint = AppleMint,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = AppleTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Offline Local Playback · $subtitle",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AppleMint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("close_offline_player_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close player",
                                    tint = AppleTextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
