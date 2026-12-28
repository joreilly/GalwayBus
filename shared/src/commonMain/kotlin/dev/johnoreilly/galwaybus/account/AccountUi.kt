package dev.johnoreilly.galwaybus.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.johnoreilly.galwaybus.GalwayBusViewModel
import galwaybus.shared.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Top bar button for the account sheet, which Settings is reached from too: the user's photo when signed in. */
@Composable
internal fun AccountButton(viewModel: GalwayBusViewModel, onClick: () -> Unit) {
    val account by viewModel.account.collectAsStateWithLifecycle()
    val description = stringResource(Res.string.cd_account_and_settings)
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = description }) {
        val signedIn = account
        if (signedIn == null) Icon(Icons.Outlined.AccountCircle, contentDescription = null)
        else AccountPhoto(signedIn, viewModel.accountPhoto, 32.dp)
    }
}

/** The user's photo, or their initial while it loads and when there isn't one. */
@Composable
private fun AccountPhoto(account: Account, photo: ImageBitmap?, size: Dp) {
    val modifier = Modifier.size(size).clip(CircleShape)
    if (photo != null) {
        Image(photo, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Text(
                account.initial,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Medium,
                fontSize = (size.value * 0.45f).sp
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountSheet(viewModel: GalwayBusViewModel, onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    val account by viewModel.account.collectAsStateWithLifecycle()
    var managing by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            val signedIn = account
            when {
                signedIn == null -> {
                    SideEffect { managing = false }
                    SignedOut(viewModel)
                }
                managing -> {
                    ManageAccount(viewModel, onBack = { managing = false })
                    return@Column
                }
                else -> SignedIn(viewModel, signedIn)
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SheetRow(Icons.Filled.Settings, stringResource(Res.string.settings), onClick = onOpenSettings)
            if (signedIn != null) {
                SheetRow(Icons.Filled.ManageAccounts, stringResource(Res.string.manage_account)) { managing = true }
                SheetRow(
                    Icons.AutoMirrored.Filled.Logout,
                    stringResource(Res.string.sign_out),
                    enabled = !viewModel.accountBusy,
                    onClick = viewModel::signOut
                )
            }
        }
    }
}

@Composable
private fun SignedOut(viewModel: GalwayBusViewModel) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Text(stringResource(Res.string.account_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(Res.string.account_why),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        GoogleSignInButton(busy = viewModel.accountBusy, onClick = viewModel::signIn)
        AccountErrorText(viewModel)
    }
}

@Composable
private fun SignedIn(viewModel: GalwayBusViewModel, account: Account) {
    val favourites by viewModel.favourites.collectAsStateWithLifecycle()
    val synced by viewModel.favouritesSynced.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccountPhoto(account, viewModel.accountPhoto, 56.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                account.name?.let {
                    Text(it, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                account.email?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    when {
                        !synced -> stringResource(Res.string.waiting_to_sync)
                        favourites.isEmpty() -> stringResource(Res.string.no_saved_stops)
                        else -> pluralStringResource(Res.plurals.stops_synced, favourites.size, favourites.size)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        AccountErrorText(viewModel)
    }
}

/** Deleting is kept a step away from signing out, with room to say what goes and what stays. */
@Composable
private fun ManageAccount(viewModel: GalwayBusViewModel, onBack: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.cd_back))
        }
        Text(stringResource(Res.string.manage_account), style = MaterialTheme.typography.titleMedium)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(stringResource(Res.string.manage_account_body), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = { confirming = true },
            enabled = !viewModel.accountBusy,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
        ) {
            Text(stringResource(Res.string.delete_account))
        }
        AccountErrorText(viewModel)
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(Res.string.delete_account_title)) },
            text = { Text(stringResource(Res.string.delete_account_body)) },
            confirmButton = {
                TextButton(
                    onClick = { confirming = false; viewModel.deleteAccount() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(Res.string.continue_with_google))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(Res.string.cancel)) }
            }
        )
    }
}

/** On the empty My stops screen, mostly for someone who has just got a new phone. */
@Composable
internal fun RestoreStopsPrompt(viewModel: GalwayBusViewModel) {
    val account by viewModel.account.collectAsStateWithLifecycle()
    if (!viewModel.accountsSupported || account != null) return
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(32.dp))
        Text(
            stringResource(Res.string.used_before),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        GoogleSignInButton(busy = viewModel.accountBusy, onClick = viewModel::signIn)
        AccountErrorText(viewModel)
    }
}

/** Colours, logo and spacing are set by Google's branding guidelines, not the app's theme. */
@Composable
private fun GoogleSignInButton(busy: Boolean, onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.isDark()
    val content = if (dark) Color(0xFFE3E3E3) else Color(0xFF1F1F1F)
    Surface(
        onClick = onClick,
        enabled = !busy,
        shape = CircleShape,
        color = if (dark) Color(0xFF131314) else Color.White,
        contentColor = content,
        border = BorderStroke(1.dp, if (dark) Color(0xFF8E918F) else Color(0xFF747775))
    ) {
        Row(Modifier.heightIn(min = 40.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = content, strokeWidth = 2.dp)
            else Image(painterResource(Res.drawable.google_g), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(Res.string.sign_in_google), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private fun Color.isDark() = red + green + blue < 1.5f

@Composable
private fun AccountErrorText(viewModel: GalwayBusViewModel) {
    val error = viewModel.accountError ?: return
    Text(
        stringResource(
            when (error) {
                AccountError.OFFLINE -> Res.string.account_offline
                AccountError.SIGN_IN -> Res.string.sign_in_failed
                AccountError.SIGN_OUT -> Res.string.sign_out_failed
                AccountError.DELETE -> Res.string.delete_account_failed
            }
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
