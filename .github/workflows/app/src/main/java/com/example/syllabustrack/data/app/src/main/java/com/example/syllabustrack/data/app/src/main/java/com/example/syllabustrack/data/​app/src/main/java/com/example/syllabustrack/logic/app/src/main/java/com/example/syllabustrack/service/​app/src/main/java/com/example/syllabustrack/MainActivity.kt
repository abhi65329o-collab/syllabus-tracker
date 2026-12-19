package com.example.syllabustrack

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.syllabustrack.data.*
import com.example.syllabustrack.logic.SyllabusEngine
import com.example.syllabustrack.service.FloatingTimerService
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = SyllabusDatabase.get(this).dao()

        setContent {
            MaterialTheme {
                SyllabusApp(dao = dao)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyllabusApp(dao: SyllabusDao) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val subjects by dao.observeSubjects().collectAsState(initial = emptyList())
    val allSubTopics by dao.observeAllSubTopics().collectAsState(initial = emptyList())
    val revisions by dao.observeRevisions().collectAsState(initial = emptyList())
    val targets by dao.observeTargets().collectAsState(initial = emptyList())
    val balance by dao.observePointsBalance().collectAsState(initial = 0)
    val ledger by dao.observeLedger().collectAsState(initial = emptyList())
    val rewards by dao.observeRewards().collectAsState(initial = emptyList())

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Syllabus", "Targets", "Revisions", "Wallet", "Summary")

    // Check missed revisions / subject targets once data loads
    LaunchedEffect(subjects, revisions) {
        if (subjects.isNotEmpty() || revisions.isNotEmpty()) {
            SyllabusEngine.runDailyPenaltyCheck(dao, subjects, revisions)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("SyllabusTrack") },
                actions = {
                    Text(
                        text = "$balance pts (₹$balance)",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(end = 16.dp)
                    )
                }
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, title ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Text(title.take(1)) },
                        label = { Text(title) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp)
        ) {
            when (selectedTab) {
                0 -> SyllabusTab(
                    dao = dao,
                    subjects = subjects,
                    onStartTimer = { subject ->
                        if (!Settings.canDrawOverlays(context)) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(intent)
                        } else {
                            val serviceIntent = Intent(context, FloatingTimerService::class.java).apply {
                                putExtra(FloatingTimerService.EXTRA_SUBJECT_ID, subject.id)
                                putExtra(FloatingTimerService.EXTRA_SUBJECT_NAME, subject.name)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                context.startForegroundService(serviceIntent)
                            } else {
                                context.startService(serviceIntent)
                            }
                        }
                    },
                    onStopTimer = {
                        val stopIntent = Intent(context, FloatingTimerService::class.java).apply {
                            action = FloatingTimerService.ACTION_STOP
                        }
                        context.startService(stopIntent)
                    }
                )
                1 -> TargetsTab(dao = dao, targets = targets)
                2 -> RevisionsTab(dao = dao, revisions = revisions)
                3 -> WalletTab(dao = dao, balance = balance, rewards = rewards, ledger = ledger)
                4 -> SummaryTab(
                    subjects = subjects,
                    allSubTopics = allSubTopics,
                    revisions = revisions,
                    balance = balance
                )
            }
        }
    }
}

@Composable
fun SyllabusTab(
    dao: SyllabusDao,
    subjects: List<SubjectEntity>,
    onStartTimer: (SubjectEntity) -> Unit,
    onStopTimer: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var newSubjectName by remember { mutableStateOf("") }
    var expandedSubjectId by remember { mutableStateOf<Long?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newSubjectName,
                onValueChange = { newSubjectName = it },
                label = { Text("New Subject") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = {
                if (newSubjectName.isNotBlank()) {
                    val name = newSubjectName.trim()
                    newSubjectName = ""
                    scope.launch {
                        dao.insertSubject(
                            SubjectEntity(
                                name = name,
                                targetDateEpochDay = LocalDate.now().plusDays(30).toEpochDay()
                            )
                        )
                    }
                }
            }) {
                Text("Add")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(onClick = onStopTimer, modifier = Modifier.fillMaxWidth()) {
            Text("Stop Floating Timer")
        }
        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(subjects, key = { it.id }) { subject ->
                SubjectCard(
                    dao = dao,
                    subject = subject,
                    isExpanded = expandedSubjectId == subject.id,
                    onToggleExpand = {
                        expandedSubjectId = if (expandedSubjectId == subject.id) null else subject.id
                    },
                    onStartTimer = { onStartTimer(subject) }
                )
            }
        }
    }
}

