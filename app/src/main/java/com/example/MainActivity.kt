package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ChatRepository
import com.example.data.FirebaseAiRepository
import com.example.data.NexiaDatabase
import com.example.data.PreferencesRepository
import com.example.firebase.configureAppCheck
import com.example.ui.NexiaScreen
import com.example.ui.NexiaViewModel
import com.example.ui.theme.NexiaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val database = NexiaDatabase.getInstance(applicationContext)
        val chatRepository = ChatRepository(database.chatDao())
        val preferencesRepository = PreferencesRepository(applicationContext)
        val aiRepository = FirebaseAiRepository(applicationContext)

        val viewModel = ViewModelProvider(
            this,
            NexiaViewModel.Factory(
                chatRepository = chatRepository,
                preferencesRepository = preferencesRepository,
                aiRepository = aiRepository,
            ),
        )[NexiaViewModel::class.java]

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.darkTheme) {
                if (uiState.darkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    )
                }
            }

            NexiaTheme(darkTheme = uiState.darkTheme) {
                NexiaScreen(viewModel = viewModel)
            }
        }
    }
}
