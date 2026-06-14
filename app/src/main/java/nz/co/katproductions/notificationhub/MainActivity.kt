package nz.co.katproductions.notificationhub

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import nz.co.katproductions.notificationhub.ui.theme.NotificationHubTheme
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import android.util.Log
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import nz.co.katproductions.notificationhub.BuildConfig
import java.text.DateFormat
import java.util.Date

private val TigerOrange = Color(0xFFF47A20)
private val Navy = Color(0xFF17202B)
private val NavySoft = Color(0xFF263445)
private val ScreenBackground = Color(0xFFF3F5F7)
private val TextPrimary = Color(0xFF1C2430)
private val TextMuted = Color(0xFF667386)
private val PillGreenBackground = Color(0xFFE8F7EF)
private val PillGreenText = Color(0xFF167A4A)
private val PillAmberBackground = Color(0xFFFFF3DF)
private val PillAmberText = Color(0xFFAA5B00)
private val PillRedBackground = Color(0xFFFFEBE8)
private val PillRedText = Color(0xFFB42318)
private const val DismissThresholdFraction = 0.75f

private val ClinicFilters = listOf("BodyGood", "Myo Takapuna", "Myo Wairau", "Revival")
private val TypeFilters = listOf("New", "Move", "Cancel")

class MainActivity : ComponentActivity() {

    // -----------------------------------------
    // GOOGLE SIGN-IN SETUP
    // -----------------------------------------

    // 1. Create the Activity Result launcher for Google Sign-In
    private val signInLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            try {
                val account = task.getResult(ApiException::class.java)

                val idToken = account.idToken
                val email = account.email

                Log.d("MainActivity", "Google sign-in success. Email = $email")
                Log.d("MainActivity", "Google ID token (first 40 chars) = ${idToken?.take(40)}...")

                if (BuildConfig.DEBUG) {
                    Log.d("MainActivity", "Google ID token FULL = $idToken")
                }

                if (idToken == null || email == null) {
                    Log.e("MainActivity", "Missing idToken or email from Google account")
                    return@registerForActivityResult
                }

                // After we have a valid Google identity, get the FCM token
                FirebaseMessaging.getInstance().token
                    .addOnCompleteListener { taskToken ->
                        if (!taskToken.isSuccessful) {
                            Log.e("MainActivity", "Fetching FCM token failed", taskToken.exception)
                            return@addOnCompleteListener
                        }

                        val fcmToken = taskToken.result
                        Log.d("MainActivity", "FCM token = $fcmToken")

                        NotificationHubRegistration.registerDeviceWithBackend(
                            this,
                            idToken,
                            email,
                            fcmToken
                        )
                    }

            } catch (e: ApiException) {
                Log.e("MainActivity", "Google sign-in failed", e)
            }
        }


    // 2. Build the Google Sign-In client
    private val googleSignInClient by lazy {
        val gso = GoogleSignInOptions.Builder(
            GoogleSignInOptions.DEFAULT_SIGN_IN
        )
            .requestIdToken(getString(R.string.server_client_id))  // Your Web Client ID
            .requestEmail()
            .build()

        GoogleSignIn.getClient(this, gso)
    }


    private fun startGoogleSignIn() {
        val signInIntent = googleSignInClient.signInIntent
        signInLauncher.launch(signInIntent)
    }
    // -----------------------------------------
    // END GOOGLE SIGN-IN SETUP
    // -----------------------------------------

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            Log.d("MainActivity", "Notification permission granted? $isGranted")
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 1. Request POST_NOTIFICATIONS on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // 2. Usual UI setup
        setContent {
            NotificationHubTheme {
                NotificationInboxApp()
            }
        }

        // 3. Start Google Sign-In flow (for now we auto-launch it)
        startGoogleSignIn()
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun NotificationInboxApp() {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var messages by remember { mutableStateOf(NotificationMessageStore.getMessages(context)) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var selectedType by remember { mutableStateOf<String?>(null) }
    var selectedClinic by remember { mutableStateOf<String?>(null) }

    DisposableEffect(context) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            mainHandler.post {
                messages = NotificationMessageStore.getMessages(context)
            }
        }

        NotificationMessageStore.registerChangeListener(context, listener)
        onDispose {
            NotificationMessageStore.unregisterChangeListener(context, listener)
        }
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        NotificationInboxScreen(
            messages = messages,
            selectedClinic = selectedClinic,
            selectedType = selectedType,
            onClinicSelected = { selectedClinic = it },
            onTypeSelected = { selectedType = it },
            onClearAll = { showClearAllDialog = true },
            onOpenMessage = { message ->
                val webUrl = message.webUrl ?: BuildConfig.NOTIFICATIONHUB_WEB_BASE_URL
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)))
            },
            onDismissMessage = { message ->
                NotificationMessageStore.deleteMessage(context, message.id)
                messages = NotificationMessageStore.getMessages(context)
            },
            modifier = Modifier.padding(innerPadding)
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Clear all messages?") },
            text = { Text("This will permanently remove every saved message.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        NotificationMessageStore.clearMessages(context)
                        messages = emptyList()
                        showClearAllDialog = false
                    }
                ) {
                    Text("Clear all", color = TigerOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun NotificationInboxScreen(
    messages: List<NotificationMessage>,
    selectedClinic: String?,
    selectedType: String?,
    onClinicSelected: (String?) -> Unit,
    onTypeSelected: (String?) -> Unit,
    onClearAll: () -> Unit,
    onOpenMessage: (NotificationMessage) -> Unit,
    onDismissMessage: (NotificationMessage) -> Unit,
    modifier: Modifier = Modifier
) {
    val displayMessages = messages.map { it.toDisplayMessage() }
    val filteredMessages = displayMessages.filter { message ->
        (selectedType == null || message.type == selectedType) &&
            (selectedClinic == null || message.clinic == selectedClinic)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ScreenBackground)
    ) {
        InboxHeader(
            messages = displayMessages,
            selectedClinic = selectedClinic,
            selectedType = selectedType,
            onClinicSelected = onClinicSelected,
            onTypeSelected = onTypeSelected,
            onClearAll = onClearAll
        )

        if (filteredMessages.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.tiger_icon),
                    contentDescription = "NotificationHub logo",
                    modifier = Modifier.size(80.dp)
                )
                Text(
                    text = if (messages.isEmpty()) "You're all caught up" else "No messages match the filters",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filteredMessages, key = { it.source.id }) { message ->
                NotificationMessageRow(
                    message = message,
                    onOpen = { onOpenMessage(message.source) },
                    onDismiss = { onDismissMessage(message.source) }
                )
            }
        }
    }
}

