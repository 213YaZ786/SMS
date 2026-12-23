package com.yaz.sms.ui.component

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory

/**
 * A player for films and sounds from outside. Media3 reads the file itself
 * in Kotlin and Java, where a crafted file can only throw, and hands the
 * picture and the sound to Android's own decoders, which run in a
 * sandboxed system process updated every month. On top of that it only
 * knows the formats a message or a post comes in: the other readers Media3
 * carries (streams, old containers) are left out, so a file pretending to
 * be one of them is never parsed. No decoder of our own, ever.
 *
 * Shared across the apps of this base: edit Modules/shared, then run sync.sh.
 */
object SafePlayer {

    /**
     * [dataSourceFactory] is where the bytes come from: an app that plays from a disk cache
     * (a CacheDataSource.Factory over a SimpleCache) passes it here and plays offline too.
     * Left null, Media3's own network source is used. The allow list of [extractors] holds either way.
     *
     * Taken from androidx/media (Apache-2.0), a cache data source factory handed to
     * DefaultMediaSourceFactory: https://github.com/androidx/media/blob/release/demos/main/src/main/java/androidx/media3/demo/main/DemoUtil.java
     * and https://developer.android.com/media/media3/exoplayer/downloading-media
     */
    @OptIn(UnstableApi::class)
    fun build(context: Context, dataSourceFactory: DataSource.Factory? = null): ExoPlayer =
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(
                if (dataSourceFactory != null) DefaultMediaSourceFactory(dataSourceFactory, extractors())
                else DefaultMediaSourceFactory(context, extractors())
            )
            // The focus is asked only while the sound is on (sound below): a muted film must not pause the user's music.
            // https://github.com/androidx/media/blob/release/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/ExoPlayer.java#setAudioAttributes
            .setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus= */ false)
            // Headphones leaving pause the film (AudioManager.ACTION_AUDIO_BECOMING_NOISY, as mpv-android's receiver does).
            // https://github.com/androidx/media/blob/release/libraries/exoplayer/src/main/java/androidx/media3/exoplayer/ExoPlayer.java#setHandleAudioBecomingNoisy
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also(::track)

    /**
     * The sound on or off: volume 1 or 0, and the audio focus asked only while it is on, as the demo's
     * player.setAudioAttributes(AudioAttributes.DEFAULT, handleAudioFocus = true) does.
     * https://github.com/androidx/media/blob/release/demos/main/src/main/java/androidx/media3/demo/main/PlayerActivity.java#L283
     * not ported: handleAudioBecomingNoisy (in SafePlayer.kt.tpl#build)
     * not ported: audioattributes (in SafePlayer.kt.tpl#build)
     * not ported: the receiver and the focus listener of mpv-android (platform: Media3's player does both itself)
     */
    fun sound(player: ExoPlayer, on: Boolean) {
        val handleAudioFocus = on
        player.volume = if (on) 1f else 0f
        player.setAudioAttributes(AudioAttributes.DEFAULT, handleAudioFocus)
    }

    // Players now playing, weakly held so a released one cannot keep the app busy for good.
    private val playing: MutableMap<Player, Boolean> = java.util.Collections.synchronizedMap(java.util.WeakHashMap())

    /**
     * Whether any player built here is playing: the update kit's busy check
     * (a film or a sound is not cut by an update). Safe from any thread.
     */
    fun anyPlaying(): Boolean = playing.isNotEmpty()

    /** Follows [player] through Player.Listener.onIsPlayingChanged (https://developer.android.com/reference/androidx/media3/common/Player.Listener#onIsPlayingChanged(boolean)). */
    private fun track(player: Player) {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) playing[player] = true else playing.remove(player)
            }
        })
    }

    /** Only the readers of [KNOWN], for a player built with a data source of its own. */
    @OptIn(UnstableApi::class)
    fun extractors(): ExtractorsFactory = ExtractorsFactory {
        DefaultExtractorsFactory().createExtractors().filter { it.javaClass.simpleName in KNOWN }.toTypedArray()
    }

    /** MP4 and 3GP, WebM and Matroska, AMR, Ogg, MP3, AAC, WAV, FLAC. */
    private val KNOWN = setOf(
        "Mp4Extractor", "FragmentedMp4Extractor", "MatroskaExtractor", "AmrExtractor",
        "OggExtractor", "Mp3Extractor", "AdtsExtractor", "WavExtractor", "FlacExtractor"
    )
}
