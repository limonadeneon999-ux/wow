package com.carstudio.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.carstudio.app.ui.CarStudioApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Barres système transparentes : le fond de l'app passe dessous, sans voile blanc
        // imposé par le mode clair du système.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        // Permet aux tests instrumentés et à la CI de capturer un écran précis :
        //   adb shell am start -n com.carstudio.app/.MainActivity -e screen settings
        val initialScreen = intent?.getStringExtra("screen") ?: "home"
        setContent {
            val state = remember { CarState(applicationContext) }
            CarStudioApp(state, initialScreen = initialScreen)
        }
    }
}
