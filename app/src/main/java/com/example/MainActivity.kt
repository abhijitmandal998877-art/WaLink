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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.geometry.center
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
import com.example.database.ReplyTemplate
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
                    color = Color(0xFF030712) // Pure deep slate/black canvas
                ) {
                    AutoLinkAppScreen(viewModel = viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AutoLinkAppScreen(viewModel: AutoLinkViewModel) {
    val context = LocalContext.current
    
    // Check permission status periodically
    var isPermissionGranted by remember { mutableStateOf(isNotificationServiceEnabled(context)) }
    
    // Listeners and Flows
    val templates by viewModel.templatesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val history by viewModel.historyFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by viewModel.settingsFlow.collectAsStateWithLifecycle(initialValue = null)
    val isLoading by viewModel.isSettingsLoading.collectAsStateWithLifecycle()

    // Dialog state variables
    var showAddTemplateDialog by remember { mutableStateOf(false) }
    var showEditGlobalPromptDialog by remember { mutableStateOf(false) }
    var showPresetDetailsDialog by remember { mutableStateOf<ReplyTemplate?>(null) }
    
    // Simulation state variables
    var simSender by remember { mutableStateOf("David") }
    var simMessage by remember { mutableStateOf("Hi! Are you still offering photo prints this afternoon?") }
    var isSimulatingResponse by remember { mutableStateOf(false) }

    // System Refresh Lifecycle check for notification permissions when resuming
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Small neon cyber link icon
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF2DD4BF), Color(0xFF0D9488))
                                    ), CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = "Logo",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        
                        Text(
                            text = "AutoLinkAI",
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 22.sp
                        )
                    }
                },
                actions = {
                    // Quick state status pulse
                    val activeColor = if (settings?.isAutoResponderActive == true && isPermissionGranted) {
                        Color(0xFF10B981) // Pulsative Green
                    } else {
                        Color(0xFFEF4444) // Off Solid Red
                    }
                    
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(activeColor, CircleShape)
                        )
                        Text(
                            text = if (settings?.isAutoResponderActive == true && isPermissionGranted) "LIVE SERVICE" else "OFFLINE",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = activeColor.copy(alpha = 0.85f),
                            fontFamily = FontFamily.Monospace
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0B0F19),
                    titleContentColor = Color.White
                )
            )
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
                        text = "Synchronizing AI Core...",
                        color = Color(0xFF94A3B8),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            // Main Content Area
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(Color(0xFF030712))
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(top = 16.dp, bottom = 48.dp)
            ) {
                // 1. Dynamic permission warning card at top if denied
                if (!isPermissionGranted) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFF451A03), // Spicy deep brown-orange amber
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
                                        contentDescription = "Warning",
                                        tint = Color(0xFFFBBF24)
                                    )
                                    Text(
                                        text = "Notification Access Required",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = Color.White
                                    )
                                }
                                Text(
                                    text = "Android requires notification listener permissions to read background WhatsApp alerts and send AI replies.",
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    color = Color(0xFFFDE68A)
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
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("notification_access_button"),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Grant Device Permission", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // 2. Main Service Management Switch
                item {
                    val isServiceOn = settings?.isAutoResponderActive == true
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isServiceOn) Color(0xFF0F2D3A) else Color(0xFF1F2937)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = 1.dp,
                                color = if (isServiceOn) Color(0xFF2DD4BF).copy(alpha = 0.5f) else Color.Transparent,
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
                                    text = "A.I. Auto responder",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = if (isServiceOn) "Active: Intercepting WhatsApp notifications..." else "Suspended: Offline",
                                    fontSize = 12.sp,
                                    color = if (isServiceOn) Color(0xFF2DD4BF) else Color(0xFF9CA3AF)
                                )
                            }
                            Switch(
                                checked = isServiceOn,
                                onCheckedChange = { viewModel.toggleAutoResponder(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF2DD4BF),
                                    checkedTrackColor = Color(0xFF0D9488),
                                    uncheckedThumbColor = Color(0xFF9CA3AF),
                                    uncheckedTrackColor = Color(0xFF374151)
                                ),
                                modifier = Modifier.testTag("is_active_toggle")
                            )
                        }
                    }
                }

                // 3. Horizontal Selection for Presets & Templates
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "AI Reply Presets",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF94A3B8),
                                fontFamily = FontFamily.Monospace
                            )
                            
                            IconButton(
                                onClick = { showAddTemplateDialog = true },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddCircle,
                                    contentDescription = "Add Custom Template",
                                    tint = Color(0xFF2DD4BF)
                                )
                            }
                        }

                        if (templates.isEmpty()) {
                            Text(
                                text = "Loading templates...",
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                        } else {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(templates) { tpl ->
                                    val isSelected = settings?.selectedTemplateId == tpl.id
                                    Card(
                                        onClick = { viewModel.updateSelectedTemplate(tpl.id) },
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isSelected) Color(0xFF134E4A) else Color(0xFF1E293B)
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .width(170.dp)
                                            .height(115.dp)
                                            .border(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) Color(0xFF2DD4BF) else Color(0xFF334155),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = tpl.name,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    maxLines = 1
                                                )
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Default.CheckCircle,
                                                        contentDescription = "Selected",
                                                        tint = Color(0xFF2DD4BF),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            
                                            Text(
                                                text = tpl.description,
                                                fontSize = 11.sp,
                                                color = Color(0xFF94A3B8),
                                                maxLines = 3,
                                                lineHeight = 14.sp
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                Text(
                                                    text = "VIEW RULES",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF2DD4BF),
                                                    modifier = Modifier
                                                        .clickable { showPresetDetailsDialog = tpl }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Selected Template Highlight Rules Card
                item {
                    val activeId = settings?.selectedTemplateId ?: 1L
                    val currentTpl = templates.firstOrNull { it.id == activeId }
                    if (currentTpl != null) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = Color(0xFF0F172A)
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFF334155), RoundedCornerShape(16.dp))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "⚡ ACTIVE INSTRUCTIONS PERSONA",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF2DD4BF),
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = currentTpl.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = currentTpl.promptInstructions,
                                    fontSize = 12.sp,
                                    color = Color(0xFFCBD5E1),
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }

                // 4. Global Custom Extra/Direct System Override Prompt Section
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFF1E293B)
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                        imageVector = Icons.Outlined.EditNote,
                                        contentDescription = "Custom Instructions",
                                        tint = Color(0xFF2DD4BF)
                                    )
                                    Text(
                                        text = "Custom User Instructions",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                IconButton(
                                    onClick = { showEditGlobalPromptDialog = true },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit Prompt",
                                        tint = Color(0xFFCBD5E1),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            
                            val customInsText = settings?.customSystemInstruction ?: ""
                            Text(
                                text = if (customInsText.isEmpty()) {
                                    "No custom instructions loaded. Tap the pencil to add detail (e.g. 'Always write in Spanish', 'Sign off as Alex')."
                                } else {
                                    customInsText
                                },
                                fontSize = 12.sp,
                                color = if (customInsText.isEmpty()) Color.Gray else Color(0xFFE2E8F0),
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                // 5. Intelligent Scheduling Panel
                item {
                    val schedulerActive = settings?.schedulingEnabled == true
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF374151), RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = "Schedule",
                                        tint = Color(0xFF38BDF8)
                                    )
                                    Column {
                                        Text(
                                            text = "Custom Scheduling rules",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "Restrict AI active times (e.g. out of office)",
                                            fontSize = 11.sp,
                                            color = Color.Gray
                                        )
                                    }
                                }
                                Switch(
                                    checked = schedulerActive,
                                    onCheckedChange = { viewModel.toggleScheduling(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color(0xFF38BDF8),
                                        checkedTrackColor = Color(0xFF0369A1)
                                    )
                                )
                            }

                            // Scheduling sliders / selector parameters if active
                            AnimatedVisibility(visible = schedulerActive) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    HorizontalDivider(color = Color(0xFF374151))
                                    
                                    // Start hour
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Active block start time",
                                            fontSize = 13.sp,
                                            color = Color(0xFFD1D5DB)
                                        )
                                        Text(
                                            text = String.format("%02d:00", settings?.startHour ?: 9),
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            color = Color(0xFF38BDF8),
                                            fontSize = 14.sp
                                        )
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
                                        colors = SliderDefaults.colors(
                                            thumbColor = Color(0xFF38BDF8),
                                            activeTrackColor = Color(0xFF38BDF8)
                                        )
                                    )

                                    // End Hour
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Active block end time",
                                            fontSize = 13.sp,
                                            color = Color(0xFFD1D5DB)
                                        )
                                        Text(
                                            text = String.format("%02d:00", settings?.endHour ?: 18),
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            color = Color(0xFF38BDF8),
                                            fontSize = 14.sp
                                        )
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
                                        colors = SliderDefaults.colors(
                                            thumbColor = Color(0xFF38BDF8),
                                            activeTrackColor = Color(0xFF38BDF8)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Intelligent Response Delay slider
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "⏱️ Artificial Reply Delay",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Simulate natural response time gaps",
                                        fontSize = 11.sp,
                                        color = Color.Gray
                                    )
                                }
                                Text(
                                    text = "${settings?.responseDelaySec ?: 2}s",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF2DD4BF)
                                )
                            }
                            
                            Slider(
                                value = (settings?.responseDelaySec ?: 2).toFloat(),
                                onValueChange = { delaySec ->
                                    viewModel.updateDelaySeconds(delaySec.toInt())
                                },
                                valueRange = 0f..30f,
                                steps = 30,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF2DD4BF),
                                    activeTrackColor = Color(0xFF2DD4BF)
                                )
                            )
                        }
                    }
                }

                // 7. Interactive Test Simulation Sandbox (Crucial verification tool)
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SendToMobile,
                                    contentDescription = "WhatsApp Simulator",
                                    tint = Color(0xFF2DD4BF)
                                )
                                Text(
                                    text = "Direct WhatsApp Simulation Box",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color.White
                                )
                            }
                            
                            Text(
                                text = "Test connectivity and prompt response output right away without real WhatsApp notifications.",
                                fontSize = 11.sp,
                                color = Color.Gray,
                                lineHeight = 15.sp
                            )

                            // Contact input Name
                            OutlinedTextField(
                                value = simSender,
                                onValueChange = { simSender = it },
                                label = { Text("Simulated Contact Name", color = Color.Gray) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF2DD4BF),
                                    unfocusedBorderColor = Color(0xFF334155),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                )
                            )

                            // Message content
                            OutlinedTextField(
                                value = simMessage,
                                onValueChange = { simMessage = it },
                                label = { Text("Incoming WhatsApp text message", color = Color.Gray) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF2DD4BF),
                                    unfocusedBorderColor = Color(0xFF334155),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                )
                            )

                            Button(
                                onClick = {
                                    isSimulatingResponse = true
                                    viewModel.simulateTestIncomingMessage(context, simSender, simMessage)
                                    isSimulatingResponse = false
                                },
                                enabled = simSender.isNotEmpty() && simMessage.isNotEmpty() && !isSimulatingResponse,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF10B981),
                                    contentColor = Color.White,
                                    disabledContainerColor = Color.Gray
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("test_message_button")
                            ) {
                                if (isSimulatingResponse) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Dispatch Simulated Reply", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // 8. Dynamic auto replies activity logs feed
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "A.I. Activity Timestamps",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF94A3B8),
                            fontFamily = FontFamily.Monospace
                        )
                        
                        if (history.isNotEmpty()) {
                            Text(
                                text = "CLEAR LOGS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFEF4444),
                                modifier = Modifier
                                    .clickable { viewModel.clearLogHistory() }
                                    .padding(vertical = 4.dp)
                            )
                        }
                    }
                }

                if (history.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Chat,
                                    contentDescription = "Inbox",
                                    tint = Color.Gray,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "Waiting for incoming WhatsApp alerts...",
                                    color = Color.Gray,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                } else {
                    items(history) { logItem ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF1F2937)),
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
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PersonPin,
                                            contentDescription = "Sender",
                                            tint = Color(0xFF2DD4BF),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = logItem.contactName,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            fontSize = 14.sp
                                        )
                                    }
                                    
                                    val isSuccess = logItem.status == "SUCCESS"
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                color = if (isSuccess) Color(0xFF065F46) else Color(0xFF7F1D1D),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (isSuccess) "REPLIED" else "FAILED",
                                            color = if (isSuccess) Color(0xFF34D399) else Color(0xFFF87171),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Inbound: \"${logItem.incomingMessage}\"",
                                        fontSize = 12.sp,
                                        color = Color(0xFF9CA3AF)
                                    )
                                    
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF111827), RoundedCornerShape(8.dp))
                                            .padding(10.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "AutoLinkAI output:",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF2DD4BF)
                                            )
                                            Text(
                                                text = logItem.aiReply,
                                                fontSize = 12.sp,
                                                color = Color.White,
                                                lineHeight = 16.sp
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

    // Modal Sheet & Dialog Implementations

    // Preset overview rules dialogue
    showPresetDetailsDialog?.let { tpl ->
        AlertDialog(
            onDismissRequest = { showPresetDetailsDialog = null },
            title = {
                Text(text = "${tpl.name} Rules", color = Color.White)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Persona instructions loaded to AI Engine:",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF090D16), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = tpl.promptInstructions,
                            fontSize = 13.sp,
                            color = Color(0xFFE2E8F0),
                            lineHeight = 18.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPresetDetailsDialog = null },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DD4BF))
                ) {
                    Text("Got it")
                }
            },
            containerColor = Color(0xFF1E293B)
        )
    }

    // Add new customizable template Dialog
    if (showAddTemplateDialog) {
        var newTplName by remember { mutableStateOf("") }
        var newTplDesc by remember { mutableStateOf("") }
        var newTplPrompt by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddTemplateDialog = false },
            title = {
                Text(text = "Add Custom AI Preset", color = Color.White)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newTplName,
                        onValueChange = { newTplName = it },
                        label = { Text("Preset Short Name (e.g. 🏡 Family)") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF2DD4BF),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    OutlinedTextField(
                        value = newTplDesc,
                        onValueChange = { newTplDesc = it },
                        label = { Text("Display Description") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF2DD4BF),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    OutlinedTextField(
                        value = newTplPrompt,
                        onValueChange = { newTplPrompt = it },
                        label = { Text("AI Persona Prompt Instructions") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF2DD4BF),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newTplName.isNotEmpty() && newTplPrompt.isNotEmpty()) {
                            viewModel.addNewCustomTemplate(
                                name = newTplName,
                                description = newTplDesc.ifEmpty { "Custom persona rules." },
                                prompt = newTplPrompt
                            )
                        }
                        showAddTemplateDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DD4BF))
                ) {
                    Text("Save Preset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTemplateDialog = false }) {
                    Text("Cancel", color = Color.White)
                }
            },
            containerColor = Color(0xFF1E293B)
        )
    }

    // Edit Custom Instructions dialog
    if (showEditGlobalPromptDialog) {
        var globalPromptText by remember { mutableStateOf(settings?.customSystemInstruction ?: "") }

        AlertDialog(
            onDismissRequest = { showEditGlobalPromptDialog = false },
            title = {
                Text(text = "Edit User Instructions", color = Color.White)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "These instruction rules are injected to the AI engine on top of selected templates. (e.g. 'Speak Spanish only', or 'Do not use emojis')",
                        fontSize = 11.sp,
                        color = Color.LightGray
                    )
                    OutlinedTextField(
                        value = globalPromptText,
                        onValueChange = { globalPromptText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(115.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF2DD4BF),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateCustomSystemInstruction(globalPromptText)
                        showEditGlobalPromptDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2DD4BF))
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditGlobalPromptDialog = false }) {
                    Text("Cancel", color = Color.White)
                }
            },
            containerColor = Color(0xFF1E293B)
        )
    }
}

