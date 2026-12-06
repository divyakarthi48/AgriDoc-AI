package com.example.agridocai   // KEEP YOUR OWN first line if it is different

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Intent
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.roundToInt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.em
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush

// ---------- Language helper: t.s("English text", "Tamil text") ----------
private class T(val tamil: Boolean) {
    fun s(en: String, ta: String): String = if (tamil) ta else en
}

// ---------- Crops (ids must match the prefixes in labels.json) ----------
private data class Crop(val id: String, val en: String, val ta: String)

private val CROPS = listOf(
    Crop("paddy", "Paddy", "நெல்"),
    Crop("banana", "Banana", "வாழை"),
    Crop("groundnut", "Groundnut", "நிலக்கடலை"),
    Crop("chilli", "Chilli", "மிளகாய்"),
    Crop("cauliflower", "Cauliflower", "காலிஃபிளவர்"),
    Crop("radish", "Radish", "முள்ளங்கி"),
)

// If the model puts less than this share of its belief on the selected crop,
// we say "not sure": the photo may be a different crop or not a leaf at all.
// (A wrong confident answer is worse than "not sure", so this is on the careful side.)
private const val MIN_CROP_MASS = 0.2f

// ---------- Colours ----------
private val Green = Color(0xFF0B5E38)
private val GreenDark = Color(0xFF083F26)
private val GreenSoft = Color(0xFFE0EDE4)
private val Cream = Color(0xFFEEF1EE)
private val Outline = Color(0xFFD5DECF)
private val AmberSoft = Color(0xFFFFF1CC)
private val Amber = Color(0xFF8A5A00)
private val RedSoft = Color(0xFFFBE3E1)
private val Red = Color(0xFFB3261E)

private enum class Screen { HOME, RESULT, HISTORY }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AgriDocApp() }
    }
}

@Composable
fun AgriDocApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("agridoc", Context.MODE_PRIVATE) }

    var tamil by rememberSaveable { mutableStateOf(prefs.getBoolean("tamil", false)) }
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }
    var cropId by rememberSaveable { mutableStateOf<String?>(null) }
    var imageUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val t = T(tamil)

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            imageUri = uri
            screen = Screen.RESULT
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            imageUri = pendingCameraUri
            screen = Screen.RESULT
        }
    }

    fun launchCamera() {
        val dir = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File.createTempFile("leaf_", ".jpg", dir)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
    }

    BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Green,
            onPrimary = Color.White,
            secondary = Color(0xFF66BB6A),
            background = Cream,
            surface = Color.White,
            error = Red,
        )
    ) {
        CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(lineHeight = 1.45.em)) {
            Scaffold { innerPadding ->
                Column(modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()).fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f)) {
                        when (screen) {
                            Screen.HOME -> HomeScreen(
                                t = t,
                                cropId = cropId,
                                onCrop = { cropId = it },
                                onCamera = { launchCamera() },
                                onGallery = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onHistory = { screen = Screen.HISTORY },
                                onToggleLang = {
                                    tamil = !tamil
                                    prefs.edit().putBoolean("tamil", tamil).apply()
                                },
                            )
                            Screen.RESULT -> ResultScreen(
                                t = t,
                                cropId = cropId,
                                imageUri = imageUri,
                                onBack = { screen = Screen.HOME },
                                onChangeCrop = { cropId = it },
                            )
                            Screen.HISTORY -> HistoryScreen(t = t, onBack = { screen = Screen.HOME })
                        }
                    }
                    if (screen != Screen.RESULT) {
                        BottomNav(
                            t = t,
                            selected = screen,
                            onHome = { screen = Screen.HOME },
                            onHistory = { screen = Screen.HISTORY },
                        )
                    }
                }
            }
        }
    }
}

// ---------- Small building blocks ----------

// A rounded white card; every screen is built from these.
@Composable
private fun SoftCard(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    border: BorderStroke? = null,
    center: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = color),
        border = border,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start,
            content = content,
        )
    }
}

