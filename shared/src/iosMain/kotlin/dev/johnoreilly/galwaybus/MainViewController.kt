package dev.johnoreilly.galwaybus

import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import dev.johnoreilly.galwaybus.account.AccountBridge
import dev.johnoreilly.galwaybus.account.IosAccounts

/** [accounts] is null when the app was built without a Firebase project to sign in to. */
fun MainViewController(accounts: AccountBridge?) = ComposeUIViewController {
    App(accounts = remember { accounts?.let(::IosAccounts) })
}
