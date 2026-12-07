package com.juliaemanuelep.plannerchatgpt

import android.os.Bundle
import android.content.Intent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.LocalContext
import androidx.room.Room
import androidx.room.withTransaction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.RadioButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF26163D)
val Muted = Color(0xFF81758F)
val Canvas = Color(0xFFFBF8FF)
val Accent = Color(0xFF7138C8)
val SoftAccent = Color(0xFFF0E8FB)

private fun habitWeekdays(habit: PlannerHabit): Set<Int> {
    val aliases = mapOf(
        "SEG" to 1, "SEGUNDA" to 1, "SEGUNDA-FEIRA" to 1,
        "TER" to 2, "TERCA" to 2, "TERÇA" to 2, "TERCA-FEIRA" to 2, "TERÇA-FEIRA" to 2,
        "QUA" to 3, "QUARTA" to 3, "QUARTA-FEIRA" to 3,
        "QUI" to 4, "QUINTA" to 4, "QUINTA-FEIRA" to 4,
        "SEX" to 5, "SEXTA" to 5, "SEXTA-FEIRA" to 5,
        "SAB" to 6, "SÁB" to 6, "SABADO" to 6, "SÁBADO" to 6,
        "DOM" to 7, "DOMINGO" to 7
    )
    return habit.customDays.split(",", ";", "/").map { it.trim().uppercase() }
        .mapNotNull { aliases[it] }.toSet()
}

fun isHabitScheduledOn(habit: PlannerHabit, date: LocalDate): Boolean {
    val day = date.dayOfWeek.value
    val selectedDays = habitWeekdays(habit)
    return when (habit.frequency) {
        "Todos os dias" -> true
        "Dias úteis" -> day <= 5
        "3 vezes/semana" -> if (selectedDays.isNotEmpty()) day in selectedDays else day in setOf(1, 3, 5)
        "5 vezes/semana" -> if (selectedDays.isNotEmpty()) day in selectedDays else day <= 5
        "1 vez/semana" -> if (selectedDays.isNotEmpty()) day in selectedDays else day == 1
        "Personalizada" -> selectedDays.isEmpty() || day in selectedDays
        else -> true
    }
}

private fun expectedHabitOccurrences(habit: PlannerHabit, monthStart: LocalDate, throughDate: LocalDate): Int {
    if (throughDate.isBefore(monthStart)) return 0
    return (1..throughDate.dayOfMonth)
        .map { monthStart.withDayOfMonth(it) }
        .count { isHabitScheduledOn(habit, it) }
}
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleAuthCallback(intent)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Accent,
                    background = Canvas,
                    surface = Color.White,
                    onBackground = Ink,
                    onSurface = Ink
                )
            ) {
                PlannerApp()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (PlannerCloud.session(this) != null) PlannerCloudSyncScheduler.schedule(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAuthCallback(intent)
    }

    private fun handleAuthCallback(source: Intent?) {
        val callback = source?.data ?: return
        if (callback.scheme != "meuplanner" || callback.host != "auth" || callback.path != "/callback") return
        lifecycleScope.launch {
            runCatching { PlannerCloud.completeEmailConfirmation(this@MainActivity, callback) }
                .onSuccess {
                    PlannerCloudSyncScheduler.schedule(this@MainActivity)
                    Toast.makeText(this@MainActivity, "E-mail confirmado! Sua conta está conectada.", Toast.LENGTH_LONG).show()
                }
                .onFailure {
                    Toast.makeText(this@MainActivity, "Falha ao confirmar e-mail: ${it.message}", Toast.LENGTH_LONG).show()
                }
        }
    }
}

private data class PlannerTab(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
private fun PlannerApp() {
    val tabs = listOf(
        PlannerTab("Início", Icons.Rounded.Home),
        PlannerTab("Tarefas", Icons.Rounded.CheckCircle),
        PlannerTab("Agenda", Icons.Rounded.CalendarMonth),
        PlannerTab("Metas", Icons.Rounded.Flag),
        PlannerTab("Hábitos", Icons.Rounded.Repeat),
        PlannerTab("Relatórios", Icons.Rounded.BarChart),
        PlannerTab("Financeiro", Icons.Rounded.AccountBalanceWallet),
        PlannerTab("Bem-estar", Icons.Rounded.Favorite)
    )
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAssistant by remember { mutableStateOf(false) }
    var showCloudSync by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val context = LocalContext.current
    val dao = remember {
        Room.databaseBuilder(
            context.applicationContext,
            PlannerDatabase::class.java,
            "meu-planner.db"
        ).addMigrations(PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3, PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5, PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7, PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9, PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11, PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15).enableMultiInstanceInvalidation().build().taskDao()
    }
    val tasks by dao.observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showAddTask by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<PlannerTask?>(null) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Color.White,
                drawerContentColor = Ink
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp)) {
                    Text("MEU PLANNER", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Todas as áreas", color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Seu espaço de organização", color = Muted, fontSize = 12.sp)
                }
                listOf(
                    "Metas" to 3,
                    "Hábitos" to 4,
                    "Relatórios" to 5,
                    "Financeiro" to 6,
                    "Bem-estar" to 7
                ).forEach { (label, index) ->
                    NavigationDrawerItem(
                        label = { Text(label) },
                        selected = selectedTab == index && !showAssistant && !showCloudSync,
                        onClick = {
                            selectedTab = index
                            showAssistant = false
                            showCloudSync = false
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.HorizontalDivider(color = SoftAccent)
                NavigationDrawerItem(
                    label = { Text("Assistente inteligente") },
                    selected = showAssistant,
                    onClick = {
                        showAssistant = true
                        showCloudSync = false
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                NavigationDrawerItem(
                    label = { Text("Conta e sincronização") },
                    selected = showCloudSync,
                    onClick = {
                        showCloudSync = true
                        showAssistant = false
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    ) {
    Surface(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), color = Canvas) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 22.dp, vertical = 24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                        Icon(Icons.Rounded.Menu, contentDescription = "Abrir menu lateral", tint = Ink)
                    }
                    Text(
                        text = "MEU PLANNER",
                        color = Accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (showCloudSync) "Sua conta,\nseus dados." else if (showAssistant) "Assistente\ninteligente." else if (selectedTab == 0) "Seu dia,\nmais organizado." else if (selectedTab == 8) "Mais opções" else tabs[selectedTab].label,
                    fontSize = 30.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Pequenos passos constroem grandes resultados.",
                    color = Muted,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(24.dp))

                if (showCloudSync) {
                    CloudSyncScreen(onBack = { showCloudSync = false })
                } else if (showAssistant) {
                    AssistantScreen(onBack = { showAssistant = false })
                } else when (selectedTab) {
                    0 -> HomeScreen(tasks, onAssistantClick = { showAssistant = true })
                    1 -> TasksScreen(
                        tasks = tasks,
                        onAddClick = { editingTask = null; showAddTask = true },
                        onEdit = { task -> editingTask = task; showAddTask = true },
                        onToggle = { task, checked ->
                            scope.launch {
                                dao.update(task.copy(completed = checked))
                                if (checked) {
                                    PlannerReminders.cancel(context, task.id)
                                } else {
                                    task.reminderAt?.let { reminderAt ->
                                        PlannerReminders.schedule(context, task.id, task.title, "Lembrete de tarefa", reminderAt)
                                    }
                                }
                                if (checked && task.recurrence != "Não se repete") {
                                    val nextDate = nextTaskOccurrenceDate(task)
                                    val alreadyScheduled = dao.allTasks().any { existing ->
                                        !existing.completed && existing.title == task.title &&
                                            existing.dueDate == nextDate && existing.recurrence == task.recurrence
                                    }
                                    if (!alreadyScheduled) {
                                        val nextReminderAt = task.reminderAt?.let { reminderMillis ->
                                            val zone = java.time.ZoneId.systemDefault()
                                            val reminderTime = java.time.Instant.ofEpochMilli(reminderMillis).atZone(zone).toLocalTime()
                                            java.time.LocalDate.parse(nextDate).atTime(reminderTime).atZone(zone).toInstant().toEpochMilli()
                                        }
                                        val nextTaskId = dao.insert(task.copy(
                                            id = 0,
                                            completed = false,
                                            createdAt = System.currentTimeMillis(),
                                            reminderAt = nextReminderAt,
                                            dueDate = nextDate,
                                            linkedGoalStepId = null
                                        ))
                                        if (nextReminderAt != null) {
                                            PlannerReminders.schedule(context, nextTaskId, task.title, "Lembrete de tarefa", nextReminderAt)
                                        }
                                    }
                                }
                                task.linkedGoalStepId?.let { stepId ->
                                    val goalDao = Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
                                        .addMigrations(PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3, PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5, PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7, PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9, PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11, PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15).enableMultiInstanceInvalidation().build().goalDao()
                                    goalDao.getStep(stepId)?.let { step ->
                                        goalDao.updateStep(step.copy(completed = checked, completedAt = if (checked) System.currentTimeMillis() else null))
                                    }
                                }
                            }
                        },
                        onDelete = { id ->
                            scope.launch {
                                val goalDatabase = Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
                                    .addMigrations(PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3, PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5, PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7, PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9, PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11, PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15)
                                    .enableMultiInstanceInvalidation().build()
                                goalDatabase.withTransaction {
                                    goalDatabase.goalDao().getStepByLinkedTaskId(id)?.let { step ->
                                        goalDatabase.goalDao().updateStep(step.copy(linkedTaskId = null))
                                    }
                                    dao.delete(id)
                                }
                                PlannerReminders.cancel(context, id)
                                goalDatabase.close()
                            }
                        }
                    )
                    2 -> CalendarScreen()
                    3 -> GoalsScreen()
                    4 -> HabitsScreen()
                    5 -> ReportsScreen()
                    6 -> FinanceScreen()
                    7 -> WellbeingScreen()
                    8 -> MoreScreen(
                        onSelect = { selectedTab = it },
                        onAssistantClick = { showAssistant = true },
                        onCloudSyncClick = { showCloudSync = true }
                    )
                    else -> HomeScreen(tasks, onAssistantClick = { showAssistant = true })
                }
            }

            NavigationBar(containerColor = Color.White) {
                listOf(0, 1, 2).forEach { index ->
                    NavigationBarItem(
                        selected = selectedTab == index && !showAssistant && !showCloudSync,
                        onClick = {
                            showAssistant = false
                            showCloudSync = false
                            selectedTab = index
                        },
                        icon = { Icon(tabs[index].icon, contentDescription = tabs[index].label) },
                        label = { Text(tabs[index].label, fontSize = 11.sp) }
                    )
                }
            }
        }
    }
    }

    if (showAddTask) {
        AddTaskDialog(
            initialTask = editingTask,
            onDismiss = { showAddTask = false; editingTask = null },
            onSave = { title, priority, recurrence, reminderAt, dueDate ->
                scope.launch {
                    val current = editingTask
                    if (current == null) {
                        val taskId = dao.insert(PlannerTask(title = title, priority = priority, recurrence = recurrence, reminderAt = reminderAt, dueDate = dueDate))
                        if (reminderAt != null) PlannerReminders.schedule(context, taskId, title, "Sua tarefa está programada para agora.", reminderAt)
                    } else {
                        PlannerReminders.cancel(context, current.id)
                        dao.update(current.copy(title = title, priority = priority, recurrence = recurrence, reminderAt = reminderAt, dueDate = dueDate))
                        if (reminderAt != null && !current.completed) PlannerReminders.schedule(context, current.id, title, "Sua tarefa está programada para agora.", reminderAt)
                    }
                }
                showAddTask = false
                editingTask = null
            }
        )
    }
}


