package com.memodeck.flashcards

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.memodeck.flashcards.ui.MemoDeckApp
import com.memodeck.flashcards.ui.MemoDeckViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MemoDeckViewModel = viewModel()
            MemoDeckApp(vm)
        }
    }
}
