package com.saurabh.sdc

import android.content.Context
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceViewRenderer
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A short-lived, consent-based WebRTC camera call.
 * This controller is created only by the visible camera screen. The child camera
 * capturer is never placed in a Service and is released when the screen stops.
 */
private class SdcCameraPeer(
    private val context: Context,
    private val isChild: Boolean,
    private val egl: EglBase,
    private val localRenderer: SurfaceViewRenderer,
    private val remoteRenderer: SurfaceViewRenderer,
    private val sendSignal: (String, JSONObject) -> Unit
) {
    private var factory: PeerConnectionFactory? = null
    private var peer: PeerConnection? = null
    private var capturer: CameraVideoCapturer? = null
    private var videoSource: VideoSource? = null
    private var localTrack: VideoTrack? = null
    private var textureHelper: SurfaceTextureHelper? = null
    private var released = false
    private var remoteDescriptionSet = false
    private val pendingCandidates = mutableListOf<IceCandidate>()

    fun start(iceConfig: JSONObject) {
        if (released) return
        if (initialized.compareAndSet(false, true)) {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                    .createInitializationOptions()
            )
        }
        val encoders = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
        val decoders = DefaultVideoDecoderFactory(egl.eglBaseContext)
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoders)
            .setVideoDecoderFactory(decoders)
            .createPeerConnectionFactory()

        val servers = mutableListOf<PeerConnection.IceServer>()
        val configured = iceConfig.optJSONArray("iceServers") ?: org.json.JSONArray()
        for (i in 0 until configured.length()) {
            val item = configured.optJSONObject(i) ?: continue
            val urls = item.optJSONArray("urls")
            if (urls != null) {
                for (j in 0 until urls.length()) {
                    val url = urls.optString(j)
                    if (url.isNotBlank()) servers += PeerConnection.IceServer.builder(url)
                        .setUsername(item.optString("username"))
                        .setPassword(item.optString("credential"))
                        .createIceServer()
                }
            } else {
                val url = item.optString("urls")
                if (url.isNotBlank()) servers += PeerConnection.IceServer.builder(url)
                    .setUsername(item.optString("username"))
                    .setPassword(item.optString("credential"))
                    .createIceServer()
            }
        }
        require(servers.isNotEmpty()) { "No WebRTC ICE servers are configured" }
        val config = PeerConnection.RTCConfiguration(servers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        peer = factory?.createPeerConnection(config, observer)
            ?: error("Could not create a secure camera connection")

        if (isChild) startVisibleCamera()
        else peer?.addTransceiver(
            MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
        )
    }

    private fun startVisibleCamera() {
        val names = Camera2Enumerator(context).deviceNames
        val enumerator = Camera2Enumerator(context)
        val selected = names.firstOrNull { enumerator.isFrontFacing(it) } ?: names.firstOrNull()
            ?: error("No camera is available")
        val source = factory?.createVideoSource(false) ?: error("Could not create camera source")
        val camera = enumerator.createCapturer(selected, null) as? CameraVideoCapturer
            ?: error("Could not open the selected camera")
        val helper = SurfaceTextureHelper.create("SDC-visible-camera", egl.eglBaseContext)
        camera.initialize(helper, context, source.capturerObserver)
        camera.startCapture(640, 480, 20)
        val track = factory?.createVideoTrack("sdc-camera-track", source)
            ?: error("Could not create camera video track")
        track.setEnabled(true)
        track.addSink(localRenderer)
        peer?.addTrack(track, listOf("sdc-camera-stream"))
        capturer = camera
        videoSource = source
        textureHelper = helper
        localTrack = track
    }

    private val observer = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
        override fun onIceCandidate(candidate: IceCandidate?) {
            candidate ?: return
            sendSignal("candidate", JSONObject()
                .put("candidate", candidate.sdp)
                .put("sdpMid", candidate.sdpMid)
                .put("sdpMLineIndex", candidate.sdpMLineIndex))
        }
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
        override fun onAddStream(stream: MediaStream?) {
            stream?.videoTracks?.firstOrNull()?.let { it.addSink(remoteRenderer) }
        }
        override fun onRemoveStream(stream: MediaStream?) = Unit
        override fun onDataChannel(channel: org.webrtc.DataChannel?) = Unit
        override fun onRenegotiationNeeded() = Unit
        override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
            (receiver?.track() as? VideoTrack)?.addSink(remoteRenderer)
        }
    }

    fun createOffer() {
        val p = peer ?: return
        p.createOffer(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription?) {
                description ?: return
                p.setLocalDescription(noopSdpObserver, description)
                sendSignal("offer", JSONObject().put("sdp", description.description))
            }
            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String?) = Unit
            override fun onSetFailure(error: String?) = Unit
        }, MediaConstraints())
    }

    fun acceptSignal(type: String, payload: JSONObject) {
        val p = peer ?: return
        when (type) {
            "offer", "answer" -> {
                val descType = if (type == "offer") SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
                p.setRemoteDescription(object : SdpObserver {
                    override fun onSetSuccess() {
                        remoteDescriptionSet = true
                        pendingCandidates.toList().forEach { p.addIceCandidate(it) }
                        pendingCandidates.clear()
                        if (type == "offer") p.createAnswer(object : SdpObserver {
                            override fun onCreateSuccess(description: SessionDescription?) {
                                description ?: return
                                p.setLocalDescription(noopSdpObserver, description)
                                sendSignal("answer", JSONObject().put("sdp", description.description))
                            }
                            override fun onSetSuccess() = Unit
                            override fun onCreateFailure(error: String?) = Unit
                            override fun onSetFailure(error: String?) = Unit
                        }, MediaConstraints())
                    }
                    override fun onCreateSuccess(description: SessionDescription?) = Unit
                    override fun onCreateFailure(error: String?) = Unit
                    override fun onSetFailure(error: String?) = Unit
                }, SessionDescription(descType, payload.optString("sdp")))
            }
            "candidate" -> {
                val mid = payload.optString("sdpMid").takeIf { it != "null" }
                val index = payload.optInt("sdpMLineIndex", 0)
                val candidate = IceCandidate(mid, index, payload.optString("candidate"))
                if (remoteDescriptionSet) p.addIceCandidate(candidate) else pendingCandidates += candidate
            }
        }
    }

    fun release() {
        if (released) return
        released = true
        runCatching { localTrack?.removeSink(localRenderer) }
        runCatching { capturer?.stopCapture() }
        runCatching { capturer?.dispose() }
        runCatching { peer?.close(); peer?.dispose() }
        runCatching { localTrack?.dispose() }
        runCatching { videoSource?.dispose() }
        runCatching { textureHelper?.dispose() }
        runCatching { factory?.dispose() }
        pendingCandidates.clear()
        capturer = null; peer = null; localTrack = null; videoSource = null; textureHelper = null; factory = null
    }

    private companion object {
        val initialized = AtomicBoolean(false)
        val noopSdpObserver = object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription?) = Unit
            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String?) = Unit
            override fun onSetFailure(error: String?) = Unit
        }
    }
}

