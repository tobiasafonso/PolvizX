# PolvizX / StanceTrees — Multiplatform Frontend

Multiplatform client built with **Kotlin Multiplatform + Compose Multiplatform** running from a single codebase on **Android, iOS, Desktop (JVM), and Web (JS)** to create, manage, and explore **Stance Trees**.

The application connects to the [FastAPI Backend](../backend/README.md) to:
* Authenticate users via email/password or Google using **Firebase Auth** (adapted per platform).
* Upload CSV datasets (with automatic column detection, stance mapping, or automatic stance detection by debate topic in Stage 1) or existing `.zip` packages, tracking real-time progress across the 5-stage pipeline.
* Explore the **polarized 2D tree** with zoom/pan, **Elasticsearch** full-text search, top branches, animated temporal evolution (21-slice timeline + activity heatmap), and an integrated **3D geospatial globe**.
* Inspect the internal hierarchy of any node with a minimap, **Treemap** view, and filterable list of opinions/tweets with live verification via **X/Twitter oEmbed**.

---

## Table of Contents

1. [How the Frontend Works (Diagrams)](#how-the-frontend-works-diagrams)
2. [3-Layer Architecture](#3-layer-architecture)
3. [Multiplatform Support (`expect`/`actual`)](#multiplatform-support-expectactual)
4. [Folder and File Structure](#folder-and-file-structure)
5. [Build, Tests, and Execution](#build-tests-and-execution)

---

## How the Frontend Works (Diagrams)

### 1. User Screen Flow
Primary navigation from sign-in through 2D tree exploration, subtrees, and the 3D globe:

```mermaid
flowchart LR
    LOGIN["LoginScreen (Email or Google)"] --> LIST["StanceTreeListScreen (My Trees / Community)"]

    LIST -->|"+ Create"| STAGE["StageSelectorScreen (Pick stage + CsvMappingDialog)"]
    STAGE -->|"Upload CSV or ZIP"| PROC["ProcessingScreen (Polls GET /status)"]
    PROC -->|"100% completed"| LIST

    LIST -->|"Visualize"| ENTRY["EntryScreen (2D Graph + Timeline + ES Search)"]
    ENTRY <-->|"Explore subtree / Back to node"| NODE["NodeViewScreen (Hierarchy + Minimap + Treemap)"]

    ENTRY -.->|"Modals"| ENTRY_M["GlobeWebView / NodeDetailsSheet / NodeItemsDialog / BranchDetailsDialog"]
    NODE -.->|"Modals"| NODE_M["NodeDetailsSheet / NodeItemsDialog"]
```

---

### 2. Layer and Dependency Map

```mermaid
flowchart LR
    subgraph ROOT["Bootstrap & DI"]
        PLAT["Entrypoints (Android / iOS / JVM / JS)"]
        APP["App.kt (HttpClient + DI)"]
    end

    subgraph L1["1. View Layer (ui/)"]
        S_LOG["LoginScreen"]
        S_LST["StanceTreeListScreen"]
        S_STG["StageSelectorScreen + CsvMappingDialog"]
        S_PRC["ProcessingScreen"]
        S_ENT["EntryScreen (Canvas + HUD + Timeline + Panels)"]
        S_NOD["NodeViewScreen (HierarchyCanvas + Minimap + Treemap)"]
        COMP["ui/components (NodeDetailsSheet + NodeItemsDialog + CommonUI)"]
    end

    subgraph L2["2. Logic Layer (state/ & domain/)"]
        NAV["AppNavigationController"]
        C_LOG["LoginController"]
        C_LST["StanceTreeListController"]
        C_STG["StageSelectorController"]
        C_PRC["ProcessingController"]
        C_ENT["EntryScreenController + ViewTransformController"]
        C_NOD["NodeViewController"]
        DOM["domain/ (TreeGraphAnalyzer, TimelineEvaluator, StanceColorMapper, CsvParser, TreemapEngine)"]
    end

    subgraph L3["3. Data Layer (data/)"]
        TREP["TreeRepository -> HttpTreeRepository"]
        OEMB["TweetOEmbedService -> HttpTweetOEmbedService"]
        AUTH["AuthRepository + GoogleAuthService (4 platforms)"]
        DTO["data/model + shared/ (@Serializable DTOs)"]
    end

    subgraph L4["4. Config & Platform"]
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

### 3. Flow per User Action
End-to-end path from user interaction to the FastAPI backend or external services and back to the UI:

```mermaid
flowchart LR
    A1["Sign in"] --> B1["LoginController"] --> C1["AuthRepository / GoogleAuthService"] --> D1["Firebase Auth -> userId"]

    A2["List / Publish / Rename"] --> B2["StanceTreeListController"] --> C2["HttpTreeRepository"] --> D2["Backend: /trees, /publish, /rename"]

    A3["Download ZIP"] --> B3["StanceTreeListController.downloadTree"] --> C3["HttpTreeRepository.downloadTree"] --> D3["FileSaver (expect/actual -> Downloads)"]

    A4["Upload CSV"] --> B4["StageSelectorController + CsvDatasetParser"] --> C4["POST /upload-dataset -> taskId"] --> D4["ProcessingController polls GET /status"]

    A5["Open 2D Tree"] --> B5["AppNavigationController.visualizeTree"] --> C5["GET /visualize -> TreeVisualData"] --> D5["EntryScreen + TreeGraphAnalyzer + TimelineEvaluator"]

    A6["Search keyword"] --> B6["EntryScreenController.searchTweets"] --> C6["GET /search (Elasticsearch)"] --> D6["computeAncestors -> highlights nodes on Canvas"]

    A7["Click Node / View Tweets"] --> B7["EntryScreenController / NodeViewController"] --> C7["GET /node_items + HttpTweetOEmbedService"] --> D7["NodeItemsDialog (oEmbed cache + semaphore)"]

    A8["Open 3D Globe"] --> B8["EntryScreenController.openGlobe"] --> C8["TreeRepository.getGlobeUrl"] --> D8["GlobeWebView (WebView / WKWebView / Browser)"]
```

---

### 4. Full Class and Object Diagram (UML)
Complete view of frontend interfaces, core classes, repositories, controllers, and domain engines:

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

    %% Interface Implementations
    TreeRepository <|.. HttpTreeRepository
    TweetOEmbedService <|.. HttpTweetOEmbedService
    AuthRepository <|.. GitLiveAuthRepository
    AuthRepository <|.. JvmAuthRepository
    AuthRepository <|.. JsAuthRepository

    %% App Wiring
    App ..> HttpClientFactory : creates client
    App *-- HttpTreeRepository
    App *-- HttpTweetOEmbedService
    App --> AuthRepository
    App --> GoogleAuthService
    App *-- AppNavigationController

    %% Data & Configuration
    HttpTreeRepository ..> ApiConfig
    TreeRepository ..> TreeReference

    %% Controllers -> Repositories & Domain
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

    %% Domain Relationships
    TimelineEvaluator ..> TreeGraphAnalyzer
    TreemapLayoutEngine ..> TreemapHierarchyBuilder
```

---

## 3-Layer Architecture

| Layer | Packages | Responsibilities |
| :--- | :--- | :--- |
| **1. View (`ui/`)** | `ui/theme`, `ui/components`, `ui/screens/*` | Renders screens, 2D Canvas, control panels, timeline player, minimap, Treemap, and dialogs. Never performs direct HTTP calls. |
| **2. Logic (`state/` + `domain/`)** | `state/`, `domain/tree`, `domain/csv`, `domain/treemap` | `state/` groups `State + Controller` pairs reacting to user actions; `domain/` contains pure, unit-testable algorithms without UI or network dependencies (topology, timeline, stance/heatmap colors, CSV parser, Treemap layout). |
| **3. Data (`data/` + `shared/`)** | `data/model`, `data/repository`, `data/auth`, `shared/` | Ktor contracts and implementations for the FastAPI backend (`HttpTreeRepository`), X/Twitter oEmbed verification with a 3-permit semaphore and exponential backoff (`HttpTweetOEmbedService`), auth adapters, and `@Serializable` DTOs. |

---

## Multiplatform Support (`expect`/`actual`)

All shared logic and screens live in `composeApp/src/commonMain`. Each platform provides only its entry point and 4 native integrations:

| Platform | Entry Point | Authentication (`AuthRepository` + Google) | Backend URL (`ApiConfig`) | 3D Globe (`GlobeWebView`) | Download (`FileSaver`) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Android** | [`androidApp/.../MainActivity.kt`](./androidApp/src/main/kotlin/com/example/stancetrees/MainActivity.kt) | `GitLiveAuthRepository` + `AndroidGoogleAuthService` (Credential Manager) | `ApiConfig.android.kt` | Android `WebView` | `MediaStore` / Downloads |
| **iOS** | [`composeApp/src/iosMain/.../MainViewController.kt`](./composeApp/src/iosMain/kotlin/com/example/stancetrees/MainViewController.kt) | `GitLiveAuthRepository` + `IosGoogleAuthService` (Swift bridge) | `ApiConfig.ios.kt` | `WKWebView` | `NSFileManager` (`FileSaver.native.kt`) |
| **Desktop (JVM)** | [`composeApp/src/jvmMain/.../main.kt`](./composeApp/src/jvmMain/kotlin/com/example/stancetrees/main.kt) | `JvmAuthRepository` (Firebase REST) + `DesktopGoogleAuthService` (OAuth loopback) | `JvmAppConfig.kt` (`polviz.properties` / env) | System browser | `~/Downloads` |
| **Web (JS)** | [`composeApp/src/jsMain/.../main.kt`](./composeApp/src/jsMain/kotlin/com/example/stancetrees/main.kt) | `JsAuthRepository` + `JsGoogleAuthService` (Firebase Web SDK) | `ApiConfig.js.kt` | Window / iframe | Blob download |

---

## Folder and File Structure

```text
frontend/
├── build.gradle.kts                         # Project Gradle plugins
├── settings.gradle.kts                      # Modules: :shared, :composeApp, :androidApp
├── gradle/libs.versions.toml                # Centralized version catalog
├── polviz.properties.example                # Local config template for Desktop (JVM)
│
├── shared/                                  # Pure shared DTO models (@Serializable)
│   └── src/commonMain/.../shared/
│       ├── Node.kt                          # Node and NodeResponse
│       └── TreeVisualData.kt                # TreeVisualData and BranchSummary
│
├── androidApp/                              # Android application (MainActivity + Credential Manager)
│   └── src/main/.../
│       ├── MainActivity.kt
│       └── data/auth/AndroidGoogleAuthService.kt
│
├── iosApp/                                  # Xcode / SwiftUI project + CocoaPods
│
└── composeApp/src/
    ├── commonMain/.../stancetrees/          # Code shared across all 4 platforms
    │   ├── App.kt                           # Root: creates HttpClient, repositories, and screen routing
    │   ├── config/
    │   │   ├── ApiConfig.kt                 # expect fun resolveApiBaseUrl()
    │   │   └── HttpClientFactory.kt         # Centralized Ktor HttpClient and Json configuration
    │   ├── platform/
    │   │   ├── GlobeWebView.kt              # expect @Composable GlobeWebView
    │   │   └── FileSaver.kt                 # expect fun saveFileToDownloads
    │   ├── data/
    │   │   ├── model/TreeApiModels.kt       # TreeReference, TreeSource, and API DTOs
    │   │   ├── repository/
    │   │   │   ├── TreeRepository.kt        # Backend access interface
    │   │   │   ├── HttpTreeRepository.kt    # Ktor implementation for FastAPI
    │   │   │   └── TweetOEmbedService.kt    # X/Twitter oEmbed client with semaphore and backoff
    │   │   └── auth/
    │   │       ├── AuthRepository.kt        # Authentication interface
    │   │       ├── GoogleAuthService.kt     # Google Sign-In interface
    │   │       ├── GitLiveAuthRepository.kt # Shared implementation for Android and iOS
    │   │       └── AuthErrorMapper.kt       # Firebase error mapping
    │   ├── domain/
    │   │   ├── tree/
    │   │   │   ├── TreeGraphAnalyzer.kt     # Topology, ancestors, top branches, and hierarchy levels
    │   │   │   ├── TimelineEvaluator.kt     # Growth, animation, temporal stance, and heatmap
    │   │   │   └── StanceColorMapper.kt     # Pro/Neutral/Anti colors and heatmap scale
    │   │   ├── csv/CsvDatasetParser.kt      # CSV parser, auto-detection, and stance inference
    │   │   └── treemap/TreemapEngine.kt     # Weighted hierarchy and 2D subdivision
    │   ├── state/                           # 7 controllers + observable Compose states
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
    │       └── screens/                     # login, list, stage, processing, entry (6 files), node, treemap
    ├── commonTest/.../FrontendDomainTest.kt # Unit tests for pure logic (domain and auth mapper)
    ├── androidMain/                         # Android actual implementations
    ├── iosMain/ + nativeMain/               # iOS actual implementations
    ├── jvmMain/                             # Desktop (JVM) actual implementations
    └── jsMain/ + webMain/                   # Web (JS) actual implementations
```

---

## Build, Tests, and Execution

Open the `frontend/` folder in **Android Studio** or run the Gradle commands below from `frontend/`:

### Run Unit Tests
```bash
cd frontend
./gradlew :shared:jvmTest :composeApp:jvmTest
```

### Run on Desktop (JVM)
```bash
cd frontend
./gradlew :composeApp:run
```

### Run on Web (JS)
```bash
cd frontend
./gradlew :composeApp:jsBrowserDevelopmentRun
```

### Build Android (Debug APK)
```bash
cd frontend
./gradlew :androidApp:assembleDebug
```

### Compile All Platforms at Once
```bash
cd frontend
./gradlew :shared:compileKotlinJvm :composeApp:compileKotlinJvm :androidApp:compileDebugKotlin :composeApp:compileKotlinJs :composeApp:compileKotlinIosSimulatorArm64
```
