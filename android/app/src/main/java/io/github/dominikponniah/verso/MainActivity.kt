package io.github.dominikponniah.verso

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.dominikponniah.verso.data.AccountStore
import io.github.dominikponniah.verso.data.Library
import io.github.dominikponniah.verso.ui.Root
import io.github.dominikponniah.verso.upload.Ledger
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
                    else -> {
                        val library = remember(current) { Library(applicationContext, current) }
                        DisposableEffect(library) { onDispose { library.close() } }
                        Root(library, onSignOut = { library.forget(); Ledger.forget(applicationContext); store.clear(); account = null })
                    }
                }
            }
        }
    }
}
