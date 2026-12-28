package com.lumen.app.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.lumen.app.navigation.LumenAppShell
import com.lumen.app.ui.theme.LumenBlack
import com.lumen.app.ui.theme.LumenTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val container = (application as LumenApplication).container

        setContent {
            LumenTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = LumenBlack) {
                    LumenAppShell(container = container)
                }
            }
        }
    }
}
