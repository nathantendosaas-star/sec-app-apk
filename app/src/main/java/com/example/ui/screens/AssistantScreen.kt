package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.SecMonitorApp
import com.example.data.local.AssistantMessageEntity
import com.example.data.local.AssistantMemoryEntity
import com.example.data.local.AssistantThreadEntity
import com.example.data.local.DailyReportEntity
import com.example.data.remote.AssistantChatRequest
import com.example.data.remote.AssistantChatTurn
import com.example.data.remote.DailyReportDto
import com.example.domain.model.TerminalFormatters
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.util.UUID

private enum class AssistantSection { CHATS, REPORTS }

@Composable
fun AssistantScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as SecMonitorApp
    val container = app.container
    val dao = remember { container.assistantDatabase.assistantDao() }
    val scope = rememberCoroutineScope()
    val threads by dao.observeThreads().collectAsStateWithLifecycle(initialValue = emptyList())
    val reports by dao.observeReports().collectAsStateWithLifecycle(initialValue = emptyList())
    val savedMemory by dao.observeMemory().collectAsStateWithLifecycle(initialValue = emptyList())
    val filings by container.database.secMonitorDao()
        .observeAllFilingsWithDetails().collectAsStateWithLifecycle(initialValue = emptyList())

    var section by remember { mutableStateOf(AssistantSection.CHATS) }
    var selectedThreadId by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var isSyncingReports by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var deviceToken by remember { mutableStateOf(container.deviceAuthStore.getToken().orEmpty()) }
    var tokenDraft by remember { mutableStateOf(deviceToken) }
    var showMemoryDialog by remember { mutableStateOf(false) }
    var memoryLabel by remember { mutableStateOf("") }
    var memoryContent by remember { mutableStateOf("") }
    val selectedThread = threads.firstOrNull { it.id == selectedThreadId }
    val messagesFlow = remember(selectedThreadId) {
        selectedThreadId?.let { dao.observeMessages(it) }
    }
    val messages = if (messagesFlow != null) {
        messagesFlow.collectAsState(initial = emptyList()).value
    } else emptyList()

    suspend fun syncReports() {
        if (isSyncingReports) return
        isSyncingReports = true
        try {
            val token = container.deviceAuthStore.getToken() ?: return
            val since = dao.latestReportTimestamp() ?: 0L
            val response = container.apiService.getDailyReports("Bearer $token", since)
            val entities = response.reports.orEmpty().mapNotNull { dto ->
                dto.toEntity()
            }
            if (entities.isNotEmpty()) dao.insertReports(entities)
            status = if (entities.isEmpty()) "You're up to date. No new daily reports."
            else "${entities.size} new daily report(s) synced."
        } catch (e: Exception) {
            status = "Daily report sync unavailable: ${e.localizedMessage ?: "backend not ready"}"
        } finally {
            isSyncingReports = false
        }
    }

    LaunchedEffect(Unit) { syncReports() }

    suspend fun createThread(firstMessage: String? = null): String {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val title = firstMessage.orEmpty().trim().take(42).ifBlank { "New conversation" }
        dao.saveThread(AssistantThreadEntity(id, title, now, now))
        selectedThreadId = id
        return id
    }

    suspend fun sendMessage() {
        val text = draft.trim()
        if (text.isEmpty() || isSending) return
        isSending = true
        draft = ""
        status = null
        try {
            val threadId = selectedThreadId ?: createThread(text)
            val thread = threads.firstOrNull { it.id == threadId }
            val now = System.currentTimeMillis()
            val previous = dao.getRecentMessages(threadId, 16).asReversed()
            dao.saveMessage(
                AssistantMessageEntity(
                    id = UUID.randomUUID().toString(),
                    threadId = threadId,
                    role = "user",
                    content = text,
                    createdAtEpochMs = now
                )
            )
            val filingContext = buildString {
                append("SEC Form 4/Form 4/A monitored filing facts. Treat these as source facts, not trading advice. ")
                filings.take(30).forEach { item ->
                    val f = item.filing
                    append("\nFiling ${f.ticker} ${f.form}, accession ${f.accessionNumber}, filed ${f.filingDate}; ")
                    append("reporting owner ${f.ownerName}; title ${f.officerTitle ?: "not disclosed"}; ")
                    append("Rule 10b5-1=${f.tenB5One}; SEC filing URL ${f.filingUrl}. ")
                    f.footnotesText?.let { append("Filing footnotes: $it. ") }
                    item.owners.forEach { owner ->
                        append("Owner ${owner.name}, role ${owner.officerTitle ?: "not disclosed"}. ")
                    }
                    item.transactions.forEach { tx ->
                        append("Transaction code ${tx.code} (${tx.codeMeaning ?: "meaning not supplied"}), ")
                        append("security ${tx.security ?: "not specified"}, date ${tx.transactionDate ?: "not disclosed"}, ")
                        append("shares ${tx.shares?.toString() ?: "not disclosed"}, price ${tx.pricePerShare?.toString() ?: "not disclosed"}, ")
                        append("estimated value ${tx.estimatedValueUsd?.toString() ?: "not disclosed"}, ")
                        append("acquired/disposed ${tx.acquiredDisposed ?: "not disclosed"}, ownership ${tx.ownershipNature ?: "not disclosed"}. ")
                    }
                }
                append("\nImportant: do not infer footnotes that are not present in this data. State when footnotes or fields are unavailable and link the original SEC filing.")
            }
            val memory = dao.getSavedMemory().joinToString("\n") { "${it.label}: ${it.content}" }
            val token = container.deviceAuthStore.getToken()
                ?: throw IllegalStateException("Connect your personal assistant token first.")
            val response = container.apiService.sendAssistantChat(
                authorization = "Bearer $token",
                request = AssistantChatRequest(
                    conversationId = threadId,
                    message = text,
                    history = previous.map { AssistantChatTurn(it.role, it.content) },
                    filingContext = filingContext,
                    savedMemory = memory
                )
            )
            val answer = response.reply?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException(response.error ?: "Gemini returned an empty response.")
            dao.saveMessage(
                AssistantMessageEntity(
                    id = UUID.randomUUID().toString(),
                    threadId = threadId,
                    role = "assistant",
                    content = answer,
                    createdAtEpochMs = System.currentTimeMillis()
                )
            )
            dao.updateThread(threadId, thread?.title ?: text.take(42), System.currentTimeMillis())
        } catch (e: Exception) {
            status = "Assistant unavailable: ${e.localizedMessage ?: "check the Cloudflare Gemini endpoint"}"
            selectedThreadId?.let { id ->
                dao.saveMessage(
                    AssistantMessageEntity(
                        id = UUID.randomUUID().toString(),
                        threadId = id,
                        role = "system",
                        content = "The request could not be completed. Your message is saved locally. Try again when the assistant service is available.",
                        createdAtEpochMs = System.currentTimeMillis()
                    )
                )
            }
        } finally {
            isSending = false
        }
    }

    Scaffold(containerColor = androidx.compose.ui.graphics.Color.Transparent) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (deviceToken.isBlank()) {
                Text("Connect your private assistant", color = TextPrimary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Paste the personal device token configured as SEC_APP_DEVICE_TOKEN in your Cloudflare Worker. It is encrypted with Android Keystore and is never built into the APK.", color = TextSecondary)
                OutlinedTextField(value = tokenDraft, onValueChange = { tokenDraft = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Personal device token") }, singleLine = true)
                Button(onClick = {
                    if (tokenDraft.isNotBlank()) {
                        container.deviceAuthStore.setToken(tokenDraft)
                        deviceToken = tokenDraft.trim()
                        status = "Device connected. Checking for daily reports…"
                        scope.launch { syncReports() }
                    }
                }, enabled = tokenDraft.isNotBlank()) { Text("Connect assistant") }
                Text("This token is separate from your Gemini API key. Never paste your Gemini API key here.", color = TextMuted, style = MaterialTheme.typography.bodySmall)
            } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text("SEC Intelligence", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Gemini research assistant · private local chat history", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                TextButton(onClick = { showMemoryDialog = true }) { Text("Memory") }
                IconButton(onClick = { scope.launch { syncReports() } }, enabled = !isSyncingReports) {
                    if (isSyncingReports) CircularProgressIndicator(strokeWidth = 2.dp)
                    else Icon(Icons.Default.Refresh, contentDescription = "Sync daily reports", tint = TextSecondary)
                }
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf(AssistantSection.CHATS, AssistantSection.REPORTS).forEachIndexed { index, item ->
                    SegmentedButton(
                        selected = section == item,
                        onClick = { section = item; selectedThreadId = null },
                        shape = SegmentedButtonDefaults.itemShape(index, 2)
                    ) { Text(if (item == AssistantSection.CHATS) "Conversations" else "Daily reports") }
                }
            }
            status?.let {
                Card(colors = CardDefaults.cardColors(containerColor = TerminalSurfaceElevated)) {
                    Text(it, modifier = Modifier.padding(12.dp), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (section == AssistantSection.REPORTS) {
                if (reports.isEmpty()) {
                    EmptyAssistantState(
                        title = "No daily reports yet",
                        body = "Reports appear here after the Cloudflare morning scan detects new SEC filings. No report is generated on quiet days.",
                        action = "Check for reports",
                        onAction = { scope.launch { syncReports() } }
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(reports, key = { it.id }) { report ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                                border = androidx.compose.foundation.BorderStroke(1.dp, TerminalBorder)
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(report.reportDate, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                    Text("${report.filingCount} new filing(s)", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                    Text(report.markdown, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                                    Text("Generated ${TerminalFormatters.formatEpochMsLocal(report.generatedAtEpochMs)}", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            } else if (selectedThreadId == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent conversations", modifier = Modifier.weight(1f), color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    Button(onClick = { scope.launch { createThread() } }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text(" New chat")
                    }
                }
                if (threads.isEmpty()) {
                    EmptyAssistantState(
                        title = "Start an SEC research chat",
                        body = "Ask about a filing, an insider's role, transaction codes, or patterns across monitored companies.",
                        action = "Start a conversation",
                        onAction = { scope.launch { createThread() } }
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(threads, key = { it.id }) { thread ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { selectedThreadId = thread.id },
                                colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                                border = androidx.compose.foundation.BorderStroke(1.dp, TerminalBorder)
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(thread.title, color = TextPrimary, fontWeight = FontWeight.Medium)
                                        Text(TerminalFormatters.formatEpochMsLocal(thread.updatedAtEpochMs), color = TextMuted, style = MaterialTheme.typography.labelSmall)
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            dao.deleteMessages(thread.id)
                                            dao.deleteThread(thread.id)
                                        }
                                    }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete conversation", tint = TextMuted) }
                                }
                            }
                        }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selectedThreadId = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to conversations", tint = TextPrimary)
                    }
                    Text(selectedThread?.title ?: "Conversation", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages, key = { it.id }) { message ->
                        val isUser = message.role == "user"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                color = if (isUser) TerminalSurfaceElevated else TerminalSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, TerminalBorder),
                                modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 0.96f)
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(if (isUser) "YOU" else if (message.role == "assistant") "GEMINI" else "NOTICE",
                                        color = TextMuted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(5.dp))
                                    Text(message.content, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    if (isSending) item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                            Text("Analysing SEC context…", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Ask about insider activity…") },
                        maxLines = 4,
                        enabled = !isSending
                    )
                    Button(onClick = { scope.launch { sendMessage() } }, enabled = draft.isNotBlank() && !isSending) {
                        Text("Send")
                    }
                }
            }
            }
        }
    }
    if (showMemoryDialog) {
        AlertDialog(
            onDismissRequest = { showMemoryDialog = false },
            title = { Text("Saved assistant memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("These notes stay in the app’s private database and are sent as context with your next Gemini question.", color = TextSecondary)
                    OutlinedTextField(value = memoryLabel, onValueChange = { memoryLabel = it }, label = { Text("Label") }, singleLine = true)
                    OutlinedTextField(value = memoryContent, onValueChange = { memoryContent = it }, label = { Text("Remember this") }, minLines = 2)
                    savedMemory.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.label, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text(item.content, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { scope.launch { dao.deleteMemory(item.id) } }) { Text("Delete") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (memoryLabel.isNotBlank() && memoryContent.isNotBlank()) {
                        scope.launch {
                            val now = System.currentTimeMillis()
                            dao.saveMemory(AssistantMemoryEntity(UUID.randomUUID().toString(), memoryLabel.trim(), memoryContent.trim(), now, now))
                            memoryLabel = ""; memoryContent = ""; showMemoryDialog = false
                        }
                    }
                }) { Text("Save memory") }
            },
            dismissButton = { TextButton(onClick = { showMemoryDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun EmptyAssistantState(title: String, body: String, action: String, onAction: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = TextPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(body, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onAction) { Text(action) }
        }
    }
}

private fun DailyReportDto.toEntity(): DailyReportEntity? {
    val reportId = id?.takeIf { it.isNotBlank() } ?: return null
    val date = reportDate?.takeIf { it.isNotBlank() } ?: return null
    val body = markdown?.takeIf { it.isNotBlank() } ?: return null
    return DailyReportEntity(
        id = reportId,
        reportDate = date,
        generatedAtEpochMs = generatedAtEpochMs ?: 0L,
        filingCount = filingCount ?: 0,
        markdown = body,
        accessionNumbers = accessionNumbers.orEmpty().joinToString(",")
    )
}
