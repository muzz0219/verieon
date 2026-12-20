package com.mozammil.verieon.ui.pcsync

import android.app.Activity
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory

/**
 * Proper full-screen QR scanner (20 Dec 2026, boss order — the stock
 * ZXing capture screen looked bad and scanned slowly).
 * Full-screen camera, corner-frame overlay, continuous autofocus,
 * torch toggle, QR-only decoding for speed, tap-to-focus via the
 * library's touch handling. Returns the scanned text in
 * [EXTRA_RESULT]; backing out returns RESULT_CANCELED.
 */
class QrScannerActivity : Activity() {

    private lateinit var scanner: DecoratedBarcodeView
    private var torchOn = false
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        scanner = DecoratedBarcodeView(this).apply {
            setStatusText("")
            barcodeView.decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
            barcodeView.cameraSettings.apply {
                isAutoFocusEnabled = true
                isContinuousFocusEnabled = true
                isMeteringEnabled = true
                isBarcodeSceneModeEnabled = true
            }
            viewFinder.setLaserVisibility(false)
            viewFinder.setMaskColor(0x99000000.toInt())
            viewFinder.setFrameColor(Color.WHITE)
            viewFinder.setFrameThickness(4)
            viewFinder.setFrameCornersRadius(24)
            viewFinder.setFrameCornersLength(64)
            decodeSingle(object : BarcodeCallback {
                override fun barcodeResult(result: BarcodeResult) {
                    if (done) return
                    done = true
                    setResult(
                        RESULT_OK,
                        Intent().putExtra(EXTRA_RESULT, result.text),
                    )
                    finish()
                }
                override fun possibleResultPoints(resultPoints: MutableList<com.google.zxing.ResultPoint>) {}
            })
        }

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(
            scanner,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        root.addView(FrameCornersView(this), FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))

        val hint = TextView(this).apply {
            text = "Point at the QR code on your PC"
            setTextColor(Color.WHITE)
            textSize = 17f
            gravity = Gravity.CENTER
            setShadowLayer(6f, 0f, 2f, Color.BLACK)
        }
        root.addView(hint, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP,
        ).apply { topMargin = dp(56) })

        val torch = Button(this).apply {
            text = "Torch"
            setOnClickListener {
                torchOn = !torchOn
                if (torchOn) scanner.setTorchOn() else scanner.setTorchOff()
                text = if (torchOn) "Torch on" else "Torch"
            }
        }
        root.addView(torch, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
        ).apply { bottomMargin = dp(48) })

        val close = Button(this).apply {
            text = "✕"
            setOnClickListener { finish() }
        }
        root.addView(close, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.END,
        ).apply { topMargin = dp(40); rightMargin = dp(16) })

        setContentView(root)
    }

    override fun onResume() { super.onResume(); scanner.resume() }
    override fun onPause() { scanner.pause(); super.onPause() }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    /** Bright corner brackets over the dimmed mask — the scan frame. */
    private class FrameCornersView(context: android.content.Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = 10f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        override fun onDraw(canvas: Canvas) {
            val size = minOf(width, height) * 0.72f
            val left = (width - size) / 2f
            val top = (height - size) / 2f
            val right = left + size
            val bottom = top + size
            val len = size * 0.16f
            // top-left, top-right, bottom-left, bottom-right
            canvas.drawLine(left, top + len, left, top, paint)
            canvas.drawLine(left, top, left + len, top, paint)
            canvas.drawLine(right - len, top, right, top, paint)
            canvas.drawLine(right, top, right, top + len, paint)
            canvas.drawLine(left, bottom - len, left, bottom, paint)
            canvas.drawLine(left, bottom, left + len, bottom, paint)
            canvas.drawLine(right - len, bottom, right, bottom, paint)
            canvas.drawLine(right, bottom - len, right, bottom, paint)
        }
    }

    companion object {
        const val EXTRA_RESULT = "verieon_qr_result"
    }
}