@Composable
fun SubjectCard(
    dao: SyllabusDao,
    subject: SubjectEntity,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onStartTimer: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val chapters by dao.observeChapters(subject.id).collectAsState(initial = emptyList())
    var newChapterName by remember { mutableStateOf("") }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(subject.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (subject.isCompleted) "Completed (+5 pts awarded)" else "In Progress",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(onClick = onToggleExpand) {
                    Text(if (isExpanded) "Hide" else "Open")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onStartTimer) {
                    Text("Timer")
                }
                if (!subject.isCompleted) {
                    Button(onClick = {
                        scope.launch { SyllabusEngine.completeSubject(dao, subject) }
                    }) {
                        Text("Finish (+5 pts)")
                    }
                }
            }

            if (isExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newChapterName,
                        onValueChange = { newChapterName = it },
                        label = { Text("Add Chapter") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(onClick = {
                        if (newChapterName.isNotBlank()) {
                            val name = newChapterName.trim()
                            newChapterName = ""
                            scope.launch {
                                dao.insertChapter(ChapterEntity(subjectId = subject.id, name = name))
                            }
                        }
                    }) {
                        Text("+")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                chapters.forEach { chapter ->
                    ChapterSection(dao = dao, chapter = chapter)
                }
            }
        }
    }
}

@Composable
fun ChapterSection(dao: SyllabusDao, chapter: ChapterEntity) {
    val scope = rememberCoroutineScope()
    val topics by dao.observeTopics(chapter.id).collectAsState(initial = emptyList())
    var newTopicName by remember { mutableStateOf("") }

    Column(modifier = Modifier.padding(start = 10.dp, top = 6.dp)) {
        Text("Chapter: ${chapter.name}", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newTopicName,
                onValueChange = { newTopicName = it },
                label = { Text("Add Topic") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(6.dp))
            Button(onClick = {
                if (newTopicName.isNotBlank()) {
                    val name = newTopicName.trim()
                    newTopicName = ""
                    scope.launch { dao.insertTopic(TopicEntity(chapterId = chapter.id, name = name)) }
                }
            }) {
                Text("+")
            }
        }

        topics.forEach { topic ->
            TopicSection(dao = dao, topic = topic)
        }
    }
}

