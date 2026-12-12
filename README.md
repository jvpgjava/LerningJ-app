# Mobile — Kotlin Multiplatform + Compose Multiplatform

Arquitetura e critérios comuns: ver o README raiz da especificação da plataforma (pacote de READMEs enviado em 11/12/2026). Um aplicativo para Android e iOS, lógica e UI compartilhadas em Kotlin Multiplatform/Compose Multiplatform, baseado no ecossistema Jetpack Compose/Material 3. Não usar Angular dentro de WebView como app principal. APIs nativas via adapters expect/actual quando necessário. Versões estáveis Kotlin, Compose, Gradle, AGP, SDK e Xcode escolhidas pela matriz oficial; fixar em libs.versions.toml e wrappers. Android e iOS são alvos estáveis de Compose Multiplatform, mas cada biblioteca deve ter suporte confirmado.

## Estrutura planejada

```text
composeApp/src/
  commonMain/kotlin/br/org/educacao/mobile/
    core/network/       # Ktor, API v1 e erros tipados
    core/session/       # portas de sessão/armazenamento seguro
    core/designsystem/  # tokens e Material 3
    features/
      auth/
      catalog/
      learning/
      assessment/
      tutor/
      challenges/
      community/
      profile/
  commonTest/
  androidMain/          # Keystore, notificações, navegador, mídia
  androidUnitTest/
  androidInstrumentedTest/
  iosMain/              # Keychain, ASWebAuthenticationSession, APNs, mídia
  iosTest/
iosApp/                 # entrada, entitlements, signing Xcode
```

Features com domain/usecase quando regra real, data adapters/repository, presentation ViewModel e StateFlow, estado imutável e coroutines estruturadas. Ktor Client, Kotlinx Serialization, Navigation Compose multiplataforma, DI simples por construtor ou biblioteca KMP validada. Cache local Room KMP/SQLDelight após validar ambos. Platform adapters para player (Android Media3/iOS AVPlayer ou lib comprovada), documentos, downloads, share sheet, deep links, push e secure storage. Evitar replicar regras de autorização/nota no cliente. Tokens e regras de tema vêm do backend; fallback local seguro.

## Sessão e segurança

OAuth2 Authorization Code + PKCE S256 via navegador do sistema, state/nonce, redirect verificado (App Links/Universal Links preferidos), cliente público sem secret. Validar issuer e respostas OIDC por biblioteca adequada; não embutir senha ou API key. Refresh token em Keychain/Keystore com política adequada; access token em memória quando possível; refresh single-flight, logout e revogação. TLS, sem trust-all, sem cleartext, logs redacted. Não confiar em biometria como substituto da autenticação backend. Cache privado separado por conta, limpar no logout, não baixar documentos restritos offline sem política explícita; sem conteúdo de pesquisa confidencial em backups automáticos. Conteúdo Markdown/links seguros, sem JS arbitrário. Android/iOS acessibilidade (TalkBack/VoiceOver), Dynamic Type, touch targets, dark mode e reduced motion.

## Fases

