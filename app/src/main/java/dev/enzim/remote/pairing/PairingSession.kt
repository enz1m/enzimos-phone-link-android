package dev.enzim.remote.pairing

import android.util.Log
import dev.enzim.remote.signaling.Capabilities
import dev.enzim.remote.signaling.HelloMessage
import dev.enzim.remote.signaling.HostMessage
import dev.enzim.remote.signaling.HostTls
import dev.enzim.remote.signaling.PairConfirmMessage
import dev.enzim.remote.signaling.PairNonceMessage
import dev.enzim.remote.signaling.PairRequestMessage
import dev.enzim.remote.signaling.encodeClientMessage
import dev.enzim.remote.signaling.parseHostMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manual pairing shows a code bound to the received certificate.
 * QR pairing uses a one-time token and the supplied certificate fingerprint.
 */
class PairingSession(
    private val deviceId: String,
    private val deviceName: String,
) {
    sealed class Event {
        /** The computer shows [code] too. Pairing needs an approval there and [confirm] here. */
        class AwaitingApproval(val hostName: String, val code: String, val confirm: () -> Unit) : Event()
        data class Paired(val host: DeviceStore.PairedHost) : Event()
        data class Failed(val reason: String, val unreachable: Boolean = false) : Event()
    }

    /**
     * Run the handshake over [addresses] ("host:port"), first reachable wins.
     * Cancel the collector to cancel the request on the computer as well.
     */
    fun pair(
        addresses: List<String>,
        expectedHostId: String? = null,
        expectedFingerprint: String? = null,
        qrToken: String? = null,
    ): Flow<Event> = callbackFlow {
        val verifiedExpectedPin = expectedFingerprint?.takeIf(HostTls::isValidPin)
        // Only auto-approve with a QR token when the QR code pinned the host certificate.
        val token = qrToken?.takeIf { verifiedExpectedPin != null }
        val (client, trust) = HostTls.pairingClientWithTrust(verifiedExpectedPin, connectTimeoutMs = 5_000)
        // Always require TLS so every new pairing establishes a certificate pin.
        val attempts = addresses.distinct().map { address -> "wss://$address/v1" to address }
        var index = 0
        var socket: WebSocket? = null
        var timeout: Job? = null
        val finished = AtomicBoolean()

        fun finish(event: Event) {
            if (!finished.compareAndSet(false, true)) return
            trySend(event)
            socket?.close(1000, null)
            close()
        }

        fun attempt() {
            if (index >= attempts.size) {
                finish(Event.Failed("Couldn't reach the computer. Check that it's on and on the same network.", unreachable = true))
                return
            }
            val (url, address) = attempts[index++]
            val nonce = HostTls.randomNonce()
            val confirmed = AtomicBoolean()
            var commitment: String? = null
            var codeShown = false
            var fingerprint = ""
            var pendingHostId: String? = null
            var pendingHostName = ""
            var deviceToken: String? = null
            val request = try {
                Request.Builder().url(url).build()
            } catch (_: IllegalArgumentException) {
                attempt()
                return
            }
            socket = client.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val seen = trust.lastSeen
                    if (!HostTls.isValidPin(seen)) {
                        finish(Event.Failed("This computer didn't provide a valid security certificate."))
                        return
                    }
                    fingerprint = seen!!
                    webSocket.send(
                        encodeClientMessage(
                            PairRequestMessage(
                                deviceId = deviceId,
                                deviceName = deviceName,
                                clientNonce = nonce.takeIf { token != null },
                                pairingToken = token,
                            ),
                        ),
                    )
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    when (val message = parseHostMessage(text)) {
                        is HostMessage.PairPending -> {
                            val pending = message.msg
                            // The nonce is sent once. Whoever knows it could look for a matching code.
                            if (token != null || commitment != null || !HostTls.isValidPin(pending.nonceCommitment)) {
                                finish(rejected("The computer sent an unexpected answer."))
                                return
                            }
                            if (expectedHostId != null && pending.hostId != expectedHostId) {
                                finish(Event.Failed("A different computer answered at this address."))
                                return
                            }
                            pendingHostId = pending.hostId
                            pendingHostName = pending.hostName
                            commitment = pending.nonceCommitment
                            webSocket.send(encodeClientMessage(PairNonceMessage(clientNonce = nonce)))
                            timeout = launch {
                                delay((pending.timeoutSecs.coerceIn(10, 120) + 5) * 1000L)
                                finish(Event.Failed("No one approved the request on the computer in time."))
                            }
                        }
                        is HostMessage.PairCode -> {
                            val hostNonce = message.msg.hostNonce
                            if (codeShown || !HostTls.nonceCommitment(hostNonce).equals(commitment, ignoreCase = true)) {
                                finish(Event.Failed("The computer sent an unexpected answer."))
                                return
                            }
                            codeShown = true
                            trySend(
                                Event.AwaitingApproval(pendingHostName, HostTls.verificationCode(fingerprint, nonce, hostNonce)) {
                                    if (confirmed.compareAndSet(false, true)) {
                                        webSocket.send(encodeClientMessage(PairConfirmMessage()))
                                    }
                                },
                            )
                        }
                        is HostMessage.PairResult -> {
                            val result = message.msg
                            if (!result.accepted || result.deviceToken.isNullOrEmpty()) {
                                finish(Event.Failed(result.reason ?: "The computer declined pairing."))
                                return
                            }
                            if (token == null && !confirmed.get()) {
                                finish(Event.Failed("The computer sent an unexpected answer."))
                                return
                            }
                            deviceToken = result.deviceToken
                            webSocket.send(
                                encodeClientMessage(
                                    HelloMessage(
                                        deviceId = deviceId,
                                        token = result.deviceToken,
                                        capabilities = Capabilities(
                                            videoCodecs = listOf("h264"),
                                            input = listOf("touch", "keyboard", "pointer"),
                                        ),
                                    ),
                                ),
                            )
                        }
                        is HostMessage.HelloAck -> {
                            val ack = message.msg
                            val pin = fingerprint.takeIf(HostTls::isValidPin)
                            if (pin == null) {
                                finish(Event.Failed("This computer didn't provide a valid security certificate."))
                                return
                            }
                            val hostId = ack.hostId ?: pendingHostId ?: expectedHostId ?: "legacy:$address"
                            val now = System.currentTimeMillis()
                            finish(
                                Event.Paired(
                                    DeviceStore.PairedHost(
                                        hostId = hostId,
                                        name = ack.hostName ?: pendingHostName.ifEmpty { address.substringBeforeLast(':') },
                                        token = deviceToken ?: return,
                                        addresses = listOf(address) + addresses.filter { it != address },
                                        fingerprint = pin,
                                        pairedAt = now,
                                        lastConnectedAt = now,
                                    ),
                                ),
                            )
                        }
                        is HostMessage.HelloReject -> finish(rejected(message.msg.reason))
                        is HostMessage.Error -> finish(rejected(message.msg.error))
                        else -> Unit
                    }
                }

                /** Computers that don't know this exchange can't read the request or answer it. */
                private fun rejected(reason: String) = Event.Failed(
                    if (token == null && commitment == null) "Update the computer, or scan its QR code instead." else reason,
                )

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (finished.get()) return
                    Log.i(TAG, "Pairing attempt failed: ${t.javaClass.simpleName}")
                    if (pendingHostId != null) {
                        finish(Event.Failed("The connection to the computer was lost."))
                    } else if (t is javax.net.ssl.SSLPeerUnverifiedException || t.cause is java.security.cert.CertificateException) {
                        finish(Event.Failed("This computer's identity doesn't match the QR code."))
                    } else {
                        attempt()
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    finish(Event.Failed(reason.ifEmpty { "The computer closed the connection." }))
                }
            })
        }

        attempt()
        awaitClose {
            finished.set(true)
            timeout?.cancel()
            socket?.cancel()
            client.dispatcher.executorService.shutdown()
        }
    }

    private companion object {
        const val TAG = "PairingSession"
    }
}
