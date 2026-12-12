<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/learningj-logo-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="docs/learningj-logo.svg">
    <img src="docs/learningj-logo.svg" width="420" alt="LearningJ — Plataforma educacional aberta">
  </picture>
</p>

<p align="center"><strong>Aprendizado aberto, trilhas guiadas e certificados verificáveis — sem paywall para quem quer aprender e ensinar.</strong></p>

<p align="center">
  <a href="https://github.com/jvpgjava/LearningJ-backend"><img src="https://img.shields.io/badge/Backend-LearningJ--backend-0A1F3D?style=flat-square&logo=github&logoColor=white&labelColor=FF6B00" alt="Backend: LearningJ-backend"></a>
  <a href="https://github.com/jvpgjava/LearningJ-frontend"><img src="https://img.shields.io/badge/Frontend-LearningJ--frontend-0A1F3D?style=flat-square&logo=github&logoColor=white&labelColor=FF6B00" alt="Frontend: LearningJ-frontend"></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Kotlin%20Multiplatform-2.4.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin Multiplatform 2.4.21">
  <img src="https://img.shields.io/badge/Compose%20Multiplatform-1.12.2-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Compose Multiplatform 1.12.2">
  <img src="https://img.shields.io/badge/Material%203-1.9.0-757575?style=flat-square&logo=materialdesign&logoColor=white" alt="Material 3 1.9.0">
  <img src="https://img.shields.io/badge/Ktor-3.6.2-087CFA?style=flat-square&logo=kotlin&logoColor=white" alt="Ktor 3.6.2">
</p>

# LearningJ — Mobile

