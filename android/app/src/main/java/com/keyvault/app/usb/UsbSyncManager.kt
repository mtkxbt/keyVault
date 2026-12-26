package com.keyvault.app.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbAccessory
import android.hardware.usb.UsbManager
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.content.ContextCompat
import com.keyvault.app.model.SealedVaultEnvelope
import com.keyvault.app.model.VaultJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

const val USB_ACCESSORY_ACTION = "android.hardware.usb.action.USB_ACCESSORY_ATTACHED"
const val USB_ACCESSORY_DETACHED_ACTION = "android.hardware.usb.action.USB_ACCESSORY_DETACHED"
const val USB_PERMISSION_ACTION = "com.keyvault.app.USB_PERMISSION"

/**
 * Manages USB accessory-mode sync for keyVault.
 *
 * When the desktop switches the phone into Android Open Accessory (AOA) mode,
 * the system broadcasts USB_ACCESSORY_ATTACHED. This manager opens the accessory,
 * runs the framed USB sync protocol, and exposes the result to the UI layer.
 */
class UsbSyncManager(private val context: Context) {

    private val usbManager: UsbManager =
        context.getSystemService(Context.USB_SERVICE) as UsbManager

    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Idle)
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    private var currentAccessory: UsbAccessory? = null
    private var currentPfd: ParcelFileDescriptor? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    @Volatile
    private var cancelled = false
    private var receiverRegistered = false
    private var permissionPending = false

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                USB_ACCESSORY_ACTION -> {
                    val accessory =
                        intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY) as? UsbAccessory
                            ?: usbManager.accessoryList?.firstOrNull()
                    if (accessory != null) {
                        handleAccessory(accessory)
                    }
                }

                USB_ACCESSORY_DETACHED_ACTION -> {
                    handleDetached()
                }
            }
        }
    }

    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == USB_PERMISSION_ACTION) {
                handleUsbPermission(intent)
            }
        }
    }

    @Synchronized
    fun hasAttachedAccessory(): Boolean {
        return currentPfd != null || usbManager.accessoryList?.isNotEmpty() == true
    }

    @Synchronized
    fun start() {
        if (receiverRegistered) return
        receiverRegistered = true
        val systemFilter = IntentFilter().apply {
            addAction(USB_ACCESSORY_ACTION)
            addAction(USB_ACCESSORY_DETACHED_ACTION)
        }
        ContextCompat.registerReceiver(
            context,
            systemReceiver,
            systemFilter,
            ContextCompat.RECEIVER_EXPORTED,
        )
        val permissionFilter = IntentFilter(USB_PERMISSION_ACTION)
        ContextCompat.registerReceiver(
            context,
            permissionReceiver,
            permissionFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        // Also check for an accessory that may already be attached.
        usbManager.accessoryList?.firstOrNull()?.let { handleAccessory(it) }
        Log.d(TAG, "USB sync receiver started")
    }

    @Synchronized
    fun stop() {
        cancelled = true
        closeConnectionLocked(clearAccessory = true)
        _sessionState.value = SessionState.Idle
        if (receiverRegistered) {
            receiverRegistered = false
            try {
                context.unregisterReceiver(systemReceiver)
            } catch (_: Exception) {
                // Already unregistered.
            }
            try {
                context.unregisterReceiver(permissionReceiver)
            } catch (_: Exception) {
                // Already unregistered.
            }
        }
    }

    fun onUsbIntent(intent: Intent) {
        when (intent.action) {
            USB_ACCESSORY_ACTION -> {
                val accessory =
                    intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY) as? UsbAccessory
                if (accessory != null) handleAccessory(accessory)
            }

            USB_PERMISSION_ACTION -> handleUsbPermission(intent)
        }
    }

    @Synchronized
    private fun handleAccessory(accessory: UsbAccessory) {
        Log.d(TAG, "Accessory attached: manufacturer=${accessory.manufacturer} model=${accessory.model}")
        if (currentPfd != null) {
            currentAccessory = accessory
            _sessionState.value = SessionState.Ready
            return
        }
        currentAccessory = accessory
        if (!usbManager.hasPermission(accessory)) {
            if (!permissionPending) {
                permissionPending = true
                _sessionState.value = SessionState.Connecting
                requestAccessoryPermission(accessory)
            }
            return
        }
        permissionPending = false
        openAccessoryLocked(accessory)
    }

    private fun requestAccessoryPermission(accessory: UsbAccessory) {
        try {
            val permissionIntent = Intent(USB_PERMISSION_ACTION)
                .setPackage(context.packageName)
                .putExtra(UsbManager.EXTRA_ACCESSORY, accessory)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                accessory.hashCode(),
                permissionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            usbManager.requestPermission(accessory, pendingIntent)
        } catch (e: Exception) {
            Log.e("UsbSyncManager", "Failed to request USB accessory permission", e)
            permissionPending = false
            _sessionState.value = SessionState.Error(
                "USB permission failed. Reconnect and try again.",
            )
        }
    }

    @Synchronized
    private fun handleUsbPermission(intent: Intent) {
        permissionPending = false
        val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
        val accessory =
            intent.getParcelableExtra(UsbManager.EXTRA_ACCESSORY) as? UsbAccessory
                ?: currentAccessory
        if (!granted || accessory == null) {
            _sessionState.value = SessionState.Error("USB permission was not granted.")
            return
        }
        handleAccessory(accessory)
    }

    @Synchronized
    private fun handleDetached() {
        Log.d(TAG, "USB accessory detached")
        closeConnectionLocked(clearAccessory = true)
        permissionPending = false
        _sessionState.value = SessionState.Error("USB disconnected.")
    }

    @Synchronized
    private fun openAccessoryLocked(accessory: UsbAccessory) {
        val pfd = try {
            usbManager.openAccessory(accessory)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open USB accessory", e)
            null
        }
        if (pfd == null || pfd.fileDescriptor == null) {
            try {
                pfd?.close()
            } catch (_: Exception) {
                // Ignore close failure.
            }
            Log.e(TAG, "openAccessory returned no descriptor")
            _sessionState.value = SessionState.Error(
                "Could not open USB. Reconnect and try again.",
            )
            return
        }
        val outputPfd = try {
            pfd.dup()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to duplicate USB accessory descriptor", e)
            try {
                pfd.close()
            } catch (_: Exception) {
                // Ignore close failure.
            }
            _sessionState.value = SessionState.Error(
                "Could not open USB. Reconnect and try again.",
            )
            return
        }
        closeConnectionLocked(clearAccessory = false)
        currentAccessory = accessory
        currentPfd = pfd
        // Each AutoClose stream owns its own duplicated descriptor and closes it on close.
        inputStream = ParcelFileDescriptor.AutoCloseInputStream(pfd)
        outputStream = ParcelFileDescriptor.AutoCloseOutputStream(outputPfd)
        Log.d(TAG, "USB accessory opened")
        _sessionState.value = SessionState.Ready
    }

    @Synchronized
    private fun tryOpenAttachedAccessory() {
        if (currentPfd != null) return
        val attached = usbManager.accessoryList ?: return
        val accessory = attached.firstOrNull { it == currentAccessory } ?: attached.firstOrNull()
        if (accessory != null) {
            handleAccessory(accessory)
        }
    }

    /**
     * Runs a full USB sync exchange. Returns the remote envelope JSON if the
     * desktop has a vault. The caller is responsible for decrypting and importing.
     */
    suspend fun exchange(
        hasLocalVault: Boolean,
        localEnvelope: SealedVaultEnvelope?,
    ): UsbSyncResult {
        cancelled = false
        synchronized(this) {
            if (currentPfd == null) {
                _sessionState.value = SessionState.Connecting
            }
            tryOpenAttachedAccessory()
        }
        waitForReady()

        val (input, output) = synchronized(this) {
            val inputStream = inputStream
            val outputStream = outputStream
            if (inputStream == null || outputStream == null) {
                throw IOException("USB accessory stream is not open.")
            }
            inputStream to outputStream
        }
        val localJson = localEnvelope?.let {
            VaultJson.encodeToString(SealedVaultEnvelope.serializer(), it)
        }
        val session = UsbSyncSession(
            input = input,
            output = output,
            hasLocalVault = hasLocalVault,
            localEnvelopeJson = localJson,
        )
        Log.d(TAG, "Starting USB sync exchange hasLocalVault=$hasLocalVault")
        return try {
            val result = session.run()
            synchronized(this) {
                closeConnectionLocked(clearAccessory = false)
                _sessionState.value = SessionState.Idle
            }
            Log.d(TAG, "USB sync exchange completed remoteHasVault=${result.remoteHasVault}")
            result
        } catch (e: Exception) {
            Log.w(TAG, "USB sync exchange failed: ${e.message}")
            if (e is CancellationException) {
                synchronized(this) {
                    closeConnectionLocked(clearAccessory = false)
                    if (_sessionState.value !is SessionState.Error) {
                        _sessionState.value = SessionState.Idle
                    }
                }
                throw e
            }
            val friendly = friendlyUsbError(e)
            session.sendErrorBestEffort(friendly.message ?: "USB sync failed.")
            synchronized(this) {
                closeConnectionLocked(clearAccessory = false)
                if (_sessionState.value !is SessionState.Error) {
                    _sessionState.value = SessionState.Idle
                }
            }
            throw friendly
        }
    }

    private fun friendlyUsbError(error: Exception): IOException {
        val message = error.message
            ?: return IOException("USB sync failed. Check the cable.", error)
        val lower = message.lowercase()
        val disconnect = USB_DISCONNECT_REGEX.containsMatchIn(lower) ||
            lower.contains("no such device") ||
            lower.contains("broken pipe") ||
            lower.contains("connection reset") ||
            lower.contains("i/o error") ||
            lower.contains("input/output error") ||
            lower.contains("bad file descriptor") ||
            lower.contains("read failed") ||
            lower.contains("write failed")
        return if (disconnect) {
            IOException("USB connection lost. Keep the phone connected.", error)
        } else {
            IOException(message, error)
        }
    }

    private suspend fun waitForReady() {
        val deadline = System.currentTimeMillis() + 60_000L
        while (true) {
            if (cancelled) throw CancellationException("USB sync cancelled.")
            val state = _sessionState.value
            when (state) {
                is SessionState.Ready -> {
                    val ready = synchronized(this) {
                        inputStream != null && outputStream != null
                    }
                    if (ready) return
                    synchronized(this) {
                        if (currentPfd == null) {
                            _sessionState.value = SessionState.Connecting
                        }
                    }
                }

                is SessionState.Error -> throw IOException(state.message)
                SessionState.Idle, SessionState.Connecting -> {
                    synchronized(this) {
                        tryOpenAttachedAccessory()
                    }
                }
            }
            if (System.currentTimeMillis() >= deadline) {
                throw IOException(
                    "Timed out waiting for the USB accessory. Connect the phone with a USB data cable and try again.",
                )
            }
            delay(100)
        }
    }

    fun cancel() {
        cancelled = true
        synchronized(this) {
            closeConnectionLocked(clearAccessory = false)
        }
        _sessionState.value = SessionState.Idle
    }

    private fun closeConnectionLocked(clearAccessory: Boolean) {
        val pfdOwnedByStreams = inputStream != null || outputStream != null
        try {
            inputStream?.close()
        } catch (_: Exception) {
            // Ignore close failures.
        }
        try {
            outputStream?.close()
        } catch (_: Exception) {
            // Ignore close failures.
        }
        if (!pfdOwnedByStreams) {
            try {
                currentPfd?.close()
            } catch (_: Exception) {
                // Ignore close failures.
            }
        }
        inputStream = null
        outputStream = null
        currentPfd = null
        if (clearAccessory) {
            currentAccessory = null
        }
    }

    companion object {
        private const val TAG = "UsbSyncManager"
        private val USB_DISCONNECT_REGEX =
            Regex("""\b(enodev|epipe|econnreset|eio|ebadf|enxio)\b""")
    }
}

/**
 * Current USB sync session state.
 */
sealed class SessionState {
    object Idle : SessionState()
    object Connecting : SessionState()
    object Ready : SessionState()
    data class Error(val message: String) : SessionState()
}
