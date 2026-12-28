package com.voicall.voicecall.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.ProfileBody
import com.voicall.voicecall.data.TokenStore
import com.voicall.voicecall.data.AppCache
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val ctx = LocalContext.current
    val store = remember { TokenStore(ctx.applicationContext) }
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var photoUrl by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val jwt = store.read()
        if (jwt == null) {
            error = "Not logged in"
            loading = false
            return@LaunchedEffect
        }

        // If cache already has profile, show immediately
        if (AppCache.profileLoaded) {
            name = AppCache.profileName ?: ""
            phone = AppCache.profilePhone ?: ""
            photoUrl = AppCache.profilePhotoUrl
            loading = false
        }

        if (AppCache.profileIsFresh()) {
            loading = false
            return@LaunchedEffect
        }

        // Silent refresh in background
        try {
            val res = ApiClient.api.getMe("Bearer $jwt")
            val body = res.body()
            if (res.isSuccessful && body != null) {
                name = body.user.name ?: ""
                phone = body.user.phone
                photoUrl = body.user.photoUrl
                AppCache.profileName = body.user.name
                AppCache.profilePhone = body.user.phone
                AppCache.profilePhotoUrl = body.user.photoUrl
                AppCache.markProfileLoaded()
            }
        } catch (_: Exception) { }
        loading = false
    }

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploading = true
        error = null
        scope.launch {
            try {
                val jwt = store.read() ?: run {
                    error = "Not logged in"
                    uploading = false
                    return@launch
                }
                val bytes = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } ?: run {
                    error = "Couldn't read image"
                    uploading = false
                    return@launch
                }
                if (bytes.size > 2 * 1024 * 1024) {
                    error = "Avatar must be 2 MB or smaller"
                    uploading = false
                    return@launch
                }
                val mimeType = ctx.contentResolver.getType(uri) ?: "image/jpeg"
                if (mimeType !in setOf("image/jpeg", "image/png", "image/webp")) {
                    error = "Choose a JPEG, PNG, or WebP image"
                    uploading = false
                    return@launch
                }
                val extension = when (mimeType) {
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    else -> "jpg"
                }
                val requestBody = bytes.toRequestBody(mimeType.toMediaType())
                val part = MultipartBody.Part.createFormData("file", "avatar.$extension", requestBody)
                val res = ApiClient.api.uploadAvatar("Bearer $jwt", part)
                val body = res.body()
                if (res.isSuccessful && body != null) {
                    photoUrl = body.photoUrl
                    AppCache.profilePhotoUrl = body.photoUrl
                } else {
                    error = "Upload failed (${res.code()})"
                }
            } catch (e: Exception) {
                error = "Upload error: ${e.message}"
            } finally {
                uploading = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit profile") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (loading) {
                CircularProgressIndicator()
                return@Column
            }

            Box(
                modifier = Modifier.size(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                Avatar(
                    name = name.ifBlank { "?" },
                    photoUrl = photoUrl,
                    size = 120.dp,
                    expandable = true,
                )
                if (uploading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(48.dp),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            TextButton(
                onClick = {
                    pickLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                enabled = !uploading && !saving,
            ) {
                Text(if (photoUrl == null) "Add photo" else "Change photo")
            }

            Spacer(Modifier.height(24.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Your name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = !saving,
            )
            Spacer(Modifier.height(16.dp))

            Text(
                "Phone: $phone",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Phone number can't be changed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    saving = true
                    error = null
                    scope.launch {
                        val jwt = store.read()
                        if (jwt == null) {
                            error = "Not logged in"
                            saving = false
                            return@launch
                        }
                        try {
                            val res = ApiClient.api.updateProfile(
                                "Bearer $jwt",
                                ProfileBody(name.trim()),
                            )
                            if (res.isSuccessful) {
                                AppCache.profileName = name.trim()
                                AppCache.markProfileLoaded()
                                onSaved()
                            } else {
                                error = "Couldn't save (${res.code()})"
                            }
                        } catch (e: Exception) {
                            error = "Network error: ${e.message}"
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = name.trim().length >= 2 && !saving && !uploading,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (saving) CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                ) else Text("Save")
            }

            if (error != null) {
                Spacer(Modifier.height(12.dp))
                Text(error!!, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}