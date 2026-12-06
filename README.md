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



## Recursos desta etapa

- **Assistente local:** acessível pelo cartão de sugestão na tela Início; cruza tarefas, prazos, prioridades, metas e lançamentos financeiros para gerar recomendações no próprio aparelho. Não envia os dados para terceiros.
- **Tarefas recorrentes:** ao concluir uma tarefa recorrente, a próxima ocorrência recebe a próxima data diária, de dia útil, semanal ou mensal. O aplicativo verifica se a próxima ocorrência já existe para evitar duplicações.
- **Contas fixas:** contas ativas são lançadas uma vez por mês automaticamente quando o usuário abre a área Financeiro no dia do vencimento ou depois dele. Isso é uma automação ao abrir o app, não um serviço em segundo plano quando o aplicativo está fechado.
- **IA conversacional e sincronização em nuvem:** continuam dependendo da configuração de um backend seguro, autenticação e credenciais do projeto. Não há chaves privadas embutidas no APK.

A branch de desenvolvimento é `planner-3.0-dev`; a branch `main` permanece preservada.


### Correção de compilação
A tela do Assistente recebe agora a ação de retorno (`onBack`) utilizada pela navegação principal. A compilação deve ser validada novamente após esta correção.

## Revisão de navegação e compatibilidade móvel

A navegação inferior foi simplificada para Início, Tarefas, Agenda e Mais. A área Mais mantém acesso a Metas, Hábitos, Relatórios, Financeiro, Bem-estar e Assistente. A tela principal respeita as áreas seguras do Android e o espaço do teclado para reduzir sobreposição com os controles do sistema.

O workflow `Build Meu Planner Android` também está habilitado para pull requests direcionados à `main`. A revisão está aberta como PR em rascunho: https://github.com/juliaemanuelep/Planner-ChatGPT/pull/1.

## Dependências externas ainda necessárias

A sincronização real entre dispositivos e a IA conversacional não podem ser ativadas apenas no código Android: precisam de um backend privado, autenticação, regras de acesso por usuário e credenciais de ambiente. Nenhuma chave de serviço deve ser colocada no APK. Até a configuração desse backend, os dados continuam armazenados localmente no aparelho e o assistente usa análise local.

## Testes automatizados

O workflow executa `testDebugUnitTest` antes de montar o APK. Foram adicionados testes unitários para recorrência diária, dias úteis, semanal, mensal e para evitar que tarefas atrasadas gerem uma ocorrência já vencida. A validação de compilação e testes da revisão atual depende da execução do workflow no GitHub Actions.