@Composable
fun TopicSection(dao: SyllabusDao, topic: TopicEntity) {
    val scope = rememberCoroutineScope()
    val subTopics by dao.observeSubTopics(topic.id).collectAsState(initial = emptyList())
    var newSubTopicName by remember { mutableStateOf("") }

    val doneCount = subTopics.count { it.isDone }
    val percent = SyllabusEngine.calcPercent(doneCount, subTopics.size)

    Column(modifier = Modifier.padding(start = 12.dp, top = 4.dp)) {
        Text(
            "Topic: ${topic.name} ($percent% done, ${100 - percent}% left)",
            style = MaterialTheme.typography.bodyMedium
        )
        LinearProgressIndicator(
            progress = { percent / 100f },
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newSubTopicName,
                onValueChange = { newSubTopicName = it },
                label = { Text("Add Sub-topic") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(6.dp))
            Button(onClick = {
                if (newSubTopicName.isNotBlank()) {
                    val name = newSubTopicName.trim()
                    newSubTopicName = ""
                    scope.launch { dao.insertSubTopic(SubTopicEntity(topicId = topic.id, name = name)) }
                }
            }) {
                Text("+")
            }
        }

        subTopics.forEach { sub ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = sub.isDone,
                    onCheckedChange = { checked ->
                        scope.launch { dao.updateSubTopic(sub.copy(isDone = checked)) }
                    }
                )
                Text(sub.name, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun TargetsTab(dao: SyllabusDao, targets: List<TargetEntity>) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var period by remember { mutableStateOf("DAILY") }
    val periods = listOf("DAILY", "WEEKLY", "MONTHLY")

    Column(modifier = Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            periods.forEach { p ->
                FilterChip(
                    selected = period == p,
                    onClick = { period = p },
                    label = { Text(p) }
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("$period Target") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = {
                if (title.isNotBlank()) {
                    val dueOffset = when (period) {
                        "DAILY" -> 0L
                        "WEEKLY" -> 7L
                        else -> 30L
                    }
                    val t = title.trim()
                    title = ""
                    scope.launch {
                        dao.insertTarget(
                            TargetEntity(
                                period = period,
                                title = t,
                                dueEpochDay = LocalDate.now().plusDays(dueOffset).toEpochDay()
                            )
                        )
                    }
                }
            }) {
                Text("Add")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(targets.filter { it.period == period }, key = { it.id }) { item ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.isCompleted,
                            onCheckedChange = { checked ->
                                scope.launch { dao.updateTarget(item.copy(isCompleted = checked)) }
                            }
                        )
                        Column {
                            Text(item.title, style = MaterialTheme.typography.bodyLarge)
                            Text("Due: ${LocalDate.ofEpochDay(item.dueEpochDay)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RevisionsTab(dao: SyllabusDao, revisions: List<RevisionTaskEntity>) {
    val scope = rememberCoroutineScope()
    Column(modifier = Modifier.fillMaxSize()) {
        Text("Auto Spaced Repetition (Missed = -10 pts)", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(revisions, key = { it.id }) { rev ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = rev.isDone,
                            onCheckedChange = { checked ->
                                scope.launch { dao.updateRevision(rev.copy(isDone = checked)) }
                            }
                        )
                        Column {
                            Text(rev.label, style = MaterialTheme.typography.bodyMedium)
                            val due = LocalDate.ofEpochDay(rev.dueEpochDay)
                            val status = when {
                                rev.isDone -> "Done"
                                rev.penaltyApplied -> "Missed (-10 pts applied)"
                                else -> "Due: $due"
                            }
                            Text(status, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WalletTab(
    dao: SyllabusDao,
    balance: Int,
    rewards: List<RewardEntity>,
    ledger: List<PointTransactionEntity>
) {
    val scope = rememberCoroutineScope()
    var rewardTitle by remember { mutableStateOf("") }
    var rewardCost by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Text("Wallet Balance: $balance pts = ₹$balance", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = rewardTitle,
                onValueChange = { rewardTitle = it },
                label = { Text("Reward") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(6.dp))
            OutlinedTextField(
                value = rewardCost,
                onValueChange = { rewardCost = it.filter { ch -> ch.isDigit() } },
                label = { Text("₹") },
                modifier = Modifier.width(80.dp),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(6.dp))
            Button(onClick = {
                val cost = rewardCost.toIntOrNull() ?: 0
                if (rewardTitle.isNotBlank() && cost > 0) {
                    val t = rewardTitle.trim()
                    rewardTitle = ""
                    rewardCost = ""
                    scope.launch { dao.insertReward(RewardEntity(title = t, costPoints = cost)) }
                }
            }) {
                Text("+")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("Rewards", style = MaterialTheme.typography.titleSmall)
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(rewards, key = { it.id }) { reward ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(reward.title)
                            Text("Cost: ${reward.costPoints} pts (₹${reward.costPoints})", style = MaterialTheme.typography.bodySmall)
                        }
                        if (reward.isRedeemed) {
                            Text("Redeemed")
                        } else {
                            Button(
                                enabled = balance >= reward.costPoints,
                                onClick = { scope.launch { SyllabusEngine.redeemReward(dao, balance, reward) } }
                            ) {
                                Text("Buy")
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("Recent Points History", style = MaterialTheme.typography.titleSmall)
        LazyColumn(modifier = Modifier.height(140.dp)) {
            items(ledger, key = { it.id }) { tx ->
                Text("${if (tx.deltaPoints >= 0) "+" else ""}${tx.deltaPoints} pts — ${tx.reason}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun SummaryTab(
    subjects: List<SubjectEntity>,
    allSubTopics: List<SubTopicEntity>,
    revisions: List<RevisionTaskEntity>,
    balance: Int
) {
    val totalSub = allSubTopics.size
    val doneSub = allSubTopics.count { it.isDone }
    val percent = SyllabusEngine.calcPercent(doneSub, totalSub)
    val completedSubjects = subjects.count { it.isCompleted }
    val doneRevisions = revisions.count { it.isDone }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Progression Summary", style = MaterialTheme.typography.headlineSmall)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Overall Sub-topics Completed: $percent% ($doneSub / $totalSub)")
                Text("Remaining: ${100 - percent}%")
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Subjects Finished: $completedSubjects / ${subjects.size}")
                Text("Revisions Done: $doneRevisions / ${revisions.size}")
                Text("Wallet Balance: $balance pts (₹$balance)")
            }
        }
    }
}
