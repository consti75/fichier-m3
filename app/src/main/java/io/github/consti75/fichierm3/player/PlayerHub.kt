@file:androidx.annotation.OptIn(UnstableApi::class)

package io.github.consti75.fichierm3.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import io.github.consti75.fichierm3.ApiException
import io.github.consti75.fichierm3.R
import io.github.consti75.fichierm3.RemoteFile
import io.github.consti75.fichierm3.Session
import io.github.consti75.fichierm3.tr
import io.github.consti75.fichierm3.transfer.TransferKind
import io.github.consti75.fichierm3.transfer.TransferStatus
import io.github.consti75.fichierm3.transfer.TransferStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToLong

/** Ein Titel der Warteschlange mit dem, was im selben Ordner dazugehört. */
data class Track(
    val file: RemoteFile,
    /** Songtext-Datei gleichen Namens (.lrc). */
    val lyrics: RemoteFile? = null,
    /** Untertitel gleichen Namens (.srt, .vtt, .ass). */
    val subtitles: List<RemoteFile> = emptyList(),
    /** Bild im selben Ordner (cover.jpg, folder.jpg …). */
    val cover: RemoteFile? = null,
    val id: String = UUID.randomUUID().toString(),
)

enum class SleepMode { OFF, TIME, END_OF_TRACK }

data class PlayerState(
    val queue: List<Track> = emptyList(),
    val index: Int = -1,
    val video: Boolean = false,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val art: Bitmap? = null,
    /** Kräftige Farbe aus dem Titelbild für den Hintergrund. */
    val color: Color? = null,
    val duration: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val speed: Float = 1f,
    val skipSilence: Boolean = false,
    /** Weicher Übergang: am Ende aus- und am Anfang einblenden (Sekunden, 0 = aus). */
    val fadeSeconds: Int = 0,
    val sleep: SleepMode = SleepMode.OFF,
    val sleepAt: Long = 0,
    val loopStart: Long? = null,
    val loopEnd: Long? = null,
    val lyrics: Lyrics? = null,
    val lyricsLoading: Boolean = false,
    /** Suche im Internet ging schief (kein Netz, Dienst nicht erreichbar). */
    val lyricsFailed: Boolean = false,
    /** Songtext von Hand gewählt (oder ausgeblendet). */
    val lyricsOwn: Boolean = false,
    val error: String? = null,
) {
    val current: Track? get() = queue.getOrNull(index)
    val active: Boolean get() = current != null
}

/**
 * Der eine Player der App (Musik und Video), gemeinsam für Oberfläche und [PlaybackService].
 * Alles läuft im Haupt-Thread, wie es ExoPlayer verlangt.
 */
