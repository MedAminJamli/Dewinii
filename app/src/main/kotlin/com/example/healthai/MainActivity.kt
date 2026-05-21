package com.example.healthai

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.healthai.data.*
import com.example.healthai.ui.theme.*
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var isTtsInitialized = false
    private var isSpeaking = mutableStateOf(false)

    // Baseline loading tips matching standard medical mindfulness guides
    private val loadingTips = listOf(
        "Deep breathing helps calm physical cardiac stress.",
        "Ensure comfort - sitting upright opens throat airways.",
        "Check preexisting condition checkboxes to refine suggestions.",
        "Your health logs persist locally under patient records.",
        "Always seek direct primary practitioners for formal tests."
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent {
            HealthAITheme {
                MainAppContainer()
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            isTtsInitialized = true
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    fun speak(text: String) {
        if (isTtsInitialized) {
            isSpeaking.value = true
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "HealthAITTS")
        }
    }

    fun stopSpeak() {
        tts?.stop()
        isSpeaking.value = false
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun MainAppContainer() {
        // App Navigation and Authentication States
        var currentScreen by remember { mutableStateOf("login") } // login, register, input, loading, results, history, profile
        var currentUser by remember { mutableStateOf<PatientProfile?>(null) }
        var currentProfileState by remember { mutableStateOf(PatientProfile()) }

        // Saved Checkup History logs List State
        val savedRecords = remember { mutableStateListOf<DiagnosticRecord>() }

        // Symptom checkbox states
        val selectedSymptoms = remember { mutableStateOf(setOf<String>()) }
        var customTextDetails by remember { mutableStateOf("") }

        // Loader quote slider index
        var loadingTipIndex by remember { mutableIntStateOf(0) }

        // Current Screening result
        var lastDiagnosticResult by remember { mutableStateOf<DiagnosticRecord?>(null) }

        // Success banner controllers
        var profileSuccessBanner by remember { mutableStateOf(false) }
        var recordSavedBanner by remember { mutableStateOf(false) }

        // Active screening variables
        var errorMessageInputScreen by remember { mutableStateOf("") }

        // Handle diagnostic submission
        fun triggerDiagnosis() {
            if (selectedSymptoms.value.isEmpty()) {
                errorMessageInputScreen = "Please select at least 1 symptom above."
                return
            }
            errorMessageInputScreen = ""
            currentScreen = "loading"
            loadingTipIndex = (0..4).random()

            val activeProfile = currentUser ?: currentProfileState
            val apiKey = BuildConfig.GEMINI_API_KEY

            diagnoseWithAI(
                symptoms = selectedSymptoms.value.toList(),
                customText = customTextDetails,
                profile = activeProfile,
                apiKey = apiKey,
                onResult = { result ->
                    lastDiagnosticResult = result
                    currentScreen = "results"
                    recordSavedBanner = false
                },
                onError = { err ->
                    Log.e("HealthAI", "Symptom check error: $err")
                    // Fallback to offline rule solver on error
                    diagnoseWithAI(
                        symptoms = selectedSymptoms.value.toList(),
                        customText = customTextDetails,
                        profile = activeProfile,
                        apiKey = "", // empty triggers simulation
                        onResult = { res ->
                            lastDiagnosticResult = res
                            currentScreen = "results"
                            recordSavedBanner = false
                        },
                        onError = {}
                    )
                }
            )
        }

        Scaffold(
            topBar = {
                if (currentScreen != "login" && currentScreen != "register" && currentScreen != "loading") {
                    CenterAlignedTopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = "Logo",
                                    tint = Rose600,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Health AI",
                                    fontWeight = FontWeight.Black,
                                    fontFamily = FontFamily.SansSerif,
                                    color = Slate900,
                                    fontSize = 20.sp
                                )
                            }
                        },
                        actions = {
                            IconButton(onClick = {
                                currentUser = null
                                currentScreen = "login"
                                selectedSymptoms.value = emptySet()
                                customTextDetails = ""
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Logout,
                                    contentDescription = "Log out",
                                    tint = Slate500
                                )
                            }
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = Color.White
                        )
                    )
                }
            },
            bottomBar = {
                if (currentScreen == "input" || currentScreen == "results" || currentScreen == "history" || currentScreen == "profile") {
                    NavigationBar(
                        containerColor = Color.White,
                        tonalElevation = 8.dp
                    ) {
                        NavigationBarItem(
                            selected = currentScreen == "input" || currentScreen == "results",
                            onClick = { currentScreen = "input" },
                            icon = { Icon(Icons.Default.Healing, contentDescription = "Symptom Check") },
                            label = { Text("Symptom Check", fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Blue600,
                                selectedTextColor = Blue600,
                                unselectedIconColor = Slate400,
                                unselectedTextColor = Slate500
                            )
                        )
                        // FIX 1: Replaced Icons.Default.ClipboardList (does not exist) with Icons.Default.History
                        NavigationBarItem(
                            selected = currentScreen == "history",
                            onClick = { currentScreen = "history" },
                            icon = { Icon(Icons.Default.History, contentDescription = "History") },
                            label = { Text("History logs", fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Blue600,
                                selectedTextColor = Blue600,
                                unselectedIconColor = Slate400,
                                unselectedTextColor = Slate500
                            )
                        )
                        NavigationBarItem(
                            selected = currentScreen == "profile",
                            onClick = { currentScreen = "profile" },
                            icon = { Icon(Icons.Default.AccountCircle, contentDescription = "Profile") },
                            label = { Text("My Profile", fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Blue600,
                                selectedTextColor = Blue600,
                                unselectedIconColor = Slate400,
                                unselectedTextColor = Slate500
                            )
                        )
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Slate50)
                    .padding(paddingValues)
            ) {
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(300))
                    },
                    label = "AppScreenTransition"
                ) { screen ->
                    when (screen) {
                        "login" -> LoginScreen(
                            onLoginSuccess = { user ->
                                currentUser = user
                                currentProfileState = user
                                currentScreen = "input"
                            },
                            onRegisterNavigate = { currentScreen = "register" }
                        )
                        "register" -> RegisterScreen(
                            onRegisterSuccess = { user ->
                                currentUser = user
                                currentProfileState = user
                                currentScreen = "input"
                            },
                            onLoginNavigate = { currentScreen = "login" }
                        )
                        "input" -> SymptomInputScreen(
                            selectedSymptoms = selectedSymptoms,
                            customTextDetails = customTextDetails,
                            onCustomDetailsChange = { customTextDetails = it },
                            errorMessage = errorMessageInputScreen,
                            onSubmit = { triggerDiagnosis() }
                        )
                        "loading" -> LoadingScreen(
                            tip = loadingTips[loadingTipIndex]
                        )
                        "results" -> ResultsScreen(
                            result = lastDiagnosticResult,
                            recordSavedBanner = recordSavedBanner,
                            onSaveRecord = {
                                lastDiagnosticResult?.let {
                                    if (!savedRecords.any { rec -> rec.id == it.id }) {
                                        savedRecords.add(0, it)
                                        recordSavedBanner = true
                                    }
                                }
                            },
                            onBackToScreenState = {
                                stopSpeak()
                                currentScreen = "input"
                            },
                            speakText = { text -> speak(text) },
                            stopSpeech = { stopSpeak() }
                        )
                        "history" -> HistoryScreen(
                            savedRecords = savedRecords,
                            onRecordClick = { rec ->
                                lastDiagnosticResult = rec
                                currentScreen = "results"
                                recordSavedBanner = true
                            },
                            onClearAll = { savedRecords.clear() }
                        )
                        "profile" -> ProfileScreen(
                            profile = currentProfileState,
                            onSaveProfile = { updated ->
                                currentProfileState = updated
                                currentUser = updated
                                profileSuccessBanner = true
                            },
                            successBanner = profileSuccessBanner,
                            dismissBanner = { profileSuccessBanner = false }
                        )
                    }
                }
            }
        }
    }

    // ==========================================
    // SCREEN: LOGIN
    // ==========================================
    @Composable
    fun LoginScreen(
        onLoginSuccess: (PatientProfile) -> Unit,
        onRegisterNavigate: () -> Unit
    ) {
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var localError by remember { mutableStateOf("") }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Brand Logo Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 24.dp)
            ) {
                Card(
                    modifier = Modifier.size(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(2.dp, Slate200)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Medical Care",
                            tint = Blue600,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Row {
                    Text("Health ", fontWeight = FontWeight.Black, fontSize = 32.sp, color = Slate900)
                    Text("AI", fontWeight = FontWeight.Normal, fontSize = 32.sp, color = Blue600)
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "Welcome back",
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        color = Slate900,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "ACCESS AI SYMPTOM DIAGNOSTIC SCREENING",
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = Slate500,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 20.dp),
                        textAlign = TextAlign.Center
                    )

                    if (localError.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Rose50),
                            border = BorderStroke(1.dp, Rose100),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp)
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = "Error", tint = Rose600)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(localError, color = Rose600, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Text("Email Address", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500)
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 12.dp),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Blue600,
                            unfocusedBorderColor = Slate200
                        )
                    )

                    Text("Secret Password", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 20.dp),
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Blue600,
                            unfocusedBorderColor = Slate200
                        )
                    )

                    Button(
                        onClick = {
                            if (email.isEmpty() || password.isEmpty()) {
                                localError = "Please enter email and password."
                            } else {
                                onLoginSuccess(
                                    PatientProfile(
                                        name = "Margaret Thompson",
                                        age = 72,
                                        gender = "Female",
                                        email = email,
                                        preexistingConditions = listOf("Hypertension", "Arthritis"),
                                        allergies = "Penicillin"
                                    )
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Blue600),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("LOGIN", fontWeight = FontWeight.Black, fontSize = 16.sp)
                    }

                    TextButton(
                        onClick = onRegisterNavigate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Text("Don't have an account? Register", color = Blue600, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Quick Presets Helper
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Slate200)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Patient Profiles (One-Click Demo)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = Slate500,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Button(
                            onClick = {
                                onLoginSuccess(
                                    PatientProfile(
                                        name = "Margaret Thompson",
                                        age = 72,
                                        gender = "Female",
                                        email = "margaret.health@example.com",
                                        preexistingConditions = listOf("Hypertension", "Arthritis"),
                                        allergies = "Penicillin"
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Slate50),
                            border = BorderStroke(2.dp, Slate200),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Person, contentDescription = "Margaret", tint = Blue600)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Margaret, 72", color = Slate900, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Button(
                            onClick = {
                                onLoginSuccess(
                                    PatientProfile(
                                        name = "Charles Sterling",
                                        age = 81,
                                        gender = "Male",
                                        email = "charles.sterling@example.com",
                                        preexistingConditions = listOf("Diabetes Typ II", "Heart Disease"),
                                        allergies = "Aspirin"
                                    )
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Slate50),
                            border = BorderStroke(2.dp, Slate200),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Person, contentDescription = "Charles", tint = Emerald600)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Charles, 81", color = Slate900, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    // ==========================================
    // SCREEN: REGISTER
    // ==========================================
    @Composable
    fun RegisterScreen(
        onRegisterSuccess: (PatientProfile) -> Unit,
        onLoginNavigate: () -> Unit
    ) {
        var name by remember { mutableStateOf("") }
        var ageStr by remember { mutableStateOf("") }
        var gender by remember { mutableStateOf("Female") }
        var email by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var preexistingText by remember { mutableStateOf("") }
        var allergiesText by remember { mutableStateOf("") }
        var localError by remember { mutableStateOf("") }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            IconButton(
                onClick = onLoginNavigate,
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Slate900)
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "Create Patient Account",
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        color = Slate900,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "START TRACKING HISTORY & ANALYZING SYMPTOMS",
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = Slate500,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 20.dp),
                        textAlign = TextAlign.Center
                    )

                    if (localError.isNotEmpty()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Rose50),
                            border = BorderStroke(1.dp, Rose100),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp)
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = "Error", tint = Rose600)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(localError, color = Rose600, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Text("Full Name", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blue600, unfocusedBorderColor = Slate200)
                    )

                    Row (modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text("Age (years)", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500)
                            OutlinedTextField(
                                value = ageStr,
                                onValueChange = { ageStr = it },
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
                                shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blue600, unfocusedBorderColor = Slate200)
                            )
                        }
                        Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
                            Text("Gender", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500)
                            Box(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp)) {
                                var expanded by remember { mutableStateOf(false) }
                                Button(
                                    onClick = { expanded = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = Slate50),
                                    border = BorderStroke(2.dp, Slate200),
                                    modifier = Modifier.fillMaxWidth().height(56.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(gender, color = Slate900, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Gender Menu", tint = Slate500)
                                }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    DropdownMenuItem(text = { Text("Female") }, onClick = { gender = "Female"; expanded = false })
                                    DropdownMenuItem(text = { Text("Male") }, onClick = { gender = "Male"; expanded = false })
                                    DropdownMenuItem(text = { Text("Other") }, onClick = { gender = "Other"; expanded = false })
                                }
                            }
                        }
                    }

                    Text("Email Address", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500)
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blue600, unfocusedBorderColor = Slate200)
                    )

                    Text("Password", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500)
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blue600, unfocusedBorderColor = Slate200)
                    )

                    Text("Pre-existing conditions (comma separated)", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500)
                    OutlinedTextField(
                        value = preexistingText,
                        onValueChange = { preexistingText = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
                        placeholder = { Text("Diabetes, Hypertension...") },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blue600, unfocusedBorderColor = Slate200)
                    )

                    Text("Medication Allergies (comma separated)", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500)
                    OutlinedTextField(
                        value = allergiesText,
                        onValueChange = { allergiesText = it },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp),
                        placeholder = { Text("Sulfa, Penicillin...") },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Blue600, unfocusedBorderColor = Slate200)
                    )

                    Button(
                        onClick = {
                            val age = ageStr.toIntOrNull()
                            if (name.isEmpty() || age == null || email.isEmpty() || password.isEmpty()) {
                                localError = "Please check input fields and supply a valid age."
                            } else {
                                val conditions = preexistingText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                onRegisterSuccess(
                                    PatientProfile(
                                        name = name,
                                        age = age,
                                        gender = gender,
                                        email = email,
                                        preexistingConditions = conditions,
                                        allergies = allergiesText
                                    )
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Blue600),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("CREATE ACCOUNT & SAVE PROFILE", fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }

    // ==========================================
    // SCREEN: SYMPTOM INPUT
    // ==========================================
    @Composable
    fun SymptomInputScreen(
        selectedSymptoms: MutableState<Set<String>>,
        customTextDetails: String,
        onCustomDetailsChange: (String) -> Unit,
        errorMessage: String,
        onSubmit: () -> Unit
    ) {
        var searchTerm by remember { mutableStateOf("") }
        var activeCategory by remember { mutableStateOf("All") }

        val allSymptomsList = listOf(
            Symptom("chest_pain", "Chest Pain", "Pressure, tightness or sharp pain in cardiac location.", "Urgent", isUrgent = true),
            Symptom("short_breath", "Shortness of Breath", "Extreme shortness or high respiratory discomfort.", "Urgent", isUrgent = true),
            Symptom("dizziness", "Severe Dizziness", "Feeling faint, lightheaded, unstable while upright.", "Urgent", isUrgent = true),
            Symptom("fever", "Fever", "Elevated body temperature above standard normal range.", "General"),
            Symptom("cough", "Dry Cough", "Persistent tickling cough yielding no heavy throat phlegm.", "General"),
            Symptom("sore_throat", "Sore Throat", "Painful swallowing, scratchiness, tonsil inflammation.", "General"),
            Symptom("aches", "Muscle Aches", "Pervasive bodily fatigue sore sensation or flu fatigue.", "General"),
            Symptom("fatigue", "Extreme Fatigue", "Severe lack of cellular energy or high grogginess.", "General"),
            Symptom("cold_feeling", "Chills & Shivering", "Sensation of sudden cold even with adequate covers.", "General"),
            Symptom("joint_pain", "Joint Pain", "Stiff knee, swollen wrist support discomfort.", "General")
        )

        val filteredSymptoms = allSymptomsList.filter {
            val matchesSearch = it.name.lowercase().contains(searchTerm.lowercase()) ||
                    it.description.lowercase().contains(searchTerm.lowercase())
            val matchesCategory = when (activeCategory) {
                "Urgent" -> it.isUrgent
                "General" -> !it.isUrgent
                else -> true
            }
            matchesSearch && matchesCategory
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            item {
                // Guidelines
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(2.dp, Slate200)
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Guideline",
                            tint = Blue600,
                            modifier = Modifier.size(24.dp).padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "QUICK GUIDELINES:",
                                fontWeight = FontWeight.ExtraBold,
                                color = Blue600,
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                "Step 1: Select symptoms you are experiencing below.\n" +
                                        "Step 2: Add details in your own words in the text box below.\n" +
                                        "Step 3: Click the diagnostic button below to begin consulting AI.",
                                color = Slate800,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }

                // Search Box
                OutlinedTextField(
                    value = searchTerm,
                    onValueChange = { searchTerm = it },
                    placeholder = { Text("Search symptoms (e.g. Fever, joint pain...)", color = Slate400, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                    shape = RoundedCornerShape(16.dp),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = Slate400) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = Blue600,
                        unfocusedBorderColor = Slate200
                    )
                )

                // Category Buttons Area
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("All", "Urgent", "General").forEach { cat ->
                        val isSel = activeCategory == cat
                        Button(
                            onClick = { activeCategory = cat },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSel) Blue600 else Color.White
                            ),
                            border = BorderStroke(2.dp, if (isSel) Blue600 else Slate200),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                cat,
                                color = if (isSel) Color.White else Slate900,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Symptoms selections block
            if (filteredSymptoms.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(2.dp, Slate200)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("No symptoms match your search.", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Slate400)
                            Text("Please use the text box below to describe how you feel.", fontSize = 12.sp, color = Slate400, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            } else {
                items(filteredSymptoms) { sym ->
                    val isChecked = selectedSymptoms.value.contains(sym.name)
                    val cardBorderColor = if (isChecked) {
                        if (sym.isUrgent) Rose600 else Blue600
                    } else {
                        Slate200
                    }
                    val cardBgColor = if (isChecked) {
                        if (sym.isUrgent) Rose50 else Blue50
                    } else {
                        Color.White
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .clickable {
                                if (isChecked) {
                                    selectedSymptoms.value = selectedSymptoms.value - sym.name
                                } else {
                                    selectedSymptoms.value = selectedSymptoms.value + sym.name
                                }
                            },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = cardBgColor),
                        border = BorderStroke(2.dp, cardBorderColor)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        sym.name,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 17.sp,
                                        color = Slate900
                                    )
                                    if (sym.isUrgent) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = Rose150()),
                                            border = BorderStroke(1.dp, Rose600),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                "HIGH PRIORITY",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                color = Rose600,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    sym.description,
                                    fontSize = 13.sp,
                                    color = Slate500,
                                    modifier = Modifier.padding(top = 4.dp),
                                    lineHeight = 17.sp
                                )
                            }

                            //Tactile custom checkbox
                            Card(
                                modifier = Modifier.size(28.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isChecked) (if (sym.isUrgent) Rose600 else Blue600) else Color.White
                                ),
                                border = BorderStroke(2.dp, if (isChecked) Color.Transparent else Slate200)
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    if (isChecked) {
                                        Icon(Icons.Default.Check, contentDescription = "Checked", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))

                // Custom Details Box
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(2.dp, Slate200)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Describe symptoms in your own words (optional):",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Slate800
                        )
                        OutlinedTextField(
                            value = customTextDetails,
                            onValueChange = onCustomDetailsChange,
                            placeholder = { Text("e.g. 'I woke up today with a sore knee and low appetite. It has been happening for 3 days and gets slightly swelling after walking.'", fontSize = 13.sp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .padding(vertical = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Slate50,
                                unfocusedContainerColor = Slate50,
                                focusedBorderColor = Blue600,
                                unfocusedBorderColor = Slate250()
                            )
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Shield, contentDescription = "Shield Guard", tint = Blue600, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Preexisting conditions from your profile are sent automatically.", color = Slate500, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                if (errorMessage.isNotEmpty()) {
                    Text(
                        text = errorMessage,
                        color = Rose600,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        textAlign = TextAlign.Center
                    )
                }

                // Huge Submit check button
                Button(
                    onClick = onSubmit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(bottom = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Blue600),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Icon(Icons.Default.LocalActivity, contentDescription = "Screen", tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("SUBMIT FOR AI SCREENING", fontWeight = FontWeight.Black, fontSize = 16.sp)
                }
            }
        }
    }

    // Colors fallbacks for layout mappings
    fun Rose150(): Color = Color(0xFFFFECEF)
    fun Slate250(): Color = Color(0xFFE6EBF5)

    // ==========================================
    // SCREEN: LOADING (BREATHING SHROUD)
    // ==========================================
    @Composable
    fun LoadingScreen(
        tip: String
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "PulseTransition")
        val breathScale by infiniteTransition.animateFloat(
            initialValue = 0.95f,
            targetValue = 1.05f,
            animationSpec = infiniteRepeatable(
                animation = tween(1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "CardiacBreath"
        )

        // FIX 2: Column uses verticalArrangement + horizontalAlignment (not the Row equivalents)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(100.dp)
                    .padding(bottom = 20.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Rose50),
                contentAlignment = Alignment.Center
            ) {
                // FIX 3: graphicsLayer for scale animation instead of invalid .padding(Modifier)
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = "Breathing support",
                    tint = Rose600,
                    modifier = Modifier
                        .size(64.dp)
                        .graphicsLayer {
                            scaleX = breathScale
                            scaleY = breathScale
                        }
                )
            }

            Text(
                "AI SIFTING DATA...",
                fontWeight = FontWeight.Black,
                fontSize = 24.sp,
                color = Blue600,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(
                modifier = Modifier.width(80.dp),
                thickness = 4.dp,
                color = Blue600
            )
            Spacer(modifier = Modifier.height(24.dp))

            // Patient mindful tips holder
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Slate50),
                border = BorderStroke(2.dp, Slate200)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.SelfImprovement, contentDescription = "Self Care", tint = Blue600, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "\"$tip\"",
                        color = Slate800,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                        fontStyle = FontStyle.Italic
                    )
                }
            }

            Spacer(modifier = Modifier.height(30.dp))
            Text(
                "System status: Live Processing",
                fontSize = 11.sp,
                color = Slate400,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }

    // ==========================================
    // SCREEN: RESULTS
    // ==========================================
    @Composable
    fun ResultsScreen(
        result: DiagnosticRecord?,
        recordSavedBanner: Boolean,
        onSaveRecord: () -> Unit,
        onBackToScreenState: () -> Unit,
        speakText: (String) -> Unit,
        stopSpeech: () -> Unit
    ) {
        if (result == null) return

        val isPlaying = isSpeaking.value

        val urgencyBg = when (result.urgency.lowercase()) {
            "critical", "high" -> Rose50
            "medium" -> Color(0xFFFFFBEB)
            else -> Emerald50
        }
        val urgencyBorder = when (result.urgency.lowercase()) {
            "critical", "high" -> Rose600
            "medium" -> Color(0xFFFBBF24)
            else -> Emerald600
        }
        val urgencyTextTint = when (result.urgency.lowercase()) {
            "critical", "high" -> Rose600
            "medium" -> Color(0xFFD97706)
            else -> Emerald600
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            // Back Icon Action
            TextButton(
                onClick = onBackToScreenState,
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Blue600)
                Spacer(modifier = Modifier.width(6.dp))
                Text("RE-RUN DIAGNOSTIC SCREEN", fontWeight = FontWeight.Bold, color = Blue600)
            }

            // Speech & Accessibility control center box
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Slate200)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Hearing, contentDescription = "Accessibility", tint = Blue600)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ACCESSIBILITY CONTROLS:", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500, fontFamily = FontFamily.Monospace)
                    }

                    Button(
                        onClick = {
                            if (isPlaying) {
                                stopSpeech()
                            } else {
                                val fullWords = "Your preliminary diagnosis match is: ${result.condition}. Urgent status is ${result.urgency}. Medical advisory disclaims: ${result.advisory}."
                                speakText(fullWords)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPlaying) Rose600 else Emerald600
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = "Voice Reader",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isPlaying) "Stop Voice" else "Read Aloud",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Main Prediction details card
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                shape = RoundedCornerShape(32.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            // FIX 4: Replaced fake 'trackingをつくる' param with valid 'letterSpacing'
                            Text(
                                "AI SYMPTOM CHECK DIAGNOSIS",
                                fontWeight = FontWeight.Bold,
                                color = Blue600,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.15.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                result.condition,
                                fontWeight = FontWeight.Black,
                                fontSize = 22.sp,
                                color = Slate900,
                                lineHeight = 28.sp
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Blue50),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Emergency, contentDescription = "Scope icon", tint = Blue600, modifier = Modifier.size(28.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text("PREDICTOR MATCH ACCURACY:", fontWeight = FontWeight.Bold, color = Slate400, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LinearProgressIndicator(
                            progress = { result.confidence / 100f },
                            modifier = Modifier
                                .weight(1f)
                                .height(16.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            color = Blue600,
                            trackColor = Slate200
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("${result.confidence}% Match", fontWeight = FontWeight.Black, fontSize = 14.sp, color = Blue600, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Calculated accuracy based on selected conditions & active medication logs.",
                        color = Slate400,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // Urgency Badge advisory block
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = urgencyBg),
                        border = BorderStroke(2.dp, urgencyBorder),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.HealthAndSafety, contentDescription = "Safety Log", tint = urgencyTextTint)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    "${result.urgency.uppercase()} URGENCY ADVISORY",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = urgencyTextTint
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = if (result.urgency.lowercase() in listOf("critical", "high")) {
                                        "Immediate emergency or medical clinic response is advised due to risk profiles."
                                    } else {
                                        "Follow-up with home supportive routines; log trends for doctor reviews."
                                    },
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate800
                                )
                            }
                        }
                    }
                }
            }

            // Medical Disclaimer Box
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Color(0xFFFCD34D))
            ) {
                Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.ReportProblem, contentDescription = "Disclaimer", tint = Color(0xFFD97706), modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            "PRESCRIPTION & HOME CARE DISCLAIMERS",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            color = Color(0xFFB45309)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            result.advisory,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF78350F),
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            // Recommended Next Steps checklist
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Steps", tint = Blue600)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Recommended Actions:", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Slate900)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    result.recommendations.forEachIndexed { idx, step ->
                        Row(modifier = Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.Top) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Blue50)
                                    .border(1.dp, Blue600, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${idx + 1}", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Blue600)
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(step, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Slate800, lineHeight = 18.sp)
                        }
                    }
                }
            }

            // Home remedies info
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Spa, contentDescription = "Home Remedies", tint = Emerald600)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Safe Support Home Care Remedies:", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Slate900)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    result.remedies.forEach { remedy ->
                        Row(modifier = Modifier.padding(bottom = 10.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.Check, contentDescription = "Bullet", tint = Emerald600, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(remedy, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Slate800, lineHeight = 18.sp)
                        }
                    }
                }
            }

            // Save records bottom CTA button
            if (!recordSavedBanner) {
                Button(
                    onClick = onSaveRecord,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Blue600),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.AddCircle, contentDescription = "Save checkup")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("SAVE SCREENING TO PATIENT HISTORY", fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Emerald50),
                    border = BorderStroke(2.dp, Emerald600),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Saved Success", tint = Emerald600)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Saved Securely to Patient History Records Log", fontWeight = FontWeight.ExtraBold, color = Emerald600, fontSize = 14.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // ==========================================
    // SCREEN: HISTORY
    // ==========================================
    @Composable
    fun HistoryScreen(
        savedRecords: List<DiagnosticRecord>,
        onRecordClick: (DiagnosticRecord) -> Unit,
        onClearAll: () -> Unit
    ) {
        var showConfirmClearModal by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Clinical Checkup History",
                    fontWeight = FontWeight.Black,
                    fontSize = 22.sp,
                    color = Slate900
                )

                if (savedRecords.isNotEmpty()) {
                    TextButton(
                        onClick = { showConfirmClearModal = true }
                    ) {
                        Text("Clear All Logs", color = Rose600, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (showConfirmClearModal) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(2.dp, Rose600)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            "Are you absolutely sure you want to clear your entire diagnostics history?",
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = Rose600,
                            lineHeight = 22.sp
                        )
                        Text(
                            "This action cannot be undone and your health trends tracking will be reset.",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Slate500,
                            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    onClearAll()
                                    showConfirmClearModal = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Rose600),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("YES, CLEAR ALL", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { showConfirmClearModal = false },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(2.dp, Slate200)
                            ) {
                                Text("CANCEL", color = Slate900, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (savedRecords.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                    shape = RoundedCornerShape(32.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(2.dp, Slate200)
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Blue50),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = "Empty Folder", tint = Blue600, modifier = Modifier.size(32.dp))
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("No diagnostic history found", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Slate900)
                        Text(
                            "Any time you perform an AI symptom checkup screening and hit 'Save', your diagnosis reports will appear here securely.",
                            fontSize = 14.sp,
                            color = Slate500,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                Text(
                    "SAVED MEDICAL REPORT LISTINGS (${savedRecords.size})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Slate400,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(savedRecords) { item ->
                        val uBg = when (item.urgency.lowercase()) {
                            "critical", "high" -> Rose50
                            "medium" -> Color(0xFFFFFBEB)
                            else -> Emerald50
                        }
                        val uBorder = when (item.urgency.lowercase()) {
                            "critical", "high" -> Rose600
                            "medium" -> Color(0xFFFBBF24)
                            else -> Emerald600
                        }
                        val uText = when (item.urgency.lowercase()) {
                            "critical", "high" -> Rose600
                            "medium" -> Color(0xFFD97706)
                            else -> Emerald600
                        }

                        val formatter = SimpleDateFormat("MMM d, yyyy - hh:mm a", Locale.getDefault())
                        val dateString = formatter.format(Date(item.date))

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRecordClick(item) },
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(2.dp, Slate200)
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CalendarToday, contentDescription = "Date", tint = Blue600, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(dateString, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Slate400, fontFamily = FontFamily.Monospace)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    item.condition,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 18.sp,
                                    color = Slate900,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = uBg),
                                        border = BorderStroke(2.dp, uBorder),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            "${item.urgency.uppercase()} URGENCY",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black,
                                            color = uText,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    Text(
                                        "${item.confidence}% Match",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 12.sp,
                                        color = Blue600,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }

                                if (item.symptoms.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    HorizontalDivider(color = Slate200, thickness = 1.dp)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Symptoms: ", fontWeight = FontWeight.Bold, color = Slate400, fontSize = 10.sp)
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.horizontalScroll(rememberScrollState())
                                        ) {
                                            item.symptoms.take(3).forEach { sym ->
                                                Card(
                                                    colors = CardDefaults.cardColors(containerColor = Slate50),
                                                    border = BorderStroke(1.dp, Slate200),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(sym, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Slate800, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                }
                                            }
                                            if (item.symptoms.size > 3) {
                                                Text("+${item.symptoms.size - 3} more", fontSize = 10.sp, color = Slate400, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ==========================================
    // SCREEN: PROFILE
    // ==========================================
    @Composable
    fun ProfileScreen(
        profile: PatientProfile,
        onSaveProfile: (PatientProfile) -> Unit,
        successBanner: Boolean,
        dismissBanner: () -> Unit
    ) {
        var name by remember { mutableStateOf(profile.name) }
        var ageStr by remember { mutableStateOf(profile.age.toString()) }
        var gender by remember { mutableStateOf(profile.gender) }
        var allergies by remember { mutableStateOf(profile.allergies) }

        val commonPreexistingList = listOf("Hypertension", "Diabetes Typ II", "Arthritis", "Asthma", "High Cholesterol")
        val conditionsState = remember { mutableStateOf(profile.preexistingConditions.toSet()) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text(
                "My Patient Profile",
                fontWeight = FontWeight.Black,
                fontSize = 22.sp,
                color = Slate900,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            if (successBanner) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = Emerald50),
                    border = BorderStroke(2.dp, Emerald600),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Saved Success", tint = Emerald600)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Profile clinical factors updated!", fontWeight = FontWeight.ExtraBold, color = Emerald600, fontSize = 13.sp)
                        }
                        IconButton(onClick = dismissBanner, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Emerald600)
                        }
                    }
                }
            }

            // Clinical mode banner
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Blue600)
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = "Info", tint = Blue600)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Demo Account Mode: Profile edits update AI outcomes dynamically.", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Blue600)
                }
            }

            // Basic Personal Info Container
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                        Icon(Icons.Default.Person, contentDescription = "Personal Info", tint = Blue600)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Basic Personal Information", fontWeight = FontWeight.Black, fontSize = 16.sp, color = Slate900)
                    }

                    Text("Patient Full Name", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500, modifier = Modifier.padding(bottom = 4.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Slate50,
                            unfocusedContainerColor = Slate50,
                            focusedBorderColor = Blue600,
                            unfocusedBorderColor = Slate200
                        )
                    )

                    Row (modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text("Age (Years)", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500, modifier = Modifier.padding(bottom = 4.dp))
                            OutlinedTextField(
                                value = ageStr,
                                onValueChange = { ageStr = it },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Slate50,
                                    unfocusedContainerColor = Slate50,
                                    focusedBorderColor = Blue600,
                                    unfocusedBorderColor = Slate200
                                )
                            )
                        }
                        Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
                            Text("Gender", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Slate500, modifier = Modifier.padding(bottom = 4.dp))
                            OutlinedTextField(
                                value = gender,
                                onValueChange = { gender = it },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Slate50,
                                    unfocusedContainerColor = Slate50,
                                    focusedBorderColor = Blue600,
                                    unfocusedBorderColor = Slate200
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Email address is tied securely to account logins and cannot be modified: ${profile.email}",
                        fontSize = 10.sp,
                        color = Slate400,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic
                    )
                }
            }

            // Chronic Preexisting checklist Card Container
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                        Icon(Icons.Default.LocalHospital, contentDescription = "Conditions", tint = Rose600)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Check Pre-existing Conditions", fontWeight = FontWeight.Black, fontSize = 16.sp, color = Slate900)
                    }
                    Text(
                        "Selecting these informs the artificial intelligence models to filter predictions specifically for your medical case:",
                        fontSize = 12.sp,
                        color = Slate500,
                        modifier = Modifier.padding(bottom = 14.dp),
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium
                    )

                    commonPreexistingList.forEach { condName ->
                        val isChecked = conditionsState.value.contains(condName)
                        val tileBorderColor = if (isChecked) Blue600 else Slate200
                        val tileBg = if (isChecked) Blue50 else Color.White

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clickable {
                                    if (isChecked) {
                                        conditionsState.value = conditionsState.value - condName
                                    } else {
                                        conditionsState.value = conditionsState.value + condName
                                    }
                                },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = tileBg),
                            border = BorderStroke(2.dp, tileBorderColor)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isChecked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                    contentDescription = "Tweak",
                                    tint = if (isChecked) Blue600 else Slate400,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(condName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                            }
                        }
                    }
                }
            }

            // Drug Allergies
            Card(
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(2.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                        Icon(Icons.Default.Warning, contentDescription = "Allergies", tint = Rose600)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Drug & Medication Allergies", fontWeight = FontWeight.Black, fontSize = 16.sp, color = Slate900)
                    }
                    Text(
                        "Write any medications you are allergic to (separated by commas). Our Gemini engine will analyze these to alert you if home remedies contain triggers:",
                        fontSize = 12.sp,
                        color = Slate500,
                        modifier = Modifier.padding(bottom = 12.dp),
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium
                    )

                    OutlinedTextField(
                        value = allergies,
                        onValueChange = { allergies = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Slate50,
                            unfocusedContainerColor = Slate50,
                            focusedBorderColor = Blue600,
                            unfocusedBorderColor = Slate200
                        )
                    )
                }
            }

            Button(
                onClick = {
                    val age = ageStr.toIntOrNull() ?: profile.age
                    onSaveProfile(
                        PatientProfile(
                            name = name,
                            age = age,
                            gender = gender,
                            email = profile.email,
                            preexistingConditions = conditionsState.value.toList(),
                            allergies = allergies
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blue600),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = "Save profile")
                Spacer(modifier = Modifier.width(8.dp))
                Text("SAVE CHANGES & UPDATE PROFILE", fontWeight = FontWeight.Black, fontSize = 13.sp)
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

// ==========================================
// OUT-OF-THREAD GEMINI DIAGNOSING AGENT
// ==========================================
private fun diagnoseWithAI(
    symptoms: List<String>,
    customText: String,
    profile: PatientProfile,
    apiKey: String,
    onResult: (DiagnosticRecord) -> Unit,
    onError: (String) -> Unit
) {
    if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY" || apiKey == "your_api_key_here") {
        CoroutineScope(Dispatchers.Default).launch {
            delay(1500)
            val mainSymptom = symptoms.firstOrNull()?.lowercase() ?: "general symptoms"
            var cond = "Mild Seasonal Allergies"
            var conf = 85
            var urg = "Low"
            var recs = listOf(
                "Keep windows closed during high pollen count periods.",
                "Maintain hydration by drinking 8 glasses of water daily.",
                "Rest in a well-ventilated, dust-free room."
            )
            var rems = listOf(
                "Saline nasal rinse to clear allergens.",
                "Warm honey-lemon tea for throat comfort.",
                "Cool damp compress applied over the forehead/eyes."
            )
            val adv = "This simulation runs because a valid GEMINI_API_KEY is pending in the Settings. To activate real live clinical predictions using the Gemini model, please specify a GEMINI_API_KEY in Settings > Secrets."

            if (symptoms.any { it.lowercase() in listOf("chest pain", "shortness of breath", "severe dizziness") }) {
                cond = "Acute Cardiac/Respiratory Stress Warning"
                conf = 65
                urg = "Critical"
                recs = listOf(
                    "Call emergency services (911) or seek immediate professional medical attention.",
                    "Sit upright & avoid strenuous movement or physical exertion.",
                    "Ensure someone stays close by you while waiting for emergency support."
                )
                rems = listOf(
                    "Sit and try to practice slow, controlled diaphragmatic breathing.",
                    "Do not ingest solid food or heavy liquids pending medical inspection."
                )
            } else if (symptoms.any { it.lowercase() in listOf("fever", "dry cough", "sore throat", "cough") }) {
                cond = "Acute Upper Respiratory Infection Support"
                conf = 78
                urg = "Medium"
                recs = listOf(
                    "Monitor body temperature 3 times daily using a calibrated thermometer.",
                    "Get plenty of physical rest; avoid heavy household tasks for 48 hours.",
                    "Consider visiting a general practitioner if fever exceeds 101°F (38.3°C) for more than 48 hours."
                )
                rems = listOf(
                    "Saltwater gargle (1/2 teaspoon of salt in warm water) every 4 hours.",
                    "Inhalation of soothing herbal steam to clear nasal passages."
                )
            }

            withContext(Dispatchers.Main) {
                onResult(
                    DiagnosticRecord(
                        id = "scan_" + System.currentTimeMillis(),
                        condition = cond,
                        confidence = conf,
                        urgency = urg,
                        recommendations = recs,
                        remedies = rems,
                        advisory = adv,
                        symptoms = symptoms
                    )
                )
            }
        }
        return
    }

    CoroutineScope(Dispatchers.IO).launch {
        try {
            val prompt = """
                Perform a professional supportive healthcare diagnosis prediction based on the following input data:
                
                1. Selectable Symptoms: ${symptoms.joinToString(", ")}
                2. Additional descriptive details: "${if (customText.isEmpty()) "None provided" else customText}"
                3. Patient Clinical Information:
                   - Age: ${profile.age} years old
                   - Gender: ${profile.gender}
                   - Pre-existing conditions: ${profile.preexistingConditions.joinToString(", ")}
                   - Allergies: ${profile.allergies}

                Provide a highly empathetic, professional preliminary assessment designed for the user. Return a structured prediction.
                As this app is built for elderly users and general audience accessibility, write clear, warm, actionable and easy-to-understand advice.
                Ensure to explicitly state that this artificial intelligence support is a preliminary checklist, NOT a definitive medical diagnosis, and recommends seeing a medical professional for formal checkups.
            """.trimIndent()

            val client = OkHttpClient()
            val mediaType = "application/json; charset=utf-8".toMediaType()

            val responseSchema = JsonObject().apply {
                addProperty("type", "OBJECT")
                val properties = JsonObject().apply {
                    add("condition", JsonObject().apply { addProperty("type", "STRING") })
                    add("confidence", JsonObject().apply { addProperty("type", "INTEGER") })
                    add("urgency", JsonObject().apply { addProperty("type", "STRING") })
                    add("recommendations", JsonObject().apply {
                        addProperty("type", "ARRAY")
                        add("items", JsonObject().apply { addProperty("type", "STRING") })
                    })
                    add("remedies", JsonObject().apply {
                        addProperty("type", "ARRAY")
                        add("items", JsonObject().apply { addProperty("type", "STRING") })
                    })
                    add("advisory", JsonObject().apply { addProperty("type", "STRING") })
                }
                add("properties", properties)
                val requiredList = Gson().toJsonTree(listOf("condition", "confidence", "urgency", "recommendations", "remedies", "advisory"))
                add("required", requiredList)
            }

            val generationConfig = JsonObject().apply {
                addProperty("responseMimeType", "application/json")
                add("responseSchema", responseSchema)
            }

            val partsArray = com.google.gson.JsonArray().apply {
                add(JsonObject().apply { addProperty("text", prompt) })
            }
            val contentObj = JsonObject().apply {
                add("parts", partsArray)
            }
            val contentsArray = com.google.gson.JsonArray().apply {
                add(contentObj)
            }

            val systemInstructionObj = JsonObject().apply {
                val parts = com.google.gson.JsonArray().apply {
                    add(JsonObject().apply { addProperty("text", "You are an empathetic, clinical, and precise healthcare assistant designed to support wellness. Provide professional predicted screening, clear home remedies, and actionable lifestyle recommendations. Keep recommendations and remedies structured, clear, and focused on elderly readability.") })
                }
                add("parts", parts)
            }

            val requestBodyJson = JsonObject().apply {
                add("contents", contentsArray)
                add("systemInstruction", systemInstructionObj)
                add("generationConfig", generationConfig)
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent?key=$apiKey"
            val requestBody = requestBodyJson.toString().toRequestBody(mediaType)
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "aistudio-build")
                .post(requestBody)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP Request Failed with code ${response.code}")
                }

                val bodyStr = response.body?.string() ?: throw IOException("Empty response body")
                val gson = Gson()
                val rootJson = gson.fromJson(bodyStr, JsonObject::class.java)

                val candidates = rootJson.getAsJsonArray("candidates")
                if (candidates == null || candidates.size() == 0) {
                    throw IOException("No candidates returned from Gemini model")
                }

                val firstCandidate = candidates[0].asJsonObject
                val content = firstCandidate.getAsJsonObject("content")
                val parts = content.getAsJsonArray("parts")
                val firstPartResultText = parts[0].asJsonObject.get("text").asString

                val resultObj = gson.fromJson(firstPartResultText, JsonObject::class.java)
                val cond = resultObj.get("condition")?.asString ?: "Symptom Cluster Analysis"
                val conf = resultObj.get("confidence")?.asInt ?: 75
                val urg = resultObj.get("urgency")?.asString ?: "Medium"

                val recsJson = resultObj.getAsJsonArray("recommendations")
                val recs = mutableListOf<String>()
                recsJson?.forEach { recs.add(it.asString) }
                if (recs.isEmpty()) recs.add("Consult primary care physician.")

                val remsJson = resultObj.getAsJsonArray("remedies")
                val rems = mutableListOf<String>()
                remsJson?.forEach { rems.add(it.asString) }
                if (rems.isEmpty()) rems.add("Ensure adequate rest and hydration.")

                val adv = resultObj.get("advisory")?.asString ?: "The screen indicates supportive AI screening only."

                withContext(Dispatchers.Main) {
                    onResult(
                        DiagnosticRecord(
                            id = "scan_" + System.currentTimeMillis(),
                            condition = cond,
                            confidence = conf,
                            urgency = urg,
                            recommendations = recs,
                            remedies = rems,
                            advisory = adv,
                            symptoms = symptoms
                        )
                    )
                }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                onError(e.message ?: "An unexpected analytical error occurred.")
            }
        }
    }
}