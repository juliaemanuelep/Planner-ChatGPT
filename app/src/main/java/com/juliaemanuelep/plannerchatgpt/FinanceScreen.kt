package com.juliaemanuelep.plannerchatgpt

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.Room
import androidx.room.withTransaction
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun FinanceScreen() {
    val context = LocalContext.current
    val db = remember {
        Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
            .addMigrations(PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3, PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5, PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7, PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9, PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11, PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13, PlannerDatabase.MIGRATION_13_14, PlannerDatabase.MIGRATION_14_15)
            .enableMultiInstanceInvalidation().build()
    }
    val dao = db.financeDao()
    val budgetDao = db.financeBudgetDao()
    val recurringDao = db.recurringBillDao()
    val savingsDao = db.savingsGoalDao()
    val contributionDao = db.savingsContributionDao()
    val savingsGoals by savingsDao.observeGoals().collectAsState(initial = emptyList())
    val recurringBills by recurringDao.observeBills().collectAsState(initial = emptyList())
    val budgets by budgetDao.observeBudgets().collectAsState(initial = emptyList())
    val entries by dao.observeEntries().collectAsState(initial = emptyList())
    val currentDate = LocalDate.now()
    val currentMonthKey = YearMonth.now().toString()
    suspend fun launchRecurringBill(bill: PlannerRecurringBill, targetMonth: YearMonth) {
        db.withTransaction {
            val day = bill.dueDay.coerceIn(1, targetMonth.lengthOfMonth())
            val dueDate = targetMonth.atDay(day).toString()
            val alreadyCreated = dao.allEntries().any { entry ->
                entry.title == bill.title && entry.type == "Despesa" &&
                    entry.category == bill.category && entry.date == dueDate &&
                    entry.note.contains("Conta recorrente")
            }
            if (!alreadyCreated) {
                dao.insert(PlannerFinanceEntry(
                    title = bill.title,
                    amountCents = bill.amountCents,
                    type = "Despesa",
                    category = bill.category,
                    date = dueDate,
                    note = "Conta recorrente"
                ))
            }
            recurringDao.update(bill.copy(lastLaunchedMonth = targetMonth.toString()))
        }
    }
    LaunchedEffect(currentDate.toString(), recurringBills) {
        recurringBills.filter { bill ->
            bill.active && bill.lastLaunchedMonth != currentMonthKey &&
                currentDate.dayOfMonth >= bill.dueDay.coerceIn(1, YearMonth.now().lengthOfMonth())
        }.forEach { bill ->
            launchRecurringBill(bill, YearMonth.now())
        }
    }
    val scope = rememberCoroutineScope()
    var showDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<PlannerFinanceEntry?>(null) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showRecurringDialog by remember { mutableStateOf(false) }
    var editingBill by remember { mutableStateOf<PlannerRecurringBill?>(null) }
    var showSavingsDialog by remember { mutableStateOf(false) }
    var editingSavingsGoal by remember { mutableStateOf<PlannerSavingsGoal?>(null) }
    var contributionGoal by remember { mutableStateOf<PlannerSavingsGoal?>(null) }
    var editingContribution by remember { mutableStateOf<Pair<PlannerSavingsGoal, PlannerSavingsContribution>?>(null) }
    var selectedMonth by remember { mutableStateOf(YearMonth.now()) }
    var searchText by remember { mutableStateOf("") }
    var entryFilter by remember { mutableStateOf("Todos") }
    val month = selectedMonth
    val monthEntries = entries.filter { it.date.startsWith(month.toString()) }
    val visibleEntries = monthEntries.filter { entry ->
        (entryFilter == "Todos" || entry.type == entryFilter) &&
            (searchText.isBlank() || entry.title.contains(searchText, true) || entry.category.contains(searchText, true) || entry.note.contains(searchText, true))
    }
    val income = monthEntries.filter { it.type == "Receita" }.sumOf { it.amountCents }
    val expenses = monthEntries.filter { it.type == "Despesa" }.sumOf { it.amountCents }
    val money = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    val dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                    writer.write("Data;Tipo;Descrição;Categoria;Valor;Observação\n")
                    monthEntries.sortedBy { it.date }.forEach { entry ->
                        val safe = listOf(entry.date, entry.type, entry.title, entry.category, "%.2f".format(Locale.US, entry.amountCents / 100.0), entry.note)
                            .map { it.replace("\r", " ").replace("\n", " ").replace(";", ",") }
                        writer.write(safe.joinToString(";") + "\n")
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("RESUMO DO MÊS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(8.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("Saldo do mês", color = Muted, fontSize = 12.sp)
                Text(money.format((income - expenses) / 100.0), color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Receitas", color = Muted, fontSize = 11.sp)
                        Text(money.format(income / 100.0), color = Color(0xFF23845A), fontWeight = FontWeight.SemiBold)
                    }
                    Column {
                        Text("Despesas", color = Muted, fontSize = 11.sp)
                        Text(money.format(expenses / 100.0), color = Color(0xFFC14B62), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { selectedMonth = selectedMonth.minusMonths(1) }) { Text("‹", color = Accent, fontSize = 23.sp) }
                Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale("pt", "BR"))).replaceFirstChar { it.uppercase() }, color = Ink, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { if (selectedMonth.isBefore(YearMonth.now())) selectedMonth = selectedMonth.plusMonths(1) }, enabled = selectedMonth.isBefore(YearMonth.now())) { Text("›", color = Accent, fontSize = 23.sp) }
            }
        }
        val categoryTotals = monthEntries.filter { it.type == "Despesa" }.groupBy { it.category }.mapValues { entry -> entry.value.sumOf { it.amountCents } }.toList().sortedByDescending { it.second }
        if (categoryTotals.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("Despesas por categoria", color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.height(7.dp))
            categoryTotals.forEach { (category, total) ->
                val ratio = if (expenses > 0) total.toFloat() / expenses.toFloat() else 0f
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(category, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text(money.format(total / 100.0), color = Muted, fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = SoftAccent)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Contas fixas", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { editingBill = null; showRecurringDialog = true }) { Text("Adicionar", color = Accent) }
        }
        if (recurringBills.isEmpty()) {
            FinanceInfoCard("Nenhuma conta cadastrada", "Cadastre aluguel, internet, água, energia e outras despesas que se repetem.")
        } else {
            recurringBills.forEach { bill ->
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(bill.title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("${bill.category} • vence dia ${bill.dueDay}", color = Muted, fontSize = 10.sp)
                            }
                            Text(money.format(bill.amountCents / 100.0), color = Ink, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { editingBill = bill; showRecurringDialog = true }) { Text("Editar", color = Accent, fontSize = 11.sp) }
                            TextButton(onClick = {
                                scope.launch {
                                    launchRecurringBill(bill, month)
                                }
                            }, enabled = bill.lastLaunchedMonth != month.toString()) {
                                Text(if (bill.lastLaunchedMonth == month.toString()) "Lançada neste mês" else "Lançar despesa", color = Accent, fontSize = 11.sp)
                            }
                            TextButton(onClick = { scope.launch { recurringDao.delete(bill.id) } }) { Text("Excluir", color = Muted, fontSize = 11.sp) }
                        }
                    }
                }
                Spacer(Modifier.height(7.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Metas de economia", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { editingSavingsGoal = null; showSavingsDialog = true }) { Text("Nova meta", color = Accent) }
        }
        if (savingsGoals.isEmpty()) {
            FinanceInfoCard("Planeje uma conquista", "Crie uma meta, defina quanto deseja guardar e acompanhe seu progresso.")
        } else {
            savingsGoals.forEach { goal ->
                val progress = (goal.savedCents.toFloat() / goal.targetCents.toFloat()).coerceIn(0f, 1f)
                val contributions by contributionDao.observeForGoal(goal.id).collectAsState(initial = emptyList())
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(goal.title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("Guardado: ${money.format(goal.savedCents / 100.0)} de ${money.format(goal.targetCents / 100.0)}", color = Muted, fontSize = 10.sp)
                                if (goal.targetDate.isNotBlank()) Text("Prazo: ${goal.targetDate}", color = Muted, fontSize = 10.sp)
                            }
                            Text("${(progress * 100).toInt()}%", color = Accent, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = SoftAccent)
                        if (contributions.isNotEmpty()) {
                            Spacer(Modifier.height(7.dp))
                            Text("Histórico de depósitos", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                            contributions.forEach { item ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(item.date, color = Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                                    Text("+ ${money.format(item.amountCents / 100.0)}", color = Color(0xFF23845A), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    TextButton(onClick = { editingContribution = goal to item }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) { Text("Editar", color = Accent, fontSize = 9.sp) }
                                    TextButton(onClick = {
                                        scope.launch {
                                            db.withTransaction {
                                                contributionDao.delete(item.id)
                                                savingsDao.update(goal.copy(savedCents = (goal.savedCents - item.amountCents).coerceAtLeast(0L)))
                                            }
                                        }
                                    }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) { Text("Excluir", color = Muted, fontSize = 9.sp) }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { contributionGoal = goal }) { Text("Adicionar valor", color = Accent, fontSize = 11.sp) }
                            TextButton(onClick = { editingSavingsGoal = goal; showSavingsDialog = true }) { Text("Editar", color = Accent, fontSize = 11.sp) }
                            TextButton(onClick = {
                                scope.launch {
                                    db.withTransaction {
                                        contributionDao.deleteForGoal(goal.id)
                                        savingsDao.delete(goal.id)
                                    }
                                }
                            }) { Text("Excluir", color = Muted, fontSize = 11.sp) }
                        }
                    }
                }
                Spacer(Modifier.height(7.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        InvestmentSimulatorCard()
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Orçamento por categoria", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { showBudgetDialog = true }) { Text("Definir limite", color = Accent) }
        }
        val monthBudgets = budgets.filter { it.month == month.toString() }
        if (monthBudgets.isEmpty()) {
            FinanceInfoCard("Planeje seus gastos", "Defina um limite mensal para cada categoria e acompanhe quanto já utilizou.")
        } else {
            monthBudgets.forEach { budget ->
                val spent = monthEntries.filter { it.type == "Despesa" && it.category == budget.category }.sumOf { it.amountCents }
                val fraction = (spent.toFloat() / budget.amountCents.toFloat()).coerceIn(0f, 1f)
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(13.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(budget.category, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text(money.format(spent / 100.0) + " / " + money.format(budget.amountCents / 100.0), color = if (spent > budget.amountCents) Color(0xFFC14B62) else Muted, fontSize = 10.sp)
                        }
                        Spacer(Modifier.height(7.dp))
                        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = if (spent > budget.amountCents) Color(0xFFC14B62) else Accent, trackColor = SoftAccent)
                    }
                }
                Spacer(Modifier.height(7.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { exportCsv.launch("meu-planner-${month}.csv") }, modifier = Modifier.fillMaxWidth()) {
            Text("Exportar lançamentos do mês (CSV)", color = Accent)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Lançamentos", color = Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Movimentações de " + month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale("pt", "BR"))), color = Muted, fontSize = 11.sp)
            }
            FloatingActionButton(onClick = { showDialog = true }, containerColor = Accent, contentColor = Color.White, shape = RoundedCornerShape(15.dp)) { Text("+", fontSize = 24.sp) }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = searchText,
            onValueChange = { searchText = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Buscar lançamentos") },
            placeholder = { Text("Descrição, categoria ou observação") },
            leadingIcon = { Text("⌕", color = Muted, fontSize = 20.sp) }
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("Todos", "Receita", "Despesa").forEach { option ->
                FilterChip(selected = entryFilter == option, onClick = { entryFilter = option }, label = { Text(option) })
            }
        }
        Spacer(Modifier.height(8.dp))
        if (monthEntries.isEmpty()) {
            FinanceInfoCard("Nenhum lançamento neste mês", "Adicione uma receita ou despesa para começar a acompanhar seu dinheiro.")
        } else if (visibleEntries.isEmpty()) {
            FinanceInfoCard("Nenhum resultado", "Tente alterar a busca ou o filtro selecionado.")
        } else {
            visibleEntries.forEach { entry ->
                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(15.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(entry.category + " • " + runCatching { LocalDate.parse(entry.date).format(dateFormat) }.getOrDefault(entry.date), color = Muted, fontSize = 10.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text((if (entry.type == "Receita") "+ " else "− ") + money.format(entry.amountCents / 100.0), color = if (entry.type == "Receita") Color(0xFF23845A) else Color(0xFFC14B62), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Row {
                                TextButton(onClick = { editingEntry = entry }) { Text("Editar", color = Accent, fontSize = 10.sp) }
                                TextButton(onClick = {
                                    scope.launch {
                                        db.withTransaction {
                                            dao.delete(entry.id)
                                            if (entry.note.contains("Conta recorrente")) {
                                                val entryMonth = runCatching { YearMonth.from(LocalDate.parse(entry.date)).toString() }.getOrDefault("")
                                                recurringDao.allBills()
                                                    .filter { bill ->
                                                        bill.title == entry.title &&
                                                            bill.category == entry.category &&
                                                            bill.dueDay.coerceIn(1, runCatching { YearMonth.parse(entryMonth).lengthOfMonth() }.getOrDefault(31)) ==
                                                                runCatching { LocalDate.parse(entry.date).dayOfMonth }.getOrDefault(-1) &&
                                                            bill.lastLaunchedMonth == entryMonth
                                                    }
                                                    .forEach { bill -> recurringDao.update(bill.copy(lastLaunchedMonth = "")) }
                                            }
                                        }
                                    }
                                }) { Text("Excluir", color = Muted, fontSize = 10.sp) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
    editingContribution?.let { (goal, item) ->
        FinanceSavingsContributionEditDialog(
            goal = goal,
            contribution = item,
            onDismiss = { editingContribution = null },
            onSave = { amount, date ->
                scope.launch {
                    val newTotal = (goal.savedCents - item.amountCents + amount).coerceAtLeast(0L)
                    if (newTotal <= goal.targetCents) {
                        db.withTransaction {
                            contributionDao.update(item.copy(amountCents = amount, date = date))
                            savingsDao.update(goal.copy(savedCents = newTotal))
                        }
                    }
                }
                editingContribution = null
            }
        )
    }
    if (showSavingsDialog) FinanceSavingsGoalDialog(
        initialGoal = editingSavingsGoal,
        onDismiss = { showSavingsDialog = false; editingSavingsGoal = null },
        onSave = { goal ->
            scope.launch { if (goal.id == 0L) savingsDao.insert(goal) else savingsDao.update(goal) }
            showSavingsDialog = false
            editingSavingsGoal = null
        }
    )
    contributionGoal?.let { goal ->
        FinanceSavingsContributionDialog(
            goal = goal,
            onDismiss = { contributionGoal = null },
            onSave = { amount ->
                scope.launch {
                    val accepted = amount.coerceAtMost((goal.targetCents - goal.savedCents).coerceAtLeast(0))
                    if (accepted > 0) {
                        db.withTransaction {
                            contributionDao.insert(PlannerSavingsContribution(goalId = goal.id, amountCents = accepted))
                            savingsDao.update(goal.copy(savedCents = goal.savedCents + accepted))
                        }
                    }
                }
                contributionGoal = null
            }
        )
    }
    if (showRecurringDialog) FinanceRecurringDialog(
        initialBill = editingBill,
        onDismiss = { showRecurringDialog = false; editingBill = null },
        onSave = { bill ->
            scope.launch { if (bill.id == 0L) recurringDao.insert(bill) else recurringDao.update(bill) }
            showRecurringDialog = false
            editingBill = null
        }
    )
    if (showBudgetDialog) FinanceBudgetDialog(
        onDismiss = { showBudgetDialog = false },
        onSave = { category, amount ->
            scope.launch { budgetDao.save(PlannerFinanceBudget(month.toString(), category, amount)) }
            showBudgetDialog = false
        }
    )
    if (showDialog || editingEntry != null) FinanceEntryDialog(
        initialEntry = editingEntry,
        onDismiss = { showDialog = false; editingEntry = null },
        onSave = { entry ->
            scope.launch { if (entry.id == 0L) dao.insert(entry) else dao.update(entry) }
            showDialog = false
            editingEntry = null
        }
    )
}

@Composable
private fun FinanceEntryDialog(initialEntry: PlannerFinanceEntry? = null, onDismiss: () -> Unit, onSave: (PlannerFinanceEntry) -> Unit) {
    var title by remember { mutableStateOf(initialEntry?.title ?: "") }
    var amount by remember { mutableStateOf(initialEntry?.let { "%.2f".format(Locale.US, it.amountCents / 100.0) } ?: "") }
    var type by remember { mutableStateOf(initialEntry?.type ?: "Despesa") }
    var category by remember { mutableStateOf(initialEntry?.category ?: "Alimentação") }
    var date by remember { mutableStateOf(initialEntry?.date ?: LocalDate.now().toString()) }
    var note by remember { mutableStateOf(initialEntry?.note ?: "") }
    val categories = if (type == "Receita") listOf("Salário", "Renda extra", "Investimentos", "Outros") else listOf("Alimentação", "Moradia", "Transporte", "Saúde", "Lazer", "Compras", "Contas", "Educação", "Outros")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialEntry == null) "Novo lançamento" else "Editar lançamento", color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Receita", "Despesa").forEach { option ->
                        Button(onClick = { type = option; category = if (option == "Receita") "Salário" else "Alimentação" }, colors = ButtonDefaults.buttonColors(containerColor = if (type == option) Accent else SoftAccent, contentColor = if (type == option) Color.White else Accent), modifier = Modifier.weight(1f)) { Text(option) }
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Descrição") }, singleLine = true)
                OutlinedTextField(value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Valor (R$)") }, singleLine = true)
                Text("Categoria", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    categories.take(3).forEach { option -> TextButton(onClick = { category = option }) { Text(if (category == option) "✓ " + option else option, color = if (category == option) Accent else Muted, fontSize = 9.sp) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    categories.drop(3).forEach { option -> TextButton(onClick = { category = option }) { Text(if (category == option) "✓ " + option else option, color = if (category == option) Accent else Muted, fontSize = 9.sp) } }
                }
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Data (AAAA-MM-DD)") }, singleLine = true)
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Observação (opcional)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = amount.replace(",", ".").toBigDecimalOrNull()?.movePointRight(2)?.toLong()
                val validDate = runCatching { LocalDate.parse(date) }.isSuccess
                if (title.isNotBlank() && cents != null && cents > 0 && validDate) onSave(PlannerFinanceEntry(id = initialEntry?.id ?: 0L, title = title.trim(), amountCents = cents, type = type, category = category, date = date, note = note.trim()))
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = Color.White
    )
}

@Composable
private fun FinanceInfoCard(title: String, description: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text(title, color = Ink, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(5.dp))
            Text(description, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun FinanceBudgetDialog(onDismiss: () -> Unit, onSave: (String, Long) -> Unit) {
    val categories = listOf("Alimentação", "Moradia", "Transporte", "Saúde", "Lazer", "Compras", "Contas", "Educação", "Outros")
    var category by remember { mutableStateOf(categories.first()) }
    var amount by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Limite mensal", color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("Escolha a categoria", color = Muted, fontSize = 12.sp)
                categories.chunked(3).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        group.forEach { item ->
                            TextButton(onClick = { category = item }) {
                                Text(if (category == item) "✓ " + item else item, color = if (category == item) Accent else Muted, fontSize = 9.sp)
                            }
                        }
                    }
                }
                OutlinedTextField(value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Limite em R$") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = amount.replace(",", ".").toBigDecimalOrNull()?.movePointRight(2)?.toLong()
                if (cents != null && cents > 0) onSave(category, cents)
            }) { Text("Salvar limite") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = Color.White
    )
}

@Composable
private fun FinanceRecurringDialog(initialBill: PlannerRecurringBill? = null, onDismiss: () -> Unit, onSave: (PlannerRecurringBill) -> Unit) {
    val categories = listOf("Moradia", "Contas", "Transporte", "Saúde", "Educação", "Outros")
    var title by remember { mutableStateOf(initialBill?.title ?: "") }
    var amount by remember { mutableStateOf(initialBill?.let { "%.2f".format(Locale.US, it.amountCents / 100.0) } ?: "") }
    var category by remember { mutableStateOf(initialBill?.category ?: "Contas") }
    var dueDay by remember { mutableStateOf((initialBill?.dueDay ?: 10).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialBill == null) "Nova conta fixa" else "Editar conta fixa", color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nome da conta") }, singleLine = true)
                OutlinedTextField(value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Valor (R$)") }, singleLine = true)
                Text("Categoria", color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                categories.chunked(3).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        group.forEach { option ->
                            TextButton(onClick = { category = option }) {
                                Text(if (category == option) "✓ " + option else option, color = if (category == option) Accent else Muted, fontSize = 9.sp)
                            }
                        }
                    }
                }
                OutlinedTextField(value = dueDay, onValueChange = { dueDay = it.filter(Char::isDigit).take(2) }, label = { Text("Dia do vencimento (1 a 31)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = amount.replace(",", ".").toBigDecimalOrNull()?.movePointRight(2)?.toLong()
                val day = dueDay.toIntOrNull()
                if (title.isNotBlank() && cents != null && cents > 0 && day != null && day in 1..31) onSave(PlannerRecurringBill(id = initialBill?.id ?: 0L, title = title.trim(), amountCents = cents, category = category, dueDay = day, active = initialBill?.active ?: true, lastLaunchedMonth = initialBill?.lastLaunchedMonth ?: ""))
            }) { Text("Salvar conta") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = Color.White
    )
}

@Composable
private fun FinanceSavingsGoalDialog(initialGoal: PlannerSavingsGoal?, onDismiss: () -> Unit, onSave: (PlannerSavingsGoal) -> Unit) {
    val context = LocalContext.current
    var title by remember(initialGoal?.id) { mutableStateOf(initialGoal?.title ?: "") }
    var target by remember(initialGoal?.id) { mutableStateOf(if (initialGoal == null) "" else (initialGoal.targetCents / 100.0).toString()) }
    var date by remember(initialGoal?.id) { mutableStateOf(initialGoal?.targetDate ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialGoal == null) "Nova meta de economia" else "Editar meta de economia", color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("O que deseja conquistar?") }, singleLine = true)
                OutlinedTextField(value = target, onValueChange = { target = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Valor desejado (R$)") }, singleLine = true)
                OutlinedTextField(
                    value = date.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrDefault(it) } ?: "",
                    onValueChange = {}, readOnly = true,
                    label = { Text("Prazo (opcional)") }, placeholder = { Text("Escolher data") },
                    trailingIcon = { TextButton(onClick = {
                        val initial = runCatching { LocalDate.parse(date) }.getOrDefault(LocalDate.now())
                        android.app.DatePickerDialog(context, { _, year, month, day -> date = LocalDate.of(year, month + 1, day).toString() }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
                    }) { Text("Calendário", fontSize = 10.sp) } },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = target.replace(",", ".").toBigDecimalOrNull()?.movePointRight(2)?.toLong()
                val validDate = date.isBlank() || runCatching { LocalDate.parse(date) }.isSuccess
                if (title.isNotBlank() && cents != null && cents > 0 && cents >= (initialGoal?.savedCents ?: 0L) && validDate) {
                    onSave(PlannerSavingsGoal(id = initialGoal?.id ?: 0L, title = title.trim(), targetCents = cents, savedCents = initialGoal?.savedCents ?: 0L, targetDate = date))
                }
            }) { Text(if (initialGoal == null) "Criar meta" else "Salvar alterações") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = Color.White
    )
}

@Composable
private fun FinanceSavingsContributionEditDialog(
    goal: PlannerSavingsGoal,
    contribution: PlannerSavingsContribution,
    onDismiss: () -> Unit,
    onSave: (Long, String) -> Unit
) {
    var amount by remember(contribution.id) { mutableStateOf("%.2f".format(Locale.US, contribution.amountCents / 100.0)) }
    var date by remember(contribution.id) { mutableStateOf(contribution.date) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar depósito", color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(goal.title, color = Muted, fontSize = 12.sp)
                OutlinedTextField(value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Valor (R$)") }, singleLine = true)
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Data (AAAA-MM-DD)") }, singleLine = true)
                Text("O total guardado será atualizado automaticamente.", color = Muted, fontSize = 10.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = amount.replace(",", ".").toBigDecimalOrNull()?.movePointRight(2)?.toLong()
                val validDate = runCatching { LocalDate.parse(date) }.isSuccess
                val totalWithoutThis = goal.savedCents - contribution.amountCents
                if (cents != null && cents > 0 && totalWithoutThis + cents <= goal.targetCents && validDate) onSave(cents, date)
            }) { Text("Salvar alterações") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = Color.White
    )
}

@Composable
private fun FinanceSavingsContributionDialog(goal: PlannerSavingsGoal, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var amount by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adicionar à meta", color = Ink, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(goal.title, color = Muted, fontSize = 12.sp)
                OutlinedTextField(value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Valor guardado (R$)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val cents = amount.replace(",", ".").toBigDecimalOrNull()?.movePointRight(2)?.toLong()
                if (cents != null && cents > 0) onSave(cents)
            }) { Text("Adicionar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        containerColor = Color.White
    )
}


@Composable
private fun InvestmentSimulatorCard() {
    var initialText by remember { mutableStateOf("1000") }
    var monthlyText by remember { mutableStateOf("500") }
    var rateText by remember { mutableStateOf("10,5") }
    var monthsText by remember { mutableStateOf("12") }
    val initial = initialText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val monthly = monthlyText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val annualRate = rateText.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 1000.0) ?: 0.0
    val months = monthsText.toIntOrNull()?.coerceIn(1, 600) ?: 1
    val monthlyRate = Math.pow(1.0 + annualRate / 100.0, 1.0 / 12.0) - 1.0
    var balance = initial
    repeat(months) { balance = balance * (1.0 + monthlyRate) + monthly }
    val invested = initial + monthly * months
    val earnings = (balance - invested).coerceAtLeast(0.0)
    val money = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }

    Card(colors = CardDefaults.cardColors(containerColor = SoftAccent), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) {
            Text("Simulador de investimentos", color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(4.dp))
            Text("Estime quanto seu dinheiro pode render com aportes mensais e juros compostos.", color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value = initialText, onValueChange = { initialText = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Valor inicial (R$)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(7.dp))
            OutlinedTextField(value = monthlyText, onValueChange = { monthlyText = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Aporte mensal (R$)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(7.dp))
            OutlinedTextField(value = rateText, onValueChange = { rateText = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Rentabilidade anual (%)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(7.dp))
            OutlinedTextField(value = monthsText, onValueChange = { monthsText = it.filter(Char::isDigit).take(3) }, label = { Text("Prazo em meses") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(13.dp)) {
                    Text("Saldo estimado ao final", color = Muted, fontSize = 11.sp)
                    Text(money.format(balance), color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total investido", color = Muted, fontSize = 10.sp)
                        Text(money.format(invested), color = Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Rendimento estimado", color = Muted, fontSize = 10.sp)
                        Text(money.format(earnings), color = Color(0xFF23845A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
            Text("Simulação aproximada, com taxa anual efetiva convertida em taxa mensal. Não considera impostos, taxas ou oscilações; o resultado real pode ser diferente.", color = Muted, fontSize = 9.sp, lineHeight = 13.sp)
        }
    }
}