// Custom modern node-connecting professional loading animation
@Composable
fun AutoLinkLoadingAnimation(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "loading")
    
    val scale1 by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale1"
    )
    val scale2 by infiniteTransition.animateFloat(
        initialValue = 1.3f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale2"
    )
    val rotateAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotate"
    )

    Box(
        modifier = modifier.size(100.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = size.center
            val radius = size.minDimension / 3.4f

            // Outer rings & lines
            for (i in 0 until 4) {
                val angleRad = Math.toRadians((rotateAngle + (i * 90)).toDouble())
                val ox = center.x + radius * Math.cos(angleRad).toFloat()
                val oy = center.y + radius * Math.sin(angleRad).toFloat()
                
                // Connection node wires
                drawLine(
                    color = Color(0xFF2DD4BF).copy(alpha = 0.35f),
                    start = center,
                    end = Offset(ox, oy),
                    strokeWidth = 2.5f
                )

                // Dot weights
                drawCircle(
                    color = if (i % 2 == 0) Color(0xFF2DD4BF) else Color(0xFF38BDF8),
                    radius = (if (i % 2 == 0) scale1 else scale2) * 9.dp.toPx(),
                    center = Offset(ox, oy)
                )
            }
            
            // Central link brain node
            drawCircle(
                color = Color.White,
                radius = scale1 * 13.dp.toPx(),
                center = center
            )
        }
    }
}

// Secure state notification permission check
fun isNotificationServiceEnabled(context: Context): Boolean {
    val enabledListeners = Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners"
    )
    return enabledListeners?.contains(context.packageName) == true
}
