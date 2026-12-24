package dev.enzim.remote

/**
 * Maps protocol error codes and conditions to user-friendly messages.
 *
 * The host sends various error strings that may contain technical details
 * not suitable for end users. This catalog maps known error patterns to
 * actionable, localized suggestions.
 */
object ErrorCatalog {

    /**
     * Convert a host error string to a user-friendly message and suggestion.
     *
     * @param error The raw error string from the host
     * @return Pair of (title, suggestion)
     */
    fun userMessage(error: String): Pair<String, String> {
        val lower = error.lowercase()
        return when {
            // Authentication errors
            lower.contains("invalid token") || lower.contains("authentication failed") ->
                "This phone isn't paired" to "Pair it with the computer again."

            lower.contains("duplicate device") ->
                "Already connected" to "This phone is already connected to the computer."

            // Session errors
            lower.contains("max") && lower.contains("session") ->
                "Too many apps are open" to "Close one on the computer or phone and try again."

            lower.contains("not found") && lower.contains("session") ->
                "This app is no longer open" to "Open it again from Home."

            lower.contains("not the owner") ->
                "In use" to "Another phone is using this app."

            // Connection errors
            lower.contains("rate limit") ->
                "Too many requests" to "Try again in a few seconds."

            lower.contains("timeout") ->
                "The computer didn't respond" to "Check that it is on and on the same network."

            lower.contains("version") && lower.contains("unsupported") ->
                "Update needed" to "Update this app and the computer to the latest version."

            // Validation errors
            lower.contains("invalid") && lower.contains("dimension") ->
                "This screen size isn't supported" to "Choose another size in the app's settings."

            lower.contains("invalid") && lower.contains("session_id") ->
                "Invalid Session Name" to "Session names must use lowercase letters, numbers, hyphens, or underscores."

            lower.contains("invalid") && lower.contains("scale") ->
                "Invalid Scale" to "Scale must be between 0.5 and 4.0."

            // WebRTC errors
            lower.contains("sdp") || lower.contains("offer") || lower.contains("answer") ->
                "The video couldn't start" to "Try again."

            lower.contains("ice") && lower.contains("failed") ->
                "Couldn't reach the computer" to "Check the network and the computer's firewall."

            // Generic
            lower.contains("connection") && lower.contains("error") ->
                "Connection problem" to "Check your network and try again."

            else ->
                "Error" to error
        }
    }

    /**
     * Check if an error is recoverable (worth retrying automatically).
     */
    fun isRecoverable(error: String): Boolean {
        val lower = error.lowercase()
        return lower.contains("timeout") ||
            lower.contains("rate limit") ||
            lower.contains("connection") ||
            lower.contains("network")
    }

    /**
     * Check if the error requires user action (re-pairing, etc.).
     */
    fun requiresUserAction(error: String): Boolean {
        val lower = error.lowercase()
        return lower.contains("invalid token") ||
            lower.contains("authentication failed") ||
            lower.contains("version") ||
            lower.contains("not the owner")
    }
}
