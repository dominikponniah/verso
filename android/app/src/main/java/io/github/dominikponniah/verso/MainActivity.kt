package io.github.dominikponniah.verso

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.dominikponniah.verso.data.AccountStore
import io.github.dominikponniah.verso.ui.HomeScreen
import io.github.dominikponniah.verso.ui.SignInScreen
import io.github.dominikponniah.verso.ui.VersoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = AccountStore(applicationContext)
        setContent {
            VersoTheme {
                var account by remember { mutableStateOf(store.load()) }
                when (val current = account) {
                    null -> SignInScreen(onSignedIn = { store.save(it); account = it })
                    else -> HomeScreen(current, onSignOut = { store.clear(); account = null })
                }
            }
        }
    }
}
