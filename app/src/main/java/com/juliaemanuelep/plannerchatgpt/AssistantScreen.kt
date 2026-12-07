package com.juliaemanuelep.plannerchatgpt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.Room
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

@Composable
fun AssistantScreen(onBack: () -> Unit = {}) {
    val context = LocalContext.current
    val database = remember {
        Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
            .addMigrations(
                PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3,
                PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5,
                PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7,
                PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9,
                PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11,
                PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15
            )
            .enableMultiInstanceInvalidation()
            .build()
    }
    val tasks by database.taskDao().observeAll().collectAsState(initial = emptyList())
    val goals by database.goalDao().observeGoals().collectAsState(initial = emptyList())
    val steps by database.goalDao().observeAllSteps().collectAsState(initial = emptyList())
    val habits by database.habitDao().observeHabits().collectAsState(initial = emptyList())
    val entries by database.financeDao().observeEntries().collectAsState(initial = emptyList())
    val wellbeing by database.wellbeingDao().observeAll().collectAsState(initial = emptyList())

    val today = LocalDate.now()
    val todayKey = today.toString()
    val monthKey = YearMonth.now().toString()
    val overdue = tasks.filter { !it.completed && it.dueDate.isNotBlank() && it.dueDate < todayKey }
    val todayPending = tasks.filter { !it.completed && it.dueDate == todayKey }
    val completedTasks = tasks.count { it.completed }
    val urgent = tasks.count { !it.completed && (it.priority == "Alta" || it.priority == "Urgente") }
    val monthEntries = entries.filter { it.date.startsWith(monthKey) }
    val income = monthEntries.filter { it.type == "Receita" }.sumOf { it.amountCents }
    val expenses = monthEntries.filter { it.type == "Despesa" }.sumOf { it.amountCents }
    val money = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    val activeGoals = goals.filter { goal ->
        val goalSteps = steps.filter { it.goalId == goal.id }
        goalSteps.isEmpty() || goalSteps.any { !it.completed }
    }
    val goalProgress = goals.mapNotNull { goal ->
        val goalSteps = steps.filter { it.goalId == goal.id }
        if (goalSteps.isEmpty()) null else {
            val completed = goalSteps.count { it.completed }
            Triple(goal.title, completed, goalSteps.size)
        }
    }
    val nextGoal = activeGoals.firstOrNull { goal ->
        steps.any { it.goalId == goal.id && !it.completed }
    } ?: activeGoals.firstOrNull()
    val recentWellbeing = wellbeing.filter { entry ->
        val date = runCatching { LocalDate.parse(entry.date) }.getOrNull()
        date != null && !date.isBefore(today.minusDays(6)) && !date.isAfter(today)
    }
    val averageEnergy = recentWellbeing.map { it.energy }.average().takeIf { !it.isNaN() }
    val averageSleep = recentWellbeing.map { it.sleepQuality }.average().takeIf { !it.isNaN() }

    val suggestions = buildList {
        if (overdue.isNotEmpty()) {
            add("Reorganize tarefas atrasadas" to "Há ${overdue.size} tarefa(s) vencida(s). Reavalie os prazos e escolha a próxima ação possível.")
        }
        if (todayPending.isNotEmpty()) {
            add("Planeje o foco de hoje" to "Você tem ${todayPending.size} tarefa(s) pendente(s) para hoje. Comece pela mais importante.")
        }
        if (urgent > 0) {
            add("Proteja tempo para prioridades" to "Existem ${urgent} tarefa(s) de prioridade alta em aberto. Reserve um bloco de tempo para elas.")
        }
        if (nextGoal != null) {
            val pendingSteps = steps.count { it.goalId == nextGoal.id && !it.completed }
            add("Avance em uma meta" to "Dê um próximo passo em \"${nextGoal.title}\". " +
                if (pendingSteps > 0) "Ainda há ${pendingSteps} etapa(s) pendente(s)." else "Cadastre etapas para transformar essa meta em ações.")
        }
        if (income > 0L || expenses > 0L) {
            if (expenses > income) {
                add("Revise o orçamento" to "Neste mês, as despesas registradas superam as receitas. Confira os lançamentos e os limites por categoria.")
            } else {
                add("Acompanhe seu saldo" to "Receitas e despesas estão registradas neste mês. Revise os gastos por categoria para manter o planejamento atualizado.")
            }
        }
        if (habits.isNotEmpty()) {
            add("Mantenha a constância" to "Você acompanha ${habits.size} hábito(s). Registre as conclusões diariamente para manter o histórico confiável.")
        }
        if (recentWellbeing.isNotEmpty()) {
            val latest = recentWellbeing.maxByOrNull { it.date }
            if (latest?.mood == "Difícil" || latest?.mood == "Cansado" ||
                (averageEnergy != null && averageEnergy < 2.5) ||
                (averageSleep != null && averageSleep < 2.5)
            ) {
                add("Reserve um tempo para você" to "Seus registros recentes indicam dias mais difíceis, baixa energia ou sono abaixo da média. Considere reduzir a carga de hoje e priorizar uma pausa.")
            } else if (averageEnergy != null && averageSleep != null) {
                add("Acompanhe seu bem-estar" to "Nos últimos 7 dias registrados, sua energia média foi ${String.format(Locale("pt", "BR"), "%.1f", averageEnergy)}/5 e a qualidade do sono ${String.format(Locale("pt", "BR"), "%.1f", averageSleep)}/5.")
            }
        }
        if (tasks.isNotEmpty() && completedTasks == 0) {
            add("Comece com uma pequena entrega" to "Ainda não há tarefas concluídas no seu Planner. Escolha uma atividade curta e marque-a ao terminar.")
        }
        if (isEmpty()) {
            add("Comece pelo essencial" to "Cadastre uma tarefa, uma meta ou um hábito. As sugestões ficam mais úteis conforme seus registros crescem.")
        }
    }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) { Text("‹ Voltar", color = Accent) }
        Text("ANÁLISE DO SEU PLANNER", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Text("Sugestões para organizar melhor seu dia", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Análise local baseada nos dados registrados neste aparelho.", color = Muted, fontSize = 12.sp)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AssistantMetric("Atrasadas", overdue.size.toString(), Modifier.weight(1f))
            AssistantMetric("Hoje", todayPending.size.toString(), Modifier.weight(1f))
            AssistantMetric("Concluídas", completedTasks.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AssistantMetric("Metas ativas", activeGoals.size.toString(), Modifier.weight(1f))
            AssistantMetric("Receitas", money.format(income / 100.0), Modifier.weight(1f))
            AssistantMetric("Despesas", money.format(expenses / 100.0), Modifier.weight(1f))
        }

        Text("RECOMENDAÇÕES", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        suggestions.forEachIndexed { index, suggestion ->
            AssistantInsightCard("${index + 1}. ${suggestion.first}", suggestion.second)
        }

        if (goalProgress.isNotEmpty()) {
            Text("EVOLUÇÃO DAS METAS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            goalProgress.forEach { item ->
                val percent = item.second * 100 / item.third
                AssistantInsightCard(item.first, "${item.second} de ${item.third} etapas concluídas (${percent}%).")
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "As recomendações são geradas no próprio aplicativo com base nos seus registros. Elas não substituem orientação profissional. A conversa com um serviço externo de IA ainda não está conectada.",
            color = Muted, fontSize = 10.sp, lineHeight = 15.sp
        )
    }
}

@Composable
private fun AssistantMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, color = Muted, fontSize = 10.sp)
            Spacer(Modifier.height(5.dp))
            Text(value, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun AssistantInsightCard(title: String, description: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(15.dp)) {
            Text(title, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(5.dp))
            Text(description, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}
