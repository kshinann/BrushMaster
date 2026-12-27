package com.brushmaster.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.brushmaster.app.ui.BrushMasterApp
import com.brushmaster.app.ui.loadLibrary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Load the character library before the UI so all 100 levels are ready (about 1 MB, a few tens of ms).
        loadLibrary(applicationContext)
        setContent { BrushMasterApp() }
    }
}
