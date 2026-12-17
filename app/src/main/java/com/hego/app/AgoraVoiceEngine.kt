package com.hego.app

import android.content.Context
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import kotlin.math.abs

interface VoiceEngine {
    fun joinRoom(roomId: String, uid: String, startMuted: Boolean)
    fun setMuted(muted: Boolean)
    fun leaveRoom()
}

class AgoraVoiceEngine(
    private val context: Context,
    private val appId: String,
    private val onActiveSpeakersChanged: (Set<Int>) -> Unit = {}
) : VoiceEngine {

    private var rtcEngine: RtcEngine? = null
    private var uidToAgoraInt: MutableMap<String, Int> = mutableMapOf()

    private val eventHandler = object : IRtcEngineEventHandler() {
        override fun onAudioVolumeIndication(
            speakers: Array<out AudioVolumeInfo>?,
            totalVolume: Int
        ) {
            val active = speakers
                ?.filter { it.volume > 20 }
                ?.map { it.uid }
                ?.toSet()
                ?: emptySet()
            onActiveSpeakersChanged(active)
        }
    }

    private fun stableIntUid(stringUid: String): Int {
        return uidToAgoraInt.getOrPut(stringUid) {
            val hashed = stringUid.hashCode()
            if (hashed == 0) 1001 else abs(hashed) % 1_000_000_000 + 1
        }
    }

    override fun joinRoom(roomId: String, uid: String, startMuted: Boolean) {
        if (appId.isBlank() || appId == "YOUR_AGORA_APP_ID") return
        if (rtcEngine == null) {
            val config = RtcEngineConfig().apply {
                mContext = context.applicationContext
                mAppId = appId
                mEventHandler = eventHandler
                mChannelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                mAudioScenario = Constants.AUDIO_SCENARIO_CHATROOM
            }
            rtcEngine = RtcEngine.create(config)?.apply {
                enableAudio()
                enableAudioVolumeIndication(250, 3, true)
            }
        }

        val options = ChannelMediaOptions().apply {
            clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
            publishMicrophoneTrack = !startMuted
            autoSubscribeAudio = true
        }

        rtcEngine?.joinChannel(null, roomId, stableIntUid(uid), options)
    }

    override fun setMuted(muted: Boolean) {
        rtcEngine?.muteLocalAudioStream(muted)
    }

    override fun leaveRoom() {
        rtcEngine?.leaveChannel()
        RtcEngine.destroy()
        rtcEngine = null
    }
}
