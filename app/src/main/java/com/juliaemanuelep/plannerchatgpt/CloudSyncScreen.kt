package com.juliaemanuelep.plannerchatgpt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.Room
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

@Composable
fun CloudSyncScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val database = remember {
        Room.databaseBuilder(context.applicationContext, PlannerDatabase::class.java, "meu-planner.db")
            .addMigrations(
                PlannerDatabase.MIGRATION_1_2, PlannerDatabase.MIGRATION_2_3,
                PlannerDatabase.MIGRATION_3_4, PlannerDatabase.MIGRATION_4_5,
                PlannerDatabase.MIGRATION_5_6, PlannerDatabase.MIGRATION_6_7,
                PlannerDatabase.MIGRATION_7_8, PlannerDatabase.MIGRATION_8_9,
                PlannerDatabase.MIGRATION_9_10, PlannerDatabase.MIGRATION_10_11,
                PlannerDatabase.MIGRATION_11_12, PlannerDatabase.MIGRATION_12_13
            ).enableMultiInstanceInvalidation().build()
    }
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf(PlannerCloud.session(context)) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var createAccount by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Os dados continuam salvos localmente. Entre para usar o backup na nuvem.") }
    var confirmRestore by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Sincronização em nuvem", color = Ink, fontWeight = FontWeight.Bold, fontSize = 19.sp)
        Text("Use sua conta para guardar uma cópia dos dados do Planner no Supabase.", color = Muted, fontSize = 13.sp)
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (session == null) {
                    Text(if (createAccount) "Criar conta" else "Entrar", color = Ink, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(email, { email = it }, label = { Text("E-mail") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(password, { password = it }, label = { Text("Senha (mínimo 6 caracteres)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !busy && email.contains("@") && password.length >= 6,
                            onClick = {
                                busy = true
                                scope.launch {
                                    runCatching {
                                        if (createAccount) {
                                            val result = PlannerCloud.signUp(context, email.trim(), password)
                                            session = PlannerCloud.session(context)
                                            result
                                        } else {
                                            session = PlannerCloud.signIn(context, email.trim(), password)
                                            "Login realizado. Conta: ${session?.email}"
                                        }
                                    }.onSuccess { message = it }
                                        .onFailure { message = it.message ?: "Não foi possível conectar." }
                                    busy = false
                                }
                            }
                        ) { Text(if (busy) "Aguarde..." else if (createAccount) "Cadastrar" else "Entrar") }
                        TextButton(onClick = { createAccount = !createAccount; message = "" }) {
                            Text(if (createAccount) "Já tenho conta" else "Criar conta")
                        }
                    }
                } else {
                    Text("Conectado", color = Accent, fontWeight = FontWeight.Bold)
                    Text(session?.email.orEmpty(), color = Ink, fontSize = 13.sp)
                    Button(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            runCatching { PlannerCloud.upload(context, PlannerBackup.export(database)) }
                                .onSuccess { message = "Backup enviado para a nuvem com sucesso." }
                                .onFailure { message = it.message ?: "Falha ao enviar backup." }
                            busy = false
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Enviando..." else "Enviar backup para a nuvem") }
                    Button(enabled = !busy, onClick = { confirmRestore = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Restaurar backup da nuvem")
                    }
                    TextButton(onClick = {
                        PlannerCloud.signOut(context)
                        session = null
                        message = "Sessão encerrada. Os dados locais não foram alterados."
                    }) { Text("Sair da conta") }
                }
            }
        }
        Text(message, color = Muted, fontSize = 12.sp)
        Text("A restauração substitui os dados locais. Faça um backup antes de confirmar. A sincronização é manual nesta versão.", color = Muted, fontSize = 11.sp)
        TextButton(onClick = onBack) { Text("Voltar") }
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Restaurar backup?") },
            text = { Text("Os dados atuais deste aparelho serão substituídos pelo backup salvo na nuvem.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    busy = true
                    scope.launch {
                        runCatching {
                            val json = PlannerCloud.download(context)
                            PlannerBackup.restore(database, json)
                        }.onSuccess {
                            PlannerReminders.rescheduleAll(context, database)
                            message = "Backup restaurado. Tarefas: ${it.tasks}, metas: ${it.goals}, hábitos: ${it.habits}."
                        }.onFailure { message = it.message ?: "Falha ao restaurar backup." }
                        busy = false
                    }
                }) { Text("Restaurar e substituir") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancelar") } }
        )
    }
}