// A small rounded label, e.g. "High 95%"
@Composable
private fun Pill(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun labelName(t: T, advice: Map<String, AdviceEntry>, label: String): String =
    advice[label]?.let { if (t.tamil) it.nameTa else it.nameEn } ?: prettyLabel(label)

// Big rounded button with a small circled "+", like the reference design
@Composable
private fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = true,
) {
    val off = Color(0xFFD3DAD3)
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (filled) Green else Color.White,
            contentColor = if (filled) Color.White else Green,
            disabledContainerColor = if (filled) off else Color.White,
            disabledContentColor = Color(0xFF8A948A),
        ),
        border = if (filled) null else BorderStroke(1.5.dp, if (enabled) Green else off),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Box(
            modifier = Modifier.size(24.dp).border(1.5.dp, LocalContentColor.current, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.size(10.dp))
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun NavItem(label: String, active: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
            .padding(horizontal = 32.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(width = 22.dp, height = 4.dp).clip(RoundedCornerShape(50))
                .background(if (active) Green else Color.Transparent)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontSize = 14.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) Green else Color(0xFF7A857A),
        )
    }
}

@Composable
private fun BottomNav(t: T, selected: Screen, onHome: () -> Unit, onHistory: () -> Unit) {
    Surface(
        color = Color.White,
        shadowElevation = 12.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            NavItem(t.s("Home", "முகப்பு"), selected == Screen.HOME, onHome)
            NavItem(t.s("History", "வரலாறு"), selected == Screen.HISTORY, onHistory)
        }
    }
}

