package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import coil.compose.AsyncImage
import com.example.R
import com.example.core.AppConfig
import com.example.core.NigeriaLocations
import com.example.data.PendingSignupProfile
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldGreen
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type received.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google credentials found on device: ${e.message}", e)
            onAuthError("No Google account found on this device. Add a Google account in Settings and try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed. Please try again.")
        }
    }
}

fun performSignOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

private enum class AuthTab(val label: String, val testTag: String) {
    LOGIN("Log In", "auth_tab_login"),
    SIGNUP("Sign Up", "auth_tab_signup"),
}

private data class RoleOption(
    val code: String,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val testTag: String,
)

private val roleOptions = listOf(
    RoleOption("CUSTOMER", "Customer", "Book services & food", Icons.Default.Person, "signup_role_customer"),
    RoleOption("PROVIDER", "Provider", "Offer skills & get hired", Icons.Default.Handyman, "signup_role_provider"),
    RoleOption("BUSINESS_OWNER", "Business", "Manage team & storefront", Icons.Default.Storefront, "signup_role_business"),
)

@Composable
fun AuthScreen(
    onPrepareSignup: (PendingSignupProfile?) -> Unit = {},
    onAuthSuccess: () -> Unit = {},
    onAuthReset: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var activeTab by remember { mutableStateOf(AuthTab.LOGIN) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Sign Up onboarding profile state (saved to Firestore users/{uid} immediately after Google Sign-In)
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var selectedState by remember { mutableStateOf(NigeriaLocations.DEFAULT_STATE) }
    var selectedArea by remember { mutableStateOf(NigeriaLocations.DEFAULT_AREA) }
    var selectedLat by remember { mutableStateOf<Double?>(9.0765) }
    var selectedLng by remember { mutableStateOf<Double?>(7.3986) }
    var selectedIsGps by remember { mutableStateOf(false) }
    var selectedRole by remember { mutableStateOf("CUSTOMER") }
    var selectedCategory by remember { mutableStateOf(AppConfig.categoryGroups.first().title) }
    var whatYouDo by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var showLocationPicker by remember { mutableStateOf(false) }

    if (showLocationPicker) {
        NigeriaLocationPickerDialog(
            currentState = selectedState,
            currentArea = selectedArea,
            onSelect = { state, area, lat, lng, isGps ->
                selectedState = state
                selectedArea = area
                selectedLat = lat
                selectedLng = lng
                selectedIsGps = isGps
            },
            onDismiss = { showLocationPicker = false },
        )
    }

    fun launchGoogleAuth(pendingProfile: PendingSignupProfile?) {
        errorMsg = null
        isLoading = true
        onPrepareSignup(pendingProfile)
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                errorMsg = msg
                onAuthReset()
            },
            scope = scope,
            onAuthCancelled = {
                isLoading = false
                onAuthReset()
            },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepNavy, DeepNavySurface)))
            .safeDrawingPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Hero Header Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(24.dp))
            ) {
                val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_auth_hero) else null
                AsyncImage(
                    model = R.drawable.img_auth_hero,
                    contentDescription = "Service Marketplace across Nigeria",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    DeepNavy.copy(alpha = 0.25f),
                                    DeepNavy.copy(alpha = 0.88f),
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        color = ElectricBlue.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = EmeraldGreen,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Nigeria • 36 States & FCT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                    Text(
                        text = AppConfig.DEFAULT_BRAND_NAME,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Text(
                        text = "Services, custom jobs, food & dispatch in one account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Trust strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AuthTrustItem(Icons.Default.Verified, "Verified Pros")
                AuthTrustItem(Icons.Default.LocationOn, "774 LGAs")
                AuthTrustItem(Icons.Default.Shield, "Google Secured")
            }

            Spacer(Modifier.height(18.dp))

            // Main Log In / Sign Up Surface Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    PrimaryTabRow(
                        selectedTabIndex = activeTab.ordinal,
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AuthTab.entries.forEach { tab ->
                            Tab(
                                selected = activeTab == tab,
                                onClick = {
                                    errorMsg = null
                                    activeTab = tab
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag(tab.testTag),
                                text = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (activeTab == tab) FontWeight.Bold else FontWeight.Medium,
                                    )
                                },
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    errorMsg?.let { msg ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = msg,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "auth_tab_content",
                    ) { tab ->
                        if (tab == AuthTab.LOGIN) {
                            LoginTabContent(
                                isLoading = isLoading,
                                onLoginClick = { launchGoogleAuth(null) },
                                onSwitchToSignUp = {
                                    errorMsg = null
                                    activeTab = AuthTab.SIGNUP
                                },
                            )
                        } else {
                            SignUpTabContent(
                                fullName = fullName,
                                onFullNameChange = { fullName = it },
                                phone = phone,
                                onPhoneChange = { phone = it },
                                locationLabel = NigeriaLocations.formatLabel(selectedArea, selectedState),
                                isGpsLocation = selectedIsGps,
                                onPickLocation = { showLocationPicker = true },
                                selectedRole = selectedRole,
                                onSelectRole = { selectedRole = it },
                                selectedCategory = selectedCategory,
                                onSelectCategory = { selectedCategory = it },
                                whatYouDo = whatYouDo,
                                onWhatYouDoChange = { whatYouDo = it },
                                bio = bio,
                                onBioChange = { bio = it },
                                isLoading = isLoading,
                                onSignUpClick = {
                                    val trimmedName = fullName.trim()
                                    val rawDigits = phone.filter { it.isDigit() }
                                    val needsOccupation = selectedRole in listOf("PROVIDER", "BUSINESS_OWNER")
                                    when {
                                        trimmedName.length < 2 -> {
                                            errorMsg = "Please enter your full name (at least 2 characters)."
                                        }
                                        phone.isNotBlank() && rawDigits.length < 10 -> {
                                            errorMsg = "Please enter a valid Nigerian phone number (e.g. 0803 123 4567) or leave it blank."
                                        }
                                        needsOccupation && whatYouDo.trim().length < 3 -> {
                                            errorMsg = "Please tell customers what you do (e.g. Licensed Plumber, Private Chef)."
                                        }
                                        else -> {
                                            launchGoogleAuth(
                                                PendingSignupProfile(
                                                    fullName = trimmedName,
                                                    phone = phone,
                                                    state = selectedState,
                                                    area = selectedArea,
                                                    role = selectedRole,
                                                    category = selectedCategory,
                                                    headline = whatYouDo.trim(),
                                                    bio = bio.trim(),
                                                    latitude = selectedLat,
                                                    longitude = selectedLng,
                                                    isGps = selectedIsGps,
                                                )
                                            )
                                        }
                                    }
                                },
                                onSwitchToLogin = {
                                    errorMsg = null
                                    activeTab = AuthTab.LOGIN
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "One verified account lets you switch anytime between Customer, Service Provider, and Business modes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun LoginTabContent(
    isLoading: Boolean,
    onLoginClick: () -> Unit,
    onSwitchToSignUp: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Welcome back",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Log in with your verified Google account to access your bookings, job requests, messages, and earnings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Passwordless Google verification",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Sign in securely without remembering another password.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Button(
            onClick = onLoginClick,
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("google_login_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricBlue,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text("Logging in…", style = MaterialTheme.typography.labelLarge)
            } else {
                Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Continue with Google", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Only Google Sign-In is enabled on this backend right now. Email & password login requires enabling Email/Password Auth in the Firebase Console.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "New here?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = onSwitchToSignUp,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("switch_to_signup_button"),
            ) {
                Text("Create an account", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SignUpTabContent(
    fullName: String,
    onFullNameChange: (String) -> Unit,
    phone: String,
    onPhoneChange: (String) -> Unit,
    locationLabel: String,
    isGpsLocation: Boolean,
    onPickLocation: () -> Unit,
    selectedRole: String,
    onSelectRole: (String) -> Unit,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit,
    whatYouDo: String,
    onWhatYouDoChange: (String) -> Unit,
    bio: String,
    onBioChange: (String) -> Unit,
    isLoading: Boolean,
    onSignUpClick: () -> Unit,
    onSwitchToLogin: () -> Unit,
) {
    val formattedPhone = remember(phone) { AppConfig.formatNigerianPhone(phone) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    val isProviderOrBusiness = selectedRole in listOf("PROVIDER", "BUSINESS_OWNER")

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Create your account",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Set up your profile and location, then verify with Google.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedTextField(
            value = fullName,
            onValueChange = { onFullNameChange(it.take(100)) },
            label = { Text("Full name") },
            placeholder = { Text("e.g. Amina Bello") },
            leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("signup_name_input"),
            shape = RoundedCornerShape(12.dp),
        )

        OutlinedTextField(
            value = phone,
            onValueChange = { onPhoneChange(it.take(18)) },
            label = { Text("Nigerian phone number (optional)") },
            placeholder = { Text("0803 123 4567") },
            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
            supportingText = if (phone.isNotBlank() && formattedPhone.startsWith("+234")) {
                { Text("Saved as $formattedPhone") }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("signup_phone_input"),
            shape = RoundedCornerShape(12.dp),
        )

        // State & LGA Selector
        OutlinedCard(
            onClick = onPickLocation,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("signup_location_button"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    if (isGpsLocation) Icons.Default.MyLocation else Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "State & LGA / Area",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = locationLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Choose location",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Role selection
        Text(
            text = "How will you start?",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            roleOptions.forEach { option ->
                val isSelected = selectedRole == option.code
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 78.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectRole(option.code) }
                        .testTag(option.testTag),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            option.icon,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = option.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        // What you do section (category + headline + short description)
        Text(
            text = if (isProviderOrBusiness) "What service do you offer?" else "What do you do? (optional)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedCard(
                onClick = { categoryMenuExpanded = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("signup_category_button"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Category, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Service Category",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = selectedCategory,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose category")
                }
            }
            DropdownMenu(
                expanded = categoryMenuExpanded,
                onDismissRequest = { categoryMenuExpanded = false },
            ) {
                AppConfig.categoryGroups.forEach { group ->
                    DropdownMenuItem(
                        text = { Text(group.title) },
                        onClick = {
                            onSelectCategory(group.title)
                            categoryMenuExpanded = false
                        },
                    )
                }
            }
        }

        OutlinedTextField(
            value = whatYouDo,
            onValueChange = { onWhatYouDoChange(it.take(140)) },
            label = { Text(if (isProviderOrBusiness) "What you do *" else "Occupation / what you do") },
            placeholder = { Text("e.g. Licensed Plumber, Private Chef, Dispatch Rider") },
            leadingIcon = { Icon(Icons.Default.WorkOutline, contentDescription = null) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("signup_occupation_input"),
            shape = RoundedCornerShape(12.dp),
        )

        if (isProviderOrBusiness) {
            OutlinedTextField(
                value = bio,
                onValueChange = { onBioChange(it.take(600)) },
                label = { Text("About your services (optional)") },
                placeholder = { Text("Briefly describe your skills, experience, and areas you cover") },
                minLines = 2,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("signup_bio_input"),
                shape = RoundedCornerShape(12.dp),
            )
        }

        Spacer(Modifier.height(2.dp))

        Button(
            onClick = onSignUpClick,
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("google_signup_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricBlue,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(10.dp))
                Text("Creating account…", style = MaterialTheme.typography.labelLarge)
            } else {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Create Account with Google", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }

        Text(
            text = "Verification uses your Google account (email & password signup requires enabling Email/Password Auth in the Firebase Console).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Already have an account?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = onSwitchToLogin,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("switch_to_login_button"),
            ) {
                Text("Log in", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun AuthTrustItem(icon: ImageVector, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
        )
    }
}
