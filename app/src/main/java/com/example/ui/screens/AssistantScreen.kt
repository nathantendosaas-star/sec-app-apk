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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AssistantSection { CHATS, PROMPTS, REPORTS }
private data class AssistantPrompt(val title: String, val category: String, val description: String, val prompt: String)
private val assistantPrompts = listOf(
 AssistantPrompt("Daily insider briefing","DAILY","Summarise the latest monitored insider activity across every company.","Prepare a concise daily insider briefing across every monitored company in my locally available SEC filing context. Group by company and reporting owner. Separate open-market purchases from sales, gifts, awards, option exercises and withholding. Highlight only supported clusters, seniority and Rule 10b5-1 disclosures. Cite accession numbers and filing URLs, and list missing data."),
 AssistantPrompt("Who is buying by company?","COMPANY","Identify reporting insiders and their disclosed roles, company by company.","For each monitored company, identify every reporting owner in the supplied filings, their disclosed title and relationship flags, transaction dates, codes, share counts, prices and estimated values. Separate direct from indirect ownership. Do not infer an executive title or call awards/options open-market purchases."),
 AssistantPrompt("Open-market purchase screen","TRANSACTIONS","Focus on genuine Form 4 transaction code P purchases.","Screen the supplied filings for transaction code P only. Group by company and insider. Calculate disclosed transaction values where possible, distinguish direct and indirect ownership, and explain whether multiple insiders or senior officers bought within a similar period. Explicitly exclude gifts, awards, option exercises and tax withholding."),
 AssistantPrompt("Insider selling review","TRANSACTIONS","Review sales and dispositions without assuming bearish intent.","Review all transaction code S and D activity in the supplied filings. Group by company and reporting owner, show disclosed values and dates, identify any relevant footnotes or 10b5-1 flags, and explain limitations. Do not infer motive or treat a sale alone as a bearish signal."),
 AssistantPrompt("Executive seniority map","PEOPLE","Rank disclosed reporting owners by the role information actually filed.","Build a company-by-company map of reporting owners and their disclosed positions or relationship flags. Distinguish CEO, CFO, chair, president, other officers, directors and 10% owners only where the filing supports it. Mark missing or ambiguous roles as undisclosed."),
 AssistantPrompt("Filing deep dive","FILING","Explain one filing, its transactions, footnotes and plan disclosures.","Deeply analyse the filing or filings I identify. Explain the reporting owner, role, transaction mechanics, security, shares, price, value, ownership nature, footnotes and Rule 10b5-1 disclosure. Link the SEC source and accession number. State clearly what the filing does not tell us.")
)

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
            val since = dao.latestReportTimestamp() ?: 0L
            val response = container.apiService.getDailyReports(since)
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
                filings.forEach { item ->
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
                val asOfDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                append("\n\nAS-OF DATE: $asOfDate. RECENCY AND ATTENTION RULES:")
                append("\n1. Start with a concise **ACTION REQUIRED / RECENT WATCHLIST** section. Rank genuinely relevant filings newest first using filing date and transaction date. Treat the last 7 days as very recent and days 8-14 as recent; older events are context only. The supplied local filing cache is the evidence boundary.")
                append("\n2. Give highest attention to verified open-market purchases with transaction code P, especially disclosed values of at least $100,000, CEO/CFO/chair/president or other senior officers, multiple independent insiders buying the same issuer within a short window, and meaningful direct ownership. Explain the evidence behind each priority.")
                append("\n3. Distinguish code P purchases from S sales, G gifts, A awards, M option exercises, F tax withholding, D issuer dispositions/transfers and J other transactions. Never label non-P codes as open-market buys.")
                append("\n4. Flag recent Rule 10b5-1 plan disclosures and explain that planned transactions may be less informative about a new discretionary view. Do not treat a sale alone as bearish or infer motive.")
                append("\n5. Use explicit attention labels such as HIGH PRIORITY, WATCH and INFORMATIONAL only when supported. For each watchlist item, state why it needs follow-up and what specific next filing, ownership change or disclosure would be worth checking. If no recent high-priority event exists in the supplied filings, say so clearly. Never invent newer filings or claim live coverage beyond the supplied cache.")
                append("\n6. Format answers in Markdown: clear headings, bold key names/tickers/values, concise bullets, and inline code for SEC transaction codes. Include filing dates, accession numbers and SEC source URLs for highlighted events.")
                append("\nImportant: do not infer footnotes that are not present in this data. State when footnotes or fields are unavailable and link the original SEC filing.")
            }
            val memory = dao.getSavedMemory().joinToString("\n") { "${it.label}: ${it.content}" }
            val response = container.apiService.sendAssistantChat(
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
            val serverDetail = (e as? retrofit2.HttpException)
                ?.response()?.errorBody()?.string()
                ?.let { body ->
                    runCatching {
                        org.json.JSONObject(body).optString("error").takeIf { detail -> detail.isNotBlank() }
                    }.getOrNull()
                }
            status = "Assistant unavailable: ${serverDetail ?: e.localizedMessage ?: "check the Cloudflare Gemini endpoint"}"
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
                listOf(AssistantSection.CHATS, AssistantSection.PROMPTS, AssistantSection.REPORTS).forEachIndexed { index, item ->
                    SegmentedButton(
                        selected = section == item,
                        onClick = { section = item; selectedThreadId = null },
                        shape = SegmentedButtonDefaults.itemShape(index, 3)
                    ) { Text(when (item) { AssistantSection.CHATS -> "Chats"; AssistantSection.PROMPTS -> "Prompts"; AssistantSection.REPORTS -> "Reports" }) }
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
                                    MarkdownText(report.markdown, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                                    Text("Generated ${TerminalFormatters.formatEpochMsLocal(report.generatedAtEpochMs)}", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            } else if (section == AssistantSection.PROMPTS) {
                Text("Prompt library", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                Text("Each prompt opens a separate conversation with a fresh context. The library is bundled locally and works offline.", color = TextMuted, style = MaterialTheme.typography.bodySmall)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(assistantPrompts, key = { it.title }) { prompt ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                scope.launch {
                                    createThread(prompt.title)
                                    draft = prompt.prompt
                                    section = AssistantSection.CHATS
                                }
                            },
                            colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                            border = androidx.compose.foundation.BorderStroke(1.dp, TerminalBorder)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(prompt.category, color = TextMuted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text(prompt.title, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text(prompt.description, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                Text("Start fresh chat", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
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
                                    MarkdownText(message.content, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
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
