package dev.enzim.remote

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.util.Size
import android.view.HapticFeedbackConstants
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import dev.enzim.remote.databinding.ActivityPairingBinding
import dev.enzim.remote.pairing.QrCodeData
import dev.enzim.remote.pairing.QrScannerAnalyzer
import com.google.android.material.snackbar.Snackbar
import java.util.concurrent.Executors

/**
 * Scans the pairing QR code shown in the computer's Phone Link settings.
 *
 * Returns RESULT_OK with [EXTRA_QR] holding the raw, validated payload. The
 * caller performs the pairing handshake (see `PairingFlow`).
 */
class PairingActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "PairingActivity"
        /** Result extra: raw QR payload (JSON). */
        const val EXTRA_QR = "qr_payload"
    }

    private lateinit var binding: ActivityPairingBinding
    private var analyzer: QrScannerAnalyzer? = null
    private val analysisExecutor = Executors.newSingleThreadExecutor()
    @Volatile private var done = false
    private var lastInvalid = 0L

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startCamera() else showCameraRefused()
    }
    private var cameraStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityPairingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.header) { view, insets ->
            view.updatePadding(top = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top)
            insets
        }
        binding.toolbar.setNavigationOnClickListener {
            setResult(RESULT_CANCELED)
            finish()
        }

        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            binding.tvPairingStatus.setText(R.string.scan_no_camera)
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onResume() {
        super.onResume()
        // The permission can be granted in system settings while this screen is in the background.
        if (binding.cameraAction.isVisible &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        ) startCamera()
    }

    private fun showCameraRefused() {
        val canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
        binding.tvPairingStatus.setText(R.string.pairing_error_camera)
        binding.viewfinder.isVisible = false
        binding.cameraAction.isVisible = true
        binding.cameraAction.setText(if (canAskAgain) R.string.scan_allow_camera else R.string.open_settings)
        binding.cameraAction.setOnClickListener {
            if (canAskAgain) {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            } else {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        analyzer?.close()
        analysisExecutor.shutdown()
    }

    private fun onDetected(raw: String) {
        if (done) return
        val data = QrCodeData.parse(raw)
        if (data == null) {
            val now = System.currentTimeMillis()
            if (now - lastInvalid > 3_000) {
                lastInvalid = now
                Snackbar.make(binding.root, R.string.scan_invalid, Snackbar.LENGTH_SHORT).show()
            }
            return
        }
        done = true
        binding.root.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        setResult(RESULT_OK, Intent().putExtra(EXTRA_QR, raw))
        finish()
    }

    private fun startCamera() {
        if (cameraStarted) return
        cameraStarted = true
        binding.cameraAction.isVisible = false
        binding.viewfinder.isVisible = true
        binding.tvPairingStatus.setText(R.string.scan_hint)
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = binding.previewView.surfaceProvider }
            val scannerAnalyzer = QrScannerAnalyzer(isActive = { !done }) { raw -> runOnUiThread { onDetected(raw) } }
            analyzer = scannerAnalyzer
            val imageAnalysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(1280, 720),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                            ),
                        )
                        .build(),
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(analysisExecutor, scannerAnalyzer) }
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis)
                Log.i(TAG, "Camera started for QR scanning")
            } catch (e: Exception) {
                Log.e(TAG, "Camera bind failed", e)
                binding.tvPairingStatus.setText(R.string.scan_camera_failed)
            }
        }, ContextCompat.getMainExecutor(this))
    }
}
