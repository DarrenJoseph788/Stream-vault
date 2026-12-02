package com.example.ui.components

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.example.data.remote.ResolvedStreamCache
import com.example.data.remote.StreamKind
import com.example.data.remote.StreamUrlClassifier
import java.io.ByteArrayInputStream
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.model.StreamServer
import com.example.ui.theme.AppleFrostedBorder
import com.example.ui.theme.AppleFrostedPill
import com.example.ui.theme.AppleHairline
import com.example.ui.theme.AppleMint
import com.example.ui.theme.AppleModalSurface
import com.example.ui.theme.AppleObsidian
import com.example.ui.theme.ApplePureWhite
import com.example.ui.theme.AppleTextPrimary
import com.example.ui.theme.AppleTextSecondary

private const val MAX_RENDERER_RECOVERY_ATTEMPTS = 1

private fun isRunningOnEmulator(): Boolean {
    return Build.FINGERPRINT.startsWith("generic") ||
        Build.FINGERPRINT.startsWith("unknown") ||
        Build.FINGERPRINT.contains("emulator", ignoreCase = true) ||
        Build.MODEL.contains("google_sdk") ||
        Build.MODEL.contains("Emulator") ||
        Build.MODEL.contains("Android SDK built for x86") ||
        Build.MANUFACTURER.contains("Genymotion") ||
        Build.HARDWARE.contains("goldfish") ||
        Build.HARDWARE.contains("ranchu") ||
        (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic")) ||
        "google_sdk" == Build.PRODUCT ||
        Build.PRODUCT.contains("sdk", ignoreCase = true) ||
        Build.PRODUCT.contains("emulator", ignoreCase = true)
}

private const val EMULATOR_EME_GUARD_JS = """
(function() {
  if (window.__svtvEmeGuarded || typeof navigator === 'undefined') return;
  if (navigator.requestMediaKeySystemAccess) {
    window.__svtvEmeGuarded = true;
    try {
      navigator.requestMediaKeySystemAccess = function() {
        return Promise.reject(new DOMException('Unsupported keySystem', 'NotSupportedError'));
      };
    } catch (e) {}
  }
})();
"""

private const val PLAYER_ENHANCEMENT_JS = """
(function() {
  if (typeof document === 'undefined' || !document.documentElement) return;
  try { window.open = function() { return null; }; } catch (e) {}

  if (!window.__svtvPatchedPlay && typeof HTMLMediaElement !== 'undefined') {
    window.__svtvPatchedPlay = true;
    var origPlay = HTMLMediaElement.prototype.play;
    HTMLMediaElement.prototype.play = function() {
      try {
        if (!this.dataset || this.dataset.svtvUserMuted !== '1') {
          if (this.muted) this.muted = false;
          if (this.defaultMuted) this.defaultMuted = false;
          if (this.hasAttribute && this.hasAttribute('muted')) this.removeAttribute('muted');
          if (this.volume === 0) this.volume = 1.0;
        }
      } catch (e) {}
      return origPlay.apply(this, arguments);
    };
  }

  function ensureUnmuted(el) {
    if (!el) return;
    if (el.dataset && el.dataset.svtvUserMuted === '1') return;
    try {
      if (el.muted) el.muted = false;
      if (el.defaultMuted) el.defaultMuted = false;
      if (el.hasAttribute && el.hasAttribute('muted')) el.removeAttribute('muted');
      if (el.volume === 0) el.volume = 1.0;
    } catch (e) {}
  }

  function wireMediaElement(el) {
    if (!el) return;
    if (el.dataset && el.dataset.svtvWired === '1') {
      ensureUnmuted(el);
      return;
    }
    if (el.dataset) el.dataset.svtvWired = '1';
    ensureUnmuted(el);

    ['loadedmetadata', 'loadeddata', 'canplay', 'play', 'playing'].forEach(function(evt) {
      el.addEventListener(evt, function() {
        ensureUnmuted(el);
        if (evt === 'canplay' && el.paused && el.dataset && !el.dataset.svtvAutoPlayed) {
          el.dataset.svtvAutoPlayed = '1';
          try { el.play().catch(function(){}); } catch (e) {}
        }
      }, true);
    });

    el.addEventListener('volumechange', function() {
      if (el.muted && !(el.dataset && el.dataset.svtvUserMuted === '1')) {
        var ageMs = Date.now() - (window.__svtvBootTs || 0);
        if (ageMs < 10000) {
          ensureUnmuted(el);
        }
      }
    }, true);
  }

  function tryStartPlayback() {
    try {
      var mediaNodes = document.querySelectorAll('video, audio');
      var hasPlaying = false;
      for (var i = 0; i < mediaNodes.length; i++) {
        var m = mediaNodes[i];
        wireMediaElement(m);
        if (!m.paused) {
          hasPlaying = true;
        } else if (m.dataset && !m.dataset.svtvAutoPlayed) {
          m.dataset.svtvAutoPlayed = '1';
          try { m.play().catch(function(){}); } catch (e) {}
        }
      }

      if (!hasPlaying && !window.__svtvClickedPlayBtn) {
        var playSelectors = [
          '.vjs-big-play-button',
          '.plyr__control--overlaid',
          '.jw-icon-display',
          'button[aria-label*="Play" i]',
          '[role="button"][aria-label*="Play" i]'
        ];
        for (var s = 0; s < playSelectors.length; s++) {
          var btn = document.querySelector(playSelectors[s]);
          if (btn && btn.offsetParent !== null) {
            window.__svtvClickedPlayBtn = true;
            try { btn.click(); } catch (e) {}
            break;
          }
        }
      }

      var unmuteSelectors = [
        'button[aria-label*="Unmute" i]',
        '[class*="unmute" i]',
        '.jw-icon-volume'
      ];
      for (var u = 0; u < unmuteSelectors.length; u++) {
        var ubtn = document.querySelector(unmuteSelectors[u]);
        if (ubtn && ubtn.offsetParent !== null && !(ubtn.dataset && ubtn.dataset.svtvUnmuteClicked === '1')) {
          var label = (ubtn.getAttribute('aria-label') || ubtn.textContent || '').toLowerCase();
          if (label.indexOf('unmute') !== -1 || label.indexOf('sound') !== -1) {
            if (ubtn.dataset) ubtn.dataset.svtvUnmuteClicked = '1';
            try { ubtn.click(); } catch (e) {}
          }
        }
      }
    } catch (e) {}
  }

  if (!window.__svtvBootTs) window.__svtvBootTs = Date.now();
  tryStartPlayback();

  if (window.__svtvInitDone) return;
  window.__svtvInitDone = true;

  if (typeof MutationObserver !== 'undefined' && document.documentElement) {
    var observer = new MutationObserver(function() {
      if (Date.now() - (window.__svtvBootTs || 0) > 12000) {
        observer.disconnect();
        return;
      }
      if (window.__svtvMutationTimer) return;
      window.__svtvMutationTimer = setTimeout(function() {
        window.__svtvMutationTimer = null;
        tryStartPlayback();
      }, 350);
    });
    observer.observe(document.documentElement, {
      childList: true,
      subtree: true
    });
    setTimeout(function() {
      try { observer.disconnect(); } catch (e) {}
    }, 12500);
  }

  var ticks = 0;
  var bootPoller = setInterval(function() {
    ticks++;
    tryStartPlayback();
    if (ticks >= 12) {
      clearInterval(bootPoller);
    }
  }, 500);
})();
"""

@Composable
fun EmbeddedStreamPlayer(
    mediaType: String,
    tmdbId: Int,
    season: Int,
    episode: Int,
    selectedServer: StreamServer,
    onSelectServer: (StreamServer) -> Unit,
    modifier: Modifier = Modifier
) {
    val embedUrl = remember(selectedServer, mediaType, tmdbId, season, episode) {
        selectedServer.buildEmbedUrl(mediaType, tmdbId, season, episode)
    }
    var isFullscreen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = AppleModalSurface,
                shape = CircleShape,
                border = BorderStroke(1.dp, AppleHairline)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StreamServer.entries.forEach { server ->
                        val selected = server == selectedServer
                        Surface(
                            onClick = { onSelectServer(server) },
                            color = if (selected) ApplePureWhite else Color.Transparent,
                            shape = CircleShape,
                            modifier = Modifier.testTag("server_chip_${server.name}")
                        ) {
                            Text(
                                text = server.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) AppleObsidian else AppleTextSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                onClick = { isFullscreen = true },
                color = AppleFrostedPill,
                shape = CircleShape,
                border = BorderStroke(1.dp, AppleHairline),
                modifier = Modifier
                    .size(40.dp)
                    .testTag("embed_fullscreen_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Fullscreen,
                        contentDescription = "Fullscreen player",
                        tint = AppleTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (!isFullscreen) {
            EmbedWebViewBox(
                url = embedUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black)
                    .testTag("embedded_player_container")
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Text("Playing in Fullscreen…", color = AppleTextSecondary)
            }
        }

        Surface(
            color = AppleModalSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(0.5.dp, AppleHairline)
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = AppleTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.embed_disclaimer),
                    style = MaterialTheme.typography.labelMedium,
                    color = AppleTextSecondary
                )
            }
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                EmbedWebViewBox(
                    url = embedUrl,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    onClick = { isFullscreen = false },
                    color = AppleModalSurface.copy(alpha = 0.85f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, AppleFrostedBorder),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Exit fullscreen",
                            tint = ApplePureWhite
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EmbedWebViewBox(
    url: String,
    modifier: Modifier = Modifier,
    onMediaIntercepted: ((String, Map<String, String>?) -> Unit)? = null
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var crashCount by remember { mutableIntStateOf(0) }
    var hasRendererFailure by remember { mutableStateOf(false) }
    var isPendingRecovery by remember { mutableStateOf(false) }
    var activeWebView by remember { mutableStateOf<WebView?>(null) }
    val destroyedWebViews = remember { mutableSetOf<WebView>() }
    val allowedHost = remember(url) { runCatching { Uri.parse(url).host?.lowercase() }.getOrNull() }
    val isEmulator = remember { isRunningOnEmulator() }

    LaunchedEffect(url) {
        crashCount = 0
        hasRendererFailure = false
        isPendingRecovery = false
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    activeWebView?.let { webView ->
                        if (webView !in destroyedWebViews) {
                            runCatching { webView.onPause() }
                        }
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (isPendingRecovery) {
                        isPendingRecovery = false
                        if (crashCount < MAX_RENDERER_RECOVERY_ATTEMPTS) {
                            crashCount++
                            Log.i("SVTVWebView", "Resumed with pending WebView recovery (attempt $crashCount)")
                            webViewGeneration++
                        } else {
                            hasRendererFailure = true
                        }
                    } else {
                        activeWebView?.let { webView ->
                            if (webView !in destroyedWebViews) {
                                runCatching { webView.onResume() }
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(modifier = modifier) {
        if (hasRendererFailure) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null,
                    tint = AppleTextSecondary,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Stream player stopped unexpectedly",
                    style = MaterialTheme.typography.titleMedium,
                    color = AppleTextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Tap reload to restart the video player or switch servers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppleTextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        crashCount = 0
                        hasRendererFailure = false
                        isPendingRecovery = false
                        webViewGeneration++
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApplePureWhite,
                        contentColor = AppleObsidian
                    ),
                    modifier = Modifier.testTag("retry_webview_player_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Reload Player", fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            key(webViewGeneration) {
                var lastRequestedUrl by remember(webViewGeneration) { mutableStateOf("") }

                AndroidView(
                    factory = { context ->
                        WebView(context).apply {
                            activeWebView = this
                            lastRequestedUrl = url
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(android.graphics.Color.BLACK)
                            isFocusable = true
                            isFocusableInTouchMode = true
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                            }
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            @Suppress("DEPRECATION")
                            settings.setGeolocationEnabled(false)
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.setSupportMultipleWindows(false)
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val reqUri = request?.url ?: return false
                                    val scheme = reqUri.scheme?.lowercase().orEmpty()
                                    if (scheme != "http" && scheme != "https") {
                                        return true
                                    }
                                    if (request.isForMainFrame) {
                                        val targetHost = reqUri.host?.lowercase().orEmpty()
                                        val rootHost = allowedHost.orEmpty()
                                        if (rootHost.isNotEmpty() &&
                                            targetHost != rootHost &&
                                            !targetHost.endsWith(".$rootHost")
                                        ) {
                                            return true
                                        }
                                    }
                                    return false
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val reqUri = request?.url
                                    val reqUrl = reqUri?.toString().orEmpty()
                                    if (reqUrl.isNotEmpty()) {
                                        if (StreamUrlClassifier.isAdOrTrackerHost(reqUri?.host)) {
                                            return WebResourceResponse(
                                                "text/plain",
                                                "utf-8",
                                                ByteArrayInputStream(ByteArray(0))
                                            )
                                        }
                                        if (onMediaIntercepted != null &&
                                            StreamUrlClassifier.classifyStreamUrl(reqUrl) != StreamKind.NONE
                                        ) {
                                            onMediaIntercepted.invoke(reqUrl, request?.requestHeaders)
                                        }
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                    if (view != null && view !in destroyedWebViews) {
                                        if (isEmulator) {
                                            view.evaluateJavascript(EMULATOR_EME_GUARD_JS, null)
                                        }
                                        view.evaluateJavascript(PLAYER_ENHANCEMENT_JS, null)
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (view != null && view !in destroyedWebViews) {
                                        if (isEmulator) {
                                            view.evaluateJavascript(EMULATOR_EME_GUARD_JS, null)
                                        }
                                        view.evaluateJavascript(PLAYER_ENHANCEMENT_JS, null)
                                        view.requestFocus()
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    val crashed = detail?.didCrash() == true
                                    Log.e(
                                        "SVTVWebView",
                                        "WebView renderer process gone (didCrash=$crashed)"
                                    )
                                    view?.let { deadView ->
                                        if (destroyedWebViews.add(deadView)) {
                                            runCatching {
                                                (deadView.parent as? ViewGroup)?.removeView(deadView)
                                                deadView.destroy()
                                            }
                                        }
                                    }
                                    if (activeWebView === view) {
                                        activeWebView = null
                                    }
                                    customView = null

                                    val isResumed = lifecycleOwner.lifecycle.currentState
                                        .isAtLeast(Lifecycle.State.RESUMED)
                                    if (isResumed) {
                                        if (crashCount < MAX_RENDERER_RECOVERY_ATTEMPTS) {
                                            crashCount++
                                            webViewGeneration++
                                        } else {
                                            hasRendererFailure = true
                                        }
                                    } else {
                                        isPendingRecovery = true
                                    }
                                    return true
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    super.onProgressChanged(view, newProgress)
                                    if (newProgress == 100 && view != null && view !in destroyedWebViews) {
                                        if (isEmulator) {
                                            view.evaluateJavascript(EMULATOR_EME_GUARD_JS, null)
                                        }
                                        view.evaluateJavascript(PLAYER_ENHANCEMENT_JS, null)
                                    }
                                }

                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    customViewCallback = callback
                                    customView = view
                                }

                                override fun onHideCustomView() {
                                    customView = null
                                    customViewCallback?.onCustomViewHidden()
                                    customViewCallback = null
                                }

                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    request?.deny()
                                }
                            }
                            requestFocus()
                            loadUrl(url)
                        }
                    },
                    update = { webView ->
                        if (webView !in destroyedWebViews && lastRequestedUrl != url) {
                            lastRequestedUrl = url
                            webView.loadUrl(url)
                        }
                    },
                    onRelease = { webView ->
                        if (activeWebView === webView) {
                            activeWebView = null
                        }
                        if (destroyedWebViews.add(webView)) {
                            runCatching {
                                webView.stopLoading()
                                webView.onPause()
                                webView.removeAllViews()
                                (webView.parent as? ViewGroup)?.removeView(webView)
                                webView.destroy()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        customView?.let { fsView ->
            AndroidView(
                factory = { context ->
                    FrameLayout(context).apply {
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        addView(fsView)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            )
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

    val exoPlayer = remember(fileUri) {
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()
        ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttributes, true)
            .build()
            .apply {
                volume = 1.0f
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
                                color = AppleTextPrimary
                            )
                            Text(
                                text = "Offline Local Playback · $subtitle",
                                style = MaterialTheme.typography.labelMedium,
                                color = AppleMint
                            )
                        }
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("close_offline_player_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close offline player",
                            tint = AppleTextPrimary
                        )
                    }
                }
            }
        }
    }
}
