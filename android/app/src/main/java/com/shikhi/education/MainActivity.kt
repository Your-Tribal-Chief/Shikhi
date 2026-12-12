package com.shikhi.education

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.shikhi.education.core.designsystem.ShikhiTheme
import com.shikhi.education.ui.ShikhiRoot
import com.shikhi.education.ui.RootViewModel
import com.shikhi.education.ui.SessionState
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        var keepSplash = true
        splash.setKeepOnScreenCondition { keepSplash }
        setContent {
            val rootViewModel: RootViewModel = hiltViewModel()
            val session = rootViewModel.session.collectAsStateWithLifecycle().value
            val themeMode = rootViewModel.themeMode.collectAsStateWithLifecycle().value
            keepSplash = session is SessionState.Loading
            ShikhiTheme(themeMode = themeMode) {
                ShikhiRoot(session = session, rootViewModel = rootViewModel)
            }
        }
    }
}