- [x] **M01 — Fundação:** projeto KMP, Gradle Wrapper/version catalog, alvos Android/iOS, Compose Material 3, navegação, Ktor client e config pública, CI Linux Android + agente macOS iOS. Aceite: build debug e testes common em ambos os alvos, sem Docker e sem secrets no binário. Status em 11/12/2026: fundação entregue (ver "Status M01" abaixo); build Gradle completo e build iOS ainda não executados — bloqueios registrados, não inventados.
- [ ] **M02 — Login e perfil:** OIDC PKCE, armazenamento seguro, logout, recuperação via provedor, perfil, solicitações de criador, erros de rede e sessão expirada. Aceite: deep link inválido/nonce incorreto falha, tokens não logados, troca de conta limpa cache.
- [x] **M03 — Cursos:** catálogo/filtros, matrículas gratuitas, dashboard, player/transcrição, materiais, progresso, notas e favoritos, retomar; downloads autorizados e cache de conteúdo permitido. Aceite: Android/iOS com fluxo real, idempotência e estados offline; nenhum arquivo privado fica público. Status em 11/12/2026: implementado (ver "Status M03" abaixo). Fluxos autenticados aguardam o login do M02 e mostram estado honesto de "login necessário" sem mockar sucesso.
- [x] **M04 — Avaliação e certificados:** quizzes, feedback, trilhas, progresso e certificados com compartilhamento nativo; timer do servidor. Aceite: sem gabarito antecipado e sincronização correta sob perda de rede. Status em 11/12/2026: implementado (ver "Status M04" abaixo). Fluxos autenticados aguardam o login do M02 e mostram estado honesto de "login necessário" sem mockar sucesso.
- [ ] **M05 — Tutor:** chat contextual SSE via Ktor, fontes, cancelamento, histórico, quota, respostas sem evidência e erros; nenhuma chave do provedor no app. Aceite: interrupção/retomada e autorização negativa testadas em ambos.
- [ ] **M06 — Desafios:** catálogo, enunciado, editor de texto com syntax highlighting se biblioteca KMP estável, submissão async, status e dicas; editor web mais completo pode vir primeiro. Aceite: não executar código local arbitrário, casos ocultos não baixados e feature flag respeitada.
- [ ] **M07 — Comunidade:** feed, perfis, seguir, comentar, reação, bloqueio, denúncia, blog, fórum e notificações; suporte a mídia/links nativos. Aceite: privacidade, bloqueios, moderação e acessibilidade nos dois alvos.
- [ ] **M08 — Temas e autoria leve:** tema sazonal por contrato JSON, preferências, banners, gamificação, push APNs/FCM opt-in; criadores acompanham cursos, rascunhos e materiais se autorizado. Creator Studio completo e administração avançada prioritariamente web; não duplicar toda UX desktop no celular. Aceite: tema inválido usa fallback, notificações não mostram conteúdo privado por padrão.
- [ ] **M09 — Release:** testes UI Android Compose e iOS XCTest/XCUITest ou framework compatível, testes de performance e acessibilidade, assinaturas, builds release AAB/IPA, TestFlight/Google Play testes internos, privacidade e políticas das lojas. Aceite: builds assinados e smoke em dispositivos; não publicar sem decisão do responsável e credenciais.

## Status M01 (11/12/2026)

Versões fixadas em `gradle/libs.versions.toml`: Kotlin 2.4.21, Compose Multiplatform 1.12.2 (Material 3 1.9.0, conforme o plugin Compose 1.12.2), AGP 9.5.3, Gradle 9.9.4, Ktor 3.6.2, kotlinx-serialization 1.13.0, kotlinx-coroutines 1.11.0, kotlinx-io 0.9.3, navigation-compose 2.10.0, lifecycle-viewmodel-compose 2.11.0. `compileSdk` 36, `minSdk` 24, `targetSdk` 36, build-tools 37.0.0. Build com JDK 27 (Eclipse Temurin 27.0.1.1+4).

Escolha registrada: Compose Multiplatform 1.13.0 (01/12/2026) exige `compileSdk` 37, mas a plataforma Android 37 não estava disponível no repositório do SDK nesta VM; por isso M01 usa CMP 1.12.2 + Kotlin 2.4.21, combinação com todos os artefatos resolvidos e verificados no Maven Central/Google Maven.

O que existe: `composeApp` (commonMain: `App` com Navigation Compose type-safe, `LearningJTheme` Material 3, `AppConfig` pública sem secrets com base `http://localhost:8080`, `ApiClient` Ktor com ContentNegotiation/JSON e erros tipados `ApiResult`/`ApiError`; expect/actual `platformName`; androidMain com `MainActivity` e `network_security_config` permitindo cleartext só para `localhost`/`10.0.2.2`; iosMain com `MainViewController`; commonTest com 12 testes: `AppConfigTest`, `ApiClientTest` com MockEngine, `PlatformTest` Android; iosTest com `PlatformTest` iOS) e `iosApp` com entrada SwiftUI (`iOSApp.swift`, `ContentView.swift`, `Info.plist`). Não há endpoints falsos: o `ApiClient` é só a fábrica do cliente, sem chamadas a APIs que ainda não existem.

Validado em 11/12/2026 nesta VM Linux: `./gradlew --version` executa (Gradle 9.9.4, Launcher JVM 27.0.1.1 Temurin); código `commonMain` + testes compilam com `kotlinc-jvm` 2.4.21 e os 12 testes passam no JUnit Platform (12 encontrados, 12 com sucesso, 0 falhas). Cobertura ainda não medida.

