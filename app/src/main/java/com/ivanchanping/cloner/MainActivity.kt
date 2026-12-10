package com.ivanchanping.cloner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * MainActivity — the app SHELL's only screen (launcher label "Cloner").
 * What it does: shows the centred placeholder text "Cloner (empty shell)". Nothing else.
 * Why it exists: the fresh-code App Cloner equivalent is built under this package; no App Cloner feature is added
 * until REA has mapped that feature's behaviour (see ../../docs/JOURNAL.md, REA stage order).
 * Status: compile/build via GitHub Actions only; not run on a device yet.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                // shellPlaceholderText — plain black text centred on a white screen
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(contentAlignment = Alignment.Center) { Text("Cloner (empty shell)") }
                }
            }
        }
    }
}