// ---------- Home ----------
@Composable
private fun HomeScreen(
    t: T,
    cropId: String?,
    onCrop: (String) -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onHistory: () -> Unit,
    onToggleLang: () -> Unit,
) {
    val context = LocalContext.current
    val advice = remember { runCatching { AdviceRepo.load(context) }.getOrNull() ?: emptyMap() }
    val recent = remember { HistoryStore.load(context).take(3) }
    val dateFormat = remember { java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()) }
    val today = remember(t.tamil) {
        java.text.SimpleDateFormat(
            "EEEE, dd MMM yyyy",
            if (t.tamil) java.util.Locale("ta", "IN") else java.util.Locale.ENGLISH
        ).format(java.util.Date())
    }
    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    val greeting = when {
        hour < 12 -> t.s("Good Morning", "காலை வணக்கம்")
        hour < 17 -> t.s("Good Afternoon", "மதிய வணக்கம்")
        else -> t.s("Good Evening", "மாலை வணக்கம்")
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Green header with rounded bottom corners
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                .background(Green)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("AgriDoc AI", fontSize = 16.sp, color = Color.White.copy(alpha = 0.85f))
                    Text(greeting, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Button(
                    onClick = onToggleLang,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White.copy(alpha = 0.22f),
                        contentColor = Color.White,
                    ),
                ) { Text(if (t.tamil) "Eng" else "தமிழ்", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
            }
            Text(today, fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.18f))
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Text(
                    t.s("Check your crop's leaf for diseases", "உங்கள் பயிரின் இலை நோய்களைச் சரிபார்க்கவும்"),
                    color = Color.White,
                    fontSize = 14.sp,
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                t.s("Select your crop", "பயிரைத் தேர்ந்தெடுக்கவும்"),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = GreenDark,
            )

            CROPS.chunked(2).forEach { rowCrops ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowCrops.forEach { crop ->
                        val selected = crop.id == cropId
                        SoftCard(
                            modifier = Modifier.weight(1f).clickable { onCrop(crop.id) },
                            color = if (selected) GreenSoft else Color.White,
                            border = if (selected) BorderStroke(2.dp, Green) else null,
                            center = true,
                        ) {
                            Text(
                                if (t.tamil) crop.ta else crop.en,
                                fontSize = 17.sp,
                                textAlign = TextAlign.Center,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) GreenDark else Color.Unspecified,
                                modifier = Modifier.padding(vertical = 6.dp),
                            )
                        }
                    }
                    repeat(2 - rowCrops.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            PillButton(
                text = t.s("Take photo", "புகைப்படம் எடுக்கவும்"),
                onClick = onCamera,
                enabled = cropId != null,
            )
            PillButton(
                text = t.s("Choose from gallery", "கேலரியிலிருந்து தேர்வு"),
                onClick = onGallery,
                enabled = cropId != null,
                filled = false,
            )
            if (cropId == null) {
                Text(
                    t.s("Select a crop first", "முதலில் பயிரைத் தேர்ந்தெடுக்கவும்"),
                    color = Red,
                    fontSize = 13.sp,
                )
            }

            // Green info card (like the weather card in the reference)
            SoftCard(color = Green) {
                Text(t.s("Photo tip", "புகைப்படக் குறிப்பு"), fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    t.s(
                        "Photograph one leaf in good daylight, filling the frame.",
                        "நல்ல வெளிச்சத்தில் ஒரு இலையை முழுமையாகத் தெரியும்படி புகைப்படம் எடுக்கவும்."
                    ),
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.92f),
                )
            }

            if (recent.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        t.s("Recent scans", "சமீபத்திய சோதனைகள்"),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = GreenDark,
                    )
                    TextButton(onClick = onHistory) { Text(t.s("View all", "அனைத்தும்"), color = Green) }
                }
                recent.forEach { HistoryRow(t, it, advice, dateFormat) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ---------- Result ----------
@Composable
private fun ResultScreen(
    t: T,
    cropId: String?,
    imageUri: Uri?,
    onBack: () -> Unit,
    onChangeCrop: (String) -> Unit,
) {
    val context = LocalContext.current
    val bitmap = remember(imageUri) { imageUri?.let { loadBitmap(context, it, 1024) } }
    val crop = CROPS.firstOrNull { it.id == cropId }

    // The model is loaded once; if the files are missing we show a message instead of crashing.
    val classifier = remember {
        runCatching { Classifier(context) }
            .onFailure { android.util.Log.e("AgriDoc", "Model load failed", it) }
    }
    var outcome by remember(imageUri, cropId) { mutableStateOf<ClassifyResult?>(null) }
    var quality by remember(imageUri, cropId) { mutableStateOf<QualityReport?>(null) }
    var severity by remember(imageUri, cropId) { mutableStateOf<Float?>(null) }
    // Remembers which photo was already saved to History (survives screen rotation)
    var savedFor by rememberSaveable { mutableStateOf<String?>(null) }
    // History id of the current result (feedback is attached to it); null = nothing saved for this photo
    var savedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showDetails by remember { mutableStateOf(false) }

    LaunchedEffect(bitmap, cropId) {
        val bmp = bitmap ?: return@LaunchedEffect

        // 1. photo quality (blur, brightness, is there a leaf?)
        val q = withContext(Dispatchers.Default) { runCatching { QualityCheck.analyse(bmp) }.getOrNull() }
        quality = q
        severity = withContext(Dispatchers.Default) { runCatching { Severity.estimate(bmp) }.getOrNull() }

        // 2. disease prediction
        val c = classifier.getOrNull() ?: return@LaunchedEffect
        val res = withContext(Dispatchers.Default) {
            runCatching { c.classify(bmp, cropId) }.getOrNull()
        }
        outcome = res

        // 3. save to History (once per photo)
        // (a photo whose crop looks wrong is not saved until the crop is corrected)
        val key = "$imageUri|$cropId"
        val wrongCrop = res?.suggestedCrop(cropId) != null
        if (res != null && cropId != null && !wrongCrop && savedFor != key) {
            savedFor = key
            val top = res.top.first()
            val noLeaf = q?.noLeaf == true
            val sure = top.confidence >= CONFIDENCE_THRESHOLD &&
                    res.cropMass >= MIN_CROP_MASS && !noLeaf
            // a photo with no leaf is saved as "none__no_leaf" so History does not show a made-up disease
            val savedLabel = if (noLeaf) "none__no_leaf" else top.label
            val savedConf = if (noLeaf) 0f else top.confidence
            savedId = withContext(Dispatchers.IO) {
                runCatching { HistoryStore.add(context, bmp, cropId, savedLabel, savedConf, sure) }.getOrNull()
            }
        } else if (savedFor != key) {
            savedId = null   // this result was not saved (wrong crop etc.), so no feedback for it
        }
    }

    val result = outcome
    // Names and treatment tips (assets/advice.json); if missing, we fall back to plain names.
    val advice = remember { runCatching { AdviceRepo.load(context) }.getOrNull() ?: emptyMap() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White).clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) { Text("←", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = GreenDark) }
            Text(t.s("Result", "முடிவு"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = GreenDark)
            if (crop != null) {
                Pill(if (t.tamil) crop.ta else crop.en, GreenSoft, GreenDark)
            }
        }

        if (bitmap != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFFE6EDE0))
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
        } else {
            Text(t.s("Could not load the photo.", "புகைப்படத்தை ஏற்ற முடியவில்லை."))
        }

        quality?.let { QualityBanner(t, it) }

        when {
            classifier.isFailure -> {
                SoftCard(color = RedSoft, border = null) {
                    Text(
                        t.s("Model could not be loaded.", "மாடலை ஏற்ற முடியவில்லை."),
                        color = Red,
                        fontWeight = FontWeight.Bold,
                    )
                    // Technical detail, so we can see what actually went wrong
                    val err = classifier.exceptionOrNull()
                    Text("${err?.javaClass?.simpleName}: ${err?.message}".take(600), fontSize = 12.sp)
                }
            }
            quality?.noLeaf == true -> {
                // no leaf in the photo: the tips card above is enough, so no prediction is shown
            }
            result != null -> {
                PredictionCard(t, result, advice, cropId, severity, onChangeCrop)
                val id = savedId
                val topNow = result.top.first()
                val sureNow = topNow.confidence >= CONFIDENCE_THRESHOLD &&
                        result.cropMass >= MIN_CROP_MASS && result.suggestedCrop(cropId) == null
                if (id != null && cropId != null && result.suggestedCrop(cropId) == null) {
                    FeedbackSection(t, advice, cropId, topNow, sureNow, id)
                }
            }
            bitmap != null -> {
                SoftCard(center = true) {
                    Text(t.s("Analysing the leaf…", "இலையை ஆய்வு செய்கிறது…"))
                }
            }
        }

        if (result != null && quality?.noLeaf != true) {
            Text(
                t.s(
                    "This is an AI suggestion, not a confirmed diagnosis. For serious crop problems, consult your local agriculture officer.",
                    "இது AI பரிந்துரை மட்டுமே, உறுதிசெய்யப்பட்ட நோயறிதல் அல்ல. தீவிரமான பிரச்சனைகளுக்கு உங்கள் அருகிலுள்ள வேளாண் அலுவலரை அணுகவும்."
                ),
                fontSize = 12.sp,
                color = Color(0xFF5F6B5C),
            )
        }

        // Testing aids, hidden until opened (remove before the final release)
        if (quality != null || result != null) {
            TextButton(onClick = { showDetails = !showDetails }) {
                Text(
                    (if (showDetails) "▾ " else "▸ ") + t.s("Technical details", "தொழில்நுட்ப விவரங்கள்"),
                    fontSize = 13.sp,
                )
            }
            if (showDetails) {
                quality?.let { q ->
                    Text(
                        "Photo check: sharpness ${q.sharpness.roundToInt()}, brightness ${q.brightness.roundToInt()}, " +
                                "leaf ${(q.leafFraction * 100).roundToInt()}%, green ${(q.greenFraction * 100).roundToInt()}%",
                        fontSize = 11.sp,
                    )
                }
                if (severity != null) Text("Severity raw: ${(severity!! * 100).roundToInt()}%", fontSize = 11.sp)
                if (result != null) {
                    Text(
                        "Crop match: ${(result.cropMass * 100).roundToInt()}%   |   Model's view: " +
                                result.cropMasses.entries.sortedByDescending { it.value }.take(3)
                                    .joinToString(", ") { "${it.key} ${(it.value * 100).roundToInt()}%" },
                        fontSize = 11.sp,
                    )
                    if (result.suggestedCrop(cropId) == null) {
                        Text(t.s("Other possibilities", "பிற சாத்தியங்கள்"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        result.top.drop(1).forEach {
                            Text("• ${labelName(t, advice, it.label)} — ${(it.confidence * 100).roundToInt()}%", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// Thumbs up / down under a result. A thumbs-down (or a "not sure" result) asks for the real problem,
// so the corrected photo can be used to retrain the model.
@Composable
private fun FeedbackSection(
    t: T,
    advice: Map<String, AdviceEntry>,
    cropId: String,
    predicted: Prediction,
    sure: Boolean,
    id: Long,
) {
    val context = LocalContext.current
    var saved by remember(id) { mutableStateOf(FeedbackStore.get(context, id)) }
    var choosing by remember(id) { mutableStateOf(false) }

    fun save(correct: Boolean, actual: String) {
        val item = FeedbackItem(id, cropId, predicted.label, predicted.confidence, correct, actual)
        FeedbackStore.save(context, item)
        saved = item
        choosing = false
    }

    SoftCard {
        Text(
            if (sure) t.s("Was this result correct?", "இந்த முடிவு சரியா?")
            else t.s("Do you know the real problem? Tell us.", "உண்மையான பிரச்சனை தெரியுமா? எங்களுக்குச் சொல்லுங்கள்."),
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )

        val s = saved
        if (choosing || (s == null && !sure)) {
            Text(t.s("What is the real problem?", "உண்மையான பிரச்சனை என்ன?"))
            val options = advice.keys.filter { it.startsWith("${cropId}__") && it != predicted.label }.sorted()
            options.forEach { key ->
                OutlinedButton(
                    onClick = { save(false, key) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(labelName(t, advice, key)) }
            }
            OutlinedButton(
                onClick = { save(false, "none__not_a_leaf") },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(t.s("It is not a leaf at all", "இது இலையே அல்ல")) }
            OutlinedButton(
                onClick = { save(false, "none__other_crop") },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(t.s("A leaf of a different crop", "வேறு பயிரின் இலை")) }
            OutlinedButton(
                onClick = { save(false, "") },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(t.s("I don't know", "எனக்குத் தெரியாது")) }
            if (sure) TextButton(onClick = { choosing = false }) { Text(t.s("Cancel", "ரத்து செய்")) }
        } else if (s != null) {
            Text(
                t.s("Thank you! Saved on your phone.", "நன்றி! உங்கள் ஃபோனில் சேமிக்கப்பட்டது.") +
                        if (!s.correct && s.actual.isNotEmpty() && !s.actual.startsWith("none__"))
                            "  (" + labelName(t, advice, s.actual) + ")" else "",
                color = GreenDark,
            )
            TextButton(onClick = { choosing = !sure; saved = null }) { Text(t.s("Change my answer", "என் பதிலை மாற்று")) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { save(true, "") }, shape = RoundedCornerShape(50)) {
                    Text("👍  " + t.s("Yes", "ஆம்"))
                }
                OutlinedButton(onClick = { choosing = true }, shape = RoundedCornerShape(50)) {
                    Text("👎  " + t.s("No, wrong", "இல்லை, தவறு"))
                }
            }
        }
    }
}

@Composable
private fun QualityBanner(t: T, q: QualityReport) {
    if (!q.hasWarning) return
    SoftCard(color = AmberSoft, border = null) {
        Text(
            t.s("Photo quality tips", "புகைப்படத் தரக் குறிப்புகள்"),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = Amber,
        )
        if (q.noLeaf) Text(
            "• " + t.s(
                "No leaf found in the photo. Fill the frame with one leaf.",
                "புகைப்படத்தில் இலை தெரியவில்லை. ஒரு இலை சட்டகம் முழுவதும் தெரியும்படி எடுக்கவும்."
            ), color = Amber
        )
        if (q.smallLeaf) Text(
            "• " + t.s(
                "The leaf looks small in the photo. Move closer.",
                "இலை சிறியதாகத் தெரிகிறது. அருகில் சென்று எடுக்கவும்."
            ), color = Amber
        )
        if (q.blurry) Text(
            "• " + t.s(
                "The photo looks blurry. Hold the phone steady, tap the screen to focus, and retake.",
                "புகைப்படம் மங்கலாக உள்ளது. கையை அசையாமல் பிடித்து, திரையைத் தொட்டு ஃபோகஸ் செய்து மீண்டும் எடுக்கவும்."
            ), color = Amber
        )
        if (q.tooDark) Text(
            "• " + t.s(
                "Too dark. Take the photo in daylight and avoid deep shade.",
                "வெளிச்சம் குறைவு. பகல் வெளிச்சத்தில், அடர் நிழலைத் தவிர்த்து எடுக்கவும்."
            ), color = Amber
        )
        if (q.tooBright) Text(
            "• " + t.s(
                "Too bright. Avoid harsh direct sunlight on the leaf; shade it with your hand.",
                "மிகவும் பிரகாசமாக உள்ளது. இலையில் நேரடிக் கடும் வெயிலைத் தவிர்க்கவும்; கையால் நிழல் தரவும்."
            ), color = Amber
        )
    }
}

@Composable
private fun PredictionCard(
    t: T,
    r: ClassifyResult,
    advice: Map<String, AdviceEntry>,
    selectedCrop: String?,
    severity: Float?,
    onChangeCrop: (String) -> Unit,
) {
    val top = r.top.first()
    val suggestion = r.suggestedCrop(selectedCrop)   // e.g. "paddy" when the photo looks like another crop
    val sure = top.confidence >= CONFIDENCE_THRESHOLD && r.cropMass >= MIN_CROP_MASS && suggestion == null
    var showChem by remember { mutableStateOf(false) }

    if (suggestion != null) {
        // The photo looks like a different crop than the one selected
        val suggested = CROPS.firstOrNull { it.id == suggestion }
        val selected = CROPS.firstOrNull { it.id == selectedCrop }
        if (suggested != null) {
            val sugName = if (t.tamil) suggested.ta else suggested.en
            val selName = if (t.tamil) selected?.ta.orEmpty() else selected?.en.orEmpty()
            SoftCard(color = AmberSoft, border = null) {
                Text(
                    t.s(
                        "This photo looks like a $sugName leaf, but $selName is selected.",
                        "இந்தப் புகைப்படம் $sugName இலை போலத் தெரிகிறது, ஆனால் $selName தேர்ந்தெடுக்கப்பட்டுள்ளது."
                    ),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Amber,
                )
                Button(
                    onClick = { onChangeCrop(suggestion) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(t.s("Check as $sugName", "$sugName என்று சரிபார்க்கவும்")) }
            }
        }
    } else if (sure) {
        val entry = advice[top.label]

        // 1. The answer
        SoftCard(color = GreenSoft, border = null) {
            Text(t.s("Most likely", "அதிக வாய்ப்புள்ளது"), fontSize = 13.sp, color = GreenDark)
            Text(labelName(t, advice, top.label), fontSize = if (t.tamil) 24.sp else 28.sp, fontWeight = FontWeight.Bold, color = GreenDark)
            val level = if (top.confidence >= 0.9f) t.s("High", "அதிகம்") else t.s("Medium", "நடுத்தரம்")
            Pill(
                t.s("Confidence: ", "நம்பகத்தன்மை: ") + level + " (${(top.confidence * 100).roundToInt()}%)",
                Color.White, GreenDark,
            )
            LinearProgressIndicator(
                progress = { top.confidence },
                modifier = Modifier.fillMaxWidth().height(8.dp),
            )
        }

        // 2. Severity: only for disease / virus / nutrient results (not healthy leaves or pests)
        if (severity != null && entry != null && entry.type in listOf("disease", "virus", "nutrient")) {
            val pct = (severity * 100).roundToInt()
            val levelEn: String
            val levelTa: String
            val pillBg: Color
            val pillFg: Color
            when {
                severity < SEVERITY_MILD_MAX -> { levelEn = "Mild"; levelTa = "லேசானது"; pillBg = GreenSoft; pillFg = GreenDark }
                severity < SEVERITY_MODERATE_MAX -> { levelEn = "Moderate"; levelTa = "நடுத்தரம்"; pillBg = AmberSoft; pillFg = Amber }
                else -> { levelEn = "Severe"; levelTa = "கடுமையானது"; pillBg = RedSoft; pillFg = Red }
            }
            SoftCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t.s("Severity (estimate)", "தீவிரம் (மதிப்பீடு)"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Pill(t.s(levelEn, levelTa), pillBg, pillFg)
                }
                Text(
                    t.s(
                        "About $pct% of the leaf looks affected",
                        "இலையின் சுமார் $pct% பாதிக்கப்பட்டதாகத் தெரிகிறது"
                    )
                )
                LinearProgressIndicator(
                    progress = { severity.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = pillFg,
                )
                Text(
                    t.s(
                        "Estimated from leaf colour only. Best with one leaf on a plain background.",
                        "இலையின் நிறத்தை வைத்து மட்டுமே மதிப்பிடப்பட்டது. சாதாரண பின்னணியில் ஒரு இலை இருந்தால் சிறந்தது."
                    ),
                    fontSize = 11.sp,
                    color = Color(0xFF5F6B5C),
                )
            }
        }

        // 3. What to do
        if (entry != null) {
            SoftCard {
                Text(
                    when (entry.type) {
                        "healthy" -> t.s("Your leaf looks healthy", "இலை ஆரோக்கியமாகத் தெரிகிறது")
                        "pest" -> t.s("What you can do (pest)", "செய்ய வேண்டியவை (பூச்சி)")
                        "nutrient" -> t.s("What you can do (nutrition)", "செய்ய வேண்டியவை (ஊட்டச்சத்து)")
                        else -> t.s("What you can do", "செய்ய வேண்டியவை")
                    },
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                (if (t.tamil) entry.careTa else entry.careEn).forEach { Text("• $it") }

                val chemText = if (t.tamil) entry.chemTa else entry.chemEn
                if (chemText.isNotBlank()) {
                    TextButton(onClick = { showChem = !showChem }) {
                        Text(
                            (if (showChem) "▾ " else "▸ ") + t.s("Chemical options", "இரசாயன மருந்துகள்"),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (showChem) Text(chemText)
                }
            }
        }
    } else {
        // Not sure
        SoftCard(color = RedSoft, border = null) {
            Text(
                t.s(
                    "Not sure — please retake the photo",
                    "உறுதியாகத் தெரியவில்லை — மீண்டும் புகைப்படம் எடுக்கவும்"
                ),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Red,
            )
            if (r.cropMass < MIN_CROP_MASS) {
                Text(
                    t.s(
                        "This may not be a leaf of the selected crop. Check the crop you chose.",
                        "இது தேர்ந்தெடுத்த பயிரின் இலையாக இல்லாமல் இருக்கலாம். தேர்வைச் சரிபார்க்கவும்."
                    )
                )
            } else {
                Text(
                    t.s(
                        "Take a close, sharp photo of one leaf in daylight, filling the frame.",
                        "நல்ல வெளிச்சத்தில் ஒரு இலையை நெருக்கமாக, தெளிவாகப் புகைப்படம் எடுக்கவும்."
                    )
                )
            }
            Text(t.s("Closest guesses", "நெருங்கிய கணிப்புகள்"), fontWeight = FontWeight.SemiBold)
            r.top.forEach { Text("• ${labelName(t, advice, it.label)}") }
        }
    }
}

// Sends feedback.json + the photos as one zip (WhatsApp, Gmail, Drive...)
private fun shareFeedback(context: Context) {
    val file = FeedbackStore.exportZip(context) ?: return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/zip"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null))
}

// "paddy__brown_spot" -> "Brown spot"
private fun prettyLabel(label: String): String =
    label.substringAfter("__").replace('_', ' ').replaceFirstChar { it.uppercase() }

// ---------- History ----------
@Composable
private fun HistoryScreen(t: T, onBack: () -> Unit) {
    val context = LocalContext.current
    val advice = remember { runCatching { AdviceRepo.load(context) }.getOrNull() ?: emptyMap() }
    val history = remember { mutableStateListOf<HistoryItem>().apply { addAll(HistoryStore.load(context)) } }
    val dateFormat = remember { java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(t.s("History", "வரலாறு"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = GreenDark)
            if (history.isNotEmpty()) {
                TextButton(onClick = {
                    HistoryStore.clear(context)
                    history.clear()
                }) { Text(t.s("Clear all", "அனைத்தையும் அழி")) }
            }
        }

        val feedbackCount = remember { FeedbackStore.count(context) }
        if (feedbackCount > 0) {
            OutlinedButton(
                onClick = { shareFeedback(context) },
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(t.s("Share feedback data ($feedbackCount)", "கருத்துத் தரவைப் பகிர் ($feedbackCount)")) }
        }

        if (history.isEmpty()) {
            SoftCard(center = true) {
                Text(t.s("No history yet.", "இன்னும் வரலாறு இல்லை."))
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(history, key = { it.id }) { item ->
                    HistoryRow(t, item, advice, dateFormat)
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    t: T,
    item: HistoryItem,
    advice: Map<String, AdviceEntry>,
    dateFormat: java.text.SimpleDateFormat,
) {
    val context = LocalContext.current
    val thumb = remember(item.id) {
        BitmapFactory.decodeFile(HistoryStore.thumbFile(context, item.id).absolutePath)
    }
    val crop = CROPS.firstOrNull { it.id == item.cropId }
    val name = labelName(t, advice, item.label)

    SoftCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.size(76.dp).clip(RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Spacer(Modifier.size(76.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (item.label.startsWith("none__")) {
                    Text(t.s("No leaf found", "இலை தெரியவில்லை"), fontWeight = FontWeight.Bold, color = Red)
                } else if (item.sure) {
                    Text(name, fontWeight = FontWeight.Bold, color = GreenDark)
                } else {
                    Text(
                        t.s("Not sure", "உறுதியில்லை") + " (" + t.s("closest: ", "நெருங்கியது: ") + name + ")",
                        fontWeight = FontWeight.Bold,
                        color = Red,
                    )
                }
                // the percentage is only shown for results the app was sure about
                val percentText = if (item.sure) " • ${(item.confidence * 100).roundToInt()}%" else ""
                Text(
                    (if (t.tamil) crop?.ta else crop?.en).orEmpty() + percentText,
                    fontSize = 13.sp,
                )
                Text(dateFormat.format(java.util.Date(item.id)), fontSize = 12.sp, color = Color(0xFF5F6B5C))
            }
        }
    }
}

// Loads a photo, shrinks it to avoid running out of memory, and fixes camera rotation.
private fun loadBitmap(context: Context, uri: Uri, maxSize: Int): Bitmap? {
    return try {
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }

        var sample = 1
        while (bounds.outWidth / sample > maxSize * 2 || bounds.outHeight / sample > maxSize * 2) {
            sample *= 2
        }

        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return null

        val rotation = resolver.openInputStream(uri)?.use { stream ->
            when (
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            ) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        if (rotation == 0f) {
            bmp
        } else {
            Bitmap.createBitmap(
                bmp, 0, 0, bmp.width, bmp.height,
                Matrix().apply { postRotate(rotation) }, true
            )
        }
    } catch (e: Exception) {
        null
    }
}