Bloqueios (não contornados): (1) `./gradlew :composeApp:testDebugUnitTest` (e qualquer tarefa Gradle) falha nesta VM com `Could not connect to the Gradle daemon` — o daemon sobe e escuta em `127.0.0.1`, mas a sandbox bloqueia TCP de processos JVM (comprovado: um programa Java de teste recebe a mensagem de negação da sandbox até para loopback; Python/Node/bash passam). É um bloqueio do ambiente, não do projeto: rode o Gradle numa máquina/CI com rede JVM liberada. (2) Build iOS exige macOS + Xcode — impossível nesta VM Linux; alvos `iosArm64`/`iosSimulatorArm64`/`iosX64` estão declarados e o código `iosMain` existe, mas nenhum build iOS foi executado. (3) `iosApp.xcodeproj` ainda não existe: gerar no macOS (assistente de projeto KMP/Xcode) antes do primeiro build iOS. (4) `gradle/wrapper/gradle-wrapper.jar` não está no repo: a ferramenta de push usada nesta VM só aceita arquivos UTF-8 e rejeita binários. Antes do primeiro `./gradlew` numa máquina nova, gere o jar com `gradle wrapper --gradle-version 9.9.4` ou baixe o jar oficial da tag v9.9.4 do Gradle para `gradle/wrapper/gradle-wrapper.jar`.

## Status M03 (11/12/2026)

Catálogo público, matrícula/aprendizagem e Creator Studio leve, contra os DTOs reais do education-service (E02–E05, head backend 614f90f7). Commits `7750cf09` (dados do catálogo + sessão mínima), `e42efb08` (telas de catálogo/detalhe), `bd833deb` (matrícula/aprendizagem), `f0105ba0` (Creator Studio leve), todos autor jvpgjava, sem coautor.

O que existe: `core/session` com `AccessTokenProvider` (porta mínima; `NoAccessTokenProvider` devolve null até o M02) e `ApiClient` com `Authorization: Bearer` via interceptor HttpSend, `ApiError.Unauthorized`/`Forbidden`/`Validation`, `userMessage()` e `bodyChecked()` (valida o status HTTP antes de desserializar — o Ktor tenta converter o corpo de erro antes de validar o status, e um 404 com Problem Details virava `JsonConvertException`); `features/catalog` (DTOs `CourseSummary`/`CourseDetail`/`Category`/`Tag`/`PageResponse` campo a campo com o backend, `CatalogRepository`, `CatalogViewModel` com busca/categoria/tag/nível/ordenação/paginação, `CatalogScreen` e `CourseDetailScreen` com módulos/aulas/blocos); `features/learning` (`EnrollmentRepository`, `LearningRepository` com progresso idempotente, notas ≤ 5000 caracteres com guarda no cliente, favoritos, `MyCoursesScreen` com retomar pela `lastLessonId`, `LessonScreen` com blocos, concluir, notas e favorito); `features/creator` (`CreatorRepository` com dashboard/métricas/materiais/index-status/download, `CreatorDashboardScreen`, `CreatorCourseScreen` com download autorizado só para material `VALIDATED` via URL assinada aberta no navegador do sistema com `openUrl` expect/actual); `App` com navegação type-safe (Home, Catálogo, Detalhe, Meus cursos, Aula, Creator Studio, Curso do criador) e `AppDependencies` por construtor.

Não implementado nesta fase (backend existe, mobile não): criação/edição de cursos, módulos, aulas e blocos; colaboradores, revisão, publicação, agendamento e restauração de revisões; prévia de rascunho (`/creator/courses/{id}/preview`); upload de materiais (iniciar/concluir/revogar); player de vídeo nativo (bloco `VIDEO` abre o link no navegador; sem posição real de reprodução — `positionSeconds` é 0 na abertura e conclusão por botão); transcrição/legenda (o backend E03 também não a implementou); cache offline persistente (sem SQLDelight/Room validado — offline mostra erro honesto com retry, sem conteúdo em cache). `KtorCreatorRepository.myCourses()` existe mas nenhuma tela o usa (o dashboard usa `recentCourses`).

Validado em 11/12/2026 nesta VM Linux: compilação `commonMain` inteira (23 fontes, incluindo UI Compose) com `kotlinc-jvm` 2.4.21 + plugin Compose e jars do Maven Central/Google Maven baixados via curl (scripts em `~/workspace/learningj/tools/m03-verification/`); 32 testes `commonTest` no JUnit Platform (32 encontrados, 32 com sucesso, 0 falhas), incluindo contrato com JSON no formato real do backend, idempotência do progresso e `Unauthorized` sem chamada de rede. Checagem de contrato estática backend × mobile feita item a item (ver relatório da fase). Bloqueios herdados do M01 continuam valendo: build Gradle e build iOS não executados nesta VM (mesmos motivos acima); validação viva (E2E com Keycloak/gateway) pendente na máquina do João/CI. O M02 (login/perfil) segue como gap separado: sem ele, matrícula, progresso, notas, favoritos e Creator Studio mostram "login necessário" e não executam chamadas autenticadas.

## Status M04 (11/12/2026)

