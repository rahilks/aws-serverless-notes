package com.rahil.notes

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rahil.notes.ui.notes.NotesRoute
import com.rahil.notes.ui.notes.NotesViewModel
import com.rahil.notes.ui.theme.NotesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as NotesApplication).repository
        setContent {
            NotesTheme {
                NotesRoute(viewModel = viewModel(factory = NotesViewModel.factory(repository)))
            }
        }
    }
}