@Composable
private fun CalendarScreen() {
    val context = LocalContext.current
    val database = remember {
        Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
            .addMigrations(PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3, PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5, PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7, PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9, PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11, PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15)
            .enableMultiInstanceInvalidation().build()
    }
    val dao = database.eventDao()
    val scope = rememberCoroutineScope()
    val formatter = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var mode by remember { mutableStateOf("Mês") }
    var showDialog by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<PlannerEvent?>(null) }

    val start = when (mode) {
        "Semana" -> selectedDate.with(java.time.DayOfWeek.MONDAY)
        "Mês" -> selectedDate.withDayOfMonth(1)
        else -> selectedDate
    }
    val end = when (mode) {
        "Semana" -> start.plusDays(6)
        "Mês" -> start.withDayOfMonth(start.lengthOfMonth())
        else -> selectedDate
    }
    val events by dao.observeBetween(start.toString(), end.toString()).collectAsState(initial = emptyList())

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("Dia", "Semana", "Mês").forEach { option ->
                Button(
                    onClick = { mode = option },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (mode == option) Accent else SoftAccent,
                        contentColor = if (mode == option) Color.White else Accent
                    ),
                    modifier = Modifier.weight(1f)
                ) { Text(option) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = {
                selectedDate = when (mode) {
                    "Dia" -> selectedDate.minusDays(1)
                    "Semana" -> selectedDate.minusWeeks(1)
                    else -> selectedDate.withDayOfMonth(1).minusMonths(1)
                }
            }) { Text("‹") }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (mode == "Mês") selectedDate.format(DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale("pt", "BR")))
                    else if (mode == "Semana") "${start.format(formatter)} – ${end.format(formatter)}"
                    else selectedDate.format(formatter),
                    color = Ink, fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { selectedDate = LocalDate.now() }) { Text("Hoje") }
            }
            TextButton(onClick = {
                selectedDate = when (mode) {
                    "Dia" -> selectedDate.plusDays(1)
                    "Semana" -> selectedDate.plusWeeks(1)
                    else -> selectedDate.withDayOfMonth(1).plusMonths(1)
                }
            }) { Text("›") }
        }
        if (mode == "Mês") {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("S", "T", "Q", "Q", "S", "S", "D").forEach {
                    Text(it, color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            val firstOffset = (start.dayOfWeek.value % 7)
            val cells = (0 until firstOffset).map { null } + (1..start.lengthOfMonth()).map { it }
            cells.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { day ->
                        if (day == null) Spacer(Modifier.weight(1f).height(38.dp))
                        else {
                            val date = start.withDayOfMonth(day)
                            val hasEvent = events.any { it.date == date.toString() }
                            Button(
                                onClick = { selectedDate = date; mode = "Dia" },
                                modifier = Modifier.weight(1f).height(34.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (date == selectedDate) Accent else if (hasEvent) SoftAccent else Color.White,
                                    contentColor = if (date == selectedDate) Color.White else Ink
                                )
                            ) { Text(day.toString(), fontSize = 11.sp) }
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(7.dp))
        } else if (mode == "Semana") {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                (0..6).forEach { offset ->
                    val date = start.plusDays(offset.toLong())
                    Button(
                        onClick = { selectedDate = date; mode = "Dia" },
                        modifier = Modifier.weight(1f).height(64.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (date == selectedDate) Accent else Color.White,
                            contentColor = if (date == selectedDate) Color.White else Ink
                        )
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("pt", "BR")), fontSize = 9.sp)
                            Text(date.dayOfMonth.toString(), fontWeight = FontWeight.Bold)
                            val dayEvents = events.count { it.date == date.toString() }
                            if (dayEvents > 0) {
                                Text("$dayEvents", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (date == selectedDate) Color.White else Accent)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(if (mode == "Dia") "Compromissos do dia" else "Compromissos do período", color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Button(onClick = { editingEvent = null; showDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Text(" Novo")
            }
        }
        Spacer(Modifier.height(10.dp))
        if (events.isEmpty()) {
            InfoCard("Agenda livre", "Nenhum compromisso neste período. Adicione um evento para organizar seu dia.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                events.forEach { event ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(event.title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                                Spacer(Modifier.height(5.dp))
                                Text("${LocalDate.parse(event.date).format(formatter)} • ${event.startTime} • ${event.durationMinutes} min", color = Muted, fontSize = 12.sp)
                                if (event.reminderMinutes > 0) {
                                    Spacer(Modifier.height(3.dp))
                                    Text("Lembrete: ${event.reminderMinutes} min antes", color = Accent, fontSize = 11.sp)
                                }
                            }
                            IconButton(onClick = { selectedDate = LocalDate.parse(event.date); editingEvent = event; showDialog = true }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Editar compromisso", tint = Accent)
                            }
                            IconButton(onClick = { scope.launch { PlannerReminders.cancel(context, 1_000_000L + event.id); dao.delete(event.id) } }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Excluir compromisso", tint = Muted)
                            }
                        }
                    }
                }
            }
        }
    }
    if (showDialog) {
        AddEventDialog(
            initialEvent = editingEvent,
            date = (editingEvent?.date?.let { LocalDate.parse(it) } ?: selectedDate).toString(),
            onDismiss = { showDialog = false; editingEvent = null },
            onSave = { title, date, time, duration, reminderMinutes ->
                scope.launch {
                    val current = editingEvent
                    val eventDate = LocalDate.parse(date)
                    if (current == null) {
                        val id = dao.insert(PlannerEvent(title = title, date = date, startTime = time, durationMinutes = duration, reminderMinutes = reminderMinutes))
                        if (reminderMinutes > 0) {
                            val eventAt = java.time.LocalDateTime.of(eventDate, java.time.LocalTime.parse(time)).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                            PlannerReminders.schedule(context, 1_000_000L + id, title, "Seu compromisso começa em $reminderMinutes minutos.", eventAt - reminderMinutes * 60_000L)
                        }
                    } else {
                        PlannerReminders.cancel(context, 1_000_000L + current.id)
                        dao.update(current.copy(title = title, date = date, startTime = time, durationMinutes = duration, reminderMinutes = reminderMinutes))
                        if (reminderMinutes > 0) {
                            val eventAt = java.time.LocalDateTime.of(eventDate, java.time.LocalTime.parse(time)).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                            PlannerReminders.schedule(context, 1_000_000L + current.id, title, "Seu compromisso começa em $reminderMinutes minutos.", eventAt - reminderMinutes * 60_000L)
                        }
                    }
                }
                showDialog = false
                editingEvent = null
            }
        )
    }
}

