package com.voicall.voicecall.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.voicall.voicecall.data.ContactsHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddContactDialog(
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val ctx = LocalContext.current

    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var needsPermission by remember { mutableStateOf(false) }

    // Only WRITE_CONTACTS — READ_CONTACTS was already granted at onboarding
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            needsPermission = false
            // Permission granted → complete the save
            doSave(ctx, name, phone, onSaved, { error = it })
        } else {
            error = "Permission denied. Open Settings to enable."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add contact") },
        text = {
            Column {
                Text(
                    "Save this person to your phone book. They'll appear in People if they're on Voicall.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { c -> c.isDigit() || c == '+' } },
                    label = { Text("Phone number") },
                    placeholder = { Text("08012345678") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (error != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(error!!, color = MaterialTheme.colorScheme.error)
                }

                if (needsPermission) {
                    Spacer(Modifier.height(12.dp))
                    TextButton(
                        onClick = {
                            ctx.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:${ctx.packageName}"),
                                )
                            )
                        },
                    ) {
                        Text("Open Settings")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isBlank() || phone.length < 10) {
                        error = "Enter name and phone number"
                        return@TextButton
                    }

                    // Contextual permission request — only when user taps Save
                    val hasWrite = ContextCompat.checkSelfPermission(
                        ctx, Manifest.permission.WRITE_CONTACTS,
                    ) == PackageManager.PERMISSION_GRANTED

                    if (!hasWrite) {
                        needsPermission = true
                        permissionLauncher.launch(Manifest.permission.WRITE_CONTACTS)
                        return@TextButton
                    }

                    doSave(ctx, name, phone, onSaved, { error = it })
                },
                enabled = name.isNotBlank() && phone.length >= 10,
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun doSave(
    ctx: android.content.Context,
    name: String,
    phone: String,
    onSaved: () -> Unit,
    onError: (String) -> Unit,
) {
    try {
        val result = ContactsHelper.writeContact(ctx, name.trim(), phone)
        when (result) {
            "SAVED" -> {
                Toast.makeText(ctx, "Saved to contacts", Toast.LENGTH_SHORT).show()
                onSaved()
            }
            "EXISTS" -> {
                onError("This number is already in your contacts.")
            }
            else -> {
                onError("Couldn't save. Try again.")
            }
        }
    } catch (e: Exception) {
        android.util.Log.e("CONTACTS", "doSave failed", e)
        onError("Couldn't save: ${e.message}")
    }
}