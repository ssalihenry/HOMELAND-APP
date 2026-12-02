package com.homeland.app

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.Build
import android.util.Rational
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

import android.net.Uri
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class VideoQuality(
    val label: String,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val trackGroup: TrackGroup,
    val trackIndex: Int
)

data class ChatMessage(
    val sender: String,
    val text: String,
    val timestamp: Long
)

@OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    title: String,
    videoUrl: String,
    episodes: List<Episode> = emptyList(),
    startPosition: Long = 0L,
    subtitleUrl: String? = null,
    tvSessionCode: String? = null,
    yocId: String? = null,
    partyCode: String? = null,
    isHost: Boolean = false,
    movieId: String? = null,
    profileName: String? = null,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = context as? LifecycleOwner
    val configuration = LocalConfiguration.current
    val coroutineScope = rememberCoroutineScope()
    val db = FirebaseFirestore.getInstance()

    var showResumeDialog by remember { mutableStateOf(startPosition > 5000L) }

    var currentVideoUrl by remember { mutableStateOf(videoUrl) }
    var currentTitle by remember { mutableStateOf(title) }
    var isLocked by remember { mutableStateOf(false) }
    var showChannelSwitcher by remember { mutableStateOf(false) }
    var tvChannels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }

    var showSeekRipple by remember { mutableStateOf(false) }
    var seekRippleLeft by remember { mutableStateOf(true) }

    var isPlaying by remember { mutableStateOf(startPosition <= 5000L) }
    var currentPosition by remember { mutableLongStateOf(startPosition) }
    var duration by remember { mutableLongStateOf(0L) }
    var showControls by remember { mutableStateOf(true) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var isLandscape by remember { mutableStateOf(false) }
    var subtitlesEnabled by remember { mutableStateOf(subtitleUrl != null) }

    var showSpeedMenu by remember { mutableStateOf(false) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var showAspectMenu by remember { mutableStateOf(false) }

    var showSleepMenu by remember { mutableStateOf(false) }
    var sleepTimerMillis by remember { mutableLongStateOf(0L) }
    var sleepFadeStartVolume by remember { mutableIntStateOf(0) }

    var smartPauseEnabled by remember { mutableStateOf(false) }

    var isAudioOnly by remember { mutableStateOf(false) }

    var hasError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var retryCount by remember { mutableIntStateOf(0) }

    var hasStartedPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }

    var dataUsedMb by remember { mutableDoubleStateOf(0.0) }

    val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    var batteryLevel by remember { mutableIntStateOf(batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)) }
    var batterySaverActive by remember { mutableStateOf(false) }

    val trackSelector = remember { DefaultTrackSelector(context) }
    var currentQuality by remember { mutableStateOf("Auto") }

    var availableQualities by remember { mutableStateOf<List<VideoQuality>>(emptyList()) }
    val tokenState = remember { mutableStateOf<String?>(null) }

    val focusRequester = remember { FocusRequester() }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    var currentVolume by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }

    var showGestureOverlay by remember { mutableStateOf(false) }
    var gestureType by remember { mutableStateOf("") }
    var gestureValue by remember { mutableFloatStateOf(0f) }
    var seekPreviewTime by remember { mutableLongStateOf(0L) }

    // 🔥 SLIDER DRAG STATE — prevents periodic updates from fighting user's drag
    var isSeeking by remember { mutableStateOf(false) }
    var seekPosition by remember { mutableLongStateOf(0L) }

    // 🔥 CHAT STATE
    var showChat by remember { mutableStateOf(false) }
    var chatInput by remember { mutableStateOf("") }
    var chatMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    val chatListState = rememberLazyListState()
    val currentUserName = FirebaseAuth.getInstance().currentUser?.email?.split("@")?.getOrNull(0) ?: "Guest"

    val exoPlayer = remember {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(15000)

        val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)

        val resolvingDataSourceFactory = ResolvingDataSource.Factory(dataSourceFactory) { dataSpec ->
            var finalUri = dataSpec.uri
            val uriString = finalUri.toString()

            if (uriString.contains("muno-yoc-proxy") && !uriString.contains("streamToken=")) {
                val token = tokenState.value
                if (!token.isNullOrEmpty()) {
                    val sep = if (uriString.contains("?")) "&" else "?"
                    val newUri = Uri.parse(uriString + sep + "streamToken=" + URLEncoder.encode(token, "UTF-8"))
                    finalUri = newUri
                }
            }
            dataSpec.withUri(finalUri)
        }

        val minBuffer = if (currentVideoUrl.contains("m3u8", ignoreCase = true)) 5000 else 15000
        val maxBuffer = if (currentVideoUrl.contains("m3u8", ignoreCase = true)) 15000 else 50000

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBuffer, maxBuffer, 2500, 5000)
            .build()

        val mediaSourceFactory = DefaultMediaSourceFactory(resolvingDataSourceFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(5))

        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }

    // 🔥 BATTERY SAVER — uses flag + label matched to actual cap, auto-restores when battery recovers
    LaunchedEffect(Unit) {
        while (true) {
            batteryLevel = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            if (batteryLevel < 15 && !batterySaverActive && !isAudioOnly) {
                batterySaverActive = true
                currentQuality = "360p (Batt Saver)"
                trackSelector.parameters = trackSelector.buildUponParameters()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .setMaxVideoSize(640, 360)
                    .setMaxVideoBitrate(500000)
                    .build()
            } else if (batteryLevel >= 15 && batterySaverActive) {
                batterySaverActive = false
                currentQuality = "Auto"
                trackSelector.parameters = trackSelector.buildUponParameters()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                    .setMaxVideoBitrate(Int.MAX_VALUE)
                    .build()
            }
            delay(60000)
        }
    }

    // 🔥 SAVE WATCH HISTORY — Incognito checked INSIDE the loop now
    LaunchedEffect(movieId, profileName, exoPlayer) {
        if (!movieId.isNullOrEmpty() && profileName != null) {
            while (true) {
                if (!SettingsManager.isIncognito(context)) {
                    if (exoPlayer.isPlaying || exoPlayer.playbackState == Player.STATE_READY) {
                        val currentPos = exoPlayer.currentPosition
                        val dur = exoPlayer.duration
                        if (dur > 0 && currentPos > 0) {
                            val uid = FirebaseAuth.getInstance().currentUser?.uid
                            if (uid != null) {
                                db.collection("users").document(uid).collection("history").document(movieId).set(
                                    mapOf(
                                        "progress" to currentPos,
                                        "duration" to dur,
                                        "profile" to profileName,
                                        "timestamp" to System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    }
                }
                delay(10000)
            }
        }
    }

    // WATCH PARTY SYNC (host)
    LaunchedEffect(partyCode, isHost, exoPlayer) {
        if (partyCode != null && isHost) {
            while (true) {
                if (exoPlayer.playbackState == Player.STATE_READY || exoPlayer.playbackState == Player.STATE_BUFFERING) {
                    db.collection("watch_parties").document(partyCode).set(
                        mapOf(
                            "isPlaying" to exoPlayer.isPlaying,
                            "position" to exoPlayer.currentPosition,
                            "timestamp" to System.currentTimeMillis()
                        )
                    )
                }
                delay(3000)
            }
        }
    }

    // WATCH PARTY SYNC (joiner) — threshold raised from 2000ms → 5000ms
    LaunchedEffect(partyCode, isHost, exoPlayer) {
        if (partyCode != null && !isHost) {
            db.collection("watch_parties").document(partyCode).addSnapshotListener { snapshot, error ->
                if (snapshot != null && snapshot.exists()) {
                    val hostIsPlaying = snapshot.getBoolean("isPlaying") ?: false
                    val hostPosition = snapshot.getLong("position") ?: 0L

                    if (hostIsPlaying && !exoPlayer.isPlaying) exoPlayer.play()
                    if (!hostIsPlaying && exoPlayer.isPlaying) exoPlayer.pause()

                    val difference = kotlin.math.abs(exoPlayer.currentPosition - hostPosition)
                    if (difference > 5000) {
                        exoPlayer.seekTo(hostPosition)
                    }
                }
            }
        }
    }

    LaunchedEffect(partyCode) {
        if (partyCode != null) {
            db.collection("watch_parties").document(partyCode).collection("messages")
                .orderBy("timestamp", Query.Direction.ASCENDING)
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null) {
                        chatMessages = snapshot.documents.map { doc ->
                            ChatMessage(
                                sender = doc.getString("sender") ?: "Guest",
                                text = doc.getString("text") ?: "",
                                timestamp = doc.getLong("timestamp") ?: 0L
                            )
                        }
                    }
                }
        }
    }

    // 🔥 CHAT AUTO-SCROLL
    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            chatListState.animateScrollToItem(chatMessages.size - 1)
        }
    }

    LaunchedEffect(videoUrl, episodes, yocId) {
        val isSeries = episodes.isNotEmpty() || videoUrl.contains("/episodes/")

        if (!yocId.isNullOrEmpty()) {
            tokenState.value = fetchFreshYocToken(yocId)
        }

        val finalVideoUrl = proxyYocUrl(videoUrl, tokenState.value, isSeries)
        val finalEpisodes = episodes.map { ep -> ep.copy(url = proxyYocUrl(ep.url, tokenState.value, true)) }

        if (finalVideoUrl.contains("youtube.com") || finalVideoUrl.contains("youtu.be")) {
            hasError = true
            errorMessage = "YouTube links are not supported. This channel requires a direct stream (.m3u8 or .mpd)."
            isBuffering = false
            hasStartedPlaying = true
            return@LaunchedEffect
        }

        if (finalVideoUrl.contains("cenc.mpd") || finalVideoUrl.contains("/dash/enc/")) {
            hasError = true
            errorMessage = "This channel uses DRM encryption and cannot be played."
            isBuffering = false
            hasStartedPlaying = true
            return@LaunchedEffect
        }

        // 🔥 EPISODE URLs FILTERED for YouTube/DRM — was previously skipped
        val validEpisodes = finalEpisodes.filter { ep ->
            !ep.url.contains("youtube.com", ignoreCase = true) &&
            !ep.url.contains("youtu.be", ignoreCase = true) &&
            !ep.url.contains("cenc.mpd", ignoreCase = true) &&
            !ep.url.contains("/dash/enc/", ignoreCase = true)
        }

        if (finalEpisodes.isNotEmpty() && validEpisodes.isEmpty()) {
            hasError = true
            errorMessage = "All episodes use unsupported streams (YouTube/DRM). Please update this series."
            isBuffering = false
            hasStartedPlaying = true
            return@LaunchedEffect
        }

        if (validEpisodes.isNotEmpty()) {
            val mediaItems = validEpisodes.map { ep ->
                val mediaMetadata = androidx.media3.common.MediaMetadata.Builder().setTitle("${ep.season} ${ep.episode}").build()
                MediaItem.Builder().setUri(ep.url).setMediaMetadata(mediaMetadata).build()
            }
            exoPlayer.setMediaItems(mediaItems)
        } else {
            val mediaItemBuilder = MediaItem.Builder().setUri(finalVideoUrl)

            if (finalVideoUrl.contains(".m3u8", ignoreCase = true)) {
                mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                val liveConfig = MediaItem.LiveConfiguration.Builder()
                    .setTargetOffsetMs(5000)
                    .setMaxPlaybackSpeed(1.1f)
                    .setMinPlaybackSpeed(0.9f)
                    .build()
                mediaItemBuilder.setLiveConfiguration(liveConfig)
            } else if (finalVideoUrl.contains(".mpd", ignoreCase = true)) {
                mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
            } else if (finalVideoUrl.contains(".mp4", ignoreCase = true)) {
                mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MP4)
            }

            exoPlayer.setMediaItem(mediaItemBuilder.build())
        }

        if (startPosition <= 5000L) {
            exoPlayer.seekTo(startPosition)
            exoPlayer.playWhenReady = true
        } else {
            exoPlayer.seekTo(0)
            exoPlayer.playWhenReady = false
        }

        try {
            exoPlayer.prepare()
        } catch (e: Exception) {
            hasError = true
            errorMessage = "Unsupported stream format or broken link."
            isBuffering = false
            hasStartedPlaying = true
        }
    }

    DisposableEffect(Unit) {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                coroutineScope.launch {
                    delay(1000)
                    if (!exoPlayer.isPlaying && !hasError) {
                        try { exoPlayer.prepare() } catch (_: Exception) {}
                        exoPlayer.play()
                    }
                }
            }
        }
        val networkRequest = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        connectivityManager.registerNetworkCallback(networkRequest, networkCallback)

        onDispose { connectivityManager.unregisterNetworkCallback(networkCallback) }
    }

    LaunchedEffect(showChannelSwitcher) {
        if (showChannelSwitcher) {
            db.collection("homeland_tv").orderBy("name", Query.Direction.ASCENDING).get().addOnSuccessListener { snap ->
                tvChannels = snap.documents.map { doc ->
                    TvChannel(id = doc.id, name = doc.getString("name") ?: "", logo = doc.getString("logo") ?: "", streamUrl = doc.getString("streamUrl") ?: "", category = doc.getString("category") ?: "", isVip = doc.getBoolean("isVip") ?: false, isFeatured = doc.getBoolean("isFeatured") ?: false)
                }
            }
        }
    }

    DisposableEffect(tvSessionCode, exoPlayer) {
        if (tvSessionCode == null) {
            return@DisposableEffect onDispose { }
        }
        val startTs = System.currentTimeMillis() - 1000
        val processedIds = mutableSetOf<String>()

        val listener: ListenerRegistration = db.collection("tv_sessions").document(tvSessionCode)
            .collection("commands")
            .whereGreaterThan("timestamp", startTs)
            .addSnapshotListener { snap, _ ->
                snap?.documents?.forEach { cmdDoc ->
                    if (!processedIds.add(cmdDoc.id)) return@forEach
                    val type = cmdDoc.getString("type") ?: return@forEach
                    val value = cmdDoc.getString("value") ?: ""
                    when (type) {
                        "play" -> { exoPlayer.play(); showControls = true }
                        "pause" -> { exoPlayer.pause(); showControls = true }
                        "toggle_play" -> { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play(); showControls = true }
                        "seek_forward" -> { exoPlayer.seekTo(exoPlayer.currentPosition + 10000); showControls = true }
                        "seek_backward" -> { exoPlayer.seekTo((exoPlayer.currentPosition - 10000).coerceAtLeast(0)); showControls = true }
                        "seek_to" -> { val pos = value.toLongOrNull() ?: 0L; exoPlayer.seekTo(pos); showControls = true }
                    }
                }
            }
        onDispose { listener.remove() }
    }

    LaunchedEffect(isAudioOnly) {
        val params = trackSelector.buildUponParameters()
        if (isAudioOnly) params.setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
        else params.setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
        trackSelector.parameters = params.build()
    }

    // 🔥 SMART PAUSE — pauses on background/screen-off, resumes on return. Skips PiP.
    DisposableEffect(smartPauseEnabled, lifecycleOwner) {
        if (!smartPauseEnabled || lifecycleOwner == null) return@DisposableEffect onDispose { }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (activity?.isInPictureInPictureMode != true && exoPlayer.isPlaying) exoPlayer.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!exoPlayer.isPlaying && exoPlayer.playbackState != Player.STATE_ENDED) exoPlayer.play()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 🔥 PLAYER LISTENER — moved to DisposableEffect so it's properly removed
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> isBuffering = true
                    Player.STATE_READY -> {
                        isBuffering = false
                        hasStartedPlaying = true
                        hasError = false
                        retryCount = 0
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                        if (episodes.isEmpty()) {
                            exoPlayer.seekTo(0)
                            try { exoPlayer.prepare() } catch (_: Exception) {}
                            exoPlayer.play()
                        } else {
                            if (SettingsManager.isAutoPlay(context) && exoPlayer.hasNextMediaItem()) {
                                exoPlayer.seekToNext()
                                exoPlayer.play()
                            }
                        }
                    }
                    Player.STATE_IDLE -> isBuffering = false
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                super.onTracksChanged(tracks)
                val videoQualities = mutableListOf<VideoQuality>()
                tracks.groups.forEach { group ->
                    if (group.type == C.TRACK_TYPE_VIDEO) {
                        for (i in 0 until group.length) {
                            if (group.isTrackSupported(i)) {
                                val format = group.getTrackFormat(i)
                                if (format.width > 0 && format.height > 0) {
                                    videoQualities.add(
                                        VideoQuality(
                                            label = "${format.height}p",
                                            width = format.width,
                                            height = format.height,
                                            bitrate = format.bitrate,
                                            trackGroup = group.mediaTrackGroup,
                                            trackIndex = i
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                availableQualities = videoQualities
                    .groupBy { it.height }
                    .map { (_, qualities) -> qualities.maxByOrNull { it.bitrate }!! }
                    .sortedByDescending { it.height }
            }

            override fun onPlayerError(error: PlaybackException) {
                super.onPlayerError(error)

                if (retryCount < 5 && episodes.isEmpty()) {
                    retryCount += 1
                    isBuffering = true
                    hasError = false

                    coroutineScope.launch {
                        delay(2000)
                        try { exoPlayer.prepare() } catch (_: Exception) {}
                        exoPlayer.playWhenReady = true
                    }
                } else {
                    hasError = true
                    isBuffering = false
                    errorMessage = "Connection lost after multiple attempts, or format is not supported."
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // 🔥 POSITION POLLING — separate from listener
    LaunchedEffect(exoPlayer) {
        while (true) {
            if (!isSeeking) {
                currentPosition = exoPlayer.currentPosition
            }
            duration = exoPlayer.duration.coerceAtLeast(0L)
            delay(500)
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            if (exoPlayer.isPlaying) {
                val formatBitrate = exoPlayer.videoFormat?.bitrate
                val currentBitrate = if (formatBitrate != null && formatBitrate > 0) formatBitrate else 1200000
                val effectiveBitrate = if (isAudioOnly) 128000 else currentBitrate
                val bytesPerSecond = effectiveBitrate / 8
                val mbPerSecond = bytesPerSecond.toDouble() / (1024 * 1024)
                dataUsedMb += mbPerSecond
            }
            delay(1000)
        }
    }

    // 🔥 SLEEP TIMER — captures volume at fade start, respects user changes, restores correctly
    LaunchedEffect(sleepTimerMillis) {
        if (sleepTimerMillis > 0) {
            delay(1000)
            sleepTimerMillis -= 1000
            if (sleepTimerMillis <= 5000 && sleepTimerMillis > 0) {
                if (sleepFadeStartVolume == 0) {
                    sleepFadeStartVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                }
                val fadeVol = ((sleepTimerMillis / 5000f) * sleepFadeStartVolume).toInt()
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, fadeVol, 0)
            }
            if (sleepTimerMillis <= 0) {
                exoPlayer.pause()
                if (sleepFadeStartVolume > 0) {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, sleepFadeStartVolume, 0)
                }
                sleepFadeStartVolume = 0
            }
        }
    }

    LaunchedEffect(showControls, isPlaying, isLocked) {
        if (showControls && isPlaying && !showResumeDialog && !hasError && hasStartedPlaying && !isLocked) {
            delay(3000)
            showControls = false
        }
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    DisposableEffect(Unit) {
        onDispose {
            if (!SettingsManager.isIncognito(context) && !movieId.isNullOrEmpty() && profileName != null) {
                val currentPos = exoPlayer.currentPosition
                val dur = exoPlayer.duration
                if (dur > 0 && currentPos > 0) {
                    val uid = FirebaseAuth.getInstance().currentUser?.uid
                    if (uid != null) {
                        db.collection("users").document(uid).collection("history").document(movieId).set(
                            mapOf(
                                "progress" to currentPos,
                                "duration" to dur,
                                "profile" to profileName,
                                "timestamp" to System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
            exoPlayer.release()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { keyEvent: KeyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && !isLocked) {
                    when (keyEvent.key) {
                        Key.MediaPlayPause, Key.Spacebar, Key.Enter, Key.DirectionCenter -> {
                            if (isPlaying) exoPlayer.pause() else exoPlayer.play()
                            showControls = true
                            true
                        }
                        Key.MediaFastForward, Key.DirectionRight -> { exoPlayer.seekTo(exoPlayer.currentPosition + 10000); showControls = true; true }
                        Key.MediaRewind, Key.DirectionLeft -> { exoPlayer.seekTo((exoPlayer.currentPosition - 10000).coerceAtLeast(0)); showControls = true; true }
                        Key.Back, Key.Escape -> { exoPlayer.pause(); onClose(); true }
                        else -> false
                    }
                } else if (keyEvent.type == KeyEventType.KeyDown && isLocked) {
                    if (keyEvent.key == Key.Back || keyEvent.key == Key.Escape) { isLocked = false; showControls = true; true } else false
                } else false
            }
            .pointerInput(isLocked, hasError, hasStartedPlaying) {
                detectTapGestures(
                    onTap = { if (!isLocked) showControls = !showControls },
                    onDoubleTap = { offset ->
                        if (isLocked || hasError || !hasStartedPlaying) return@detectTapGestures
                        val isLeftSide = offset.x < configuration.screenWidthDp.dp.toPx() / 2
                        if (isLeftSide) {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10000).coerceAtLeast(0))
                            seekRippleLeft = true
                        } else {
                            exoPlayer.seekTo(exoPlayer.currentPosition + 10000)
                            seekRippleLeft = false
                        }
                        showSeekRipple = true
                        coroutineScope.launch {
                            delay(500)
                            showSeekRipple = false
                        }
                        showControls = true
                    }
                )
            }
    ) {
        if (!isAudioOnly) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    }
                },
                update = { view ->
                    view.resizeMode = resizeMode
                    view.player?.setPlaybackSpeed(playbackSpeed)
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize().background(Brush.radialGradient(colors = listOf(Color(0xFF1A0002), Color(0xFF0B0C10)), radius = 1200f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(modifier = Modifier.size(130.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.05f)).border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Headphones, contentDescription = "Audio", tint = Color(0xFFE50914), modifier = Modifier.size(70.dp))
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(currentTitle, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Audio-Only Mode • Saving Data", color = Color.Gray, fontSize = 14.sp)
                }
            }
        }

        if (showSeekRipple) {
            val rippleAlpha by animateFloatAsState(targetValue = if (showSeekRipple) 1f else 0f, animationSpec = tween(300), label = "ripple")
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.4f)
                    .align(if (seekRippleLeft) Alignment.CenterStart else Alignment.CenterEnd)
                    .background(
                        Brush.horizontalGradient(
                            if (seekRippleLeft) listOf(Color.White.copy(alpha = 0.2f * rippleAlpha), Color.Transparent)
                            else listOf(Color.Transparent, Color.White.copy(alpha = 0.2f * rippleAlpha))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (seekRippleLeft) Icons.Default.FastRewind else Icons.Default.FastForward, null, tint = Color.White, modifier = Modifier.size(48.dp))
                    Text("10s", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isAudioOnly, hasError, hasStartedPlaying, isLocked) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            if (showControls || isAudioOnly || hasError || !hasStartedPlaying || isLocked) return@detectDragGestures
                            val isLeftSide = offset.x < configuration.screenWidthDp / 2
                            gestureType = if (isLeftSide) "brightness" else "volume"
                            showGestureOverlay = true
                            if (gestureType == "brightness") gestureValue = activity?.window?.attributes?.screenBrightness ?: 0.5f
                            else gestureValue = currentVolume.toFloat() / maxVolume.toFloat()
                            seekPreviewTime = exoPlayer.currentPosition
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (abs(dragAmount.x) > abs(dragAmount.y)) {
                                gestureType = "seek"
                                val seekSensitivity = 500f
                                val seekDelta = (dragAmount.x * seekSensitivity).toLong()
                                seekPreviewTime = (seekPreviewTime + seekDelta).coerceIn(0L, duration)
                                gestureValue = if (duration > 0) seekPreviewTime.toFloat() / duration.toFloat() else 0f
                            } else {
                                val delta = -dragAmount.y / 300f
                                gestureValue = (gestureValue + delta).coerceIn(0f, 1f)
                                if (gestureType == "volume") {
                                    val newVol = (gestureValue * maxVolume).toInt()
                                    if (newVol != currentVolume) {
                                        currentVolume = newVol
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
                                    }
                                } else if (gestureType == "brightness") {
                                    activity?.let { act ->
                                        val params = act.window.attributes
                                        params.screenBrightness = gestureValue
                                        act.window.attributes = params
                                    }
                                }
                            }
                        },
                        onDragEnd = {
                            if (gestureType == "seek") exoPlayer.seekTo(seekPreviewTime)
                            showGestureOverlay = false
                        },
                        onDragCancel = { showGestureOverlay = false }
                    )
                }
        )

        if (showGestureOverlay && !isLocked) {
            Box(modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(24.dp)).background(Color.Black.copy(alpha = 0.6f)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(24.dp)).padding(horizontal = 32.dp, vertical = 24.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    when (gestureType) {
                        "volume" -> { Icon(Icons.Default.VolumeUp, null, tint = Color.White, modifier = Modifier.size(40.dp)); Text("${(gestureValue * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                        "brightness" -> { Icon(Icons.Default.BrightnessHigh, null, tint = Color.White, modifier = Modifier.size(40.dp)); Text("${(gestureValue * 100).toInt()}%", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                        "seek" -> { Icon(Icons.Default.FastForward, null, tint = Color.White, modifier = Modifier.size(40.dp)); Text(formatTime(seekPreviewTime), color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                    }
                }
            }
        }

        Box(modifier = Modifier.align(Alignment.TopStart).padding(top = 20.dp, start = 20.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.4f)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(text = String.format("%.2f MB", dataUsedMb), color = Color(0xFF10B981), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        if (partyCode != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 20.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isHost) Color(0xFF3B82F6).copy(alpha = 0.8f) else Color(0xFF10B981).copy(alpha = 0.8f))
                    .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Group, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHost) "Hosting Party: $partyCode" else "Joined Party: $partyCode",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Box(modifier = Modifier.align(Alignment.TopEnd).padding(top = 20.dp, end = 20.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.4f)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp)) {
            Text("HOMELAND APP", color = Color.White.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        if (!hasStartedPlaying && !hasError) {
            Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0C10)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val infiniteTransition = rememberInfiniteTransition(label = "load")
                    val scale by infiniteTransition.animateFloat(initialValue = 1f, targetValue = 1.12f, animationSpec = infiniteRepeatable(animation = tween(700, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse), label = "pulse")
                    Box(modifier = Modifier.size(100.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(24.dp)).background(Color(0xFFE50914)), contentAlignment = Alignment.Center) { Text("H", color = Color.White, fontSize = 56.sp, fontWeight = FontWeight.Black) }
                    Spacer(modifier = Modifier.height(32.dp))
                    Text(currentTitle, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 32.dp))
                    Spacer(modifier = Modifier.height(28.dp))
                    CircularProgressIndicator(color = Color(0xFFE50914), strokeWidth = 3.dp, modifier = Modifier.size(44.dp))
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Preparing your stream...", color = Color.Gray, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        if (hasStartedPlaying && isBuffering && !hasError && !isLocked) {
            Box(modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(24.dp)).background(Color(0xFF15171E).copy(alpha = 0.85f)).border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(24.dp)).padding(horizontal = 40.dp, vertical = 28.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color(0xFFE50914), strokeWidth = 3.dp, modifier = Modifier.size(46.dp))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(text = if (retryCount > 0) "Reconnecting... (Attempt $retryCount/5)" else "Buffering...", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (isLocked) {
            Box(modifier = Modifier.fillMaxSize().clickable { showControls = true }, contentAlignment = Alignment.Center) {
                AnimatedVisibility(visible = showControls, enter = fadeIn(), exit = fadeOut()) {
                    Box(modifier = Modifier.size(60.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape).clickable { isLocked = false; showControls = true }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.LockOpen, "Unlock", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
            }
            LaunchedEffect(Unit) {
                delay(3000)
                showControls = false
            }
        }

        AnimatedVisibility(visible = showControls && !hasError && hasStartedPlaying && !isLocked, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                Box(modifier = Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(colors = listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent))).align(Alignment.TopCenter))

                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).align(Alignment.TopCenter), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable { exoPlayer.pause(); onClose() }, contentAlignment = Alignment.Center) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(currentTitle, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)

                    if (episodes.isEmpty()) {
                        Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable { showChannelSwitcher = true }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.PlaylistPlay, "Channels", tint = Color.White)
                        }
                    }
                }

                Box(modifier = Modifier.size(80.dp).align(Alignment.Center).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape).clickable { if (isPlaying) exoPlayer.pause() else exoPlayer.play() }, contentAlignment = Alignment.Center) { Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Play/Pause", tint = Color.White, modifier = Modifier.size(48.dp)) }

                Box(modifier = Modifier.fillMaxWidth().height(200.dp).background(Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f), Color.Black))).align(Alignment.BottomCenter))

                Column(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(formatTime(if (isSeeking) seekPosition else currentPosition), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Slider(
                            value = (if (isSeeking) seekPosition else currentPosition).toFloat(),
                            onValueChange = { isSeeking = true; seekPosition = it.toLong() },
                            onValueChangeFinished = { exoPlayer.seekTo(seekPosition); isSeeking = false },
                            valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                            colors = SliderDefaults.colors(thumbColor = Color(0xFFE50914), activeTrackColor = Color(0xFFE50914), inactiveTrackColor = Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
                        )
                        Text(formatTime(duration), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {

                        Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable { isLocked = true; showControls = false }, contentAlignment = Alignment.Center) { Icon(Icons.Default.Lock, "Lock", tint = Color.White, modifier = Modifier.size(22.dp)) }

                        if (partyCode != null) {
                            Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(if (showChat) Color(0xFF3B82F6).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.1f)).border(1.dp, if (showChat) Color(0xFF3B82F6) else Color.White.copy(alpha = 0.15f), CircleShape).clickable { showChat = !showChat }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Chat, "Chat", tint = if (showChat) Color(0xFF3B82F6) else Color.White, modifier = Modifier.size(22.dp))
                            }
                        }

                        Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(if (smartPauseEnabled) Color(0xFF8B5CF6).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.1f)).border(1.dp, if (smartPauseEnabled) Color(0xFF8B5CF6) else Color.White.copy(alpha = 0.15f), CircleShape).clickable { smartPauseEnabled = !smartPauseEnabled }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Visibility, "Smart Pause", tint = if (smartPauseEnabled) Color(0xFF8B5CF6) else Color.White, modifier = Modifier.size(22.dp))
                        }

                        Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(if (isAudioOnly) Color(0xFFE50914).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.1f)).border(1.dp, if (isAudioOnly) Color(0xFFE50914) else Color.White.copy(alpha = 0.15f), CircleShape).clickable { isAudioOnly = !isAudioOnly }, contentAlignment = Alignment.Center) { Icon(Icons.Default.Headphones, "Audio Only", tint = if (isAudioOnly) Color(0xFFE50914) else Color.White, modifier = Modifier.size(22.dp)) }
                        if (subtitleUrl != null && !isAudioOnly) {
                            Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(if (subtitlesEnabled) Color(0xFFE50914).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.1f)).border(1.dp, if (subtitlesEnabled) Color(0xFFE50914) else Color.White.copy(alpha = 0.15f), CircleShape).clickable { subtitlesEnabled = !subtitlesEnabled }, contentAlignment = Alignment.Center) { Icon(Icons.Default.ClosedCaption, "CC", tint = if (subtitlesEnabled) Color(0xFFE50914) else Color.White, modifier = Modifier.size(22.dp)) }
                        }
                        Box {
                            Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(if (sleepTimerMillis > 0) Color(0xFFE50914).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.1f)).border(1.dp, if (sleepTimerMillis > 0) Color(0xFFE50914) else Color.White.copy(alpha = 0.15f), CircleShape).clickable { showSleepMenu = !showSleepMenu; showSpeedMenu = false; showQualityMenu = false; showAspectMenu = false }, contentAlignment = Alignment.Center) { Icon(Icons.Default.Timer, "Sleep", tint = if (sleepTimerMillis > 0) Color(0xFFE50914) else Color.White, modifier = Modifier.size(22.dp)) }
                            DropdownMenu(expanded = showSleepMenu, onDismissRequest = { showSleepMenu = false }, modifier = Modifier.background(Color(0xFF15171E))) {
                                DropdownMenuItem(text = { Text("Off", color = if(sleepTimerMillis == 0L) Color(0xFFE50914) else Color.White) }, onClick = { sleepTimerMillis = 0L; sleepFadeStartVolume = 0; showSleepMenu = false })
                                DropdownMenuItem(text = { Text("15 mins", color = Color.White) }, onClick = { sleepTimerMillis = 15 * 60 * 1000L; sleepFadeStartVolume = 0; showSleepMenu = false })
                                DropdownMenuItem(text = { Text("30 mins", color = Color.White) }, onClick = { sleepTimerMillis = 30 * 60 * 1000L; sleepFadeStartVolume = 0; showSleepMenu = false })
                                DropdownMenuItem(text = { Text("60 mins", color = Color.White) }, onClick = { sleepTimerMillis = 60 * 60 * 1000L; sleepFadeStartVolume = 0; showSleepMenu = false })
                            }
                        }
                        Box {
                            Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable { showSpeedMenu = !showSpeedMenu; showQualityMenu = false; showAspectMenu = false; showSleepMenu = false }, contentAlignment = Alignment.Center) { Icon(Icons.Default.Speed, "Speed", tint = Color.White, modifier = Modifier.size(22.dp)) }
                            DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }, modifier = Modifier.background(Color(0xFF15171E))) {
                                listOf(0.5f, 1f, 1.5f, 2f).forEach { speed ->
                                    DropdownMenuItem(
                                        text = { Text("${speed}x", color = if(playbackSpeed == speed) Color(0xFFE50914) else Color.White) },
                                        onClick = {
                                            playbackSpeed = speed
                                            exoPlayer.playbackParameters = PlaybackParameters(speed, 1.0f)
                                            showSpeedMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        if (!isAudioOnly) {
                            Box {
                                Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable { showQualityMenu = !showQualityMenu; showSpeedMenu = false; showAspectMenu = false; showSleepMenu = false }, contentAlignment = Alignment.Center) { Icon(Icons.Default.HighQuality, "Quality", tint = Color.White, modifier = Modifier.size(22.dp)) }

                                DropdownMenu(expanded = showQualityMenu, onDismissRequest = { showQualityMenu = false }, modifier = Modifier.background(Color(0xFF15171E))) {
                                    DropdownMenuItem(
                                        text = { Text("Auto", color = if(currentQuality == "Auto") Color(0xFFE50914) else Color.White) },
                                        onClick = {
                                            currentQuality = "Auto"
                                            batterySaverActive = false
                                            trackSelector.parameters = trackSelector.buildUponParameters()
                                                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                                .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                                                .setMaxVideoBitrate(Int.MAX_VALUE)
                                                .build()
                                            showQualityMenu = false
                                        }
                                    )
                                    availableQualities.forEach { quality ->
                                        DropdownMenuItem(
                                            text = { Text(quality.label, color = if(currentQuality == quality.label) Color(0xFFE50914) else Color.White) },
                                            onClick = {
                                                currentQuality = quality.label
                                                batterySaverActive = false
                                                val override = TrackSelectionOverride(quality.trackGroup, quality.trackIndex)
                                                trackSelector.parameters = trackSelector.buildUponParameters()
                                                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                                    .setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
                                                    .setMaxVideoBitrate(Int.MAX_VALUE)
                                                    .addOverride(override)
                                                    .build()
                                                showQualityMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        if (!isAudioOnly) {
                            Box {
                                Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable { showAspectMenu = !showAspectMenu; showSpeedMenu = false; showQualityMenu = false; showSleepMenu = false }, contentAlignment = Alignment.Center) { Icon(Icons.Default.AspectRatio, "Aspect", tint = Color.White, modifier = Modifier.size(22.dp)) }
                                DropdownMenu(expanded = showAspectMenu, onDismissRequest = { showAspectMenu = false }, modifier = Modifier.background(Color(0xFF15171E))) {
                                    listOf("Fit", "Fill", "Zoom").forEach { aspect ->
                                        DropdownMenuItem(text = { Text(aspect, color = Color.White) }, onClick = { resizeMode = when(aspect) { "Fit" -> AspectRatioFrameLayout.RESIZE_MODE_FIT; "Fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL; else -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM }; showAspectMenu = false })
                                    }
                                }
                            }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isAudioOnly) {
                            Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable { try { val aspectRatio = Rational(16, 9); val params = PictureInPictureParams.Builder().setAspectRatio(aspectRatio).build(); activity?.enterPictureInPictureMode(params); showControls = false } catch (e: Exception) { } }, contentAlignment = Alignment.Center) { Icon(Icons.Default.PictureInPicture, "PiP", tint = Color.White, modifier = Modifier.size(22.dp)) }
                        }
                        Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape).clickable { if (isLandscape) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE; isLandscape = !isLandscape }, contentAlignment = Alignment.Center) { Icon(if (isLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen, "Rotate", tint = Color.White, modifier = Modifier.size(22.dp)) }
                    }
                }
            }
        }

        if (sleepTimerMillis > 0 && !showControls && !hasError && hasStartedPlaying && !isLocked) {
            Box(modifier = Modifier.align(Alignment.TopCenter).padding(top = 20.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.5f)).border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                val mins = sleepTimerMillis / 60000
                val secs = (sleepTimerMillis % 60000) / 1000
                Text(text = "Sleep in: %02d:%02d".format(mins, secs), color = Color(0xFFFCDC04), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (showChat && partyCode != null && !isLocked) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 100.dp, end = 16.dp)
                    .width(300.dp)
                    .height(400.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.85f))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxWidth().background(Color(0xFF3B82F6).copy(alpha = 0.3f)).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Party Chat", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        IconButton(onClick = { showChat = false }, modifier = Modifier.size(24.dp)) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
                    }

                    LazyColumn(state = chatListState, modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        items(chatMessages) { msg ->
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = if (msg.sender == currentUserName) Arrangement.End else Arrangement.Start) {
                                Column(horizontalAlignment = if (msg.sender == currentUserName) Alignment.End else Alignment.Start) {
                                    Text(msg.sender, color = Color.Gray, fontSize = 10.sp, modifier = Modifier.padding(bottom = 2.dp))
                                    Box(modifier = Modifier.background(if (msg.sender == currentUserName) Color(0xFF3B82F6) else Color(0xFF333333), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                                        Text(msg.text, color = Color.White, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it },
                            modifier = Modifier.weight(1f).height(45.dp),
                            placeholder = { Text("Type...", color = Color.Gray, fontSize = 12.sp) },
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color(0xFF3B82F6), unfocusedBorderColor = Color.Gray)
                        )
                        Spacer(Modifier.width(4.dp))

                        IconButton(onClick = { db.collection("watch_parties").document(partyCode).collection("messages").add(mapOf("sender" to currentUserName, "text" to "🌹 Sent a Rose!", "timestamp" to System.currentTimeMillis())) }) { Text("🌹", fontSize = 20.sp) }
                        IconButton(onClick = { db.collection("watch_parties").document(partyCode).collection("messages").add(mapOf("sender" to currentUserName, "text" to "🍿 Sent Popcorn!", "timestamp" to System.currentTimeMillis())) }) { Text("🍿", fontSize = 20.sp) }

                        IconButton(onClick = {
                            if (chatInput.isNotBlank()) {
                                db.collection("watch_parties").document(partyCode).collection("messages").add(mapOf("sender" to currentUserName, "text" to chatInput, "timestamp" to System.currentTimeMillis()))
                                chatInput = ""
                            }
                        }) { Icon(Icons.Default.Send, "Send", tint = Color(0xFF3B82F6)) }
                    }
                }
            }
        }

        if (hasError && !isLocked) {
            Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp).clip(RoundedCornerShape(32.dp)).background(Color(0xFF15171E).copy(alpha = 0.85f)).border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(32.dp)).padding(32.dp)) {
                    val infiniteTransition = rememberInfiniteTransition(label = "signal")
                    val pulseAlpha by infiniteTransition.animateFloat(initialValue = 1f, targetValue = 0.35f, animationSpec = infiniteRepeatable(animation = tween(1000), repeatMode = RepeatMode.Reverse), label = "pulse")
                    Box(modifier = Modifier.size(130.dp).background(Color.White.copy(alpha = 0.05f), CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Default.WifiOff, contentDescription = "Signal Lost", tint = Color(0xFFE50914).copy(alpha = pulseAlpha), modifier = Modifier.size(70.dp)) }
                    Spacer(modifier = Modifier.height(32.dp))
                    Text("Signal Lost", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(errorMessage, color = Color.Gray, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = 16.dp))
                    Spacer(modifier = Modifier.height(40.dp))
                    Button(onClick = {
                        hasError = false
                        hasStartedPlaying = false
                        isBuffering = true
                        retryCount = 0
                        try { exoPlayer.prepare() } catch (_: Exception) {}
                        exoPlayer.playWhenReady = true
                    }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE50914)), shape = RoundedCornerShape(50), modifier = Modifier.height(56.dp).fillMaxWidth(0.85f).shadow(12.dp, RoundedCornerShape(50), spotColor = Color(0xFFE50914), ambientColor = Color(0xFFE50914))) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White); Spacer(modifier = Modifier.width(10.dp)); Text("Retry", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    TextButton(onClick = { exoPlayer.pause(); onClose() }) { Text("Close Player", color = Color.Gray, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
                }
            }
        }

        if (showResumeDialog) {
            AlertDialog(
                onDismissRequest = { showResumeDialog = false; exoPlayer.play() },
                title = { Text("Resume Playback?", color = Color.White) },
                text = { Text("Do you want to resume from where you left off (${formatTime(startPosition)})?", color = Color.Gray) },
                confirmButton = { Button(onClick = { exoPlayer.seekTo(startPosition); exoPlayer.play(); showResumeDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE50914))) { Text("Resume") } },
                dismissButton = { TextButton(onClick = { exoPlayer.seekTo(0); exoPlayer.play(); showResumeDialog = false }) { Text("Start Over", color = Color.White) } },
                containerColor = Color(0xFF15171E)
            )
        }
    }

    if (showChannelSwitcher) {
        ModalBottomSheet(
            onDismissRequest = { showChannelSwitcher = false },
            containerColor = Color(0xFF15171E),
            contentColor = Color.White,
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.3f)) }
        ) {
            Column(modifier = Modifier.padding(16.dp).fillMaxHeight(0.8f)) {
                Text("Switch Channel", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 16.dp))
                LazyColumn {
                    items(tvChannels) { channel ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.05f)).clickable {
                                if (channel.streamUrl.contains("youtube.com") || channel.streamUrl.contains("youtu.be")) {
                                    hasError = true
                                    errorMessage = "YouTube links are not supported by the built-in player."
                                    isBuffering = false
                                    hasStartedPlaying = true
                                    showChannelSwitcher = false
                                    return@clickable
                                }

                                currentVideoUrl = channel.streamUrl
                                currentTitle = channel.name
                                showChannelSwitcher = false
                                hasStartedPlaying = false
                                isBuffering = true
                                hasError = false

                                val mediaItemBuilder = MediaItem.Builder().setUri(channel.streamUrl)

                                if (channel.streamUrl.contains(".m3u8", ignoreCase = true)) {
                                    mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                                    mediaItemBuilder.setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(5000).setMaxPlaybackSpeed(1.1f).setMinPlaybackSpeed(0.9f).build())
                                } else if (channel.streamUrl.contains(".mpd", ignoreCase = true)) {
                                    mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
                                } else if (channel.streamUrl.contains(".mp4", ignoreCase = true)) {
                                    mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_MP4)
                                }

                                try {
                                    exoPlayer.setMediaItem(mediaItemBuilder.build())
                                    exoPlayer.prepare()
                                    exoPlayer.playWhenReady = true
                                } catch (e: Exception) {
                                    hasError = true
                                    errorMessage = "Unsupported stream format."
                                    isBuffering = false
                                    hasStartedPlaying = true
                                }

                            }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Tv, null, tint = Color.Gray, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Text(channel.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

fun formatTime(millis: Long): String {
    val totalSeconds = millis / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) String.format("%02d:%02d:%02d", hours, minutes, seconds) else String.format("%02d:%02d", minutes, seconds)
}

