# Meu Planner 3.0

Aplicativo Android nativo desenvolvido em Kotlin e Jetpack Compose.

## Identidade visual
Moderna e minimalista, com foco em clareza, organização e facilidade de uso.

## Tecnologias
- Kotlin
- Jetpack Compose
- Material 3
- Gradle

## Compilação
Acesse a aba **Actions** no GitHub e abra o workflow **Build Meu Planner Android**. Quando a compilação terminar com sucesso, o APK de depuração estará disponível no artefato `meu-planner-native-debug`.

## Etapas
1. Estrutura nativa e identidade visual
2. Navegação e componentes reutilizáveis
3. Persistência local com Room e DataStore
4. Tarefas e produtividade
5. Agenda mensal, semanal e diária
6. Metas, etapas e subáreas
7. Hábitos e acompanhamento
8. Relatórios e indicadores
9. Notificações, backup e restauração
10. Migração dos dados da versão anterior e testes

## Importação do Planner 2.0

Na versão nativa, abra **Relatórios > Backup e segurança > Importar dados do Planner 2.0** e selecione o arquivo JSON criado pelo botão **Backup** da versão HTML antiga. O importador reconhece o formato exportado pelo Planner 2.0 (incluindo o envelope `data`), valida o conteúdo antes de substituir os dados e mostra uma confirmação explícita.

A conversão preserva tarefas, datas e recorrência, compromissos com horário/duração, metas, subáreas, etapas, hábitos e registros diários, lançamentos financeiros, contas, investimentos, metas de economia e registros de bem-estar. O progresso e o histórico antigo das metas ficam registrados na descrição da meta, pois o modelo nativo atual calcula o progresso a partir das etapas. Contas e investimentos são importados como tipos próprios no livro financeiro para não serem somados como receitas ou despesas comuns.

**Segurança:** a importação substitui os dados atuais do aplicativo. Faça um backup nativo antes de importar. Um arquivo inválido é rejeitado antes da restauração.

A branch de desenvolvimento é `planner-3.0-dev`; a branch `main` permanece preservada.
