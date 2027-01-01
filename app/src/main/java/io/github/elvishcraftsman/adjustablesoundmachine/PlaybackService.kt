package io.github.elvishcraftsman.adjustablesoundmachine

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Keeps the sound going while the app is in the background, and runs the cycle's timer. */
class PlaybackService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mixer = Mixer(scope)
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var session: MediaSession
    private lateinit var audioManager: AudioManager
    private lateinit var focusRequest: AudioFocusRequest

    private var following: Job? = null
    private var publishing: Job? = null
    private var ending: Job? = null
    private var hasFocus = false
    private var duck = 1f
    private var lastStartId = 0

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener(::onFocusChange)
            // Without this, Android itself turns the sound down for every notification.
            .setWillPauseWhenDucked(true)
            .build()

        session = MediaSession(this, "Adjustable Sound Machine")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() = play()
            override fun onPause() = pause(PauseReason.MEDIA_BUTTON)
            override fun onStop() = pause(PauseReason.MEDIA_BUTTON)
            override fun onSkipToNext() = skip(1)
            override fun onSkipToPrevious() = skip(-1)
            override fun onCustomAction(action: String, extras: Bundle?) {
                if (action == ACTION_FAVORITE) store.toggleFavorite(store.state.value.selectedId)
            }
        })
        session.setSessionActivity(openApp(this))
        session.isActive = true

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW
            )
        )
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "soundmachine:playback")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        // Android requires this promptly after every start, even one that is about to end.
        if (!enterForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (publishing == null) publishing = scope.launch { publishChanges() }
        when (intent?.action) {
            ACTION_PLAY -> play()
            ACTION_PAUSE -> pause()
            ACTION_TOGGLE -> if (store.state.value.playing) pause() else play()
            ACTION_NEXT -> skip(1)
            ACTION_PREVIOUS -> skip(-1)
            ACTION_FAVORITE -> store.toggleFavorite(store.state.value.selectedId)
            ACTION_CLOSE -> close()
            // Android restarted the service after reclaiming memory.
            else -> if (store.wasPlaying) play() else close()
        }
        return if (store.state.value.playing) START_STICKY else START_NOT_STICKY
    }

    private fun skip(step: Int) {
        store.skip(step)
        if (!store.state.value.playing) play()
    }

    @SuppressLint("WakelockTimeout") // Playing all night is the point.
    private fun play() {
        ending?.cancel()
        ending = null
        store.setPlaying(true)
        if (!wakeLock.isHeld) wakeLock.acquire()
        if (following == null) following = scope.launch { followState() }
    }

    private fun CoroutineScope.launchFollowers() {
        launch {
            store.state.map { it.playOverOthers }.distinctUntilChanged().collect { setFocus(!it) }
        }
        launch {
            store.state.map { it.volume }.distinctUntilChanged().collect { applyVolume() }
        }
        launch {
            store.state.map { it.cycleStep }.distinctUntilChanged().collectLatest { step ->
                if (step == null || step.pausedAt != null) return@collectLatest
                delay(step.endsAt - SystemClock.elapsedRealtime())
                store.advanceCycle()
            }
        }
    }

    private suspend fun followState(): Unit = coroutineScope {
        launchFollowers()
        var playing: Sound? = null
        var editing: String? = null
        store.state.collect { state ->
            val sound = state.current
            val old = playing
            val draftId = state.draft?.id
            if (draftId != null && editing == null) mixer.finishTurningOn()
            when {
                old == null || mixer.isEmpty -> mixer.turnOn(sound, fadeSeconds(state))
                old.sameAudio(sound) -> Unit
                draftId != null && draftId == editing -> mixer.adjust(sound)
                else -> mixer.blendTo(sound, state.blendSeconds)
            }
            playing = sound
            editing = draftId
        }
    }

    /** Fades out but keeps the media controls up for a while, so playing again is one tap. */
    private fun pause(reason: PauseReason? = null) {
        if (!store.state.value.playing) return
        store.setPlaying(false, reason)
        val fade = fadeSeconds(store.state.value)
        // Get out of the way quickly when another app starts playing.
        end(KEEP_CONTROLS_MS, if (reason == PauseReason.OTHER_APP) minOf(fade, 1f) else fade)
    }

    /** The editor is for listening closely, so there the sound turns on and off at once. */
    private fun fadeSeconds(state: AppState): Float =
        if (state.draft != null) AppState.EDITOR_BLEND else state.fadeSeconds.toFloat()

    /** The user swiped the controls away. */
    private fun close() {
        if (store.state.value.playing) store.setPlaying(false)
        end(0, fadeSeconds(store.state.value))
    }

    private fun end(keepControlsMs: Long, fadeSeconds: Float) {
        following?.cancel()
        following = null
        ending?.cancel()
        ending = scope.launch {
            mixer.turnOff(fadeSeconds)
            setFocus(false)
            if (wakeLock.isHeld) wakeLock.release()
            delay(keepControlsMs)
            // Does nothing if a newer start command is on its way.
            stopSelfResult(lastStartId)
        }
    }

    override fun onDestroy() {
        if (store.state.value.playing) store.setPlaying(false)
        scope.cancel()
        mixer.releaseAll()
        setFocus(false)
        session.release()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // Sharing the speaker with other apps

    private fun setFocus(wanted: Boolean) {
        if (wanted == hasFocus) return
        hasFocus = wanted
        if (wanted) audioManager.requestAudioFocus(focusRequest)
        else audioManager.abandonAudioFocusRequest(focusRequest)
        duck = 1f
        applyVolume()
    }

    private fun onFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasFocus = false
                pause(PauseReason.OTHER_APP)
            }
            // An alarm or a phone call.
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> duck = 0f
            // A notification or spoken directions. Dipping at night is more jarring than overlap.
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> Unit
            AudioManager.AUDIOFOCUS_GAIN -> duck = 1f
        }
        applyVolume()
    }

    private fun applyVolume() {
        val volume = store.state.value.volume
        // Squaring gives finer control at the quiet end.
        mixer.setMaster(volume * volume * duck)
    }

    // Media controls in the notification shade and on the lock screen

    private suspend fun publishChanges() {
        store.state
            // The curve itself is left out: redrawing during every drag would be wasteful.
            .map {
                listOf(
                    it.current.name, it.selectedId, it.playing, it.cycling, it.changeCount,
                    it.draft == null, it.selectedId in it.favorites,
                )
            }
            .distinctUntilChanged()
            .collect {
                publishSession()
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification())
            }
    }

    private fun publishSession() {
        val state = store.state.value
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, state.current.name)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, statusText(state))
                // Android tints the whole card to match this picture.
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, soundArt(state.current))
                // An endless sound has no length, so there is no seek bar.
                .putLong(MediaMetadata.METADATA_KEY_DURATION, -1)
                .build()
        )
        val playback = PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
                    PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS
            )
            .setState(
                if (state.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                if (state.playing) 1f else 0f,
            )
        // Android 13 and newer build the card's buttons from these actions.
        if (state.draft == null) {
            val (icon, label) = favoriteButton(state)
            playback.addCustomAction(
                PlaybackState.CustomAction.Builder(ACTION_FAVORITE, getString(label), icon).build()
            )
        }
        session.setPlaybackState(playback.build())
    }

    private fun favoriteButton(state: AppState): Pair<Int, Int> =
        if (state.selectedId in state.favorites) R.drawable.ic_star to R.string.favorite_remove
        else R.drawable.ic_star_outline to R.string.favorite_add

    private fun statusText(state: AppState) = getString(
        when {
            !state.playing -> R.string.status_paused
            state.cycling -> R.string.status_cycling
            else -> R.string.status_playing
        }
    )

    private fun enterForeground(): Boolean = try {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION, notification())
        }
        true
    } catch (e: IllegalStateException) {
        // Android 12+ can refuse when it restarts the service in the background.
        Log.w("SoundMachine", "Not allowed to play from the background", e)
        false
    }

    /** Android 12 and older build the card's buttons from these notification actions. */
    private fun notification(): Notification {
        val state = store.state.value
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_wave)
            .setLargeIcon(soundArt(state.current))
            .setContentTitle(state.current.name)
            .setContentText(statusText(state))
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setOngoing(state.playing)
            .setContentIntent(openApp(this))
            .setDeleteIntent(pending(this, ACTION_CLOSE))
            .addAction(action(R.drawable.ic_previous, R.string.previous, ACTION_PREVIOUS))
            .addAction(
                if (state.playing) action(R.drawable.ic_pause, R.string.pause, ACTION_PAUSE)
                else action(R.drawable.ic_play, R.string.play, ACTION_PLAY)
            )
            .addAction(action(R.drawable.ic_next, R.string.next, ACTION_NEXT))
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        if (state.draft == null) {
            val (icon, label) = favoriteButton(state)
            builder.addAction(action(icon, label, ACTION_FAVORITE))
        }
        return builder.build()
    }

    private fun action(icon: Int, label: Int, action: String) = Notification.Action.Builder(
        Icon.createWithResource(this, icon), getString(label), pending(this, action)
    ).build()

    companion object {
        const val ACTION_PLAY = "play"
        const val ACTION_PAUSE = "pause"
        const val ACTION_TOGGLE = "toggle"
        const val ACTION_NEXT = "next"
        const val ACTION_PREVIOUS = "previous"
        private const val ACTION_FAVORITE = "favorite"
        private const val ACTION_CLOSE = "close"
        private const val CHANNEL = "playback"
        private const val NOTIFICATION = 1
        private const val KEEP_CONTROLS_MS = 10 * 60_000L

        private fun intent(context: Context, action: String) =
            Intent(context, PlaybackService::class.java).setAction(action)

        /** Returns false if Android won't let the app start playing right now. */
        fun send(context: Context, action: String): Boolean = try {
            context.startForegroundService(intent(context, action))
            true
        } catch (e: IllegalStateException) {
            Log.w("SoundMachine", "Couldn't start playback", e)
            false
        }

        fun pending(context: Context, action: String): PendingIntent =
            PendingIntent.getForegroundService(
                context, 0, intent(context, action), PendingIntent.FLAG_IMMUTABLE
            )

        fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
    }
}
