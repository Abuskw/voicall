package com.voicall.voicecall.ui.navigation
import com.voicall.voicecall.data.EventsClient
import com.voicall.voicecall.BuildConfig
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import com.google.firebase.messaging.FirebaseMessaging
import com.voicall.voicecall.CallViewModel
import com.voicall.voicecall.data.ApiClient
import com.voicall.voicecall.data.AppCache
import com.voicall.voicecall.data.AuthState
import com.voicall.voicecall.data.DeviceBody
import com.voicall.voicecall.data.TokenStore
import com.voicall.voicecall.data.PersistentCache
import com.voicall.voicecall.ui.screens.BatteryGuideScreen
import com.voicall.voicecall.ui.screens.BlockedScreen
import com.voicall.voicecall.ui.screens.ContactDetailScreen
import com.voicall.voicecall.ui.screens.DataUsageScreen
import com.voicall.voicecall.ui.screens.DeleteAccountScreen
import com.voicall.voicecall.ui.screens.MainScaffold
import com.voicall.voicecall.ui.screens.OtpScreen
import com.voicall.voicecall.ui.screens.PermissionsScreen
import com.voicall.voicecall.ui.screens.PhoneScreen
import com.voicall.voicecall.ui.screens.ProfileEditScreen
import com.voicall.voicecall.ui.screens.ProfileScreen
import com.voicall.voicecall.ui.screens.TermsScreen
import com.voicall.voicecall.ui.screens.WelcomeScreen
import com.voicall.voicecall.data.CrashLogger
private object Routes {
    const val Welcome = "welcome"
    const val Phone = "phone"
    const val Otp = "otp/{phone}"
    const val Profile = "profile/{token}"
    const val Permissions = "permissions"
    const val Home = "home"
    const val ProfileEdit = "profileEdit"
    const val Blocked = "blocked"
    const val DeleteAccount = "deleteAccount"
    const val DataUsage = "dataUsage"
    const val BatteryGuide = "batteryGuide"
    const val Terms = "terms"
    const val ContactDetail = "contactDetail/{userId}/{userName}/{photoUrl}"
}

