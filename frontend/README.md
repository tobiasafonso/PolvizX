# PolvizX / StanceTrees — Frontend Multiplataforma

Cliente multiplataforma en **Kotlin Multiplatform + Compose Multiplatform** que corre desde una única base de código en **Android, iOS, Desktop (JVM) y Web (JS)** para crear, gestionar y explorar **Árboles de Posturas (*Stance Trees*)**.

La aplicación se conecta al [Backend FastAPI](../backend/README.md) para:
* Autenticar usuarios por email/contraseña o Google mediante **Firebase Auth** (adaptado a cada plataforma).
* Subir datasets CSV (con detección automática de columnas y mapeo de posturas) o paquetes `.zip` existentes, monitoreando en tiempo real el avance del pipeline de 5 etapas.
* Explorar el **árbol polarizado 2D** con zoom/paneo, búsqueda textual sobre **Elasticsearch**, ramas principales, evolución temporal animada (*timeline* en 21 cortes + mapa de calor) y **globo geoespacial 3D** integrado.
* Inspeccionar la jerarquía interna de cualquier nodo con minimapa, vista **Treemap** y listado filtrable de opiniones/tweets con verificación en vivo vía **X/Twitter oEmbed**.

---

## Tabla de Contenidos

1. [Cómo funciona el Frontend (Diagramas)](#cómo-funciona-el-frontend-diagramas)
2. [Arquitectura en 3 Capas](#arquitectura-en-3-capas)
3. [Soporte Multiplataforma (`expect` / `actual`)](#soporte-multiplataforma-expect--actual)
4. [Estructura de Carpetas y Archivos](#estructura-de-carpetas-y-archivos)
5. [Configuración (`polviz.properties` y URL del Backend)](#configuración-polvizproperties-y-url-del-backend)
6. [Compilación, Tests y Ejecución](#compilación-tests-y-ejecución)

---

## Cómo funciona el Frontend (Diagramas)

### 1. Recorrido de Pantallas del Usuario
Navegación principal desde el inicio de sesión hasta la exploración del árbol 2D, subárboles y globo 3D:

```mermaid
flowchart LR
    LOGIN["LoginScreen (Email o Google)"] --> LIST["StanceTreeListScreen (Mis Árboles / Comunidad)"]

    LIST -->|"+ Crear"| STAGE["StageSelectorScreen (Elegir etapa + CsvMappingDialog)"]
    STAGE -->|"Subir CSV o ZIP"| PROC["ProcessingScreen (Sondeo GET /status)"]
    PROC -->|"100% completado"| LIST

    LIST -->|"Visualizar"| ENTRY["EntryScreen (Grafo 2D + Timeline + Búsqueda ES)"]
    ENTRY <-->|"Explorar subárbol / Volver al nodo"| NODE["NodeViewScreen (Jerarquía + Minimapa + Treemap)"]

    ENTRY -.->|"Modales"| ENTRY_M["GlobeWebView / NodeDetailsSheet / NodeItemsDialog / BranchDetailsDialog"]
    NODE -.->|"Modales"| NODE_M["NodeDetailsSheet / NodeItemsDialog"]
```

---

### 2. Mapa de Capas y Dependencias (Quién usa a quién)
El código compartido (`composeApp/src/commonMain`) se organiza en **3 capas limpias** (**Vista -> Lógica -> Datos**), apoyadas por puentes de configuración y plataforma:

```mermaid
flowchart LR
    subgraph ROOT["Arranque e Inyección"]
        PLAT["Entrypoints (Android / iOS / JVM / JS)"]
        APP["App.kt (HttpClient + DI)"]
    end

    subgraph L1["1. Capa de Vista (ui/)"]
        S_LOG["LoginScreen"]
        S_LST["StanceTreeListScreen"]
        S_STG["StageSelectorScreen + CsvMappingDialog"]
        S_PRC["ProcessingScreen"]
        S_ENT["EntryScreen (Canvas + HUD + Timeline + Paneles)"]
        S_NOD["NodeViewScreen (HierarchyCanvas + Minimap + Treemap)"]
        COMP["ui/components (NodeDetailsSheet + NodeItemsDialog + CommonUI)"]
    end

    subgraph L2["2. Capa de Lógica (state/ y domain/)"]
        NAV["AppNavigationController"]
        C_LOG["LoginController"]
        C_LST["StanceTreeListController"]
        C_STG["StageSelectorController"]
        C_PRC["ProcessingController"]
        C_ENT["EntryScreenController + ViewTransformController"]
        C_NOD["NodeViewController"]
        DOM["domain/ (TreeGraphAnalyzer, TimelineEvaluator, StanceColorMapper, CsvParser, TreemapEngine)"]
    end

    subgraph L3["3. Capa de Datos (data/)"]
        TREP["TreeRepository -> HttpTreeRepository"]
        OEMB["TweetOEmbedService -> HttpTweetOEmbedService"]
        AUTH["AuthRepository + GoogleAuthService (4 plataformas)"]
        DTO["data/model + shared/ (DTOs @Serializable)"]
    end

    subgraph L4["4. Configuración y Plataforma"]
        CFG["ApiConfig + HttpClientFactory"]
        PLF["GlobeWebView + FileSaver (expect/actual)"]
    end

    PLAT --> APP
    APP --> NAV
    APP --> TREP
    APP --> OEMB
    APP --> AUTH

    S_LOG --> C_LOG
    S_LST --> C_LST
    S_STG --> C_STG
    S_PRC --> C_PRC
    S_ENT --> C_ENT
    S_ENT --> DOM
    S_ENT --> COMP
    S_ENT --> PLF
    S_NOD --> C_NOD
    S_NOD --> DOM
    S_NOD --> COMP

    NAV --> TREP
    C_LOG --> AUTH
    C_LST --> TREP
    C_LST --> PLF
    C_STG --> TREP
    C_STG --> DOM
    C_PRC --> TREP
    C_ENT --> TREP
    C_ENT --> DOM
    C_NOD --> TREP
    COMP --> OEMB

    TREP --> CFG
    TREP --> DTO
    OEMB --> DTO
```

---

### 3. Flujo ante cada acción del Usuario
Recorrido desde el gesto en pantalla hasta el backend FastAPI o los servicios externos y de vuelta a la interfaz:

```mermaid
flowchart LR
    A1["Iniciar sesión"] --> B1["LoginController"] --> C1["AuthRepository / GoogleAuthService"] --> D1["Firebase Auth -> userId"]

    A2["Listar / Publicar / Renombrar"] --> B2["StanceTreeListController"] --> C2["HttpTreeRepository"] --> D2["Backend: /trees, /publish, /rename"]

    A3["Descargar ZIP"] --> B3["StanceTreeListController.downloadTree"] --> C3["HttpTreeRepository.downloadTree"] --> D3["FileSaver (expect/actual -> Descargas)"]

    A4["Subir CSV"] --> B4["StageSelectorController + CsvDatasetParser"] --> C4["POST /upload-dataset -> taskId"] --> D4["ProcessingController sondea GET /status"]

    A5["Abrir Árbol 2D"] --> B5["AppNavigationController.visualizeTree"] --> C5["GET /visualize -> TreeVisualData"] --> D5["EntryScreen + TreeGraphAnalyzer + TimelineEvaluator"]

    A6["Buscar palabra"] --> B6["EntryScreenController.searchTweets"] --> C6["GET /search (Elasticsearch)"] --> D6["computeAncestors -> resalta nodos en Canvas"]

    A7["Clic en Nodo / Ver Tweets"] --> B7["EntryScreenController / NodeViewController"] --> C7["GET /node_items + HttpTweetOEmbedService"] --> D7["NodeItemsDialog (cache oEmbed + semáforo)"]

    A8["Abrir Globo 3D"] --> B8["EntryScreenController.openGlobe"] --> C8["TreeRepository.getGlobeUrl"] --> D8["GlobeWebView (WebView / WKWebView / Browser)"]
```

---

### 4. Diagrama de Clases y Objetos Completo (UML)
Vista completa de las interfaces, clases principales, repositorios, controladores y motores de dominio del frontend:

```mermaid
classDiagram
    direction TB

    class App {
        +HttpClient httpClient
        +TreeRepository repository
        +TweetOEmbedService oEmbedService
        +render(userId, authRepository, googleAuthService)
    }

    class HttpClientFactory {
        +Json sharedJson
        +create() HttpClient
    }

    class ApiConfig {
        +String baseUrl
    }

    class TreeReference {
        +String userId
        +String fileName
        +TreeSource source
        +String ownerId
        +Boolean isPublic
    }

    class TreeRepository {
        <<interface>>
        +getGlobeUrl(tree) String
        +uploadDataset(bytes, name, userId, stage, mapping) UploadResponse
        +checkStatus(taskId) StatusResponse
        +getUserTrees(userId) List
        +getPublicTrees() List
        +downloadTree(tree) ByteArray
        +renameTree(userId, oldName, newName)
        +publishTree(userId, fileName)
        +unpublishTree(userId, fileName)
        +getTreeVisualData(tree) TreeVisualData
        +getNodeHierarchy(tree, nodeId, levels) NodeResponse
        +getNodeDetails(tree, nodeId) NodeDetailsResponse
        +searchTweets(tree, query) SearchResult
        +getNodeItems(tree, nodeId) NodeItemsResponse
    }

    class HttpTreeRepository {
        -HttpClient client
        -String baseUrl
        -ensureSuccess(response, op)
    }

    class TweetOEmbedService {
        <<interface>>
        +fetchOEmbed(tweetId) OEmbedResult
    }

    class HttpTweetOEmbedService {
        -HttpClient client
        -Semaphore semaphore
        +fetchOEmbed(tweetId) OEmbedResult
    }

    class AuthRepository {
        <<interface>>
        +AuthUser currentUser
        +signInWithEmail(email, pass) AuthResult
        +registerWithEmail(email, pass) AuthResult
        +sendPasswordReset(email) AuthResult
        +signInWithGoogleToken(idToken, accessToken) AuthResult
        +signOut()
    }

    class GitLiveAuthRepository {
        -FirebaseAuth auth
    }
    class JvmAuthRepository {
        -HttpClient client
        -String apiKey
    }
    class JsAuthRepository {
        -dynamic firebaseAuth
    }

    class GoogleAuthService {
        <<interface>>
        +signIn() String
        +signOut()
    }

    class AppNavigationController {
        -AppState state
        -TreeRepository repository
        +navigateToCreate()
        +navigateBack()
        +visualizeTree(fileName, source)
        +navigateToNodeDetail(nodeId)
        +navigateToEntryWithNode(nodeId)
        +startProcessing(taskId)
        +finishProcessing()
    }

    class LoginController {
        -LoginScreenState state
        -AuthRepository authRepository
        -GoogleAuthService googleAuthService
        +switchMode(mode)
        +submitPrimaryAction()
        +submitGoogleSignIn()
    }

    class StanceTreeListController {
        -StanceTreeListState state
        -TreeRepository repository
        +loadTrees()
        +downloadTree(fileName)
        +togglePublish(fileName, published)
        +renameTree()
    }

    class StageSelectorController {
        -StageSelectorState state
        -TreeRepository repository
        +prepareCsvMapping(name, bytes)
        +selectStanceColumn(col, config)
        +confirmCsvMapping(config)
        +processFile(bytes, name, stage, mapping)
    }

    class ProcessingController {
        -ProcessingScreenState state
        -TreeRepository repository
        +monitorTask(taskId, onCompleted)
    }

    class EntryScreenController {
        -EntryScreenState state
        -TreeRepository repository
        -TreeReference tree
        +inspectNode(nodeId)
        +fetchNodeItems(nodeId)
        +openBranchDetails(branchId, viewCtrl)
        +loadTopBranches(data, idToIndex)
        +searchTweets(query, data)
        +openGlobe()
    }

    class ViewTransformController {
        -EntryScreenState state
        -TreeVisualData data
        +applyInitialTransform()
        +zoomToNode(nodeId, scale)
        +zoomIn()
        +zoomOut()
        +resetView()
        +applyTransformGesture(centroid, pan, zoom)
    }

    class NodeViewController {
        -NodeViewState state
        -TreeRepository repository
        -TreeReference tree
        +fetchTreeData(id, levels)
        +handleNodeClick(nodeId)
        +inspectNode(id)
        +fetchNodeItems(nodeId)
        +navigateBackHistory(onExit)
    }

    class TreeGraphAnalyzer {
        +squashVertically(data, factor) TreeVisualData
        +computeNormalizedDepths(data) FloatArray
        +buildParentIndices(data) IntArray
        +findClosestNode(tapWorld, data) Int
        +computeAncestors(targets, data) Set
        +computeTopBranches(data) List
        +calculateGlobalStance(data) Float
        +calculateHierarchyLevels(root, descendants) List
    }

    class TimelineEvaluator {
        +Boolean isTimelineActive
        +Float progress
        +isNodeActive(idx) Boolean
        +growthFactor(idx) Float
        +animatedPosition(idx) Offset
        +stanceValue(idx) Float
        +heatmapColor(idx) Color
        +computeBranchStats(branch, subtree) DynamicBranchData
    }

    class StanceColorMapper {
        +colorForStance(value) Color
        +stanceGradientBrush() Brush
        +colorForNumericStance(stance) Color
        +colorForTreeNodeValue(colorValue) Color
        +heatmapColor(velocity) Color
    }

    class CsvDatasetParser {
        +parseHeadersAndSamples(name, bytes) CsvConfig
        +detectDefaultColumns(config) AutoDetectedColumns
        +inferStanceMappings(samples) Map
    }

    class TreemapHierarchyBuilder {
        +build() TreemapNode
    }

    class TreemapLayoutEngine {
        +computeLayout(node, area) LayoutNode
    }

    %% Implementaciones de interfaces
    TreeRepository <|.. HttpTreeRepository
    TweetOEmbedService <|.. HttpTweetOEmbedService
    AuthRepository <|.. GitLiveAuthRepository
    AuthRepository <|.. JvmAuthRepository
    AuthRepository <|.. JsAuthRepository

    %% Cableado en App
    App ..> HttpClientFactory : crea cliente
    App *-- HttpTreeRepository
    App *-- HttpTweetOEmbedService
    App --> AuthRepository
    App --> GoogleAuthService
    App *-- AppNavigationController

    %% Datos y configuracion
    HttpTreeRepository ..> ApiConfig
    TreeRepository ..> TreeReference

    %% Controladores -> Repositorios y Dominio
    AppNavigationController --> TreeRepository
    LoginController --> AuthRepository
    LoginController --> GoogleAuthService
    StanceTreeListController --> TreeRepository
    StageSelectorController --> TreeRepository
    StageSelectorController ..> CsvDatasetParser
    ProcessingController --> TreeRepository
    EntryScreenController --> TreeRepository
    EntryScreenController ..> TreeGraphAnalyzer
    EntryScreenController ..> ViewTransformController
    NodeViewController --> TreeRepository
    NodeViewController ..> TreeGraphAnalyzer

    %% Relaciones de Dominio
    TimelineEvaluator ..> TreeGraphAnalyzer
    TreemapLayoutEngine ..> TreemapHierarchyBuilder
```

---

## Arquitectura en 3 Capas

| Capa | Paquetes | Qué hace |
| :--- | :--- | :--- |
| **1. Vista (`ui/`)** | `ui/theme`, `ui/components`, `ui/screens/*` | Dibuja pantallas, Canvas 2D, paneles de control, reproductor de timeline, minimapa, Treemap y diálogos. Nunca hace peticiones HTTP directas. |
| **2. Lógica (`state/` + `domain/`)** | `state/`, `domain/tree`, `domain/csv`, `domain/treemap` | `state/` agrupa pares `State + Controller` que reaccionan a las acciones del usuario; `domain/` contiene algoritmos puros testeables sin red ni UI (topología, timeline, colores de postura/heatmap, parser CSV RFC-4180, layout Treemap). |
| **3. Datos (`data/` + `shared/`)** | `data/model`, `data/repository`, `data/auth`, `shared/` | Contratos e implementaciones Ktor hacia el backend FastAPI (`HttpTreeRepository`), verificación oEmbed de X/Twitter con semáforo de 3 permisos y backoff exponencial (`HttpTweetOEmbedService`), adaptadores de autenticación y DTOs `@Serializable`. |

---

## Soporte Multiplataforma (`expect` / `actual`)

Toda la lógica y las pantallas viven en `composeApp/src/commonMain`. Cada plataforma aporta únicamente su punto de entrada y 4 integraciones nativas:

| Plataforma | Punto de entrada | Autenticación (`AuthRepository` + Google) | URL del Backend (`ApiConfig`) | Globo 3D (`GlobeWebView`) | Descarga (`FileSaver`) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Android** | [`androidApp/.../MainActivity.kt`](./androidApp/src/main/kotlin/com/example/stancetrees/MainActivity.kt) | `GitLiveAuthRepository` + `AndroidGoogleAuthService` (Credential Manager) | `ApiConfig.android.kt` | Android `WebView` | `MediaStore` / Downloads |
| **iOS** | [`composeApp/src/iosMain/.../MainViewController.kt`](./composeApp/src/iosMain/kotlin/com/example/stancetrees/MainViewController.kt) | `GitLiveAuthRepository` + `IosGoogleAuthService` (bridge Swift) | `ApiConfig.ios.kt` | `WKWebView` | `NSFileManager` (`FileSaver.native.kt`) |
| **Desktop (JVM)** | [`composeApp/src/jvmMain/.../main.kt`](./composeApp/src/jvmMain/kotlin/com/example/stancetrees/main.kt) | `JvmAuthRepository` (Firebase REST) + `DesktopGoogleAuthService` (OAuth loopback) | `JvmAppConfig.kt` (`polviz.properties` / env) | Navegador del sistema | `~/Downloads` |
| **Web (JS)** | [`composeApp/src/jsMain/.../main.kt`](./composeApp/src/jsMain/kotlin/com/example/stancetrees/main.kt) | `JsAuthRepository` + `JsGoogleAuthService` (Firebase Web SDK) | `ApiConfig.js.kt` | Ventana / iframe | Descarga vía Blob |

---

## Estructura de Carpetas y Archivos

```text
frontend/
├── build.gradle.kts                         # Plugins Gradle del proyecto
├── settings.gradle.kts                      # Módulos: :shared, :composeApp, :androidApp
├── gradle/libs.versions.toml                # Catálogo centralizado de versiones
├── polviz.properties.example                # Plantilla de configuración local para Desktop (JVM)
│
├── shared/                                  # Modelos DTO puros compartidos (@Serializable)
│   └── src/commonMain/.../shared/
│       ├── Node.kt                          # Node y NodeResponse
│       └── TreeVisualData.kt                # TreeVisualData y BranchSummary
│
├── androidApp/                              # Aplicación Android (MainActivity + Credential Manager)
│   └── src/main/.../
│       ├── MainActivity.kt
│       └── data/auth/AndroidGoogleAuthService.kt
│
├── iosApp/                                  # Proyecto Xcode / SwiftUI + CocoaPods
│
└── composeApp/src/
    ├── commonMain/.../stancetrees/          # Código compartido por las 4 plataformas
    │   ├── App.kt                           # Raíz: crea HttpClient, repositorios y enruta pantallas
    │   ├── config/
    │   │   ├── ApiConfig.kt                 # expect fun resolveApiBaseUrl()
    │   │   └── HttpClientFactory.kt         # Configuración única de Ktor HttpClient y Json
    │   ├── platform/
    │   │   ├── GlobeWebView.kt              # expect @Composable GlobeWebView
    │   │   └── FileSaver.kt                 # expect fun saveFileToDownloads
    │   ├── data/
    │   │   ├── model/TreeApiModels.kt       # TreeReference, TreeSource y DTOs de la API
    │   │   ├── repository/
    │   │   │   ├── TreeRepository.kt        # Interfaz de acceso al backend
    │   │   │   ├── HttpTreeRepository.kt    # Implementación Ktor contra FastAPI
    │   │   │   └── TweetOEmbedService.kt    # Cliente X/Twitter oEmbed con semáforo y backoff
    │   │   └── auth/
    │   │       ├── AuthRepository.kt        # Interfaz de autenticación
    │   │       ├── GoogleAuthService.kt     # Interfaz de Google Sign-In
    │   │       ├── GitLiveAuthRepository.kt # Implementación compartida para Android e iOS
    │   │       └── AuthErrorMapper.kt       # Traducción de errores Firebase
    │   ├── domain/
    │   │   ├── tree/
    │   │   │   ├── TreeGraphAnalyzer.kt     # Topología, ancestros, ramas principales y niveles
    │   │   │   ├── TimelineEvaluator.kt     # Crecimiento, animación, postura temporal y heatmap
    │   │   │   └── StanceColorMapper.kt     # Colores Pro/Neutral/Anti y escala de mapa de calor
    │   │   ├── csv/CsvDatasetParser.kt      # Parser CSV RFC-4180, autodetección e inferencia
    │   │   └── treemap/TreemapEngine.kt     # Jerarquía ponderada y subdivisión 2D
    │   ├── state/                           # 7 controladores + estados observables Compose
    │   │   ├── AppNavigationController.kt
    │   │   ├── LoginController.kt
    │   │   ├── TreeListController.kt
    │   │   ├── StageSelectorController.kt
    │   │   ├── ProcessingController.kt
    │   │   ├── EntryScreenController.kt
    │   │   └── NodeViewController.kt
    │   └── ui/
    │       ├── theme/                       # AppTheme.kt, AppIcons.kt
    │       ├── components/                  # CommonUiComponents, NodeDetailsSheet, NodeItemsDialog
    │       └── screens/                     # login, list, stage, processing, entry (6 archivos), node, treemap
    ├── commonTest/.../FrontendDomainTest.kt # Tests unitarios de lógica pura (dominio y auth mapper)
    ├── androidMain/                         # actual Android
    ├── iosMain/ + nativeMain/               # actual iOS
    ├── jvmMain/                             # actual Desktop (JVM)
    └── jsMain/ + webMain/                   # actual Web (JS)
```

---

## Configuración (`polviz.properties` y URL del Backend)

### Desktop (JVM)
Copiá [`polviz.properties.example`](./polviz.properties.example) a `polviz.properties` en la carpeta `frontend/` (está incluido en `.gitignore` para no subir credenciales) o definí las variables de entorno equivalentes:

| Clave | Valor por defecto | Descripción |
| :--- | :--- | :--- |
| `POLVIZ_API_URL` | `http://127.0.0.1:8000` | URL base del backend FastAPI. |
| `FIREBASE_API_KEY` | — | Web API Key del proyecto Firebase (login por email en Desktop). |
| `GOOGLE_CLIENT_ID` | — | OAuth Client ID para Google Sign-In en escritorio. |
| `GOOGLE_CLIENT_SECRET` | — | OAuth Client Secret para Google Sign-In en escritorio. |

### Android, iOS y Web
* **Android:** asegurá `androidApp/google-services.json` y ajustá la URL del servidor en `composeApp/src/androidMain/.../config/ApiConfig.android.kt` (`10.0.2.2:8000` para emulador local o la IP de tu servidor).
* **iOS:** configurá `iosApp/GoogleService-Info.plist` y ejecutá `pod install` dentro de `iosApp/`.
* **Web (JS):** ajusta la URL del servidor en `composeApp/src/jsMain/.../config/ApiConfig.js.kt`.

---

## Compilación, Tests y Ejecución

Abrí la carpeta `frontend/` en **Android Studio** o ejecutá los comandos Gradle desde `frontend/`:

### Correr los tests unitarios
```bash
cd frontend
./gradlew :shared:jvmTest :composeApp:jvmTest
```

### Ejecutar en Desktop (JVM)
```bash
cd frontend
./gradlew :composeApp:run
```

### Ejecutar en Web (JS)
```bash
cd frontend
./gradlew :composeApp:jsBrowserDevelopmentRun
```

### Compilar Android (Debug APK)
```bash
cd frontend
./gradlew :androidApp:assembleDebug
```

### Compilar todas las plataformas a la vez
```bash
cd frontend
./gradlew :shared:compileKotlinJvm :composeApp:compileKotlinJvm :androidApp:compileDebugKotlin :composeApp:compileKotlinJs :composeApp:compileKotlinIosSimulatorArm64
```
