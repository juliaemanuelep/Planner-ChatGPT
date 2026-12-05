package com.juliaemanuelep.plannerchatgpt

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.LocalContext
import androidx.room.Room
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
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

private val Ink = Color(0xFF26163D)
private val Muted = Color(0xFF81758F)
private val Canvas = Color(0xFFFBF8FF)
private val Accent = Color(0xFF7138C8)
private val SoftAccent = Color(0xFFF0E8FB)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        PlannerTab("Hábitos", Icons.Rounded.Repeat)
    )
    var selectedTab by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val dao = remember {
        Room.databaseBuilder(
            context.applicationContext,
            PlannerDatabase::class.java,
            "meu-planner.db"
        ).build().taskDao()
    }
    val tasks by dao.observeAll().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showAddTask by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = Canvas) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 22.dp, vertical = 24.dp)
            ) {
                Text(
                    text = "MEU PLANNER",
                    color = Accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (selectedTab == 0) "Seu dia,\\nmais organizado." else tabs[selectedTab].label,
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

                when (selectedTab) {
                    0 -> HomeScreen(tasks)
                    1 -> TasksScreen(
                        tasks = tasks,
                        onAddClick = { showAddTask = true },
                        onToggle = { task, checked ->
                            scope.launch { dao.update(task.copy(completed = checked)) }
                        },
                        onDelete = { id ->
                            scope.launch { dao.delete(id) }
                        }
                    )
                    else -> {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            InfoCard(
                                "Área de ${tabs[selectedTab].label}",
                                "Esta seção será desenvolvida nas próximas etapas do Meu Planner 3.0."
                            )
                        }
                    }
                }
            }

            NavigationBar(containerColor = Color.White) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 10.sp) }
                    )
                }
            }
        }
    }

    if (showAddTask) {
        AddTaskDialog(
            onDismiss = { showAddTask = false },
            onSave = { title, priority ->
                scope.launch { dao.insert(PlannerTask(title = title, priority = priority)) }
                showAddTask = false
            }
        )
    }
}

@Composable
private fun HomeScreen(tasks: List<PlannerTask>) {
    val pending = tasks.count { !it.completed }
    val completed = tasks.count { it.completed }
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text(
            "VISÃO GERAL",
            color = Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            SummaryCard("Tarefas", pending.toString(), "pendentes", Modifier.weight(1f))
            SummaryCard("Concluídas", completed.toString(), "finalizadas", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        SummaryCard("Metas em andamento", "0", "Continue avançando um passo por vez.", Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
        Text(
            "PRÓXIMAS ETAPAS",
            color = Muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp
        )
        Spacer(Modifier.height(12.dp))
        InfoCard("Planeje sua semana", "Use a agenda para visualizar seus compromissos.")
        Spacer(Modifier.height(10.dp))
        InfoCard("Acompanhe suas metas", "Divida objetivos maiores em etapas menores.")
        Spacer(Modifier.height(10.dp))
        InfoCard("Crie bons hábitos", "Registre sua constância e acompanhe sua evolução.")
        Spacer(Modifier.height(18.dp))
        Text("MEU PLANNER 3.0 • EM DESENVOLVIMENTO", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
    }
}

@Composable
private fun TasksScreen(
    tasks: List<PlannerTask>,
    onAddClick: () -> Unit,
    onToggle: (PlannerTask, Boolean) -> Unit,
    onDelete: (Long) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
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
        Spacer(Modifier.height(18.dp))
        if (tasks.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().padding(28.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Accent)
                    Spacer(Modifier.height(10.dp))
                    Text("Tudo começa com uma tarefa", color = Ink, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(5.dp))
                    Text("Toque no botão + para adicionar sua primeira atividade.", color = Muted, fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(tasks, key = { it.id }) { task ->
                    TaskItem(task, onToggle, onDelete)
                }
            }
        }
    }
}

@Composable
private fun TaskItem(task: PlannerTask, onToggle: (PlannerTask, Boolean) -> Unit, onDelete: (Long) -> Unit) {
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
                    "Prioridade: ${task.priority}",
                    color = if (task.priority == "Alta") Accent else Muted,
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = { onDelete(task.id) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Excluir tarefa", tint = Muted)
            }
        }
    }
}

@Composable
private fun AddTaskDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("Média") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nova tarefa", color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column {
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
            }
        },
        confirmButton = {
            TextButton(onClick = { if (title.isNotBlank()) onSave(title.trim(), priority) }, enabled = title.isNotBlank()) {
                Text("Adicionar")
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