@Composable
fun NavGraph() {
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { TokenStore(ctx.applicationContext) }

    var startRoute by remember { mutableStateOf<String?>(null) }

    val loggedOut by AuthState.loggedOut.collectAsState()
    LaunchedEffect(loggedOut) {
        if (loggedOut) {
            EventsClient.disconnect()
            CallViewModel.resetToIdle()
            CallViewModel.setToken(null)
            AppCache.clear()
            AuthState.reset()
            nav.navigate(Routes.Welcome) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    LaunchedEffect(Unit) {
        val jwt = store.read()
        if (jwt == null) {
            CrashLogger.log("NavGraph: no token → Welcome")
            startRoute = Routes.Welcome

            return@LaunchedEffect
        }
        var shouldLogout = false
        try {
            val fcmToken = FirebaseMessaging.getInstance().token.await()
            if (!fcmToken.isNullOrBlank()) {
                val previousFcmToken = store.readFcmToken()
                val res = ApiClient.api.registerDevice(
                    "Bearer $jwt",
                    DeviceBody(
                        fcmToken,
                        isLogin = false,
                        previousFcmToken = previousFcmToken,
                    ),
                )
                val body = res.body()
                CrashLogger.log("startup: device check code=${res.code()} loggedOut=${body?.loggedOut}")
                if (body?.loggedOut == true || res.code() == 401) {

                    shouldLogout = true
                } else if (res.isSuccessful && body?.ok == true) {
                    store.saveFcmToken(fcmToken)
                }
            }
        } catch (_: Exception) {  }
        if (shouldLogout) {
            CrashLogger.log("startup: logout forced → Welcome")
            store.clear()
            startRoute = Routes.Welcome
        } else {
            CallViewModel.setToken(jwt)
            EventsClient.connect(jwt, BuildConfig.API_BASE_URL)
            startRoute = Routes.Home
        }
    }

    if (startRoute == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

     suspend fun goAfterLogin(token: String, userId: String) {
        store.save(token)
        store.saveUserId(userId)
        CallViewModel.setToken(token)
        try {
            val fcmToken = FirebaseMessaging.getInstance().token.await()
            if (!fcmToken.isNullOrBlank()) {
                val response = ApiClient.api.registerDevice(
                    "Bearer $token",
                    DeviceBody(fcmToken, isLogin = true),
                )
                if (response.isSuccessful && response.body()?.ok == true) {
                    store.saveFcmToken(fcmToken)
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("FCM_REG", "Failed", e)
        }

        // Connect WebSocket after device registration (so old device gets kicked first)
        EventsClient.connect(token, BuildConfig.API_BASE_URL)

        var hasName = false
        try {
            val meRes = ApiClient.api.getMe("Bearer $token")
            val body = meRes.body()
            if (meRes.isSuccessful && body != null) {
                hasName = !body.user.name.isNullOrBlank()
                AppCache.profileName = body.user.name
                AppCache.profilePhone = body.user.phone
                AppCache.profilePhotoUrl = body.user.photoUrl
                AppCache.profileLoaded = true
            }
        } catch (_: Exception) { }

        if (hasName) {
            nav.navigate(Routes.Home) {
                popUpTo(Routes.Welcome) { inclusive = true }
            }
        } else {
            nav.navigate("profile/$token") {
                popUpTo(Routes.Welcome) { inclusive = true }
            }
        }
    }

    NavHost(navController = nav, startDestination = startRoute!!) {

        composable(Routes.Welcome) {
            WelcomeScreen(onContinue = { nav.navigate(Routes.Phone) })
        }

        composable(Routes.Phone) {
            PhoneScreen(onOtpSent = { phone -> nav.navigate("otp/$phone") })
        }

        composable(
            Routes.Otp,
            arguments = listOf(navArgument("phone") { type = NavType.StringType }),
        ) { entry ->
            val phone = entry.arguments?.getString("phone").orEmpty()
            OtpScreen(
                phone = phone,
                onResult = { result ->
                    if (result.token != null) {
                        scope.launch {
                            goAfterLogin(result.token, result.userId.orEmpty())
                        }
                    }
                },
                onChangePhone = { nav.popBackStack() },
            )
        }

        composable(
            Routes.Profile,
            arguments = listOf(navArgument("token") { type = NavType.StringType }),
        ) { entry ->
            val token = entry.arguments?.getString("token").orEmpty()
            ProfileScreen(token = token, onSaved = { nav.navigate(Routes.Permissions) })
        }

        composable(Routes.Permissions) {
            PermissionsScreen(onAllGranted = {
                nav.navigate(Routes.Home) {
                    popUpTo(Routes.Welcome) { inclusive = true }
                }
            })
        }

        composable(Routes.Home) {
            MainScaffold(
                onLogout = {
                    scope.launch {
                        val jwt = store.read()
                        store.clear()
                        EventsClient.disconnect()
                        CallViewModel.resetToIdle()
                        CallViewModel.setToken(null)
                        AppCache.clear()
                        if (jwt != null) {
                            try {
                                val fcmToken = FirebaseMessaging.getInstance().token.await()
                                if (!fcmToken.isNullOrBlank()) {
                                    ApiClient.api.deleteDevice(
                                        "Bearer $jwt",
                                        DeviceBody(fcmToken),
                                    )
                                }
                            } catch (_: Exception) { }
                        }
                        nav.navigate(Routes.Welcome) {
                            popUpTo(Routes.Home) { inclusive = true }
                        }
                    }

                },
                onEditProfile = { nav.navigate(Routes.ProfileEdit) },
                onBlocked = { nav.navigate(Routes.Blocked) },
                onDeleteAccount = { nav.navigate(Routes.DeleteAccount) },
                onDataUsage = { nav.navigate(Routes.DataUsage) },
                onBatteryGuide = { nav.navigate(Routes.BatteryGuide) },
                onTerms = { nav.navigate(Routes.Terms) },
                onCall = { calleeId, calleeName, calleePhotoUrl ->
                    CallViewModel.startCall(calleeId, calleeName, calleePhotoUrl)
                },
                onContactDetail = { userId, userName, photoUrl ->
                    val encodedName = Uri.encode(userName)
                    val encodedPhoto = Uri.encode(photoUrl ?: "")
                    nav.navigate("contactDetail/$userId/$encodedName/$encodedPhoto")
                },
            )
        }
        composable(Routes.ProfileEdit) {
            ProfileEditScreen(
                onBack = { nav.popBackStack() },
                onSaved = { nav.popBackStack() },
            )
        }
        composable(Routes.Blocked) {
            BlockedScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.DeleteAccount) {
            DeleteAccountScreen(
                onBack = { nav.popBackStack() },
                onDeleted = {
                    CallViewModel.resetToIdle()
                    CallViewModel.setToken(null)
                    AppCache.clear()
                    nav.navigate(Routes.Welcome) {
                        popUpTo(0) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.DataUsage) {
            DataUsageScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.BatteryGuide) {
            BatteryGuideScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.Terms) {
            TermsScreen(onBack = { nav.popBackStack() })
        }
        composable(
            Routes.ContactDetail,
            arguments = listOf(
                navArgument("userId") { type = NavType.StringType },
                navArgument("userName") { type = NavType.StringType },
                navArgument("photoUrl") { type = NavType.StringType },
            ),
        ) { entry ->
            val userId = entry.arguments?.getString("userId").orEmpty()
            val userName = entry.arguments?.getString("userName").orEmpty()
            val rawPhoto = entry.arguments?.getString("photoUrl").orEmpty()
            val photoUrl = if (rawPhoto.isBlank()) null else Uri.decode(rawPhoto)
            ContactDetailScreen(
                userId = userId,
                userName = userName,
                photoUrl = photoUrl,
                onBack = { nav.popBackStack() },
                onCall = { CallViewModel.startCall(userId, userName, photoUrl) },
            )
        }
    }
}