class PlayerHub private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences("player", Context.MODE_PRIVATE)
    private val positions = PlaybackPositions(context)

    private val _state = MutableStateFlow(
        PlayerState(
            skipSilence = prefs.getBoolean("skip_silence", false),
            fadeSeconds = prefs.getInt("fade", 0),
        ),
    )
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** Getrennt vom Rest, damit nur Fortschrittsbalken und Songtext mitlaufen. */
    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private var exo: ExoPlayer? = null
    private var ticker: Job? = null
    private var extras: Job? = null
    private var tick = 0

    /** Songtexte im Internet suchen? Ab Werk an (Wunsch des Besitzers: „kommt direkt“). */
    private val _onlineLyrics = MutableStateFlow(prefs.getBoolean("online_lyrics", true))
    val onlineLyrics: StateFlow<Boolean> = _onlineLyrics.asStateFlow()

    fun setOnlineLyrics(on: Boolean) {
        prefs.edit().putBoolean("online_lyrics", on).apply()
        _onlineLyrics.value = on
        if (on && _state.value.lyrics?.wordSync != true) loadExtras()
    }

    /** Quellen in der Reihenfolge, in der sie gefragt werden. */
    private val _sources = MutableStateFlow(readSources(prefs.getString("lyric_sources", null)))
    val lyricSources: StateFlow<List<SourceChoice>> = _sources.asStateFlow()

    /** null = wieder wie ab Werk. */
    fun setLyricSources(list: List<SourceChoice>?) {
        prefs.edit().apply { if (list == null) remove("lyric_sources") else putString("lyric_sources", writeSources(list)) }.apply()
        _sources.value = list ?: readSources(null)
    }

    private fun sources() = _sources.value.filter { it.on }.map { it.source }

    /** Noch einmal suchen, ohne Gemerktes zu nehmen. */
    fun retryLyrics() = loadExtras(fresh = true)

    /** Alle Treffer zu Titel und Interpret, wie von Hand eingegeben. */
    fun searchLyrics(title: String, artist: String): Flow<LyricHit> {
        // Steht der eingegebene Name auch in der Datei, helfen dessen andere Schreibweisen mit
        val inFile = _state.value.let { songOf(it.title, it.artist).second }
        val name = if (inFile.isNotBlank() && SongMatch.sameArtist(artist, inFile)) inFile else artist
        return online.search(title, name, _state.value.duration, sources())
    }

    /** Diesen Songtext für die laufende Datei nehmen und merken; null = keinen anzeigen. */
    fun chooseLyrics(found: Found?) {
        val track = _state.value.current ?: return
        extras?.cancel()
        own.set(track.file.url, found)
        _state.update { it.copy(lyrics = found?.lyrics, lyricsLoading = false, lyricsFailed = false, lyricsOwn = true) }
    }

    /** Eigene Wahl vergessen, wieder von selbst suchen. */
    fun autoLyrics() {
        own.remove(_state.value.current?.file?.url ?: return)
        loadExtras(fresh = true)
    }

    private val own = OwnLyrics(context)
    private val online = OnlineLyrics(context)

    /** Genaue Stelle jetzt (für mitlaufende Songtexte), nicht nur alle 200 ms wie [position]. */
    fun positionNow(): Long = exo?.currentPosition ?: _position.value

    private val lyricClock = SmoothClock()
    private var jumps = 0

    /** Stelle für mitlaufende Songtexte im Bild mit der Zeit [frame]: läuft gleichmäßig, auch wenn der Player in Sätzen meldet. */
    fun lyricPosition(frame: Long): Long =
        lyricClock.tick(frame, positionNow(), exo?.isPlaying == true, _state.value.speed, jumps).roundToLong()

    private val _lyricMotion by lazy { MutableStateFlow(LyricMotion.entries.find { it.name == lyricPrefs.getString("motion", null) } ?: LyricMotion.FLOW) }
    val lyricMotion: StateFlow<LyricMotion> get() = _lyricMotion
    fun setLyricMotion(m: LyricMotion) { _lyricMotion.value = m; lyricPrefs.edit().putString("motion", m.name).apply() }

    // Anzeige der Songtexte: Schriftgröße (0…2), Lautschrift, Übersetzung, Zeitversatz je Titel
    private val lyricPrefs = context.getSharedPreferences("lyrics", Context.MODE_PRIVATE)
    var lyricSize: Int
        get() = lyricPrefs.getInt("size", 1)
        set(value) = lyricPrefs.edit().putInt("size", value).apply()
    var lyricRoman: Boolean
        get() = lyricPrefs.getBoolean("roman", true)
        set(value) = lyricPrefs.edit().putBoolean("roman", value).apply()
    var lyricTranslation: Boolean
        get() = lyricPrefs.getBoolean("translation", true)
        set(value) = lyricPrefs.edit().putBoolean("translation", value).apply()

    /** Um so viele Millisekunden erscheint der Text früher (positiv) oder später. */
    fun lyricShift(track: Track): Long = lyricPrefs.getLong("shift:" + track.file.url, 0)
    fun setLyricShift(track: Track, ms: Long) = lyricPrefs.edit().apply { if (ms == 0L) remove("shift:" + track.file.url) else putLong("shift:" + track.file.url, ms) }.apply()

    fun player(): ExoPlayer = exo ?: create().also { exo = it }

    private fun create(): ExoPlayer {
        // Erst die Decoder des Geräts, FFmpeg nur für Formate, die es nicht kann (AC3, DTS …).
        val renderers = NextRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setEnableDecoderFallback(true)
        val sources = DefaultMediaSourceFactory(FichierDataSource.factory(context))
            .setLoadErrorHandlingPolicy(StreamErrorPolicy())
        return ExoPlayer.Builder(context, renderers, sources)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(SEEK_MS)
            .setSeekForwardIncrementMs(SEEK_MS)
            .build()
            .apply {
                skipSilenceEnabled = _state.value.skipSilence
                addListener(listener)
            }
    }

    // ---------- Starten ----------

    fun play(tracks: List<Track>, start: Int, video: Boolean, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        savePosition()
        val first = if (shuffle) tracks.indices.random() else start.coerceIn(tracks.indices)
        _state.update {
            it.copy(
                queue = tracks, index = first, video = video, error = null, lyrics = null, lyricsFailed = false, lyricsOwn = false, art = null, color = null,
                title = displayTitle(tracks[first].file.name), artist = "", album = "", duration = 0,
                loopStart = null, loopEnd = null,
            )
        }
        val p = player()
        p.setMediaItems(tracks.map(::mediaItem), first, positions.resumeAt(tracks[first].file.url))
        p.shuffleModeEnabled = shuffle
        p.repeatMode = if (video) Player.REPEAT_MODE_OFF else _state.value.repeat
        if (video || _state.value.video) p.playbackParameters = PlaybackParameters(1f)
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().clearOverrides().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        p.volume = 1f
        p.prepare()
        p.play()
        context.startService(Intent(context, PlaybackService::class.java))
        loadExtras()
    }

    /** Ans Ende der Warteschlange hängen; läuft nichts, sofort abspielen. */
    fun enqueue(tracks: List<Track>) {
        if (!_state.value.active || _state.value.video) return play(tracks, 0, video = false)
        player().addMediaItems(tracks.map(::mediaItem))
        _state.update { it.copy(queue = it.queue + tracks) }
    }

    private fun mediaItem(t: Track): MediaItem {
        val name = displayTitle(t.file.name)
        val split = name.split(" - ", limit = 2)
        return MediaItem.Builder()
            .setMediaId(t.id)
            .setUri(localCopy(t.file) ?: FichierDataSource.uri(t.file.name, t.file.url))
            .setMediaMetadata(
                // Nur Vorgaben, bis die Angaben aus der Datei gelesen sind
                MediaMetadata.Builder().setDisplayTitle(name).setTitle(if (split.size == 2) split[1] else name)
                    .apply { if (split.size == 2) setArtist(split[0]) }.build(),
            )
            .setSubtitleConfigurations(
                t.subtitles.map { s ->
                    val rest = s.name.removePrefix(t.file.name.substringBeforeLast('.')).trim('.').substringBeforeLast('.', "")
                    MediaItem.SubtitleConfiguration.Builder(FichierDataSource.uri(s.name, s.url))
                        .setMimeType(subtitleType(s.extension))
                        .setLanguage(rest.takeIf { it.length in 2..3 })
                        .setLabel(rest.ifEmpty { s.name })
                        .build()
                },
            )
            .build()
    }

    /** Schon heruntergeladen? Dann vom Gerät abspielen (kein Datenverbrauch). */
    private fun localCopy(file: RemoteFile): Uri? {
        val done = TransferStore.get(context).items.value.lastOrNull {
            it.kind == TransferKind.DOWNLOAD && it.status == TransferStatus.DONE && it.fileUrl == file.url
        }?.localUri?.let(Uri::parse) ?: return null
        val there = runCatching { context.contentResolver.openFileDescriptor(done, "r")?.use { it.statSize } == file.size }.getOrDefault(false)
        return done.takeIf { there }
    }

    // ---------- Bedienen ----------

    fun toggle() {
        val p = player()
        when {
            p.playerError != null || p.playbackState == Player.STATE_IDLE -> { p.prepare(); p.play() }
            p.playbackState == Player.STATE_ENDED -> { p.seekToDefaultPosition(); p.play() }
            p.isPlaying || p.playWhenReady -> p.pause()
            else -> p.play()
        }
    }

    fun pause() = exo?.pause() ?: Unit
    fun next() = player().seekToNext()
    fun previous() = player().seekToPrevious()
    fun seek(ms: Long) { jumps++; player().seekTo(ms.coerceAtLeast(0)); _position.value = ms }
    fun skip(ms: Long) = seek((player().currentPosition + ms).coerceIn(0, player().duration.coerceAtLeast(0)))

    fun jumpTo(index: Int) {
        savePosition()
        player().seekTo(index, positions.resumeAt(_state.value.queue[index].file.url))
        player().play()
    }

    fun removeAt(index: Int) {
        if (_state.value.queue.size <= 1) return stop()
        _state.update { it.copy(queue = it.queue.filterIndexed { i, _ -> i != index }) }
        player().removeMediaItem(index)
        _state.update { it.copy(index = player().currentMediaItemIndex) }
    }

    fun move(from: Int, to: Int) {
        val q = _state.value.queue
        if (from !in q.indices || to !in q.indices) return
        _state.update { s -> s.copy(queue = q.toMutableList().apply { add(to, removeAt(from)) }) }
        player().moveMediaItem(from, to)
        _state.update { it.copy(index = player().currentMediaItemIndex) }
    }

    fun setShuffle(on: Boolean) { player().shuffleModeEnabled = on }

    fun cycleRepeat() {
        player().repeatMode = when (player().repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setSpeed(speed: Float) { player().playbackParameters = PlaybackParameters(speed) }

    fun setSkipSilence(on: Boolean) {
        prefs.edit().putBoolean("skip_silence", on).apply()
        player().skipSilenceEnabled = on
        _state.update { it.copy(skipSilence = on) }
    }

    fun setFade(seconds: Int) {
        prefs.edit().putInt("fade", seconds).apply()
        _state.update { it.copy(fadeSeconds = seconds) }
        player().volume = 1f
    }

    /** Einschlaf-Timer: [minutes] = 0 aus, -1 = nach diesem Titel. */
    fun setSleep(minutes: Int) {
        _state.update {
            when (minutes) {
                0 -> it.copy(sleep = SleepMode.OFF, sleepAt = 0)
                -1 -> it.copy(sleep = SleepMode.END_OF_TRACK, sleepAt = 0)
                else -> it.copy(sleep = SleepMode.TIME, sleepAt = System.currentTimeMillis() + minutes * 60_000L)
            }
        }
        exo?.pauseAtEndOfMediaItems = minutes == -1
        exo?.volume = 1f
    }

    /** A-B-Wiederholung: erst Anfang, dann Ende setzen, beim dritten Tippen aus. */
    fun markLoop() {
        val at = player().currentPosition
        _state.update {
            when {
                it.loopStart == null -> it.copy(loopStart = at)
                it.loopEnd == null && at > it.loopStart + 500 -> it.copy(loopEnd = at)
                else -> it.copy(loopStart = null, loopEnd = null)
            }
        }
    }

    fun selectTrack(override: TrackSelectionOverride?, type: @C.TrackType Int) {
        val p = player()
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(type)
            .setTrackTypeDisabled(type, override == null && type == C.TRACK_TYPE_TEXT)
            .apply { if (override != null) addOverride(override) }
            .build()
    }

    /** Video ohne Bild weiterhören: erscheint dann als Musik im Mini-Player. */
    fun continueAsAudio() {
        _state.update { it.copy(video = false) }
        loadExtras()
    }

    fun setVideo(on: Boolean) = _state.update { it.copy(video = on) }

    /** Beenden und Player freigeben. */
    fun stop() {
        savePosition()
        ticker?.cancel()
        ticker = null
        extras?.cancel()
        exo?.let { it.removeListener(listener); it.stop() }
        PlaybackService.release()
        exo?.release()
        exo = null
        _state.update { PlayerState(skipSilence = it.skipSilence, fadeSeconds = it.fadeSeconds) }
        _position.value = 0
    }

    /** Beim Abmelden: Wiedergabe beenden und gemerkte Stellen löschen. */
    fun forget() {
        stop()
        positions.clear()
        online.clear()
        own.clear()
        lyricPrefs.edit().clear().apply()
    }

    // ---------- Beobachten ----------

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            _state.update {
                it.copy(
                    index = player.currentMediaItemIndex,
                    playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED && player.playerError == null,
                    buffering = player.playbackState == Player.STATE_BUFFERING,
                    duration = player.duration.coerceAtLeast(0),
                    shuffle = player.shuffleModeEnabled,
                    repeat = player.repeatMode,
                    speed = player.playbackParameters.speed,
                )
            }
            _position.value = player.currentPosition
            if (player.isPlaying) startTicker()
        }

        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return
            _state.update { it.copy(index = player().currentMediaItemIndex, loopStart = null, loopEnd = null, lyrics = null, lyricsFailed = false, lyricsOwn = false, art = null, color = null, error = null) }
            loadExtras()
        }

        override fun onMediaMetadataChanged(m: MediaMetadata) {
            val file = _state.value.current?.file ?: return
            _state.update {
                it.copy(
                    title = m.title?.toString()?.takeIf(String::isNotBlank) ?: displayTitle(file.name),
                    artist = (m.artist ?: m.albumArtist)?.toString().orEmpty(),
                    album = m.albumTitle?.toString().orEmpty(),
                )
            }
            m.artworkData?.let { data -> scope.launch { showArt(file.url) { BitmapFactory.decodeByteArray(data, 0, data.size) } } }
        }

        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            if (reason != Player.DISCONTINUITY_REASON_SILENCE_SKIP) jumps++
            val left = _state.value.queue.getOrNull(old.mediaItemIndex)
            if (old.mediaItemIndex != new.mediaItemIndex && left != null) positions.save(left.file.url, old.positionMs, 0)
        }

        override fun onPlayWhenReadyChanged(ready: Boolean, reason: Int) {
            if (!ready) savePosition()
            // „Nach diesem Titel“: einmalig
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) setSleep(0)
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(error = describe(error)) }
        }
    }

    private fun describe(error: PlaybackException): String {
        var c: Throwable? = error
        while (c != null) {
            if (c is ApiException) return c.message ?: tr(R.string.err_server)
            c = c.cause
        }
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> tr(R.string.err_offline)
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> tr(R.string.err_timeout)
            else -> tr(R.string.player_error, error.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' '))
        }
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (true) {
                val p = exo ?: break
                if (!p.isPlaying) break
                val s = _state.value
                val at = p.currentPosition
                _position.value = at
                if (s.loopEnd != null && s.loopStart != null && at >= s.loopEnd) p.seekTo(s.loopStart)
                p.volume = volumeFor(s, at, p.duration)
                if (s.sleep == SleepMode.TIME && System.currentTimeMillis() >= s.sleepAt) {
                    p.pause()
                    setSleep(0)
                }
                if (++tick % 50 == 0) savePosition()
                delay(200)
            }
        }
    }

    private fun volumeFor(s: PlayerState, at: Long, duration: Long): Float {
        var v = 1f
        if (s.fadeSeconds > 0 && !s.video && duration > 30_000 && s.loopEnd == null) {
            val f = s.fadeSeconds * 1000f
            v = minOf(v, 0.05f + at / f, (duration - at) / f)
        }
        // Einschlafen: in den letzten 15 Sekunden leiser werden
        if (s.sleep == SleepMode.TIME) v = minOf(v, (s.sleepAt - System.currentTimeMillis()) / 15_000f)
        return v.coerceIn(0f, 1f)
    }

    private fun savePosition() {
        val p = exo ?: return
        val t = _state.value.current ?: return
        if (p.playbackState == Player.STATE_IDLE || p.duration <= 0) return
        positions.save(t.file.url, p.currentPosition, p.duration)
    }

    // ---------- Titelbild und Songtext ----------

    /** Songtext neu suchen (z. B. nachdem die Online-Suche erlaubt wurde). */
    private fun loadExtras(fresh: Boolean = false) {
        extras?.cancel()
        val track = _state.value.current ?: return
        if (_state.value.video) return
        extras = scope.launch {
            _state.update { it.copy(lyricsLoading = true, lyricsFailed = false, lyricsOwn = false) }
            try {
                val images = ImageCache.get(context)
                val chosen = withContext(Dispatchers.IO) { if (own.has(track.file.url)) Result.success(own.get(track.file.url)) else null }
                if (chosen != null) _state.update { if (it.current?.id == track.id) it.copy(lyrics = chosen.getOrNull(), lyricsOwn = true, lyricsLoading = false) else it }
                val sidecar = track.lyrics?.let { l ->
                    runCatching { withContext(Dispatchers.IO) { parseLyrics(images.file(l).readText()) } }.getOrNull()
                }
                // Angaben aus der Datei kommen kurz nach dem Start
                var waited = 0
                while (waited < 8000 && exo?.playbackState == Player.STATE_BUFFERING) { delay(250); waited += 250 }
                delay(300)
                if (_state.value.art == null && track.cover != null) {
                    showArt(track.file.url) { images.bitmap(track.cover, 1024) }
                    showInNotification(track)
                }
                fun show(l: Lyrics?) = _state.update { if (it.current?.id == track.id) it.copy(lyrics = l) else it }
                if (chosen != null) return@launch
                val local = listOfNotNull(sidecar, fromFile()).maxByOrNull { it.rank }
                show(local)
                if (!onlineLyrics.value || Session.get(context).demo.value || local?.wordSync == true) return@launch
                // Ohne Länge passen die Zeiten nicht sicher zum Lied
                while (waited < 20_000 && _state.value.duration <= 0) { delay(250); waited += 250 }
                val s = _state.value
                if (s.title.isBlank()) return@launch
                try {
                    // Ersetzt nur, was ungenauer mitläuft
                    online.find(SongQuery(s.title, s.artist, s.album, s.duration), sources(), local?.rank ?: -1, fresh) { show(it) }
                } catch (_: java.io.IOException) {
                    _state.update { if (it.current?.id == track.id) it.copy(lyricsFailed = true) else it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Ohne Songtext und Bild geht es auch.
            } finally {
                _state.update { if (it.current?.id == track.id) it.copy(lyricsLoading = false) else it }
            }
        }
    }

    private fun fromFile(): Lyrics? {
        val tracks = exo?.currentTracks ?: return null
        for (g in tracks.groups) for (i in 0 until g.length) {
            g.getTrackFormat(i).metadata?.let(::embeddedLyrics)?.let { return parseLyrics(it) }
        }
        return null
    }

    /** Titelbild aus dem Ordner auch in Benachrichtigung und Sperrbildschirm zeigen. */
    private suspend fun showInNotification(track: Track) {
        val art = _state.value.art ?: return
        val jpeg = withContext(Dispatchers.Default) {
            val side = 512f / maxOf(art.width, art.height)
            val small = if (side < 1f) Bitmap.createScaledBitmap(art, (art.width * side).toInt().coerceAtLeast(1), (art.height * side).toInt().coerceAtLeast(1), true) else art
            java.io.ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
        }
        val p = exo ?: return
        val item = p.currentMediaItem ?: return
        if (item.mediaId != track.id) return
        p.replaceMediaItem(
            p.currentMediaItemIndex,
            item.buildUpon().setMediaMetadata(
                item.mediaMetadata.buildUpon().setArtworkData(jpeg, MediaMetadata.PICTURE_TYPE_FRONT_COVER).build(),
            ).build(),
        )
    }

    private suspend fun showArt(url: String, load: suspend () -> Bitmap?) {
        val pair = runCatching {
            withContext(Dispatchers.Default) {
                load()?.let { b ->
                    val max = 1024f / maxOf(b.width, b.height)
                    val small = if (max < 1f) Bitmap.createScaledBitmap(b, (b.width * max).toInt().coerceAtLeast(1), (b.height * max).toInt().coerceAtLeast(1), true) else b
                    small to dominantColor(small)
                }
            }
        }.getOrNull() ?: return
        _state.update { if (it.current?.file?.url == url) it.copy(art = pair.first, color = pair.second) else it }
    }

    /** Beispiel für Screenshots im Demo-Modus. */
    internal fun showDemo(state: PlayerState, at: Long) { jumps++; _state.value = state; _position.value = at }

    companion object {
        const val SEEK_MS = 10_000L

        @SuppressLint("StaticFieldLeak") // Application-Kontext
        @Volatile private var instance: PlayerHub? = null
        fun get(context: Context): PlayerHub =
            instance ?: synchronized(this) {
                instance ?: PlayerHub(context.applicationContext).also { instance = it }
            }

        fun displayTitle(name: String): String =
            name.substringBeforeLast('.').replace('_', ' ').trim().replace(Regex("""^\d{1,3}\s*[.)-]\s+"""), "").ifEmpty { name }

        private fun subtitleType(ext: String) = when (ext) {
            "vtt" -> MimeTypes.TEXT_VTT
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "ttml", "xml" -> MimeTypes.APPLICATION_TTML
            else -> MimeTypes.APPLICATION_SUBRIP
        }
    }
}

/** Häufigste kräftige Farbe eines Bildes. */
internal fun dominantColor(bitmap: Bitmap): Color {
    val small = Bitmap.createScaledBitmap(bitmap, 24, 24, true).copy(Bitmap.Config.ARGB_8888, false)
    val weight = FloatArray(24)
    val sum = Array(24) { FloatArray(3) }
    val hsv = FloatArray(3)
    for (y in 0 until small.height) for (x in 0 until small.width) {
        android.graphics.Color.colorToHSV(small.getPixel(x, y), hsv)
        val w = hsv[1] * hsv[2] + 0.02f
        val bin = (hsv[0] / 15f).toInt().coerceIn(0, 23)
        weight[bin] += w
        for (i in 0..2) sum[bin][i] += hsv[i] * w
    }
    val best = weight.indices.maxBy { weight[it] }
    val w = weight[best]
    return Color(
        android.graphics.Color.HSVToColor(
            floatArrayOf(sum[best][0] / w, (sum[best][1] / w).coerceAtMost(0.75f), (sum[best][2] / w).coerceIn(0.35f, 0.7f)),
        ),
    )
}

/** Gehörte und gesehene Stellen langer Titel (höchstens [LIMIT]), damit es dort weitergeht. */
internal class PlaybackPositions(context: Context) {
    private val prefs = context.getSharedPreferences("positions", Context.MODE_PRIVATE)

    fun clear() = prefs.edit().clear().apply()

    fun resumeAt(url: String): Long = prefs.getString(url, null)?.substringBefore('|')?.toLongOrNull() ?: 0

    /** [duration] = 0: verlassen ohne bekannte Länge, vorhandenen Eintrag behalten. */
    fun save(url: String, position: Long, duration: Long) {
        if (duration <= 0) return
        val worth = duration >= MIN_LENGTH && position > 30_000 && position < duration * 95 / 100
        val edit = prefs.edit()
        if (worth) edit.putString(url, "$position|${System.currentTimeMillis()}") else edit.remove(url)
        val all = prefs.all
        if (all.size > LIMIT) {
            all.entries.sortedBy { (it.value as? String)?.substringAfter('|')?.toLongOrNull() ?: 0 }.take(all.size - LIMIT)
                .forEach { edit.remove(it.key) }
        }
        edit.apply()
    }

    private companion object {
        const val LIMIT = 300
        const val MIN_LENGTH = 10 * 60_000L
    }
}

private val COVER_NAMES = listOf("cover", "folder", "front", "album", "albumart")
private val LYRIC_FILES = setOf("lrc", "elrc", "ttml")
private val SUBTITLES = setOf("srt", "vtt", "ass", "ssa")

/** Zu jedem Titel Songtext, Untertitel und Titelbild aus denselben Ordner-Dateien [siblings] suchen. */
fun tracksOf(files: List<RemoteFile>, siblings: List<RemoteFile>): List<Track> {
    val lyrics = siblings.filter { it.extension in LYRIC_FILES }.sortedBy { it.extension == "ttml" }.associateBy { it.name.substringBeforeLast('.').lowercase() }
    val subs = siblings.filter { it.extension in SUBTITLES }
    val images = siblings.filter { it.isImage && it.size < 15_000_000 }
    val cover = COVER_NAMES.firstNotNullOfOrNull { n -> images.firstOrNull { it.name.substringBeforeLast('.').lowercase() == n } }
        ?: images.singleOrNull()
    val here = siblings.mapTo(HashSet()) { it.url }
    return files.map { f ->
        val base = f.name.substringBeforeLast('.').lowercase()
        if (f.url !in here) Track(f)
        else Track(
            f,
            lyrics = lyrics[base],
            subtitles = if (f.isVideo) subs.filter { s -> s.name.lowercase().let { it.startsWith("$base.") } } else emptyList(),
            cover = cover,
        )
    }
}