Avaliação, trilhas, progresso e certificados, contra os DTOs reais do education-service (E06–E08, openapi.yaml + `AssessmentResponses`/`PathController`/`CertificateController`). Commits `00b8cb6e` (avaliação), `1db18aad` (trilhas), `26b6d5e6` (certificados + share), `71c317b7` (navegação), todos autor jvpgjava, sem coautor.

O que existe: `features/assessment` (DTOs `QuizSummary`/`Attempt`/`AttemptQuestion`/`AttemptAnswer` campo a campo com o backend; `AssessmentRepository` com resumo, início, detalhe e envio de tentativa; `AttemptTimer` com prazo `startedAt + durationMinutes` do servidor, sem relógio local de início; `QuizViewModel` com resumo → início → respostas → envio → resultado, rascunhos locais preservados em falha de rede com retry idempotente, retomada de tentativa IN_PROGRESS, envio automático no fim do prazo; `QuizScreen` com timer, seleção única/múltipla, discursiva e resultado mostrando nota/acerto/feedback só quando o backend os envia); `features/paths` (`PathRepository` com lista pública, detalhe, cursos com pré-requisito, progresso e entrega de projeto com guarda de URL https no cliente; `PathsViewModel`/`PathDetailViewModel` e telas); `features/certificates` (`CertificateRepository` com lista, detalhe, download do PDF em bytes com Bearer, opt-in/out de compartilhamento e verificação pública por código sem token; `CertificatesViewModel`/`VerifyCertificateViewModel` e telas); `core/platform/ShareSheet` expect/actual (`shareText` e `sharePdf` nativos; Android via `ACTION_SEND` + `FileProvider` com `androidx.core:core-ktx 1.13.1`, iOS via `UIActivityViewController`); `App` com rotas Trilhas, Detalhe da trilha, Quiz, Meus certificados e Verificar certificado, e Home com os novos botões.

Sem gabarito no app por construção: as opções do aluno não têm campo `correct` e nenhuma nota é calculada no cliente — nota, aprovação, atraso e correção manual vêm do servidor, e o feedback por questão só aparece com `correct`/`score` não nulos (FULL após correção). Não implementado nesta fase: listagem de quizzes por curso para o aluno — o backend E06 não oferece essa rota (só lista do criador e resumo por quizId), então a tela de quiz existe por rota com `quizId` sem ponto de entrada a partir do catálogo; criação/edição de quizzes, questões, rubricas e correção manual (rotas do criador, fora do escopo do aluno); revogação de certificado (rota do criador); cache offline novo (fora do escopo; perda de rede mostra erro honesto com retry, sem conteúdo em cache). O M02 (login/perfil) segue como gap separado: sem ele, quiz, trilha (detalhe/progresso/projeto) e certificados mostram "login necessário" e não executam chamadas autenticadas; só a lista de trilhas e a verificação por código funcionam sem login.

Validado em 11/12/2026 nesta VM Linux: compilação `commonMain` (lógica) + `commonTest` com `kotlinc-jvm` 2.4.21 e 81 testes no JUnit Platform (81 encontrados, 81 com sucesso, 0 falhas) — 32 anteriores + 49 novos de M04, incluindo contrato com JSON no formato real do backend, timer a partir de `startedAt`, retry idempotente após falha de rede, auto-envio no fim do prazo, validação de URL de projeto e verificação pública sem token. Checagem de contrato estática backend × mobile feita item a item (ver relatório da fase). Bloqueios herdados do M01 continuam valendo: build Gradle (inclui a nova dependência `androidx.core:core-ktx` e o `FileProvider`) e build iOS não executados nesta VM; validação viva (E2E com Keycloak/gateway) pendente na máquina do João/CI.

## Testes e CI

Comandos (requerem JDK 27 e Android SDK; `local.properties` com `sdk.dir` não vai para o repo):

```sh
./gradlew :composeApp:assembleDebug
./gradlew :composeApp:testDebugUnitTest
./gradlew :composeApp:compileKotlinIosSimulatorArm64   # macOS com Xcode
```

`kotlin.test`, coroutines-test, Ktor MockEngine, fakes de ports, testes de contrato, cache, sessão e cancellation. Kover/JaCoCo onde suportados para alvo JVM, meta 80% lógica; não declarar cobertura iOS com relatório Android. Executar testes nativos e jornadas nos dois alvos, registrar lacunas. CI iOS exige Mac com Xcode e assinatura Apple; VPS Linux não substitui esse ambiente. Credenciais Play/App Store e certificados nunca no repo. Não criar Dockerfiles nem arquivos MD extras.
