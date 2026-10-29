package com.example.tafakkurai

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.example.tafakkurai.surfaces.AndroidNativeSurfaces
import com.example.tafakkurai.surfaces.NativeSurfaceBridge

class MainActivity : ComponentActivity() {

    private val locationPermission =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { AndroidNativeSurfaces.refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        intent?.data?.toString()?.let(NativeSurfaceBridge::openUrl)

        locationPermission.launch(
            buildList {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                // Without it the recitation notification is silent-but-invisible on 13+;
                // playback itself still works either way.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
        )

        setContent {
            App()
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.toString()?.let(NativeSurfaceBridge::openUrl)
    }

    override fun onResume() {
        super.onResume()
        AndroidNativeSurfaces.refresh()
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
