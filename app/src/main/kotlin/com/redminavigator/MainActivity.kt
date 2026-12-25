package com.redminavigator

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.redminavigator.ui.MainScreen
import com.redminavigator.ui.MainViewModel

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private val hasLocation = mutableStateOf(false)

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasLocation.value = result[Manifest.permission.ACCESS_FINE_LOCATION] == true || checkLocation()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        hasLocation.value = checkLocation()
        if (!hasLocation.value) requestLocation()

        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF1A73E8), secondary = Color(0xFF0B6E4F))) {
                MainScreen(vm, hasLocation.value, ::requestLocation)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hasLocation.value = checkLocation()
    }

    private fun checkLocation() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun requestLocation() {
        locationPermission.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }
}
