package com.galaxymode.basicwidget

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

object BgRemover {
    suspend fun removeBackground(source: Bitmap): Bitmap? = suspendCancellableCoroutine { cont ->
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .build()

        val segmenter = SubjectSegmentation.getClient(options)
        val image = InputImage.fromBitmap(source, 0)

        segmenter.process(image)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result.foregroundBitmap)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
    }
}