@Composable
internal fun CameraSessionScreen(
    sessionId: String,
    isChild: Boolean,
    onStop: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val egl = remember { EglBase.create() }
    val localRenderer = remember {
        SurfaceViewRenderer(context).apply {
            init(egl.eglBaseContext, null)
            setEnableHardwareScaler(true)
            setMirror(true)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
    }
    val remoteRenderer = remember {
        SurfaceViewRenderer(context).apply {
            init(egl.eglBaseContext, null)
            setEnableHardwareScaler(true)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
    }
    val controller = remember(sessionId, isChild) {
        SdcCameraPeer(context, isChild, egl, localRenderer, remoteRenderer) { type, payload ->
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { FamilyApi.sendCameraSignal(sessionId, type, payload) } }
            }
        }
    }

    LaunchedEffect(sessionId, isChild) {
        try {
            val iceConfig = withContext(Dispatchers.IO) { FamilyApi.cameraIceConfig(sessionId) }
            withContext(Dispatchers.IO) { controller.start(iceConfig) }
            if (!isChild) controller.createOffer()
            var cursor = Instant.now().minusSeconds(45).toString()
            val seen = mutableSetOf<String>()
            while (isActive) {
                val signals = withContext(Dispatchers.IO) { FamilyApi.cameraSignals(sessionId, cursor) }
                for (i in 0 until signals.length()) {
                    val signal = signals.optJSONObject(i) ?: continue
                    val signalId = signal.optString("id")
                    if (signalId.isNotBlank() && !seen.add(signalId)) continue
                    val createdAt = signal.optString("created_at")
                    if (createdAt.isNotBlank() && createdAt > cursor) cursor = createdAt
                    controller.acceptSignal(signal.optString("signal_type"), signal.optJSONObject("payload") ?: JSONObject())
                }
                delay(900)
            }
        } catch (e: Exception) {
            controller.release()
            Banner.show(e.message ?: "Camera connection ended.")
            runCatching { withContext(Dispatchers.IO) { FamilyApi.endCameraSession(sessionId) } }
            onStop()
        }
    }

    DisposableEffect(lifecycleOwner, sessionId) {
        val observer = LifecycleEventObserver { _, event ->
            if (isChild && event == Lifecycle.Event.ON_STOP) {
                controller.release()
                scope.launch {
                    runCatching { withContext(Dispatchers.IO) { FamilyApi.endCameraSession(sessionId) } }
                    onStop()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.release()
            runCatching { localRenderer.release() }
            runCatching { remoteRenderer.release() }
            runCatching { egl.release() }
        }
    }

    val stopSession: () -> Unit = {
        controller.release()
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { FamilyApi.endCameraSession(sessionId) } }
            onStop()
        }
    }
    BackHandler { stopSession() }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (isChild) "CAMERA SHARING IS ACTIVE" else "LIVE CAMERA SESSION",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.error
        )
        Text(
            if (isChild) "Your camera is being shared with your parent. This screen must remain open. Tap Stop at any time."
            else "Live preview from the child device. The child can stop sharing at any time.",
            style = MaterialTheme.typography.bodyMedium
        )
        Card(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { if (isChild) localRenderer else remoteRenderer }
            )
        }
        Button(onClick = stopSession, modifier = Modifier.fillMaxWidth()) {
            Text("STOP CAMERA SESSION")
        }
    }
}
