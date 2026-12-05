package com.galaxyvision.os.tracking

/** One landmark in upright, display-oriented normalized coordinates (x already mirrored for front camera). */
data class Pt(val x: Float, val y: Float, val z: Float)

data class Hand(val isRight: Boolean, val lm: List<Pt>)

data class HandFrame(val hands: List<Hand>, val timestampMs: Long, val latencyMs: Long)

enum class TrackerStatus { OFF, STARTING, NO_HAND, TRACKING, ERROR }

object LM { // MediaPipe landmark indices
    const val WRIST = 0
    const val THUMB_TIP = 4
    const val INDEX_MCP = 5; const val INDEX_PIP = 6; const val INDEX_TIP = 8
    const val MIDDLE_MCP = 9; const val MIDDLE_PIP = 10; const val MIDDLE_TIP = 12
    const val RING_PIP = 14; const val RING_TIP = 16
    const val PINKY_PIP = 18; const val PINKY_TIP = 20
}
