package com.forestry.counter.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import androidx.activity.ComponentActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exige l’autorisation caméra accordée sur le terminal de recette. Aucune image n’est enregistrée. */
@RunWith(AndroidJUnit4::class)
class CameraXCompatibilityTest {
    @get:Rule val ecran = createAndroidComposeRule<ComponentActivity>()

    @Test fun conversion_native_d_une_image_de_la_camera_arriere() {
        val contexte = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(contexte.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        val fournisseur = ProcessCameraProvider.getInstance(contexte).get(40, TimeUnit.SECONDS)
        val camera = CameraSelector.DEFAULT_BACK_CAMERA
        assumeTrue(fournisseur.hasCamera(camera))
        val analyse = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
        val premiereImage = CountDownLatch(1)
        val valide = AtomicBoolean()
        val execution = Executors.newSingleThreadExecutor()
        try {
            analyse.setAnalyzer(execution) { image ->
                try {
                    if (image.format == PixelFormat.RGBA_8888 && image.width > 0 && image.height > 0 &&
                        image.planes.firstOrNull()?.buffer?.hasRemaining() == true
                    ) valide.set(true)
                } finally {
                    image.close()
                    premiereImage.countDown()
                }
            }
            ecran.runOnUiThread { fournisseur.bindToLifecycle(ecran.activity, camera, analyse) }
            assertTrue("Aucune image reçue", premiereImage.await(45, TimeUnit.SECONDS))
            assertTrue("Conversion RGBA absente ou vide", valide.get())
        } finally {
            analyse.clearAnalyzer()
            ecran.runOnUiThread { fournisseur.unbind(analyse) }
            execution.shutdownNow()
        }
    }
}
