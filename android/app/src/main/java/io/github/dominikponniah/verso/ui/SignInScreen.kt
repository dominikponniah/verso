package io.github.dominikponniah.verso.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.dominikponniah.verso.R
import io.github.dominikponniah.verso.data.Account
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import uniffi.verso_bridge.probe
import uniffi.verso_bridge.signInWithApiKey
import uniffi.verso_bridge.signInWithPassword

@Composable
fun SignInScreen(onSignedIn: (Account) -> Unit) {
    var server by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var withKey by rememberSaveable { mutableStateOf(false) }
    // Secrets are not saved with the activity's state: they would be written to disk unencrypted.
    var password by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val palette = LocalPalette.current

    val complete = server.isNotBlank() && if (withKey) key.isNotBlank() else email.isNotBlank() && password.isNotEmpty()
    fun submit() {
        if (!complete || busy) return
        busy = true
        failure = null
        scope.launch {
            try {
                // The server check also completes the address and refuses an Immich that is too old.
                val address = probe(server.trim(), null).address
                val signedIn = if (withKey) {
                    signInWithApiKey(address, key, null)
                } else {
                    signInWithPassword(address, email.trim(), password, null)
                }
                onSignedIn(Account(address, signedIn.credential))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                failure = resources.describe(error)
            } finally {
                busy = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(palette.background).safeDrawingPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Label(stringResource(R.string.sign_in_title), Type.largeTitle)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(palette.separator.copy(alpha = 0.12f)).padding(2.dp)) {
            for (option in listOf(false, true)) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(7.dp))
                        .background(if (withKey == option) palette.group else palette.group.copy(alpha = 0f))
                        .clickable { withKey = option }.padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Label(stringResource(if (option) R.string.api_key else R.string.with_password), Type.footnote)
                }
            }
        }
        Group {
            FieldRow(server, { server = it }, stringResource(R.string.server), KeyboardType.Uri, last = false)
            Separator()
            if (withKey) {
                FieldRow(key, { key = it }, stringResource(R.string.api_key), KeyboardType.Password, last = true, ::submit, secret = true)
            } else {
                FieldRow(email, { email = it }, stringResource(R.string.email), KeyboardType.Email, last = false)
                Separator()
                FieldRow(password, { password = it }, stringResource(R.string.password), KeyboardType.Password, last = true, ::submit, secret = true)
            }
        }
        failure?.let { Label(it, Type.footnote, palette.destructive) }
        FilledButton(stringResource(if (busy) R.string.signing_in else R.string.sign_in), enabled = complete && !busy, ::submit)
        Label(stringResource(R.string.unofficial), Type.footnote, palette.secondary)
    }
}
