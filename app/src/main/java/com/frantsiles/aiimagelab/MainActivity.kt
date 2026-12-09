package com.frantsiles.aiimagelab

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.frantsiles.aiimagelab.core.designsystem.AIImageLabTheme
import com.frantsiles.aiimagelab.core.image.SharedImageInbox
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableSharedFlow
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var sharedImages: SharedImageInbox

    /** Avisa a la navegación que llegaron fotos, para volver al editor si estaba en otra pantalla. */
    private val shareArrivals = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Al recrearse (rotación, proceso restaurado) el Intent original ya se atendió
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            AIImageLabTheme {
                AppNavHost(shareArrivals = shareArrivals)
            }
        }
    }

    /** singleTask: compartir con la app ya abierta llega aquí en vez de crear otra instancia. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(intent: Intent) {
        val uris = intent.sharedImageUris()
        if (uris.isEmpty()) return
        sharedImages.offer(uris)
        shareArrivals.tryEmit(Unit)
    }
}