suspend fun fetchFreshYocToken(yocId: String): String? = withContext(Dispatchers.IO) {
    try {
        val url = URL("https://muno-yoc-proxy.henryssali219.workers.dev/movies/$yocId/stream-token")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        conn.doOutput = true
        conn.outputStream.use { it.write("{}".toByteArray()) }

        if (conn.responseCode == 200) {
            val response = conn.inputStream.bufferedReader().readText()
            val json = JSONObject(response)
            if (json.optBoolean("success", false) && json.has("data")) {
                json.getJSONObject("data").optString("streamToken", null)
            } else {
                json.optString("streamToken", null)
            }
        } else {
            null
        }
    } catch (e: Exception) {
        null
    }
}

fun proxyYocUrl(url: String, token: String?, isSeries: Boolean = false): String {
    if (url.isEmpty()) return url
    if (!url.contains("api.yocinema.dpdns.org")) return url

    val parts = url.split("api.yocinema.dpdns.org/api/v1")
    val path = if (parts.size > 1) parts[1] else ""

    val sep = if (path.contains("?")) "&" else "?"
    var out = "https://muno-yoc-proxy.henryssali219.workers.dev$path"

    if (!token.isNullOrEmpty()) {
        out += "$sep" + "streamToken=" + URLEncoder.encode(token, "UTF-8")
    }
    if (isSeries) {
        val sep2 = if (out.contains("?")) "&" else "?"
        out += "${sep2}isSeries=true"
    }
    return out
}