Este é o aplicativo móvel do **LearningJ**, a plataforma educacional aberta (sem paywall) para aprender e ensinar: um único código Kotlin para **Android e iOS**, com lógica e interface compartilhadas em Kotlin Multiplatform + Compose Multiplatform, consumindo a API do [backend](https://github.com/jvpgjava/LearningJ-backend) pelo gateway. Não é uma WebView da versão web — é um app nativo de verdade, com adapters de plataforma onde o sistema operacional importa (compartilhamento, abertura de links).

## Sobre o Projeto

Muita gente estuda pelo celular, em intervalos curtos, longe da mesa. O app mobile do LearningJ existe para esse momento: descobrir um curso, retomar de onde parou, responder uma avaliação e guardar o certificado — sem precisar abrir o computador.

O que já existe no app (fases M01, M03, M04 e M05):

- **Catálogo público**: busca, filtros por categoria/tag/nível, ordenação e paginação, com tela de detalhe mostrando módulos, aulas e blocos do curso.
- **Meus cursos**: matrículas, progresso idempotente por aula, notas (até 5.000 caracteres), favoritos e retomada pela última aula acessada.
- **Avaliações**: quizzes com seleção única/múltipla e questões discursivas, timer calculado a partir do prazo do **servidor** (`startedAt + durationMinutes`), rascunhos preservados em falha de rede, retomada de tentativa em andamento e envio automático no fim do prazo. Não há gabarito no app: nota, aprovação e feedback vêm do backend.
- **Trilhas e projetos**: lista pública de trilhas, detalhe com pré-requisitos, progresso e entrega de projeto com validação de URL HTTPS no cliente.
- **Certificados**: lista, detalhe, download do PDF, opt-in/opt-out de compartilhamento, **compartilhamento nativo** (share sheet do Android/iOS) e **verificação pública por código**, sem precisar de login.
- **Tutor contextual (M05)**: chat SSE via Ktor a partir do curso ou da aula, com streaming, botão parar (cancelamento desconecta e o backend marca a resposta como incompleta), ações perguntar/explicar/resumir/exemplo, citações com material/revisão/localizador (inclusive fonte revogada), aviso de resposta sem evidência, fallback offline extrativo rotulado (nunca como modelo real), histórico paginado por cursor, lista/retomada/exclusão de conversas e uso/quota do dia. Nenhuma chave do provedor existe no app.
- **Creator Studio leve**: dashboard do criador com métricas e cursos recentes, e download autorizado de materiais validados via URL assinada aberta no navegador do sistema.

> **Honestidade de status:** o login/perfil (**M02**) ainda **não** foi implementado. As telas que exigem autenticação (matrícula, progresso, notas, favoritos, quiz, progresso de trilha, certificados, Creator Studio e tutor) já existem e estão testadas contra os contratos reais do backend, mas hoje mostram o estado **"login necessário"** e não executam chamadas autenticadas — nada é mockado como sucesso. Funcionam sem login: catálogo/detalhe de curso, lista de trilhas e verificação pública de certificado.

### Como o LearningJ ajuda no dia a dia

- **Descobrir sem conta**: o catálogo público abre direto — dá para explorar cursos e trilhas antes de decidir se matricular.
- **Retomar em segundos**: "Meus cursos" volta para a última aula, com progresso, notas e favoritos no lugar.
- **Avaliação sem ansiedade de relógio**: o timer segue o prazo do servidor, o rascunho sobrevive a uma queda de rede e o envio é idempotente.
- **Certificado que se prova**: compartilhe o PDF pelo share sheet nativo e qualquer pessoa pode verificar a autenticidade pelo código público.
- **Criador no bolso**: acompanhe métricas e baixe materiais validados do celular, sem abrir o Creator Studio web.

## Arquitetura e Detalhes Técnicos

| Módulo / target | Stack | Responsabilidade |
|---|---|---|
| `composeApp/src/commonMain` | Kotlin Multiplatform, Compose Multiplatform, Material 3 | Toda a UI e a lógica compartilhada: `core` (config, rede, sessão, design system, plataforma) e `features` (catalog, learning, assessment, paths, certificates, creator, tutor, home) |
| `composeApp/src/androidMain` | Android (`minSdk` 24, `targetSdk`/`compileSdk` 36) | `MainActivity`, `ShareSheet` via `ACTION_SEND` + `FileProvider`, abertura de URLs, `network_security_config` |
| `composeApp/src/iosMain` | iOS (alvos `iosArm64`, `iosSimulatorArm64`, `iosX64`) | `MainViewController`, `ShareSheet` via `UIActivityViewController`, abertura de URLs |
| `composeApp/src/commonTest` | `kotlin.test`, coroutines-test, Ktor MockEngine | 109 testes JVM de contrato, repositórios e ViewModels |
| `iosApp/` | SwiftUI | Entrada do app iOS (`iOSApp.swift`, `ContentView.swift`, `Info.plist`) |

Versões fixadas em `gradle/libs.versions.toml`: Kotlin 2.4.21, Compose Multiplatform 1.12.2 (Material 3 1.9.0), AGP 9.5.3, Gradle 9.9.4, Ktor 3.6.2, kotlinx-serialization 1.13.0, kotlinx-coroutines 1.11.0, navigation-compose 2.10.0, lifecycle-viewmodel-compose 2.11.0. A escolha do CMP 1.12.2 (em vez do 1.13.0) foi registrada na M01: o 1.13.0 exige `compileSdk` 37, indisponível no SDK da época.

### KMP + Compose Multiplatform

Uma base de código, duas plataformas: telas, ViewModels (StateFlow, estado imutável, coroutines estruturadas) e repositórios vivem em `commonMain`, organizados por feature com `data` (DTOs campo a campo com o backend + repository) e `presentation` (ViewModel + tela). Diferenças de plataforma ficam em adapters `expect`/`actual` pequenos e explícitos (`ShareSheet`, `UrlOpener`, `platformName`). Injeção de dependências simples por construtor (`AppDependencies`), sem framework de DI.

### Navegação type-safe

Navigation Compose multiplataforma com rotas tipadas: Home, Catálogo, Detalhe do curso, Meus cursos, Aula, Creator Studio, Curso do criador, Trilhas, Detalhe da trilha, Quiz, Meus certificados, Verificar certificado, Tutor (conversas) e Chat do tutor. Argumentos de rota são tipos Kotlin, não strings soltas.

### Rede com Ktor e erros tipados

`ApiClient` (Ktor + ContentNegotiation/JSON) é a fábrica única do cliente HTTP. Toda chamada devolve `ApiResult`/`ApiError` tipados (`Unauthorized`, `Forbidden`, `Validation`, rede etc.), com `userMessage()` para a UI e `bodyChecked()`, que valida o status HTTP antes de desserializar — sem isso, um 404 com Problem Details viraria exceção de conversão em vez de erro tratável. O cabeçalho `Authorization: Bearer` é injetado por interceptor a partir da porta de sessão.

### Sessão mínima (M02 pendente)

`AccessTokenProvider` é a porta mínima de sessão: hoje a única implementação é `NoAccessTokenProvider`, que devolve `null` e faz os repositórios autenticados responderem `Unauthorized` **sem tocar na rede**. Quando o M02 chegar (OIDC Authorization Code + PKCE via navegador do sistema, armazenamento seguro em Keystore/Keychain, logout e revogação), ele entra atrás dessa mesma porta, sem alterar os repositórios. Nenhum secret, senha ou API key é embutido no app; a configuração pública (`AppConfig`) não carrega credenciais.

### Tema Material 3

`LearningJTheme` em `core/designsystem` aplica o Material 3 compartilhado nas duas plataformas, na identidade visual da plataforma (azul-marinho `#0A1F3D` e laranja `#FF6B00`).

### Compartilhamento nativo

`ShareSheet` (`expect`/`actual`) compartilha texto e o PDF do certificado pela folha nativa: Android com `ACTION_SEND` + `FileProvider` (`androidx.core:core-ktx` 1.13.1) e iOS com `UIActivityViewController`. Links externos (material validado, bloco de vídeo) abrem no navegador do sistema via `UrlOpener`.

### O que ainda não existe (sem fingir)

Sem cache offline persistente (nada de SQLDelight/Room validado ainda — perda de rede mostra erro honesto com retry), sem player de vídeo nativo (bloco `VIDEO` abre o link no navegador), sem transcrição/legenda, sem criação/edição de cursos ou quizzes no app (autoria completa é web; no mobile o Creator Studio é leve) e sem ponto de entrada do catálogo para o quiz — o backend ainda não oferece a listagem de quizzes por curso para o aluno, então a tela de quiz existe por rota com `quizId`.

### Testes

109 testes em `commonTest` rodando na JVM: contrato com JSON no formato real do backend, idempotência de progresso e de envio de tentativa, timer a partir de `startedAt`, retry após falha de rede, auto-envio no fim do prazo, validação de URL de projeto, verificação pública sem token, `Unauthorized` sem chamada de rede e, no tutor, parser SSE incremental, streaming com citações/fallback, Problem Details de quota (`quota_exceeded`) e fila (`queue_full`), cancelamento, rascunho preservado com retry idempotente e histórico por cursor. Cobertura ainda não medida; testes de UI e jornadas nativas são da fase de release (M09).

## Perfis de Acesso

O que o app permite **hoje**, sem prometer login pronto:

| Perfil | O que consegue no app hoje |
|---|---|
| Visitante (sem login) | Catálogo público com busca/filtros, detalhe de curso (módulos/aulas/blocos), lista pública de trilhas e verificação pública de certificado por código |
| Estudante | Telas prontas (matrícula, progresso, notas, favoritos, quiz, trilhas/projetos, certificados, tutor), mas **aguardando o login do M02** — hoje exibem "login necessário" |
| Criador | Creator Studio leve pronto (dashboard, métricas, download de material validado), **aguardando o login do M02** e as permissões do backend |
| Administrador | Sem área administrativa no mobile — administração é na web |

As regras de autorização, nota e aprovação são sempre do backend; o app nunca decide sozinho quem pode o quê.

## Roadmap e status

| Fase | Escopo | Status |
|---|---|---|
| M01 — Fundação | Projeto KMP, version catalog, alvos Android/iOS, Material 3, navegação, Ktor | ✅ Concluída (11/12/2026) |
| M02 — Login e perfil | OIDC PKCE, armazenamento seguro, logout, perfil, solicitação de criador | ⏳ Pendente — não implementada/verificada |
| M03 — Cursos | Catálogo, matrículas, progresso, notas, favoritos, Creator Studio leve | ✅ Concluída (11/12/2026) |
| M04 — Avaliação e certificados | Quizzes com timer do servidor, trilhas/projetos, certificados com share nativo | ✅ Concluída (11/12/2026) |
| M05 — Tutor | Chat contextual SSE via Ktor, fontes, cancelamento, histórico, quota | ✅ Concluída (11/12/2026) — aguardando o login do M02 para uso real |
| M06 — Desafios | Editor, submissão assíncrona, dicas | ⏳ Planejada |
| M07 — Comunidade | Feed, perfis, fórum, notificações | ⏳ Planejada |
| M08 — Temas e autoria leve | Tema sazonal, gamificação, push opt-in | ⏳ Planejada |
| M09 — Release | Testes de UI, assinaturas, AAB/IPA, lojas | ⏳ Planejada |

Limitações registradas com honestidade: o build Gradle completo e o build iOS ainda não foram executados no ambiente de desenvolvimento atual (a sandbox bloqueia TCP de processos JVM, o que impede o daemon do Gradle; iOS exige macOS + Xcode, e o `iosApp.xcodeproj` ainda precisa ser gerado no macOS). A validação viva de ponta a ponta (app + gateway + Keycloak) também segue pendente. O código `commonMain` inteiro e os 109 testes foram compilados e executados na JVM fora do Gradle.

---

## Início Rápido (Desenvolvimento Local)

### Pré-requisitos

- **JDK 27** (build validado com Eclipse Temurin 27.0.1.1+4)
- **Android SDK** com plataforma 36 e build-tools 37.0.0; crie `local.properties` com `sdk.dir=<caminho do SDK>` (esse arquivo não vai para o repositório)
- Para iOS: **macOS com Xcode** (e gerar o `iosApp.xcodeproj` no assistente de projeto KMP/Xcode antes do primeiro build iOS)
- O backend rodando localmente (veja o [LearningJ-backend](https://github.com/jvpgjava/LearningJ-backend)) para o catálogo responder

> **Importante — `gradle-wrapper.jar`:** o jar do wrapper não está neste repositório (a ferramenta de push usada no desenvolvimento só aceita arquivos UTF-8 e rejeita binários). Antes do primeiro `./gradlew` numa máquina nova, gere o jar com uma instalação local do Gradle:
>
> ```sh
> gradle wrapper --gradle-version 9.9.4
> ```
>
> (ou baixe o jar oficial da tag v9.9.4 do Gradle para `gradle/wrapper/gradle-wrapper.jar`).

### Build e testes (Android)

```sh
./gradlew :composeApp:assembleDebug
./gradlew :composeApp:testDebugUnitTest
```

### iOS (macOS com Xcode)

```sh
./gradlew :composeApp:compileKotlinIosSimulatorArm64
```

### Apontando para o backend local

A URL base pública padrão é `http://localhost:8080` (`AppConfig.DEFAULT_BASE_URL`), que é onde o gateway do backend escuta em desenvolvimento. No **emulador Android**, `localhost` é o próprio emulador: use `http://10.0.2.2:8080` para alcançar a sua máquina (o `network_security_config` do Android permite cleartext apenas para `localhost` e `10.0.2.2` — fora de desenvolvimento, só HTTPS). Sem Docker: o app roda direto no emulador/dispositivo.
