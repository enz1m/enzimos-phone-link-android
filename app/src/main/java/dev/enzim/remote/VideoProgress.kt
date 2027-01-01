package dev.enzim.remote

internal class VideoProgress {
    companion object {
        const val STARTING = "Starting video…"
    }

    // Opening a running desktop app resumes its session before the phone has seen a frame.
    @Volatile private var hasPicture = false

    fun frameRendered() {
        hasPicture = true
    }

    fun status(afterFirstFrame: String) = if (hasPicture) afterFirstFrame else STARTING
}