@Composable
private fun AddEventDialog(initialEvent: PlannerEvent? = null, date: String, onDismiss: () -> Unit, onSave: (String, String, String, Int, Int) -> Unit) {
    var title by remember(initialEvent?.id) { mutableStateOf(initialEvent?.title ?: "") }
    var eventDate by remember(initialEvent?.id) { mutableStateOf(initialEvent?.date ?: date) }
    var time by remember(initialEvent?.id) { mutableStateOf(initialEvent?.startTime ?: "09:00") }
    var duration by remember(initialEvent?.id) { mutableStateOf((initialEvent?.durationMinutes ?: 60).toString()) }
    var reminder by remember(initialEvent?.id) { mutableStateOf((initialEvent?.reminderMinutes ?: 10).toString()) }
    var validationMessage by remember(initialEvent?.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialEvent == null) "Novo compromisso" else "Editar compromisso", color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = eventDate, onValueChange = { eventDate = it }, label = { Text("Data (AAAA-MM-DD)") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nome do compromisso") }, singleLine = true)
                OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Horário (HH:mm)") }, singleLine = true)
                OutlinedTextField(value = duration, onValueChange = { duration = it.filter(Char::isDigit) }, label = { Text("Duração em minutos") }, singleLine = true)
                OutlinedTextField(value = reminder, onValueChange = { reminder = it.filter(Char::isDigit); validationMessage = "" }, label = { Text("Lembrete antes (minutos; 0 = nenhum)") }, singleLine = true)
                if (validationMessage.isNotBlank()) {
                    Text(validationMessage, color = Color(0xFFB3261E), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val minutes = duration.toIntOrNull()
                val parsedTime = runCatching { java.time.LocalTime.parse(time) }.getOrNull()
                val parsedDate = runCatching { LocalDate.parse(eventDate) }.getOrNull()
                val reminderValue = reminder.toIntOrNull()
                validationMessage = when {
                    title.isBlank() -> "Informe o nome do compromisso."
                    parsedDate == null -> "Data inválida. Use AAAA-MM-DD."
                    parsedTime == null -> "Horário inválido. Use HH:mm."
                    minutes == null || minutes !in 1..1440 -> "A duração deve ser de 1 a 1440 minutos."
                    reminderValue == null || reminderValue !in 0..10080 -> "O lembrete deve ser de 0 a 10080 minutos."
                    else -> ""
                }
                if (validationMessage.isBlank()) onSave(title.trim(), eventDate, time, minutes!!, reminderValue!!)
            }) { Text(if (initialEvent == null) "Salvar" else "Salvar alterações") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = Color.White
    )
}


@Composable
private fun GoalsScreen() {
    val context = LocalContext.current
    val database = remember {
        Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
            .addMigrations(PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3, PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5, PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7, PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9, PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11, PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15).enableMultiInstanceInvalidation().build()
    }
    val dao = database.goalDao()
    val taskDao = database.taskDao()
    val goals by dao.observeGoals().collectAsState(initial = emptyList())
    val allGoalSteps by dao.observeAllSteps().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var selectedGoalId by remember { mutableStateOf<Long?>(null) }
    var goalSearch by remember { mutableStateOf("") }
    var goalFilter by remember { mutableStateOf("Todas") }
    var showGoalDialog by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<PlannerGoal?>(null) }
    var showItemDialog by remember { mutableStateOf(false) }
    var itemType by remember { mutableStateOf("Etapa") }
    var editingSubarea by remember { mutableStateOf<PlannerGoalSubarea?>(null) }
    var editingStep by remember { mutableStateOf<PlannerGoalStep?>(null) }

    val selectedGoal = goals.firstOrNull { it.id == selectedGoalId }
    val steps by (selectedGoalId?.let { dao.observeSteps(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .collectAsState(initial = emptyList())
    val subareas by (selectedGoalId?.let { dao.observeSubareas(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .collectAsState(initial = emptyList())
    val progress = if (steps.isEmpty()) 0 else (steps.count { it.completed } * 100 / steps.size)

    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(if (selectedGoal == null) "Seus objetivos" else selectedGoal.title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(if (selectedGoal == null) "${goals.size} metas cadastradas" else "Acompanhe suas etapas e evolução", color = Muted, fontSize = 12.sp)
            }
            if (selectedGoal == null) {
                FloatingActionButton(onClick = { showGoalDialog = true }, containerColor = Accent, contentColor = Color.White) {
                    Icon(Icons.Rounded.Add, contentDescription = "Nova meta")
                }
            } else {
                TextButton(onClick = { editingGoal = selectedGoal; showGoalDialog = true }) { Text("Editar") }
                TextButton(onClick = { selectedGoalId = null }) { Text("Voltar") }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (selectedGoal == null) {
            if (goals.isEmpty()) {
                InfoCard("Transforme planos em metas", "Crie um objetivo, adicione etapas e acompanhe seu progresso.")
            } else {
                OutlinedTextField(value = goalSearch, onValueChange = { goalSearch = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Buscar meta") }, placeholder = { Text("Digite o nome ou descrição") })
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Todas", "Em andamento", "Concluídas").forEach { option ->
                        TextButton(onClick = { goalFilter = option }, modifier = Modifier.weight(1f)) {
                            Text(option, color = if (goalFilter == option) Accent else Muted, fontSize = 10.sp, fontWeight = if (goalFilter == option) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                val visibleGoals = goals.filter { goal ->
                    val matchesSearch = goal.title.contains(goalSearch, ignoreCase = true) || goal.description.contains(goalSearch, ignoreCase = true)
                    val goalStepsForFilter = allGoalSteps.filter { it.goalId == goal.id }
                    val isCompleted = goalStepsForFilter.isNotEmpty() && goalStepsForFilter.all { it.completed }
                    val matchesFilter = when (goalFilter) {
                        "Em andamento" -> !isCompleted
                        "Concluídas" -> isCompleted
                        else -> true
                    }
                    matchesSearch && matchesFilter
                }
                if (visibleGoals.isEmpty()) InfoCard("Nenhuma meta encontrada", "Tente outro termo de busca.")
                else LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(visibleGoals, key = { it.id }) { goal ->
                        val goalSteps by dao.observeSteps(goal.id).collectAsState(initial = emptyList())
                        val done = goalSteps.count { it.completed }
                        val percent = if (goalSteps.isEmpty()) 0 else done * 100 / goalSteps.size
                        Card(onClick = { selectedGoalId = goal.id }, colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Text(goal.title, color = Ink, fontWeight = FontWeight.SemiBold)
                                if (goal.description.isNotBlank()) Text(goal.description, color = Muted, fontSize = 12.sp)
                                Spacer(Modifier.height(10.dp))
                                androidx.compose.material3.LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = SoftAccent)
                                Spacer(Modifier.height(5.dp))
                                Text("$percent% • $done de ${goalSteps.size} etapas concluídas", color = Muted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Progresso da meta", color = Muted, fontSize = 12.sp)
                            Text("$progress%", color = Accent, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                            androidx.compose.material3.LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = SoftAccent)
                            Text("${steps.count { it.completed }} de ${steps.size} etapas concluídas", color = Muted, fontSize = 11.sp)
                        }
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Subáreas", color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { itemType = "Subárea"; showItemDialog = true }) { Text("+ Adicionar") }
                    }
                }
                if (subareas.isEmpty()) item { Text("Nenhuma subárea cadastrada.", color = Muted, fontSize = 12.sp) }
                items(subareas, key = { "sub${it.id}" }) { sub ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(sub.title, color = Ink, fontWeight = FontWeight.Medium)
                                Text("Subárea vinculada a esta meta", color = Muted, fontSize = 11.sp)
                            }
                            TextButton(onClick = { editingSubarea = sub; itemType = "Subárea"; showItemDialog = true }) { Text("Editar") }
                        }
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Etapas", color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { itemType = "Etapa"; showItemDialog = true }) { Text("+ Adicionar") }
                    }
                }
                if (steps.isEmpty()) item { Text("Adicione etapas para acompanhar o progresso.", color = Muted, fontSize = 12.sp) }
                items(steps, key = { "step${it.id}" }) { step ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Checkbox(checked = step.completed, onCheckedChange = { checked ->
                                    scope.launch {
                                        database.withTransaction {
                                            dao.updateStep(step.copy(completed = checked, completedAt = if (checked) System.currentTimeMillis() else null))
                                            step.linkedTaskId?.let { linkedTaskId ->
                                                taskDao.getTask(linkedTaskId)?.let { linkedTask ->
                                                    taskDao.update(linkedTask.copy(completed = checked))
                                                }
                                            }
                                        }
                                    }
                                })
                                Column(Modifier.weight(1f)) {
                                    Text(step.title, color = if (step.completed) Muted else Ink, textDecoration = if (step.completed) TextDecoration.LineThrough else TextDecoration.None, fontWeight = FontWeight.Medium)
                                    if (step.completedAt != null) Text("Concluída em " + java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale("pt", "BR")).format(java.util.Date(step.completedAt)), color = Muted, fontSize = 10.sp)
                                }
                                TextButton(onClick = { editingStep = step; itemType = "Etapa"; showItemDialog = true }) { Text("Editar", fontSize = 10.sp) }
                            }
                            if (step.linkedTaskId == null && !step.completed) {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            database.withTransaction {
                                                val currentStep = dao.getStep(step.id)
                                                if (currentStep != null && currentStep.linkedTaskId == null) {
                                                    val taskId = taskDao.insert(PlannerTask(title = currentStep.title, priority = "Média", linkedGoalStepId = currentStep.id))
                                                    dao.updateStep(currentStep.copy(linkedTaskId = taskId))
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Tornar tarefa", fontSize = 12.sp) }
                            } else if (step.linkedTaskId != null) {
                                Text("Tarefa vinculada", color = Accent, fontSize = 11.sp, modifier = Modifier.padding(start = 12.dp, top = 4.dp))
                            }
                        }
                    }
                }
                item {
                    TextButton(onClick = {
                        scope.launch {
                            database.withTransaction {
                                taskDao.unlinkTasksFromGoal(selectedGoal.id)
                                dao.deleteStepsForGoal(selectedGoal.id)
                                dao.deleteSubareasForGoal(selectedGoal.id)
                                dao.deleteGoal(selectedGoal.id)
                            }
                            selectedGoalId = null
                        }
                    }) { Text("Excluir meta", color = Color(0xFFB3261E)) }
                }
            }
        }
    }
    if (showGoalDialog) {
        GoalDialog(initialGoal = editingGoal, onDismiss = { showGoalDialog = false; editingGoal = null }, onSave = { title, description ->
            scope.launch {
                val current = editingGoal
                if (current == null) selectedGoalId = dao.insertGoal(PlannerGoal(title = title, description = description))
                else dao.updateGoal(current.copy(title = title, description = description))
            }
            showGoalDialog = false
            editingGoal = null
        })
    }
    if (showItemDialog && selectedGoal != null) {
        val currentValue = editingStep?.title ?: editingSubarea?.title
        SimpleGoalItemDialog(title = if (currentValue == null) "Nova $itemType" else "Editar $itemType", initialValue = currentValue ?: "", onDismiss = {
            showItemDialog = false
            editingStep = null
            editingSubarea = null
        }, onSave = { value ->
            scope.launch {
                when {
                    editingStep != null -> {
                        val currentStep = editingStep!!
                        database.withTransaction {
                            dao.updateStep(currentStep.copy(title = value))
                            currentStep.linkedTaskId?.let { linkedTaskId ->
                                taskDao.getTask(linkedTaskId)?.let { linkedTask ->
                                    taskDao.update(linkedTask.copy(title = value))
                                }
                            }
                        }
                    }
                    editingSubarea != null -> dao.updateSubarea(editingSubarea!!.copy(title = value))
                    itemType == "Etapa" -> dao.insertStep(PlannerGoalStep(goalId = selectedGoal.id, title = value))
                    else -> dao.insertSubarea(PlannerGoalSubarea(goalId = selectedGoal.id, title = value))
                }
            }
            showItemDialog = false
            editingStep = null
            editingSubarea = null
        })
    }
}

@Composable
private fun GoalDialog(initialGoal: PlannerGoal? = null, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember(initialGoal?.id) { mutableStateOf(initialGoal?.title ?: "") }
    var description by remember(initialGoal?.id) { mutableStateOf(initialGoal?.description ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialGoal == null) "Nova meta" else "Editar meta", color = Ink) },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nome da meta") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Descrição (opcional)") })
            }
        },
        confirmButton = { TextButton(onClick = { if (title.isNotBlank()) onSave(title.trim(), description.trim()) }, enabled = title.isNotBlank()) { Text(if (initialGoal == null) "Criar" else "Salvar alterações") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = Color.White
    )
}