@Composable
fun InboxHeader(
    messages: List<NotificationMessageDisplay>,
    selectedClinic: String?,
    selectedType: String?,
    onClinicSelected: (String?) -> Unit,
    onTypeSelected: (String?) -> Unit,
    onClearAll: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Navy)
            .padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.tiger_icon),
                contentDescription = "NotificationHub logo",
                modifier = Modifier.size(42.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "Notification",
                        fontSize = fixedSp(18),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Hub",
                        fontSize = fixedSp(18),
                        color = TigerOrange,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "${messages.size} messages",
                    fontSize = fixedSp(11),
                    color = Color(0xFFAEB8C6)
                )
            }
            if (messages.isNotEmpty()) {
                IconButton(onClick = onClearAll) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete_24),
                        contentDescription = "Clear all messages",
                        tint = Color.White
                    )
                }
            }
        }

        FilterGroup {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterButton(
                    label = "All",
                    selected = selectedType == null,
                    modifier = Modifier.weight(1f),
                    filledWhenSelected = true,
                    onClick = { onTypeSelected(null) }
                )
                TypeFilters.forEach { type ->
                    FilterButton(
                        label = type,
                        selected = selectedType == type,
                        accent = typeColor(type).text,
                        dotColor = typeColor(type).text,
                        modifier = Modifier.weight(1f),
                        filledWhenSelected = true,
                        onClick = { onTypeSelected(type) }
                    )
                }
            }
        }

        FilterGroup {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    FilterButton(
                        label = "All clinics",
                        selected = selectedClinic == null,
                        modifier = Modifier.weight(1.25f),
                        filledWhenSelected = true,
                        onClick = { onClinicSelected(null) }
                    )
                    listOf("BodyGood", "Revival").forEach { clinic ->
                        FilterButton(
                            label = clinic,
                            selected = selectedClinic == clinic,
                            modifier = Modifier.weight(1f),
                            filledWhenSelected = true,
                            onClick = { onClinicSelected(if (selectedClinic == clinic) null else clinic) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf("Myo Takapuna", "Myo Wairau").forEach { clinic ->
                        FilterButton(
                            label = clinic,
                            selected = selectedClinic == clinic,
                            modifier = Modifier.weight(1f),
                            filledWhenSelected = true,
                            onClick = { onClinicSelected(if (selectedClinic == clinic) null else clinic) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationMessageRow(
    message: NotificationMessageDisplay,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                onDismiss()
                true
            } else {
                false
            }
        },
        positionalThreshold = { totalDistance -> totalDistance * DismissThresholdFraction }
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.fillMaxWidth(),
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TigerOrange)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = "Clear",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen),
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            )
        ) {
            Row(
                modifier = Modifier
                    .height(IntrinsicSize.Min)
                    .defaultMinSize(minHeight = 104.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(4.dp)
                        .background(typeColor(message.type).text)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TypePill(message.type)
                        Text(
                            text = compactAppointmentTime(message.appointmentTime),
                            modifier = Modifier.weight(1.55f),
                            fontSize = fixedSp(15),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = message.clinic,
                            modifier = Modifier.weight(0.95f),
                            fontSize = fixedSp(15),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color(0xFFE1E6EC))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            Text(
                                text = message.client,
                                fontSize = fixedSp(17),
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = message.service,
                                fontSize = fixedSp(14),
                                lineHeight = fixedSp(15),
                                color = TextMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = ">",
                            color = TextMuted,
                            fontSize = fixedSp(18)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FilterButton(
    label: String,
    count: Int? = null,
    selected: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = TigerOrange,
    dotColor: Color? = null,
    filledWhenSelected: Boolean = false,
    onClick: () -> Unit
) {
    val background = if (selected && filledWhenSelected) accent else if (selected) NavySoft else Color(0xFF202B38)
    val border = if (selected) accent else Color(0xFF354457)
    Row(
        modifier = modifier
            .height(32.dp)
            .border(1.dp, border, RoundedCornerShape(18.dp))
            .background(background, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, RoundedCornerShape(999.dp))
            )
        }
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            fontSize = fixedSp(11),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        if (count != null) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) TigerOrange else Color(0xFFAEB8C6),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun FilterGroup(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, TigerOrange, RoundedCornerShape(22.dp))
            .padding(5.dp)
    ) {
        content()
    }
}

@Composable
fun TypePill(type: String) {
    val colors = typeColor(type)
    Box(
        modifier = Modifier
            .width(54.dp)
            .height(22.dp)
            .background(colors.background, RoundedCornerShape(999.dp))
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = type,
            modifier = Modifier.padding(bottom = 1.dp),
            fontSize = fixedSp(9),
            lineHeight = fixedSp(9),
            color = colors.text,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

data class NotificationMessageDisplay(
    val source: NotificationMessage,
    val type: String,
    val clinic: String,
    val client: String,
    val appointmentTime: String,
    val service: String
)

private data class PillColors(
    val background: Color,
    val text: Color
)

private fun NotificationMessage.toDisplayMessage(): NotificationMessageDisplay {
    val bodyLines = body
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toList()

    return NotificationMessageDisplay(
        source = this,
        type = normalizeType(title),
        clinic = normalizeClinic(extractClinic(title)),
        client = bodyLines.getOrNull(0).orEmpty().ifBlank { "Unknown client" },
        appointmentTime = bodyLines.getOrNull(1).orEmpty().ifBlank { formatReceivedAt(receivedAtMillis) },
        service = bodyLines.drop(2).joinToString(" ").ifBlank { bodyLines.getOrNull(2).orEmpty() }
    )
}

private fun normalizeType(title: String): String {
    val lower = title.lowercase()
    return when {
        "cancel" in lower -> "Cancel"
        "moved" in lower || "move" in lower -> "Move"
        else -> "New"
    }
}

private fun extractClinic(title: String): String {
    val afterColon = title.substringAfter(':', title).trim()
    return afterColon
        .removePrefix("New Booking")
        .removePrefix("Booking Moved")
        .removePrefix("Booking Cancelled")
        .removePrefix("New")
        .removePrefix("Move")
        .removePrefix("Moved")
        .removePrefix("Cancel")
        .removePrefix("Cancelled")
        .trim()
        .ifBlank { "BodyGood" }
}

private fun normalizeClinic(clinic: String): String =
    when (clinic.trim().lowercase()) {
        "bodygood", "body good" -> "BodyGood"
        "myo bodyworks - takapuna", "myo takapuna" -> "Myo Takapuna"
        "myo bodyworks - wairau", "myo bodyworks - wairau valley", "myo wairau" -> "Myo Wairau"
        "revival massage", "revival massage and movement", "revival" -> "Revival"
        else -> clinic.trim().ifBlank { "BodyGood" }
    }

private fun typeColor(type: String): PillColors =
    when (type) {
        "Move" -> PillColors(PillAmberBackground, PillAmberText)
        "Cancel" -> PillColors(PillRedBackground, PillRedText)
        else -> PillColors(PillGreenBackground, PillGreenText)
    }

@Composable
private fun fixedSp(value: Int) = (value / LocalDensity.current.fontScale).sp

private fun compactAppointmentTime(value: String): String =
    value
        .replace(Regex("^[A-Za-z]{3} "), "")
        .replace(" 2026 ", " ")
        .replace("AM", "am")
        .replace("PM", "pm")

private fun formatReceivedAt(receivedAtMillis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(receivedAtMillis))

private val previewMessages = listOf(
    NotificationMessage(
        id = "1",
        receivedAtMillis = 1_767_213_600_000,
        title = "New Booking: BodyGood",
        body = "Alex Morgan\nThu 21 May 2026 9:30AM\nMassage"
    ),
    NotificationMessage(
        id = "2",
        receivedAtMillis = 1_767_210_000_000,
        title = "Booking Moved: BodyGood",
        body = "Jamie Lee\nThu 21 May 2026 1:15PM\nPhysiotherapy"
    )
)

@Preview(showBackground = true)
@Composable
fun NotificationInboxPreview() {
    NotificationHubTheme {
        NotificationInboxScreen(
            messages = previewMessages,
            selectedClinic = null,
            selectedType = null,
            onClinicSelected = {},
            onTypeSelected = {},
            onClearAll = {},
            onOpenMessage = {},
            onDismissMessage = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
fun EmptyNotificationInboxPreview() {
    NotificationHubTheme {
        NotificationInboxScreen(
            messages = emptyList(),
            selectedClinic = null,
            selectedType = null,
            onClinicSelected = {},
            onTypeSelected = {},
            onClearAll = {},
            onOpenMessage = {},
            onDismissMessage = {}
        )
    }
}

