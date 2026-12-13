package com.saurabh.sdc

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.ViewGroup

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val requestCode = 410

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
            setBackgroundColor(0xFF080D18.toInt())
        }
        val title = TextView(this).apply {
            text = "SAURABH DEVICE CONTROL"
            textSize = 22f
            setTextColor(0xFFEAF3FF.toInt())
        }
        val subtitle = TextView(this).apply {
            text = "SDC COMPANION · PERMISSION CENTER"
            textSize = 12f
            setTextColor(0xFF65B5FF.toInt())
            setPadding(0, 16, 0, 24)
        }
        status = TextView(this).apply {
            textSize = 15f
            setTextColor(0xFFB8C7DA.toInt())
            setPadding(0, 0, 0, 24)
        }
        val camera = Button(this).apply {
            text = "Grant camera permission"
            setOnClickListener { requestPermissions(arrayOf(Manifest.permission.CAMERA), requestCode) }
        }
        val media = Button(this).apply {
            text = "Choose media access permission"
            setOnClickListener { requestMediaPermissions() }
        }
        val refresh = Button(this).apply {
            text = "Refresh permission status"
            setOnClickListener { refreshStatus() }
        }
        val note = TextView(this).apply {
            text = "This starter app does not upload, record, or remotely expose anything. Permissions are requested only after you tap a button. You can revoke them anytime in Android Settings."
            textSize = 13f
            setTextColor(0xFF91A4BD.toInt())
            setPadding(0, 28, 0, 0)
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(status)
        root.addView(camera, matchWidth())
        root.addView(media, matchWidth())
        root.addView(refresh, matchWidth())
        root.addView(note)
        setContentView(root)
        refreshStatus()
    }

    private fun matchWidth() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 12 }

    private fun requestMediaPermissions() {
        val permissions = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        requestPermissions(permissions, requestCode + 1)
    }

    private fun refreshStatus() {
        val cameraGranted = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val imagePermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        val imagesGranted = checkSelfPermission(imagePermission) == PackageManager.PERMISSION_GRANTED
        val videoGranted = Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        val selectedGranted = Build.VERSION.SDK_INT >= 34 && checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
        status.text = "Camera: ${state(cameraGranted)}\nImages: ${state(imagesGranted)}\nVideos: ${state(videoGranted)}\nSelected-media access: ${state(selectedGranted)}"
    }

    private fun state(granted: Boolean) = if (granted) "Granted" else "Not granted"

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }
}