@Composable
private fun SimpleGoalItemDialog(title: String, initialValue: String = "", onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var value by remember(title, initialValue) { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = Ink) },
        text = { OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Nome") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { if (value.isNotBlank()) onSave(value.trim()) }, enabled = value.isNotBlank()) { Text("Adicionar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = Color.White
    )
}


@Composable
private fun HabitsScreen() {
    val context = LocalContext.current
    val database = remember {
        Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
            .addMigrations(PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3, PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5, PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7, PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9, PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11, PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15)
            .enableMultiInstanceInvalidation().build()
    }
    val dao = database.habitDao()
    val scope = rememberCoroutineScope()
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showAdd by remember { mutableStateOf(false) }
    var editingHabit by remember { mutableStateOf<PlannerHabit?>(null) }
    var habitSearch by remember { mutableStateOf("") }
    var habitAreaFilter by remember { mutableStateOf("Todas") }
    var historyHabitId by remember { mutableStateOf<Long?>(null) }
    val monthStart = selectedDate.withDayOfMonth(1)
    val monthEnd = selectedDate.withDayOfMonth(selectedDate.lengthOfMonth())
    val habits by dao.observeHabits().collectAsState(initial = emptyList())
    val checks by dao.observeChecks(monthStart.toString(), monthEnd.toString()).collectAsState(initial = emptyList())
    val allChecks by dao.observeAllChecks().collectAsState(initial = emptyList())
    val history by (historyHabitId?.let { dao.observeHistory(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .collectAsState(initial = emptyList())
    val dateFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale("pt", "BR"))

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Sua constância", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("${habits.size} hábitos cadastrados", color = Muted, fontSize = 12.sp)
            }
            FloatingActionButton(onClick = { editingHabit = null; showAdd = true }, containerColor = Accent, contentColor = Color.White) {
                Icon(Icons.Rounded.Add, contentDescription = "Novo hábito")
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(value = habitSearch, onValueChange = { habitSearch = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Buscar hábito") }, placeholder = { Text("Digite o nome do hábito") })
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (listOf("Todas") + listOf("Pessoal", "Saúde", "Trabalho", "Estudos", "Financeiro", "Casa", "Bem-estar")).forEach { area ->
                TextButton(onClick = { habitAreaFilter = area }) {
                    Text(area, color = if (habitAreaFilter == area) Accent else Muted, fontSize = 11.sp, fontWeight = if (habitAreaFilter == area) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        val filteredHabits = habits.filter { it.title.contains(habitSearch, ignoreCase = true) && (habitAreaFilter == "Todas" || it.area == habitAreaFilter) }
        Spacer(Modifier.height(6.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                TextButton(onClick = { selectedDate = selectedDate.minusMonths(1) }) { Text("‹") }
                Text(selectedDate.format(dateFormatter), color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                TextButton(onClick = { selectedDate = selectedDate.plusMonths(1) }) { Text("›") }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Registro de hoje", color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = { selectedDate = LocalDate.now() }) { Text("Hoje") }
        }
        Text(selectedDate.format(DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM", java.util.Locale("pt", "BR"))), color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
        val scheduledToday = habits.filter { isHabitScheduledOn(it, selectedDate) }
        val completedToday = scheduledToday.count { habit -> checks.any { it.habitId == habit.id && it.date == selectedDate.toString() } }
        val dailyPercent = if (scheduledToday.isEmpty()) 0 else completedToday * 100 / scheduledToday.size
        Card(colors = CardDefaults.cardColors(containerColor = SoftAccent), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text(if (scheduledToday.isEmpty()) "Nenhum hábito programado para este dia" else "$completedToday de ${scheduledToday.size} hábitos programados concluídos • $dailyPercent%", color = Ink, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(7.dp))
                androidx.compose.material3.LinearProgressIndicator(progress = { dailyPercent / 100f }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = Color.White)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (habits.isEmpty()) {
            InfoCard("Comece com um pequeno hábito", "Cadastre algo que deseja praticar e registre sua constância diariamente.")
        } else if (filteredHabits.isEmpty()) {
            InfoCard("Nenhum hábito encontrado", "Tente mudar a busca ou selecionar outra área.")
        } else {
            filteredHabits.forEach { habit ->
                    val habitChecks = checks.filter { it.habitId == habit.id }
                    val marked = habitChecks.any { it.date == selectedDate.toString() }
                    val monthlyCount = habitChecks.count { check ->
                        runCatching { !LocalDate.parse(check.date).isAfter(selectedDate) }.getOrDefault(false)
                    }
                    val expected = expectedHabitOccurrences(habit, monthStart, selectedDate)
                    val monthPercent = if (expected == 0) 0 else (monthlyCount * 100 / expected).coerceAtMost(100)
                    val streak = run {
                        var cursor = selectedDate
                        var count = 0
                        var scanned = 0
                        while (scanned < 366 && count < 366) {
                            if (isHabitScheduledOn(habit, cursor)) {
                                if (allChecks.any { it.habitId == habit.id && it.date == cursor.toString() }) count++ else break
                            }
                            cursor = cursor.minusDays(1)
                            scanned++
                        }
                        count
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(17.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(13.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            if (marked) dao.unmark(habit.id, selectedDate.toString())
                                            else dao.mark(PlannerHabitCheck(habitId = habit.id, date = selectedDate.toString()))
                                            PlannerReminders.rescheduleAll(context, database)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (marked) SoftAccent else Accent,
                                        contentColor = if (marked) Accent else Color.White
                                    ),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(if (marked) "Feito ✓" else "Marcar feito", fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(habit.title, color = Ink, fontWeight = FontWeight.SemiBold)
                                    Text("${habit.area} • ${habit.frequency}" + (habit.scheduledTime.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""), color = Muted, fontSize = 10.sp)
                                }
                                IconButton(onClick = { editingHabit = habit; showAdd = true }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar hábito", tint = Accent)
                                }
                                IconButton(onClick = {
                                    scope.launch { dao.deleteChecks(habit.id); dao.deleteHabit(habit.id); PlannerReminders.rescheduleAll(context, database) }
                                }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Excluir hábito", tint = Muted) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Text("Mês: $monthlyCount registros", color = Muted, fontSize = 10.sp)
                                Text("$monthPercent% da frequência", color = Accent, fontSize = 10.sp)
                                Text("Sequência: $streak dias", color = Muted, fontSize = 10.sp)
                            }
                            Spacer(Modifier.height(5.dp))
                            androidx.compose.material3.LinearProgressIndicator(progress = { monthPercent / 100f }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = SoftAccent)
                            TextButton(onClick = { historyHabitId = habit.id }) { Text("Ver histórico", fontSize = 11.sp) }
                        }
                    }
                    Spacer(Modifier.height(9.dp))
            }
        }
    }
    if (showAdd) {
        AddHabitDialog(initialHabit = editingHabit, onDismiss = { showAdd = false; editingHabit = null }, onSave = { title, frequency, area, custom, scheduledTime, repeatInterval ->
            scope.launch {
                val current = editingHabit
                if (current == null) dao.insertHabit(PlannerHabit(title = title, frequency = frequency, area = area, customDays = custom, scheduledTime = scheduledTime, repeatIntervalMinutes = repeatInterval))
                else dao.updateHabit(current.copy(title = title, frequency = frequency, area = area, customDays = custom, scheduledTime = scheduledTime))
                PlannerReminders.rescheduleAll(context, database)
            }
            showAdd = false
            editingHabit = null
        })
    }
    if (historyHabitId != null) {
        val habit = habits.firstOrNull { it.id == historyHabitId }
        AlertDialog(
            onDismissRequest = { historyHabitId = null },
            title = { Text("Histórico • ${habit?.title.orEmpty()}", color = Ink) },
            text = {
                Column(modifier = Modifier.height(280.dp).verticalScroll(rememberScrollState())) {
                    if (history.isEmpty()) Text("Ainda não há registros.", color = Muted)
                    history.forEach { check ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(LocalDate.parse(check.date).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")), color = Ink, modifier = Modifier.weight(1f))
                            TextButton(onClick = { scope.launch { dao.unmark(check.habitId, check.date) } }) { Text("Desmarcar") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyHabitId = null }) { Text("Fechar") } },
            containerColor = Color.White
        )
    }
}

@Composable
private fun AddHabitDialog(initialHabit: PlannerHabit? = null, onDismiss: () -> Unit, onSave: (String, String, String, String, String, Int) -> Unit) {
    var title by remember(initialHabit?.id) { mutableStateOf(initialHabit?.title ?: "") }
    var frequency by remember(initialHabit?.id) { mutableStateOf(initialHabit?.frequency ?: "Todos os dias") }
    var area by remember(initialHabit?.id) { mutableStateOf(initialHabit?.area ?: "Pessoal") }
    var customDays by remember(initialHabit?.id) { mutableStateOf(initialHabit?.customDays ?: "") }
    var scheduledTime by remember(initialHabit?.id) { mutableStateOf(initialHabit?.scheduledTime ?: "") }
    var timeError by remember { mutableStateOf(false) }
    var repeatInterval by remember(initialHabit?.id) { mutableIntStateOf(initialHabit?.repeatIntervalMinutes ?: 0) }
    val weekDays = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
    var selectedWeekDays by remember(initialHabit?.id) {
        mutableStateOf(customDays.split(",", ";", "/").map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet())
    }
    val frequencies = listOf("Todos os dias", "Dias úteis", "3 vezes/semana", "5 vezes/semana", "1 vez/semana", "Personalizada")
    val areas = listOf("Pessoal", "Saúde", "Trabalho", "Estudos", "Financeiro", "Casa", "Bem-estar")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialHabit == null) "Novo hábito" else "Editar hábito", color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.height(430.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nome do hábito") }, singleLine = true)
                Spacer(Modifier.height(10.dp))
                Text("Frequência", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                frequencies.forEach { option ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = frequency == option, onClick = { frequency = option })
                        Text(option, color = Ink, fontSize = 12.sp)
                    }
                }
                if (frequency == "Personalizada" || frequency == "3 vezes/semana" || frequency == "5 vezes/semana" || frequency == "1 vez/semana") {
                    Text("Dias da semana (opcional)", color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        weekDays.forEach { day ->
                            val key = day.lowercase()
                            val selected = key in selectedWeekDays
                            Button(
                                onClick = {
                                    selectedWeekDays = if (selected) selectedWeekDays - key else selectedWeekDays + key
                                    customDays = weekDays.filter { it.lowercase() in selectedWeekDays }
                                        .joinToString(", ")
                                },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 11.dp, vertical = 4.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) Accent else SoftAccent,
                                    contentColor = if (selected) Color.White else Accent
                                )
                            ) { Text(day, fontSize = 11.sp) }
                        }
                    }
                    Text("Selecione os dias desejados. Sem seleção, a frequência será flexível.", color = Muted, fontSize = 10.sp)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = scheduledTime,
                    onValueChange = { scheduledTime = it; timeError = false },
                    label = { Text("Horário (opcional)") },
                    placeholder = { Text("Ex.: 07:30") },
                    singleLine = true
                )
                if (timeError) Text("Use o formato HH:mm, por exemplo 07:30.", color = Color.Red, fontSize = 10.sp)
                Spacer(Modifier.height(8.dp))
                Text("Repetir lembrete até concluir", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                listOf(0 to "Não repetir", 5 to "A cada 5 minutos", 10 to "A cada 10 minutos", 15 to "A cada 15 minutos", 30 to "A cada 30 minutos", 60 to "A cada 1 hora").forEach { (minutes, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = repeatInterval == minutes, onClick = { repeatInterval = minutes })
                        Text(label, color = Ink, fontSize = 12.sp)
                    }
                }
                Text("O lembrete continua no mesmo dia até você marcar o hábito como feito.", color = Muted, fontSize = 10.sp)
                Spacer(Modifier.height(8.dp))
                Text("Área", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                areas.forEach { option ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = area == option, onClick = { area = option })
                        Text(option, color = Ink, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = {
            val validTime = scheduledTime.isBlank() || runCatching { java.time.LocalTime.parse(scheduledTime.trim(), DateTimeFormatter.ofPattern("HH:mm")) }.isSuccess
            timeError = !validTime
            if (title.isNotBlank() && validTime) onSave(title.trim(), frequency, area, customDays.trim(), scheduledTime.trim(), repeatInterval)
        }, enabled = title.isNotBlank()) { Text(if (initialHabit == null) "Salvar" else "Salvar alterações") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = Color.White
    )
}


@Composable
private fun ReportsScreen() {
    val context = LocalContext.current
    val database = remember {
        Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
            .addMigrations(PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3, PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5, PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7, PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9, PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11, PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15)
            .enableMultiInstanceInvalidation().build()
    }
    val taskDao = database.taskDao()
    val goalDao = database.goalDao()
    val habitDao = database.habitDao()
    val eventDao = database.eventDao()
    val financeDao = database.financeDao()
    val wellbeingDao = database.wellbeingDao()
    val scope = rememberCoroutineScope()
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var legacyImportUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var taskReportFilter by remember { mutableStateOf("Pendentes") }
    var selectedReportMonth by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val json = PlannerBackup.export(database)
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) } ?: error("Não foi possível gravar o arquivo.")
            }.onSuccess { Toast.makeText(context, "Backup salvo com sucesso.", Toast.LENGTH_LONG).show() }
             .onFailure { Toast.makeText(context, "Falha ao criar backup: " + it.message, Toast.LENGTH_LONG).show() }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }
    val legacyImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> legacyImportUri = uri }
    val tasks by taskDao.observeAll().collectAsState(initial = emptyList())
    val goals by goalDao.observeGoals().collectAsState(initial = emptyList())
    val steps by goalDao.observeAllSteps().collectAsState(initial = emptyList())
    val habits by habitDao.observeHabits().collectAsState(initial = emptyList())
    val monthStart = selectedReportMonth.withDayOfMonth(1)
    val monthEnd = selectedReportMonth.withDayOfMonth(selectedReportMonth.lengthOfMonth())
    val checks by habitDao.observeChecks(monthStart.toString(), monthEnd.toString()).collectAsState(initial = emptyList())
    val events by eventDao.observeBetween(monthStart.toString(), monthEnd.toString()).collectAsState(initial = emptyList())
    val financeEntries by financeDao.observeEntries().collectAsState(initial = emptyList())
    val wellbeingEntries by wellbeingDao.observeBetween(monthStart.toString(), monthEnd.toString()).collectAsState(initial = emptyList())
    val monthFinanceEntries = financeEntries.filter { it.date.startsWith(selectedReportMonth.toString()) }
    val monthIncome = monthFinanceEntries.filter { it.type == "Receita" }.sumOf { it.amountCents }
    val monthExpenses = monthFinanceEntries.filter { it.type == "Despesa" }.sumOf { it.amountCents }
    val monthBalance = monthIncome - monthExpenses
    val averageEnergy = wellbeingEntries.map { it.energy }.average().takeIf { !it.isNaN() } ?: 0.0
    val averageSleep = wellbeingEntries.map { it.sleepQuality }.average().takeIf { !it.isNaN() } ?: 0.0
    val frequentMood = wellbeingEntries.groupingBy { it.mood }.eachCount().maxByOrNull { it.value }?.key ?: "—"
    val moneyFormat = remember { java.text.NumberFormat.getCurrencyInstance(java.util.Locale("pt", "BR")) }

    val completedTasks = tasks.count { it.completed }
    val pendingTasks = tasks.size - completedTasks
    val taskRate = if (tasks.isEmpty()) 0 else completedTasks * 100 / tasks.size
    val completedSteps = steps.count { it.completed }
    val goalRate = if (steps.isEmpty()) 0 else completedSteps * 100 / steps.size
    val reportThroughDate = if (selectedReportMonth.year == LocalDate.now().year && selectedReportMonth.month == LocalDate.now().month) LocalDate.now() else monthEnd
    val monthHabitChecks = checks.filter { check ->
        val checkDate = runCatching { LocalDate.parse(check.date) }.getOrNull()
        checkDate != null && !checkDate.isAfter(reportThroughDate) &&
            habits.any { it.id == check.habitId && isHabitScheduledOn(it, checkDate) }
    }.distinctBy { it.habitId to it.date }
    val completedHabits = monthHabitChecks.size
    val possibleHabitChecks = habits.sumOf { expectedHabitOccurrences(it, monthStart, reportThroughDate) }
    val habitRate = if (possibleHabitChecks == 0) 0 else (completedHabits * 100 / possibleHabitChecks).coerceAtMost(100)
    val reportTasks = when (taskReportFilter) {
        "Concluídas" -> tasks.filter { it.completed }
        "Todas" -> tasks
        else -> tasks.filter { !it.completed }
    }
    val reportTaskTotal = reportTasks.size
    val highPriority = reportTasks.count { it.priority == "Alta" }
    val mediumPriority = reportTasks.count { it.priority == "Média" }
    val lowPriority = reportTasks.count { it.priority == "Baixa" }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("BACKUP E SEGURANÇA", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("Proteja seus dados", color = Ink, fontWeight = FontWeight.SemiBold)
                Text("Exporte e restaure tarefas, agenda, metas, hábitos, finanças e bem-estar em um arquivo JSON.", color = Muted, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { exportLauncher.launch("meu-planner-backup.json") }, colors = ButtonDefaults.buttonColors(containerColor = Accent), modifier = Modifier.weight(1f)) { Text("Fazer backup", fontSize = 11.sp) }
                    TextButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }, modifier = Modifier.weight(1f)) { Text("Restaurar", fontSize = 11.sp) }
                }
                Spacer(Modifier.height(7.dp))
                TextButton(onClick = { legacyImportLauncher.launch(arrayOf("application/json", "text/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Importar dados do Planner 2.0") }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("VISÃO DO MÊS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = { selectedReportMonth = selectedReportMonth.minusMonths(1) }) { Text("‹") }
            Text(selectedReportMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale("pt", "BR"))), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(onClick = { if (selectedReportMonth.isBefore(LocalDate.now().withDayOfMonth(1))) selectedReportMonth = selectedReportMonth.plusMonths(1) }, enabled = selectedReportMonth.isBefore(LocalDate.now().withDayOfMonth(1))) { Text("›") }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
            SummaryCard("Tarefas", completedTasks.toString(), "concluídas no total", Modifier.weight(1f))
            SummaryCard("Pendentes", pendingTasks.toString(), "em aberto no total", Modifier.weight(1f))
        }
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
            SummaryCard("Metas", goals.size.toString(), "cadastradas", Modifier.weight(1f))
            SummaryCard("Hábitos", habits.size.toString(), "ativos", Modifier.weight(1f))
        }
        Spacer(Modifier.height(18.dp))
        Text("PRODUTIVIDADE", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        ReportProgressCard("Conclusão de tarefas", taskRate, "$completedTasks de ${tasks.size} tarefas concluídas")
        Spacer(Modifier.height(8.dp))
        ReportProgressCard("Etapas das metas", goalRate, "$completedSteps de ${steps.size} etapas concluídas")
        Spacer(Modifier.height(8.dp))
        ReportProgressCard("Constância dos hábitos", habitRate, "$completedHabits registros no mês")
        Spacer(Modifier.height(18.dp))
        Text("TAREFAS POR PRIORIDADE", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(15.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Pendentes", "Concluídas", "Todas").forEach { option ->
                        TextButton(onClick = { taskReportFilter = option }, modifier = Modifier.weight(1f)) {
                            Text(option, color = if (taskReportFilter == option) Accent else Muted, fontSize = 10.sp, fontWeight = if (taskReportFilter == option) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                Text("$reportTaskTotal tarefas no filtro", color = Muted, fontSize = 10.sp)
                Spacer(Modifier.height(7.dp))
                PriorityReportRow("Alta", highPriority, reportTaskTotal)
                PriorityReportRow("Média", mediumPriority, reportTaskTotal)
                PriorityReportRow("Baixa", lowPriority, reportTaskTotal)
                if (reportTaskTotal == 0) Text("Não há tarefas neste filtro.", color = Muted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("AGENDA E ROTINA", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
            SummaryCard("Compromissos", events.size.toString(), "neste mês", Modifier.weight(1f))
            SummaryCard("Registros", completedHabits.toString(), "de hábitos", Modifier.weight(1f))
        }
        Spacer(Modifier.height(18.dp))
        Text("RESUMO FINANCEIRO", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(15.dp)) {
                Text("Saldo do mês", color = Muted, fontSize = 11.sp)
                Text(moneyFormat.format(monthBalance / 100.0), color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Receitas", color = Muted, fontSize = 10.sp)
                        Text(moneyFormat.format(monthIncome / 100.0), color = Color(0xFF23845A), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                    Column {
                        Text("Despesas", color = Muted, fontSize = 10.sp)
                        Text(moneyFormat.format(monthExpenses / 100.0), color = Color(0xFFC14B62), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
                Text("${monthFinanceEntries.size} lançamentos no mês", color = Muted, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("BEM-ESTAR", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        if (wellbeingEntries.isEmpty()) {
            InfoCard("Sem registros neste mês", "Registre humor, energia e sono para acompanhar esses indicadores.")
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                SummaryCard("Energia média", String.format(java.util.Locale("pt", "BR"), "%.1f/5", averageEnergy), "no mês", Modifier.weight(1f))
                SummaryCard("Sono médio", String.format(java.util.Locale("pt", "BR"), "%.1f/5", averageSleep), "no mês", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            SummaryCard("Humor mais frequente", frequentMood, "${wellbeingEntries.size} registros no mês", Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(18.dp))
        Text("METAS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        if (goals.isEmpty()) {
            InfoCard("Nenhuma meta cadastrada", "Crie metas e etapas para acompanhar sua evolução aqui.")
        } else {
            goals.forEach { goal ->
                val goalSteps = steps.filter { it.goalId == goal.id }
                val done = goalSteps.count { it.completed }
                val percent = if (goalSteps.isEmpty()) 0 else done * 100 / goalSteps.size
                ReportProgressCard(goal.title, percent, "$done de ${goalSteps.size} etapas")
                Spacer(Modifier.height(7.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Tarefas e metas mostram o acumulado geral. Compromissos e constância dos hábitos consideram o mês selecionado; no mês atual, a taxa de hábitos considera até hoje e respeita os dias programados de cada hábito. Os dados ficam salvos neste aparelho.", color = Muted, fontSize = 10.sp, lineHeight = 15.sp)
    }
    if (restoreUri != null) {
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Restaurar backup?", color = Ink) },
            text = { Text("A restauração substitui os dados atuais deste aparelho pelos dados do arquivo escolhido. Faça um backup antes se quiser guardar o estado atual.", color = Muted) },
            confirmButton = { TextButton(onClick = {
                val uri = restoreUri
                restoreUri = null
                if (uri != null) scope.launch {
                    runCatching {
                        val json = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("Não foi possível ler o arquivo.")
                        PlannerBackup.restore(database, json)
                    } .onSuccess { summary ->
                        scope.launch { PlannerReminders.rescheduleAll(context, database) }
                        val message = "Backup restaurado: ${summary.tasks} tarefas, ${summary.events} compromissos, ${summary.goals} metas, ${summary.habits} hábitos, ${summary.finance} lançamentos e ${summary.wellbeing} registros de bem-estar."
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    }
                     .onFailure { Toast.makeText(context, "Falha ao restaurar: " + it.message, Toast.LENGTH_LONG).show() }
                }
            }) { Text("Restaurar dados") } },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Cancelar") } },
            containerColor = Color.White
        )
    }
    if (legacyImportUri != null) {
        AlertDialog(
            onDismissRequest = { legacyImportUri = null },
            title = { Text("Importar dados do Planner 2.0?", color = Ink) },
            text = { Text("Os dados do arquivo serão convertidos e substituirão os dados atuais deste aparelho. A conversão é validada antes da restauração. Faça um backup atual antes de continuar.", color = Muted) },
            confirmButton = { TextButton(onClick = {
                val uri = legacyImportUri
                legacyImportUri = null
                if (uri != null) scope.launch {
                    runCatching {
                        val source = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("Não foi possível ler o arquivo.")
                        val converted = PlannerV2Migration.convertToNativeBackup(source)
                        val restored = PlannerBackup.restore(database, converted.first)
                        Pair(converted.second, restored)
                    }.onSuccess { result ->
                        PlannerReminders.rescheduleAll(context, database)
                        val summary = result.first
                        val message = "Importação concluída: ${summary.tasks} tarefas, ${summary.goals} metas, ${summary.habits} hábitos, ${summary.transactions} lançamentos, ${summary.bills} contas, ${summary.investments} investimentos e ${summary.wellbeingEntries} registros de bem-estar."
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    }.onFailure { error ->
                        Toast.makeText(context, "Falha ao importar Planner 2.0: " + error.message, Toast.LENGTH_LONG).show()
                    }
                }
            }) { Text("Importar e substituir") } },
            dismissButton = { TextButton(onClick = { legacyImportUri = null }) { Text("Cancelar") } },
            containerColor = Color.White
        )
    }
}

@Composable
private fun ReportProgressCard(title: String, percent: Int, detail: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("$percent%", color = Accent, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(7.dp))
            androidx.compose.material3.LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = SoftAccent)
            Spacer(Modifier.height(5.dp))
            Text(detail, color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun PriorityReportRow(label: String, count: Int, total: Int) {
    val fraction = if (total == 0) 0f else count.toFloat() / total
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row {
            Text(label, color = Ink, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(count.toString(), color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(4.dp))
        androidx.compose.material3.LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = SoftAccent)
    }
}

@Composable
private fun MoreScreen(onSelect: (Int) -> Unit, onAssistantClick: () -> Unit, onCloudSyncClick: () -> Unit) {
    val sections = listOf(
        "Metas" to 3,
        "Hábitos" to 4,
        "Relatórios" to 5,
        "Financeiro" to 6,
        "Bem-estar" to 7
    )
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Todas as áreas", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Acesse cada módulo do seu planejamento.", color = Muted, fontSize = 13.sp)
        sections.forEach { (label, index) ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                TextButton(
                    onClick = { onSelect(index) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
                ) {
                    Text(label, color = Ink, fontSize = 15.sp)
                }
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SoftAccent)
        ) {
            TextButton(onClick = onAssistantClick, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text("Assistente inteligente", color = Accent, fontSize = 15.sp)
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            TextButton(onClick = onCloudSyncClick, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Text("Conta e sincronização na nuvem", color = Ink, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun HomeScreen(tasks: List<PlannerTask>, onAssistantClick: () -> Unit) {
    val context = LocalContext.current
    val database = remember {
        Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
            .addMigrations(PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3, PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5, PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7, PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9, PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11, PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15)
            .enableMultiInstanceInvalidation().build()
    }
    val today = LocalDate.now()
    val goals by database.goalDao().observeGoals().collectAsState(initial = emptyList())
    val steps by database.goalDao().observeAllSteps().collectAsState(initial = emptyList())
    val habits by database.habitDao().observeHabits().collectAsState(initial = emptyList())
    val checks by database.habitDao().observeChecks(today.toString(), today.toString()).collectAsState(initial = emptyList())
    val events by database.eventDao().observeBetween(today.toString(), today.toString()).collectAsState(initial = emptyList())
    val pending = tasks.filter { !it.completed }
    val completed = tasks.count { it.completed }
    val scheduledHabits = habits.filter { isHabitScheduledOn(it, today) }
    val doneHabits = scheduledHabits.count { habit -> checks.any { it.habitId == habit.id && it.date == today.toString() } }
    val goalProgress = if (steps.isEmpty()) 0 else steps.count { it.completed } * 100 / steps.size
    val overdueTasks = pending.count { task ->
        task.dueDate.isNotBlank() && runCatching { LocalDate.parse(task.dueDate).isBefore(today) }.getOrDefault(false)
    }
    val highPriorityPending = pending.count { it.priority == "Alta" }
    val remainingHabits = (scheduledHabits.size - doneHabits).coerceAtLeast(0)
    val dailyGuidance = when {
        overdueTasks > 0 -> "Você tem $overdueTasks tarefa(s) atrasada(s). Reorganize os prazos e escolha uma para resolver primeiro."
        highPriorityPending > 0 -> "Há $highPriorityPending tarefa(s) de alta prioridade. Comece por uma delas antes de assumir novas atividades."
        remainingHabits > 0 && habits.isNotEmpty() -> "Ainda faltam $remainingHabits hábito(s) para concluir a rotina de hoje. Reserve alguns minutos para eles."
        pending.isNotEmpty() -> "Escolha uma tarefa pendente e avance nela por 20 minutos, sem dividir sua atenção."
        goals.isNotEmpty() && goalProgress < 100 -> "Suas metas estão em andamento. Transforme a próxima etapa em uma pequena ação de hoje."
        else -> "Sua rotina está em dia. Use alguns minutos para planejar as prioridades de amanhã."
    }
    val greeting = when (java.time.LocalTime.now().hour) {
        in 5..11 -> "Bom dia!"
        in 12..17 -> "Boa tarde!"
        else -> "Boa noite!"
    }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text(greeting, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(today.format(DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM", java.util.Locale("pt", "BR"))), color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(18.dp))
        Card(colors = CardDefaults.cardColors(containerColor = SoftAccent), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("Seu dia em foco", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Um passo de cada vez. Organize o que importa hoje.", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    DashboardMetric("Pendentes", pending.size.toString(), Modifier.weight(1f))
                    DashboardMetric("Concluídas", completed.toString(), Modifier.weight(1f))
                    DashboardMetric("Compromissos", events.size.toString(), Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(15.dp)) {
                Text("SUGESTÃO PARA HOJE", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(5.dp))
                Text(dailyGuidance, color = Ink, fontSize = 12.sp, lineHeight = 18.sp)
                TextButton(onClick = onAssistantClick) { Text("Abrir assistente inteligente", color = Accent, fontSize = 11.sp) }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("MINHA ROTINA", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
            SummaryCard("Hábitos", "$doneHabits/${scheduledHabits.size}", "previstos para hoje", Modifier.weight(1f))
            SummaryCard("Metas", goals.size.toString(), "$goalProgress% das etapas", Modifier.weight(1f))
        }
        Spacer(Modifier.height(18.dp))
        Text("TAREFAS PRIORITÁRIAS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(8.dp))
        val priorityTasks = pending.sortedWith(
            compareBy<PlannerTask> {
                if (it.dueDate.isNotBlank() && runCatching { LocalDate.parse(it.dueDate).isBefore(today) }.getOrDefault(false)) 0 else 1
            }.thenBy { if (it.dueDate.isBlank()) "9999-12-31" else it.dueDate }
                .thenBy { when (it.priority) { "Alta" -> 0; "Média" -> 1; else -> 2 } }
        ).take(4)
        if (priorityTasks.isEmpty()) {
            InfoCard("Tudo em dia!", "Você não tem tarefas pendentes. Aproveite para planejar os próximos passos.")
        } else {
            priorityTasks.forEach { task ->
                val isOverdue = task.dueDate.isNotBlank() && runCatching { LocalDate.parse(task.dueDate).isBefore(today) }.getOrDefault(false)
                val dueLabel = task.dueDate.takeIf { it.isNotBlank() }?.let {
                    runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(it)
                }
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp)) {
                        Text(task.title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            (if (isOverdue) "ATRASADA • " else "") + "Prioridade ${task.priority}" + (dueLabel?.let { " • Prazo: $it" } ?: ""),
                            color = if (isOverdue || task.priority == "Alta") Color(0xFFB3261E) else Muted,
                            fontSize = 10.sp
                        )
                    }
                }
                Spacer(Modifier.height(7.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("AGENDA DE HOJE", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(8.dp))
        if (events.isEmpty()) InfoCard("Sem compromissos hoje", "Sua agenda está livre por enquanto.")
        else events.take(4).forEach { event ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(13.dp)) {
                    Text(event.startTime, color = Accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(event.title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("${event.durationMinutes} minutos", color = Muted, fontSize = 10.sp)
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text("ACOMPANHAMENTO DAS METAS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(8.dp))
        if (goals.isEmpty()) InfoCard("Defina uma meta", "Transforme seus objetivos em pequenas etapas possíveis.")
        else goals.take(3).forEach { goal ->
            val goalSteps = steps.filter { it.goalId == goal.id }
            val percent = if (goalSteps.isEmpty()) 0 else goalSteps.count { it.completed } * 100 / goalSteps.size
            ReportProgressCard(goal.title, percent, "${goalSteps.count { it.completed }} de ${goalSteps.size} etapas")
            Spacer(Modifier.height(7.dp))
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun DashboardMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun TasksScreen(
    tasks: List<PlannerTask>,
    onAddClick: () -> Unit,
    onEdit: (PlannerTask) -> Unit,
    onToggle: (PlannerTask, Boolean) -> Unit,
    onDelete: (Long) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("Todas") }
    var priorityFilter by remember { mutableStateOf("Todas") }
    val filteredTasks = tasks.filter { task ->
        val matchesQuery = task.title.contains(searchQuery, ignoreCase = true)
        val matchesStatus = when (statusFilter) {
            "Pendentes" -> !task.completed
            "Atrasadas" -> !task.completed && task.dueDate.isNotBlank() &&
                runCatching { LocalDate.parse(task.dueDate).isBefore(LocalDate.now()) }.getOrDefault(false)
            "Concluídas" -> task.completed
            else -> true
        }
        val matchesPriority = priorityFilter == "Todas" || task.priority == priorityFilter
        matchesQuery && matchesStatus && matchesPriority
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Suas tarefas", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                Text("${tasks.count { !it.completed }} pendentes • ${tasks.count { it.completed }} concluídas", color = Muted, fontSize = 12.sp)
            }
            FloatingActionButton(
                onClick = onAddClick,
                containerColor = Accent,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Adicionar tarefa")
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Buscar tarefa") },
            placeholder = { Text("Digite o nome da tarefa") }
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("Todas", "Pendentes", "Atrasadas", "Concluídas").forEach { option ->
                TextButton(onClick = { statusFilter = option }, modifier = Modifier.weight(1f)) {
                    Text(option, color = if (statusFilter == option) Accent else Muted, fontSize = 10.sp,
                        fontWeight = if (statusFilter == option) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("Todas", "Alta", "Média", "Baixa").forEach { option ->
                TextButton(onClick = { priorityFilter = option }, modifier = Modifier.weight(1f)) {
                    Text(if (option == "Todas") "Prioridade" else option,
                        color = if (priorityFilter == option) Accent else Muted, fontSize = 11.sp,
                        fontWeight = if (priorityFilter == option) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        if (filteredTasks.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(24.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Accent)
                    Spacer(Modifier.height(10.dp))
                    Text(if (tasks.isEmpty()) "Tudo começa com uma tarefa" else "Nenhuma tarefa encontrada",
                        color = Ink, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(5.dp))
                    Text(if (tasks.isEmpty()) "Toque no botão + para adicionar sua primeira atividade."
                        else "Tente alterar a busca ou os filtros.", color = Muted, fontSize = 12.sp)
                }
            }
        } else {
            filteredTasks.forEach { task ->
                TaskItem(task, onToggle, onDelete, onEdit)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun TaskItem(task: PlannerTask, onToggle: (PlannerTask, Boolean) -> Unit, onDelete: (Long) -> Unit, onEdit: (PlannerTask) -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
        ) {
            Checkbox(checked = task.completed, onCheckedChange = { onToggle(task, it) })
            Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(
                    task.title,
                    color = if (task.completed) Muted else Ink,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "Prioridade: ${task.priority}" + if (task.recurrence != "Não se repete") " • ${task.recurrence}" else "",
                    color = if (task.priority == "Alta") Accent else Muted,
                    fontSize = 11.sp
                )
                if (task.dueDate.isNotBlank()) {
                    val dueLabel = runCatching { LocalDate.parse(task.dueDate).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(task.dueDate)
                    Text("Prazo: $dueLabel", color = if (!task.completed && task.dueDate < LocalDate.now().toString()) Color(0xFFB3261E) else Muted, fontSize = 10.sp)
                }
                if (task.reminderAt != null && !task.completed) {
                    val reminderLabel = java.time.Instant.ofEpochMilli(task.reminderAt)
                        .atZone(java.time.ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm"))
                    Text("Lembrete: $reminderLabel", color = Accent, fontSize = 10.sp)
                }
            }
            IconButton(onClick = { onEdit(task) }) {
                Icon(Icons.Rounded.Edit, contentDescription = "Editar tarefa", tint = Accent)
            }
            IconButton(onClick = { onDelete(task.id) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Excluir tarefa", tint = Muted)
            }
        }
    }
}

@Composable
private fun AddTaskDialog(initialTask: PlannerTask? = null, onDismiss: () -> Unit, onSave: (String, String, String, Long?, String) -> Unit) {
    val context = LocalContext.current
    var title by remember(initialTask?.id) { mutableStateOf(initialTask?.title ?: "") }
    var priority by remember(initialTask?.id) { mutableStateOf(initialTask?.priority ?: "Média") }
    var recurrence by remember(initialTask?.id) { mutableStateOf(initialTask?.recurrence ?: "Não se repete") }
    var dueDate by remember(initialTask?.id) { mutableStateOf(initialTask?.dueDate ?: "") }
    var dueDateError by remember { mutableStateOf(false) }
    var reminderDateTime by remember(initialTask?.id) {
        mutableStateOf(initialTask?.reminderAt?.let {
            java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        } ?: "")
    }
    var reminderError by remember { mutableStateOf(false) }
    fun showDatePicker(current: String, withTime: Boolean) {
        val initial = runCatching { LocalDate.parse(current.take(10)) }.getOrDefault(LocalDate.now())
        android.app.DatePickerDialog(context, { _, year, month, day ->
            val chosen = LocalDate.of(year, month + 1, day)
            if (withTime) {
                val time = reminderDateTime.takeIf { it.length >= 16 }?.takeLast(5) ?: "09:00"
                reminderDateTime = chosen.toString() + " " + time
                val parts = time.split(":")
                android.app.TimePickerDialog(context, { _, hour, minute ->
                    reminderDateTime = chosen.toString() + " " + String.format(java.util.Locale.US, "%02d:%02d", hour, minute)
                    reminderError = false
                }, parts[0].toIntOrNull() ?: 9, parts[1].toIntOrNull() ?: 0, true).show()
            } else { dueDate = chosen.toString(); dueDateError = false }
        }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialTask == null) "Nova tarefa" else "Editar tarefa", color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("O que você precisa fazer?") },
                    singleLine = true
                )
                Spacer(Modifier.height(14.dp))
                Text("Prioridade", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Baixa", "Média", "Alta").forEach { option ->
                        Button(
                            onClick = { priority = option },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (priority == option) Accent else SoftAccent,
                                contentColor = if (priority == option) Color.White else Accent
                            ),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(option, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = dueDate.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(it) } ?: "",
                    onValueChange = {}, readOnly = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { TextButton(onClick = { showDatePicker(dueDate, false) }) { Text("Calendário", fontSize = 10.sp) } },
                    label = { Text("Prazo") }, singleLine = true,
                    placeholder = { Text("Escolher data") }
                )
                if (dueDateError) Text("Escolha uma data válida.", color = Color.Red, fontSize = 11.sp)
                OutlinedTextField(
                    value = reminderDateTime.takeIf { it.isNotBlank() }?.let { runCatching { LocalDateTime.parse(it, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")) }.getOrDefault(it) } ?: "",
                    onValueChange = {}, readOnly = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { TextButton(onClick = { showDatePicker(reminderDateTime, true) }) { Text("Data e hora", fontSize = 10.sp) } },
                    label = { Text("Lembrete") }, singleLine = true,
                    placeholder = { Text("Escolher data e horário") }
                )
                if (reminderError) Text("Informe uma data e horário futuros no formato indicado.", color = Color.Red, fontSize = 11.sp)
                Text("Repetição", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                listOf("Não se repete", "Diariamente", "Dias úteis", "Semanalmente", "Mensalmente").forEach { option ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = recurrence == option, onClick = { recurrence = option })
                        Text(option, color = Ink, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val reminder = if (reminderDateTime.isBlank()) null else runCatching { LocalDateTime.parse(reminderDateTime.trim(), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
                val valid = reminderDateTime.isBlank() || (reminder != null && reminder > System.currentTimeMillis())
                val validDueDate = dueDate.isBlank() || runCatching { LocalDate.parse(dueDate.trim()) }.isSuccess
                reminderError = !valid
                dueDateError = !validDueDate
                if (title.isNotBlank() && valid && validDueDate) onSave(title.trim(), priority, recurrence, reminder, dueDate.trim())
            }, enabled = title.isNotBlank()) {
                Text(if (initialTask == null) "Adicionar" else "Salvar alterações")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = Color.White
    )
}

@Composable
private fun SummaryCard(title: String, value: String, detail: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(title, color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            Text(value, color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun InfoCard(title: String, description: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(Modifier.height(5.dp))
                Text(description, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun WellbeingScreen() {
    val context = LocalContext.current
    val database = remember {
        Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
            .addMigrations(PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3, PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5, PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7, PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9, PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11, PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15)
            .enableMultiInstanceInvalidation().build()
    }
    val today = LocalDate.now().toString()
    val entries by database.wellbeingDao().observeAll().collectAsState(initial = emptyList())
    var selectedWellbeingMonth by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    val monthKey = selectedWellbeingMonth.toString().take(7)
    val monthEntries = entries.filter { it.date.startsWith(monthKey) }
    val averageEnergy = monthEntries.map { it.energy }.average().takeIf { !it.isNaN() } ?: 0.0
    val averageSleep = monthEntries.map { it.sleepQuality }.average().takeIf { !it.isNaN() } ?: 0.0
    val frequentMood = monthEntries.groupingBy { it.mood }.eachCount().maxByOrNull { it.value }?.key ?: "—"
    val todayEntry = entries.firstOrNull { it.date == today }
    val scope = rememberCoroutineScope()
    var mood by remember { mutableStateOf("Bem") }
    var energy by remember { mutableIntStateOf(3) }
    var sleep by remember { mutableIntStateOf(3) }
    var note by remember { mutableStateOf("") }
    var entryToDelete by remember { mutableStateOf<PlannerWellbeingEntry?>(null) }
    LaunchedEffect(todayEntry?.date) {
        mood = todayEntry?.mood ?: "Bem"
        energy = todayEntry?.energy ?: 3
        sleep = todayEntry?.sleepQuality ?: 3
        note = todayEntry?.note ?: ""
    }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Como você está hoje?", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, dd 'de' MMMM", java.util.Locale("pt", "BR"))), color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Seu humor", color = Ink, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                listOf("Ótimo", "Bem", "Neutro", "Cansado", "Difícil").forEach { option ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = mood == option, onClick = { mood = option })
                        Text(option, color = Ink, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Nível de energia: $energy/5", color = Ink, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { value ->
                        TextButton(onClick = { energy = value }) {
                            Text(value.toString(), color = if (energy == value) Accent else Muted, fontWeight = if (energy == value) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                Text("Qualidade do sono: $sleep/5", color = Ink, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { value ->
                        TextButton(onClick = { sleep = value }) {
                            Text(value.toString(), color = if (sleep == value) Accent else Muted, fontWeight = if (sleep == value) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Observações (opcional)") }, minLines = 2)
                Spacer(Modifier.height(10.dp))
                Button(onClick = {
                    scope.launch {
                        database.wellbeingDao().save(PlannerWellbeingEntry(today, mood, energy, sleep, note.trim()))
                        Toast.makeText(context, "Registro de bem-estar salvo", Toast.LENGTH_SHORT).show()
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (todayEntry == null) "Salvar registro de hoje" else "Atualizar registro de hoje")
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("RESUMO DO MÊS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { selectedWellbeingMonth = selectedWellbeingMonth.minusMonths(1) }) { Text("‹ Anterior", color = Accent) }
            Text(selectedWellbeingMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale("pt", "BR"))), color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            TextButton(onClick = { if (selectedWellbeingMonth.isBefore(LocalDate.now().withDayOfMonth(1))) selectedWellbeingMonth = selectedWellbeingMonth.plusMonths(1) }, enabled = selectedWellbeingMonth.isBefore(LocalDate.now().withDayOfMonth(1))) { Text("Próximo ›", color = Accent) }
        }
        if (monthEntries.isEmpty()) {
            InfoCard("Sem registros neste mês", "Quando você registrar seu humor, energia e sono, as médias aparecerão aqui.")
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SummaryCard("Registros", monthEntries.size.toString(), "dias acompanhados", Modifier.weight(1f))
                SummaryCard("Energia média", String.format(java.util.Locale("pt", "BR"), "%.1f/5", averageEnergy), "no mês", Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SummaryCard("Sono médio", String.format(java.util.Locale("pt", "BR"), "%.1f/5", averageSleep), "no mês", Modifier.weight(1f))
                SummaryCard("Humor frequente", frequentMood, "mais registrado", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("HISTÓRICO", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(8.dp))
        if (entries.isEmpty()) InfoCard("Seu histórico começa aqui", "Registre seu humor, energia e sono para acompanhar seu bem-estar ao longo do tempo.")
        entries.forEach { item ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(13.dp)) {
                    Text(runCatching { LocalDate.parse(item.date).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(item.date), color = Accent, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Text("Humor: ${item.mood} • Energia: ${item.energy}/5 • Sono: ${item.sleepQuality}/5", color = Ink, fontSize = 12.sp)
                    if (item.note.isNotBlank()) Text(item.note, color = Muted, fontSize = 11.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { entryToDelete = item }) {
                            Text("Excluir registro", color = Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
        }
    }
    entryToDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { entryToDelete = null },
            title = { Text("Excluir registro?", color = Ink, fontWeight = FontWeight.Bold) },
            text = { Text("O registro de ${item.date} será removido do histórico de bem-estar.", color = Muted) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        database.wellbeingDao().delete(item.date)
                        if (item.date == today) {
                            mood = "Bem"
                            energy = 3
                            sleep = 3
                            note = ""
                        }
                        entryToDelete = null
                    }
                }) { Text("Excluir", color = Color(0xFFC14B62)) }
            },
            dismissButton = {
                TextButton(onClick = { entryToDelete = null }) { Text("Cancelar") }
            },
            containerColor = Color.White
        )
    }
}

