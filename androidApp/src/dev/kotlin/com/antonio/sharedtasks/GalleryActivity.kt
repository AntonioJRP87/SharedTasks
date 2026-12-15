package com.antonio.sharedtasks

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.antonio.sharedtasks.designsystem.gallery.ComponentGallery
import com.antonio.sharedtasks.designsystem.theme.SharedTasksTheme

/** Dev-only entry point: shows every design system component in each state, to check them by hand. */
class GalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            SharedTasksTheme {
                ComponentGallery()
            }
        }
    }
}
