package com.shad.photosearch

import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.text.TextOutput
import com.shad.syed.core.*
import kotlin.math.*

/** Every player of the app is made here. */
@OptIn(UnstableApi::class)
object Players {
    /** the words of a film come this much later (or earlier), in thousandths of a second; only for words that are inside the film */
    @Volatile var late = 0L
    private class Factory(c: Context) : DefaultRenderersFactory(c) {
        override fun buildAudioSink(c: Context, float: Boolean, params: Boolean): AudioSink = DefaultAudioSink.Builder(c).setEnableFloatOutput(false).setEnableAudioTrackPlaybackParams(params).setAudioProcessors(arrayOf<AudioProcessor>(EarProcessor())).build()
        override fun buildTextRenderers(c: Context, o: TextOutput, l: Looper, mode: Int, out: ArrayList<Renderer>) { val x = ArrayList<Renderer>(); super.buildTextRenderers(c, o, l, mode, x); for (r in x) out += moved(r) }
        /** the same reader of words, told another time */
        private fun moved(r: Renderer): Renderer = java.lang.reflect.Proxy.newProxyInstance(Renderer::class.java.classLoader, arrayOf<Class<*>>(Renderer::class.java)) { p, m, a -> try { when {
            m.name == "render" && a != null && a.size == 2 -> { a[0] = max(0L, (a[0] as Long) - late * 1000); m.invoke(r, *a) }
            m.name == "equals" && a?.size == 1 -> a[0] === p
            a == null -> m.invoke(r); else -> m.invoke(r, *a) } } catch (e: java.lang.reflect.InvocationTargetException) { throw e.targetException } } as Renderer
    }
    fun make(c: Context, film: Boolean): ExoPlayer { Ear.load(); return ExoPlayer.Builder(c, Factory(c).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON).setEnableDecoderFallback(true)).apply { if (film) setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(c, WebSource.Maker))) }.setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL)
        .setAudioAttributes(androidx.media3.common.AudioAttributes.Builder().setContentType(if (film) C.AUDIO_CONTENT_TYPE_MOVIE else C.AUDIO_CONTENT_TYPE_MUSIC).setUsage(C.USAGE_MEDIA).build(), true).setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000).build() }
    fun speed(p: Player, v: Float) { p.playbackParameters = androidx.media3.common.PlaybackParameters(v) }
}
