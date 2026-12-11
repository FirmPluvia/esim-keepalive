package com.esim.keepalive

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.esim.keepalive.ui.KeepAliveViewModel
import com.esim.keepalive.ui.MainScreen
import com.esim.keepalive.ui.theme.EsimKeepAliveTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EsimKeepAliveTheme {
                val vm: KeepAliveViewModel = viewModel()
                MainScreen(viewModel = vm)
            }
        }
    }
}
