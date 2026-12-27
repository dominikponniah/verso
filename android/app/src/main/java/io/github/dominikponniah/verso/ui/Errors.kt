package io.github.dominikponniah.verso.ui

import android.content.res.Resources
import io.github.dominikponniah.verso.R
import uniffi.verso_bridge.BridgeException
import uniffi.verso_bridge.SignInRefusal

/** A failure in the person's words: the bridge gives the kind, each app its own text. */
fun Resources.describe(error: Throwable): String = when (error) {
    is BridgeException.NotAuthenticated -> getString(R.string.error_signed_out)
    is BridgeException.ServerUnreachable -> getString(R.string.error_unreachable) +
        if (error.reason.isEmpty()) "" else "\n${error.reason}"
    is BridgeException.Busy -> getString(R.string.error_busy)
    is BridgeException.NotPermitted -> getString(R.string.error_permission, error.permission ?: "?")
    is BridgeException.UntrustedCertificate -> getString(R.string.error_certificate)
    is BridgeException.Failed -> getString(R.string.error_other, error.detail)
    is BridgeException.Refused -> getString(R.string.error_other, "HTTP ${error.status} ${error.reason}")
    is BridgeException.SignIn -> when (val refusal = error.refusal) {
        is SignInRefusal.Address -> getString(R.string.error_address) + "\n${refusal.detail}"
        is SignInRefusal.TooOld -> getString(R.string.error_too_old, refusal.version, refusal.minimum)
        is SignInRefusal.WrongPassword -> getString(R.string.error_wrong_password)
        is SignInRefusal.NoPasswords -> getString(R.string.error_no_passwords)
        is SignInRefusal.KeyRefused -> getString(R.string.error_key)
        else -> getString(R.string.error_other, refusal.toString())
    }
    else -> getString(R.string.error_other, error.javaClass.simpleName)
}
