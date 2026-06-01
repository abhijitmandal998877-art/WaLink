package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.database.AppSettings
import com.example.database.AutoReplyHistory
import com.example.database.AutoReplyRule
import com.example.ui.AutoLinkViewModel
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val viewModel: AutoLinkViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF030712) // Slate luxury deep black canvas
                ) {
                    AutoLinkAppScreen(viewModel = viewModel)
                }
            }
        }
    }
}

fun isNotificationServiceEnabled(context: Context): Boolean {
    val pkgName = context.packageName
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
    if (!flat.isNullOrEmpty()) {
        val names = flat.split(":")
        for (name in names) {
            val cn = android.content.ComponentName.unflattenFromString(name)
            if (cn != null && cn.packageName == pkgName) {
                return true
            }
        }
    }
    return false
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AutoLinkAppScreen(viewModel: AutoLinkViewModel) {
    val context = LocalContext.current
    
    // Check permission status periodically
    var isPermissionGranted by remember { mutableStateOf(isNotificationServiceEnabled(context)) }

    // State bindings
    val rules by viewModel.rulesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val history by viewModel.historyFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by viewModel.settingsFlow.collectAsStateWithLifecycle(initialValue = null)
    val isLoading by viewModel.isSettingsLoading.collectAsStateWithLifecycle()

    // Dialog sheets variables
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf("RULES") } // "RULES", "SETTINGS", "SANDBOX", "LOGS"

    // New Rule Input states
    var newTrigger by remember { mutableStateOf("") }
    var newReply by remember { mutableStateOf("") }
    var isExactMatchSelected by remember { mutableStateOf(false) }

    // Simulation tool states
    var simSender by remember { mutableStateOf("Abhijit") }
    var simMessage by remember { mutableStateOf("Hi") }
    var simIsGroup by remember { mutableStateOf(false) }
    var simAppSource by remember { mutableStateOf("WhatsApp") } // WhatsApp, Telegram, WhatsApp Business
    var simulationFeedbackMsg by remember { mutableStateOf<String?>(null) }

    // Synchronize permission checker
    LaunchedEffect(Unit) {
        while (true) {
            isPermissionGranted = isNotificationServiceEnabled(context)
            delay(1500)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Unique tech logo link icon with micro neon indicator
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF2DD4BF), Color(0xFF0369A1))
                                    ), CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = "Logo icon",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        
                        Column {
                            Text(
                                text = "AutoLinkAI",
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 18.sp,
                                lineHeight = 22.sp
                            )
                            Text(
                                text = "Smart Auto-Responder Engine",
                                color = Color(0xFF2DD4BF),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                },
                actions = {
                    // Modern Minimalist Pulsing Indicator widget
                    val activeColor = if (settings?.isAutoResponderActive == true && isPermissionGranted) {
                        Color(0xFF10B981) // Neon Green
                    } else {
                        Color(0xFFEF4444) // Flat red warning
                    }
                    
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(end = 16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(activeColor, CircleShape)
                        )
                        Text(
                            text = if (settings?.isAutoResponderActive == true && isPermissionGranted) "MONITORING" else "PAUSED",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = activeColor.copy(alpha = 0.9f),
                            fontFamily = FontFamily.Monospace
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0B0F19),
                    titleContentColor = Color.White
                )
            )
        },
        bottomBar = {
            // Elegant Navigation System supporting full-screen configurations
            NavigationBar(
                containerColor = Color(0xFF0B0F19),
                contentColor = Color.LightGray,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                NavigationBarItem(
                    selected = activeTab == "RULES",
                    onClick = { activeTab = "RULES" },
                    icon = { Icon(Icons.Default.List, contentDescription = "Rules") },
                    label = { Text("Response Rules", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF2DD4BF),
                        selectedTextColor = Color(0xFF2DD4BF),
                        indicatorColor = Color(0xFF112240),
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray
                    )
                )

                NavigationBarItem(
                    selected = activeTab == "SETTINGS",
                    onClick = { activeTab = "SETTINGS" },
                    icon = { Icon(Icons.Default.Tune, contentDescription = "Filters") },
                    label = { Text("Filters & Apps", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF2DD4BF),
                        selectedTextColor = Color(0xFF2DD4BF),
                        indicatorColor = Color(0xFF112240),
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray
                    )
                )

                NavigationBarItem(
                    selected = activeTab == "SANDBOX",
                    onClick = { activeTab = "SANDBOX" },
                    icon = { Icon(Icons.Default.SendToMobile, contentDescription = "Simulate") },
                    label = { Text("Sim Sandbox", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF2DD4BF),
                        selectedTextColor = Color(0xFF2DD4BF),
                        indicatorColor = Color(0xFF112240),
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray
                    )
                )

                NavigationBarItem(
                    selected = activeTab == "LOGS",
                    onClick = { activeTab = "LOGS" },
                    icon = { Icon(Icons.Default.History, contentDescription = "History") },
                    label = { Text("App Logs", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF2DD4BF),
                        selectedTextColor = Color(0xFF2DD4BF),
                        indicatorColor = Color(0xFF112240),
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray
                    )
                )
            }
        }
    ) { innerPadding ->
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AutoLinkLoadingAnimation()
                    Text(
                        text = "Synchronizing database...",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(Color(0xFF030712))
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp)
            ) {
                // 1. Alert Banner for Device Permission Request
                if (!isPermissionGranted) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFF3F1B0B),
                                contentColor = Color(0xFFFEF3C7)
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFFD97706), RoundedCornerShape(16.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Warning Notification Settings Required",
                                        tint = Color(0xFFFBBF24)
                                    )
                                    Text(
                                        text = "Permission Not Detected",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = Color.White
                                    )
                                }
                                Text(
                                    text = "AutoLinkAI needs system notification access to read incoming messages and instantly send auto responses without opening the main apps.",
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    color = Color(0xFFFDE68A),
                                    lineHeight = 16.sp
                                )
                                Button(
                                    onClick = {
                                        val intent = Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(intent)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFFD97706),
                                        contentColor = Color.White
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("notification_grant_btn")
                                ) {
                                    Text("Open Android Access Settings", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // 2. Main Auto responder active monitor toggle
                item {
                    val isActive = settings?.isAutoResponderActive == true
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isActive) Color(0xFF0F2530) else Color(0xFF1E293B)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = if (isActive) Color(0xFF2DD4BF).copy(alpha = 0.5f) else Color.Transparent,
                                shape = RoundedCornerShape(16.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Automated Engine Switch",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = if (isActive) "Engine is currently armed & active" else "Engine is paused/offline",
                                    fontSize = 12.sp,
                                    color = if (isActive) Color(0xFF2DD4BF) else Color(0xFF94A3B8)
                                )
                            }
                            Switch(
                                checked = isActive,
                                onCheckedChange = { viewModel.toggleAutoResponder(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF2DD4BF),
                                    checkedTrackColor = Color(0xFF0F766E),
                                    uncheckedThumbColor = Color(0xFF94A3B8),
                                    uncheckedTrackColor = Color(0xFF374151)
                                ),
                                modifier = Modifier.testTag("on_off_switch")
                            )
                        }
                    }
                }

                // 3. Tab Specific Content Nodes
                when (activeTab) {
                    "RULES" -> {
                        // Header section with modern Add rule button Action row
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Custom Trigger Rules",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Provide triggers for instant auto-replies",
                                        fontSize = 11.sp,
                                        color = Color.Gray
                                    )
                                }
                                Button(
                                    onClick = { showAddRuleDialog = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF2DD4BF),
                                        contentColor = Color(0xFF030712)
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add Rule", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (rules.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Inbox,
                                            contentDescription = "Empty",
                                            tint = Color.Gray,
                                            modifier = Modifier.size(40.dp)
                                        )
                                        Text(
                                            text = "No trigger rules defined. Click Add Rule above!",
                                            fontSize = 12.sp,
                                            color = Color.Gray,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            items(rules) { rule ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .background(Color(0xFF112240), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = "INCOMING: \"${rule.incomingTrigger}\"",
                                                        fontSize = 11.sp,
                                                        color = Color(0xFF2DD4BF),
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                }
                                                
                                                Box(
                                                    modifier = Modifier
                                                        .background(Color(0xFF1F2937), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = if (rule.isExactMatch) "EXACT" else "CONTAINS",
                                                        fontSize = 9.sp,
                                                        color = Color.LightGray,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                }
                                            }

                                            Text(
                                                text = "AUTO REPLY: ${rule.replyContent}",
                                                fontSize = 13.sp,
                                                color = Color(0xFFE2E8F0),
                                                fontWeight = FontWeight.Normal
                                            )
                                        }

                                        IconButton(
                                            onClick = { viewModel.deleteRule(rule.id) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Delete trigger rule",
                                                tint = Color(0xFFEF4444)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "SETTINGS" -> {
                        // Recipient and Source settings controllers
                        item {
                            Text(
                                text = "A. TARGET APPS & SELECTION",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2DD4BF),
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }

                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Choose which messaging platform notifications to read:",
                                        fontSize = 12.sp,
                                        color = Color.LightGray
                                    )

                                    // WhatsApp Active Toggle Check list
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.toggleAppWhatsApp(settings?.appWhatsApp != true) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ChatBubbleOutline,
                                                contentDescription = null,
                                                tint = Color(0xFF10B981)
                                            )
                                            Text("WhatsApp", color = Color.White, fontSize = 14.sp)
                                        }
                                        Checkbox(
                                            checked = settings?.appWhatsApp == true,
                                            onCheckedChange = { viewModel.toggleAppWhatsApp(it) },
                                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF2DD4BF))
                                        )
                                    }

                                    // WhatsApp Business Active Toggle Check list
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.toggleAppWhatsAppBusiness(settings?.appWhatsAppBusiness != true) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Business,
                                                contentDescription = null,
                                                tint = Color(0xFF0284C7)
                                            )
                                            Text("WhatsApp Business", color = Color.White, fontSize = 14.sp)
                                        }
                                        Checkbox(
                                            checked = settings?.appWhatsAppBusiness == true,
                                            onCheckedChange = { viewModel.toggleAppWhatsAppBusiness(it) },
                                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF2DD4BF))
                                        )
                                    }

                                    // Telegram Active Toggle Check list
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.toggleAppTelegram(settings?.appTelegram != true) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Send,
                                                contentDescription = null,
                                                tint = Color(0xFF38BDF8)
                                            )
                                            Text("Telegram", color = Color.White, fontSize = 14.sp)
                                        }
                                        Checkbox(
                                            checked = settings?.appTelegram == true,
                                            onCheckedChange = { viewModel.toggleAppTelegram(it) },
                                            colors = CheckboxDefaults.colors(checkedColor = Color(0xFF2DD4BF))
                                        )
                                    }
                                }
                            }
                        }

                        // Target Audience (Contacts, Groups, Both) Selection
                        item {
                            Text(
                                text = "B. TARGET AUDIENCE FILTER",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2DD4BF),
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }

                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Determine who should receive automated trigger responses:",
                                        fontSize = 12.sp,
                                        color = Color.LightGray
                                    )

                                    val currentAudience = settings?.targetAudience ?: "BOTH"

                                    // Contacts, Groups, Both selectable options
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // Option 1: Only Contacts
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .background(
                                                    if (currentAudience == "CONTACTS") Color(0xFF0F766E) else Color(0xFF0F172A),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .border(
                                                    1.dp,
                                                    if (currentAudience == "CONTACTS") Color(0xFF2DD4BF) else Color(0xFF334155),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable { viewModel.updateTargetAudience("CONTACTS") }
                                                .padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text("Only Contacts", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                        }

                                        // Option 2: Only Groups
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .background(
                                                    if (currentAudience == "GROUPS") Color(0xFF0F766E) else Color(0xFF0F172A),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .border(
                                                    1.dp,
                                                    if (currentAudience == "GROUPS") Color(0xFF2DD4BF) else Color(0xFF334155),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable { viewModel.updateTargetAudience("GROUPS") }
                                                .padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(Icons.Default.Group, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text("Only Groups", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                        }

                                        // Option 3: Both
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .background(
                                                    if (currentAudience == "BOTH") Color(0xFF0F766E) else Color(0xFF0F172A),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .border(
                                                    1.dp,
                                                    if (currentAudience == "BOTH") Color(0xFF2DD4BF) else Color(0xFF334155),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable { viewModel.updateTargetAudience("BOTH") }
                                                .padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(Icons.Default.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text("Both All", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                        }
                                    }
                                }
                            }
                        }

                        // C. Append Signature Settings Toggle
                        item {
                            Text(
                                text = "C. AUTOMATED SIGNATURE SIGN-OFF",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2DD4BF),
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }

                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Sign Off Text Footer",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                            Text(
                                                text = "Include Powered by 'AutoLinkAI' at message bottom",
                                                color = Color.LightGray,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Switch(
                                            checked = settings?.appendSignature == true,
                                            onCheckedChange = { viewModel.toggleAppendSignature(it) },
                                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF2DD4BF))
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF0F172A), RoundedCornerShape(6.dp))
                                            .padding(10.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("Demo Auto-Response Output preview:", color = Color.Gray, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                            Text("Happy to hear from you!", color = Color.White, fontSize = 13.sp)
                                            if (settings?.appendSignature == true) {
                                                Text("Powered by AutoLinkAI", color = Color(0xFF2DD4BF), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // D. Time Scheduling Sliders
                        item {
                            Text(
                                text = "D. TIME SCHEDULE SLIDERS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2DD4BF),
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }

                        item {
                            val scheduleActive = settings?.schedulingEnabled == true
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Activate Target Schedule Hours", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text("Only auto reply within specific hours", color = Color.LightGray, fontSize = 11.sp)
                                        }
                                        Switch(
                                            checked = scheduleActive,
                                            onCheckedChange = { viewModel.toggleScheduling(it) },
                                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF2DD4BF))
                                        )
                                    }

                                    if (scheduleActive) {
                                        HorizontalDivider(color = Color(0xFF334155))
                                        
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Start active hour:", color = Color.LightGray, fontSize = 12.sp)
                                            Text("${settings?.startHour ?: 9}:00", color = Color(0xFF2DD4BF), fontWeight = FontWeight.Bold)
                                        }
                                        Slider(
                                            value = (settings?.startHour ?: 9).toFloat(),
                                            onValueChange = { h ->
                                                viewModel.updateScheduleTimes(
                                                    h.toInt(), 0,
                                                    settings?.endHour ?: 18, 0
                                                )
                                            },
                                            valueRange = 0f..23f,
                                            steps = 23,
                                            colors = SliderDefaults.colors(activeTrackColor = Color(0xFF2DD4BF), thumbColor = Color(0xFF2DD4BF))
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("End active hour:", color = Color.LightGray, fontSize = 12.sp)
                                            Text("${settings?.endHour ?: 18}:00", color = Color(0xFF2DD4BF), fontWeight = FontWeight.Bold)
                                        }
                                        Slider(
                                            value = (settings?.endHour ?: 18).toFloat(),
                                            onValueChange = { h ->
                                                viewModel.updateScheduleTimes(
                                                    settings?.startHour ?: 9, 0,
                                                    h.toInt(), 0
                                                )
                                            },
                                            valueRange = 0f..23f,
                                            steps = 23,
                                            colors = SliderDefaults.colors(activeTrackColor = Color(0xFF2DD4BF), thumbColor = Color(0xFF2DD4BF))
                                        )
                                    }
                                }
                            }
                        }

                        // Delay Slider item
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Artificial Response Delay Time", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text("Pause some seconds to look natural", color = Color.LightGray, fontSize = 11.sp)
                                        }
                                        Text("${settings?.responseDelaySec ?: 2}s", color = Color(0xFF2DD4BF), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    }
                                    Slider(
                                        value = (settings?.responseDelaySec ?: 2).toFloat(),
                                        onValueChange = { viewModel.updateDelaySeconds(it.toInt()) },
                                        valueRange = 0f..30f,
                                        steps = 30,
                                        colors = SliderDefaults.colors(activeTrackColor = Color(0xFF2DD4BF), thumbColor = Color(0xFF2DD4BF))
                                    )
                                }
                            }
                        }
                    }

                    "SANDBOX" -> {
                        // Interactive direct sandbox simulator module
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Interactive Simulation Sandbox",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "Directly type and test how different apps, senders, and keywords matches correspond",
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                            }
                        }

                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(12.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    // Senders Info 
                                    OutlinedTextField(
                                        value = simSender,
                                        onValueChange = { simSender = it },
                                        label = { Text("Contact Sender Name") },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFF2DD4BF),
                                            unfocusedBorderColor = Color(0xFF334155),
                                            focusedLabelColor = Color(0xFF2DD4BF),
                                            unfocusedLabelColor = Color.Gray
                                        ),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = simMessage,
                                        onValueChange = { simMessage = it },
                                        label = { Text("Incoming message payload (eg: Hi, status, help)") },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFF2DD4BF),
                                            unfocusedBorderColor = Color(0xFF334155),
                                            focusedLabelColor = Color(0xFF2DD4BF),
                                            unfocusedLabelColor = Color.Gray
                                        ),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    // Source App Select Dropdown simulation
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Source App:", color = Color.LightGray, fontSize = 13.sp)
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            listOf("WhatsApp", "WhatsApp Business", "Telegram").forEach { app ->
                                                val sel = simAppSource == app
                                                Box(
                                                    modifier = Modifier
                                                        .background(
                                                            if (sel) Color(0xFF0F766E) else Color(0xFF1E293B),
                                                            RoundedCornerShape(8.dp)
                                                        )
                                                        .clickable { simAppSource = app }
                                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text(app, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }

                                    // Checkbox Is Group Status select
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { simIsGroup = !simIsGroup }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("Convert payload into Group message", color = Color.LightGray, fontSize = 13.sp)
                                        Switch(
                                            checked = simIsGroup,
                                            onCheckedChange = { simIsGroup = it },
                                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF2DD4BF))
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            viewModel.simulateTestIncomingMessage(
                                                context = context,
                                                contact = simSender,
                                                message = simMessage,
                                                isGroup = simIsGroup,
                                                sourceApp = simAppSource
                                            )
                                            simulationFeedbackMsg = "Injected simulated alert! Check App Logs tab for full outcome details."
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF2DD4BF),
                                            contentColor = Color(0xFF030712)
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("execute_sim_btn")
                                    ) {
                                        Text("Dispatch Test Auto-Response", fontWeight = FontWeight.Bold)
                                    }

                                    simulationFeedbackMsg?.let { feedback ->
                                        Text(
                                            text = feedback,
                                            color = Color(0xFF34D399),
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "LOGS" -> {
                        // Dynamic log reports matching outcome results
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Activity Log History",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Review all auto responses printed and managed",
                                        fontSize = 11.sp,
                                        color = Color.Gray
                                    )
                                }
                                if (history.isNotEmpty()) {
                                    Text(
                                        text = "Clear History",
                                        color = Color(0xFFEF4444),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable { viewModel.clearLogHistory() }
                                            .padding(4.dp)
                                    )
                                }
                            }
                        }

                        if (history.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Chat,
                                            contentDescription = "Empty history logs",
                                            tint = Color.Gray,
                                            modifier = Modifier.size(40.dp)
                                        )
                                        Text(
                                            text = "Waiting for auto respond activity to trace...",
                                            fontSize = 12.sp,
                                            color = Color.Gray
                                        )
                                    }
                                }
                            }
                        } else {
                            items(history) { log ->
                                val successState = log.status == "SUCCESS"
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ChatBubble,
                                                    contentDescription = null,
                                                    tint = Color(0xFF94A3B8),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = log.contactName,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    fontSize = 14.sp
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .background(Color(0xFF0F172A), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = log.sourceApp,
                                                        color = Color(0xFF2DD4BF),
                                                        fontSize = 9.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .background(
                                                        if (successState) Color(0xFF065F46) else Color(0xFF7F1D1D),
                                                        RoundedCornerShape(6.dp)
                                                    )
                                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                            ) {
                                                Text(
                                                    text = if (successState) "REPLIED" else "SKIPPED",
                                                    color = if (successState) Color(0xFF34D399) else Color(0xFFF87171),
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 9.sp
                                                )
                                            }
                                        }

                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "Received: \"${log.incomingMessage}\"",
                                                fontSize = 12.sp,
                                                color = Color.LightGray
                                            )
                                            Text(
                                                text = "Sent reply: \"${log.replySent}\"",
                                                fontSize = 12.sp,
                                                color = Color.White,
                                                fontWeight = FontWeight.Medium
                                            )
                                            log.errorMessage?.let { err ->
                                                Text(
                                                    text = "Reason: $err",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFFF87171),
                                                    fontFamily = FontFamily.Monospace
                                                )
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

    // Modal dialog to add a new custom trigger response rule element
    if (showAddRuleDialog) {
        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = {
                Text("Create Trigger Rule", fontWeight = FontWeight.Bold, color = Color.White)
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Set up an automatic reply. When an incoming message matches the trigger, AutoLinkAI sends your reply instantly.",
                        fontSize = 12.sp,
                        color = Color.LightGray
                    )

                    OutlinedTextField(
                        value = newTrigger,
                        onValueChange = { newTrigger = it },
                        label = { Text("Trigger Keyword (eg. Hello)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF2DD4BF),
                            unfocusedBorderColor = Color.Gray
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = newReply,
                        onValueChange = { newReply = it },
                        label = { Text("Response Text") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF2DD4BF),
                            unfocusedBorderColor = Color.Gray
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isExactMatchSelected = !isExactMatchSelected }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Exact Match Mode", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("Only reply when message is exact", fontSize = 11.sp, color = Color.Gray)
                        }
                        Switch(
                            checked = isExactMatchSelected,
                            onCheckedChange = { isExactMatchSelected = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF2DD4BF))
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newTrigger.isNotEmpty() && newReply.isNotEmpty()) {
                            viewModel.addNewRule(newTrigger.trim(), newReply.trim(), isExactMatchSelected)
                            newTrigger = ""
                            newReply = ""
                            showAddRuleDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DD4BF), contentColor = Color(0xFF030712)),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text("Save Rule", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            containerColor = Color(0xFF0B0F19),
            shape = RoundedCornerShape(16.dp)
        )
    }
}

// Gorgeous, premium futuristic loading animation requested by the user
@Composable
fun AutoLinkLoadingAnimation() {
    val infiniteTransition = rememberInfiniteTransition(label = "Pulse")
    
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ), label = "Rotate"
    )

    val scale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "Scale"
    )

    Box(
        modifier = Modifier
            .size(100.dp)
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    // Modern glowing backdrop
                    drawCircle(
                        Brush.radialGradient(
                            colors = listOf(Color(0x332DD4BF), Color.Transparent),
                            center = Offset(size.width / 2f, size.height / 2f)
                        )
                    )
                }
        ) {
            // Rotating elegant cybernetic rings with gap effect
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(Color(0xFF2DD4BF), Color(0xFF0369A1), Color(0xFF2DD4BF))
                ),
                startAngle = rotation,
                sweepAngle = 280f,
                useCenter = false,
                style = Stroke(width = 6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(40f, 15f)))
            )
        }

        // Animated pulsating linking core anchor icon
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF1F2937), Color(0xFF0B0F19))
                    ), CircleShape
                )
                .border(1.5.dp, Color(0xFF2DD4BF).copy(alpha = scale), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Link,
                contentDescription = null,
                tint = Color(0xFF2DD4BF),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
