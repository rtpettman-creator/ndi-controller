package com.example.ndicontroller.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties

// Bright enough to read on the dark dialog (the theme's primary colour is dark slate).
@Composable
private fun buttonText() = ButtonDefaults.textButtonColors(contentColor = Color(0xFFE8B923))

@Composable
private fun Body(text: String, bold: Boolean = false) {
    Text(text, fontSize = 13.sp, fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal)
}

/** Shown on first launch; the app is unusable until accepted. */
@Composable
fun TermsDialog(onAccept: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text("Terms of use") },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                Body(LegalText.TERMS)
                Body("\n" + LegalText.COPYRIGHT)
                Body("\n" + LegalText.NDI_TRADEMARK, bold = true)
            }
        },
        confirmButton = { TextButton(onClick = onAccept, colors = buttonText()) { Text("Accept") } },
        dismissButton = { TextButton(onClick = onDecline, colors = buttonText()) { Text("Exit") } },
    )
}

/** About box: version, NDI trademark and copyright, terms, and the bundled third-party licence files. */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
    }
    fun asset(name: String) = runCatching {
        context.assets.open(name).bufferedReader().use { it.readText() }
    }.getOrDefault("(notice file missing from this build)")
    val ndiLicenses = remember { asset("ndi_licenses.txt") }
    val bonjour = remember { asset("ndi_bonjour_license.txt") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("NDI Controller $version") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Body(LegalText.NDI_TRADEMARK, bold = true)
                Body("\n" + LegalText.COPYRIGHT)
                Body("\nTerms of use", bold = true)
                Body(LegalText.TERMS)
                Body("\nNDI notices and third-party licences", bold = true)
                Body(ndiLicenses)
                Body("\n" + bonjour)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, colors = buttonText()) { Text("Close") } },
    )
}
