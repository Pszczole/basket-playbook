package com.basketplaybook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.basketplaybook.ui.AppNavigation
import com.basketplaybook.ui.theme.BasketPlayBookTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BasketPlayBookTheme {
                AppNavigation()
            }
        }
    }
}
