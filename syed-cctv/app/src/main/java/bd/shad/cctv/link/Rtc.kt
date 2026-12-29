package bd.shad.cctv

import android.content.Context
import org.webrtc.CandidatePairChangeEvent
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** WebRTC set-up: data channels only (no camera, no microphone). */
object Rtc {
    @Volatile private var f: PeerConnectionFactory? = null

    fun factory(ctx: Context): PeerConnectionFactory = f ?: synchronized(this) {
        f ?: run {
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(ctx.applicationContext)
                .createInitializationOptions())
            PeerConnectionFactory.builder().createPeerConnectionFactory().also { f = it }
        }
    }

    fun config(): PeerConnection.RTCConfiguration {
        val servers = listOf(
            PeerConnection.IceServer.builder(listOf("stun:stun.l.google.com:19302", "stun:stun2.l.google.com:19302")).createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
            // On a port that strict networks often leave open.
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:53").createIceServer(),
        )
        return PeerConnection.RTCConfiguration(servers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_ONCE
            // Every network of the phone counts: Wi-Fi, 4G beside a VPN, IPv6.
            candidateNetworkPolicy = PeerConnection.CandidateNetworkPolicy.ALL
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
        }
    }

    /** Observer that only cares about gathering and connection state. */
    open class Obs : PeerConnection.Observer {
        val gathered = CountDownLatch(1)
        val connected = CountDownLatch(1)
        @Volatile var state: PeerConnection.PeerConnectionState = PeerConnection.PeerConnectionState.NEW
        var onState: ((PeerConnection.PeerConnectionState) -> Unit)? = null
        var onChannel: ((DataChannel) -> Unit)? = null
        override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {}
        override fun onConnectionChange(s: PeerConnection.PeerConnectionState?) {
            if (s == null) return
            state = s
            // A failure is known at once, there is nothing more to wait for.
            if (s == PeerConnection.PeerConnectionState.CONNECTED || s == PeerConnection.PeerConnectionState.FAILED) connected.countDown()
            onState?.invoke(s)
        }
        override fun onIceConnectionReceivingChange(b: Boolean) {}
        override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {
            if (s == PeerConnection.IceGatheringState.COMPLETE) gathered.countDown()
        }
        private var outside = 0L
        override fun onIceCandidate(c: IceCandidate?) { if (outside == 0L && c?.sdp?.contains("typ srflx") == true) outside = System.currentTimeMillis() }
        /** Waits for this phone's addresses: until all are known, 2 s after the first one seen from outside, or 8 s when none is. */
        fun gather() { val t0 = System.currentTimeMillis()
            while (!gathered.await(100, TimeUnit.MILLISECONDS)) { val t = System.currentTimeMillis(); if (t - t0 > 8000 || (outside > 0 && t - outside > 2000)) break } }
        override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) {}
        override fun onSelectedCandidatePairChanged(e: CandidatePairChangeEvent?) {}
        override fun onAddStream(s: MediaStream?) {}
        override fun onRemoveStream(s: MediaStream?) {}
        override fun onDataChannel(dc: DataChannel?) { if (dc != null) onChannel?.invoke(dc) }
        override fun onRenegotiationNeeded() {}
    }

    private class Sdp(val latch: CountDownLatch) : SdpObserver {
        @Volatile var desc: SessionDescription? = null
        @Volatile var err: String? = null
        override fun onCreateSuccess(d: SessionDescription?) { desc = d; latch.countDown() }
        override fun onSetSuccess() { latch.countDown() }
        override fun onCreateFailure(e: String?) { err = e ?: "failed"; latch.countDown() }
        override fun onSetFailure(e: String?) { err = e ?: "failed"; latch.countDown() }
    }

    private fun await(f: (SdpObserver) -> Unit): SessionDescription? {
        val o = Sdp(CountDownLatch(1))
        f(o)
        if (!o.latch.await(10, TimeUnit.SECONDS)) throw IOException("Link set-up timed out")
        o.err?.let { throw IOException("Link set-up failed: $it") }
        return o.desc
    }

    fun offer(pc: PeerConnection, obs: Obs): String {
        val d = await { pc.createOffer(it, MediaConstraints()) } ?: throw IOException("No offer")
        await { pc.setLocalDescription(it, d) }
        obs.gather()
        return pc.localDescription?.description ?: d.description
    }

    fun answer(pc: PeerConnection, obs: Obs, offer: String): String {
        await { pc.setRemoteDescription(it, SessionDescription(SessionDescription.Type.OFFER, offer)) }
        val d = await { pc.createAnswer(it, MediaConstraints()) } ?: throw IOException("No answer")
        await { pc.setLocalDescription(it, d) }
        obs.gather()
        return pc.localDescription?.description ?: d.description
    }

    /** A STUN server saw this phone, so its network lets such connections out. */
    fun seenOutside(sdp: String) = "typ srflx" in sdp

    fun setAnswer(pc: PeerConnection, sdp: String) {
        await { pc.setRemoteDescription(it, SessionDescription(SessionDescription.Type.ANSWER, sdp)) }
    }
}
