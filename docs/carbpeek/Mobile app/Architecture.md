---
parent: "[[Mobile app]]"
order: 4
---
# Architecture

Feature modules split into api, domain, data and ui, one screen pattern with a state factory, Koin, and rules that keep the app ready for Kotlin Multiplatform.

Section numbers stay as they were in the single architecture document: 0 is the note Repository, 1 to 11 the mobile app, 12 the server and 13 the shared code.

## 1. KMP rules (apply to everything in `mobile/` and `shared/`)

`server/` is JVM-only and follows section 12 instead.

Code outside the Android-only zones must compile for `commonMain` once the module is converted. In practice:

- No `android.*`, `androidx.*` Android-only APIs, or `java.*` APIs where a Kotlin equivalent exists:
  - time: `kotlin.time.Instant` / `kotlinx-datetime`, never `java.util.Date` or `Calendar`;
  - `kotlin.uuid.Uuid`, never `java.util.UUID`;
  - `String.format` is JVM-only, so numbers and dates reach the UI as raw values in `UiArg` and are formatted when
    `UiText` is resolved. The only `java.util` use is `Locale` and `TimeZone` in `core:designsystem/text`
    (`NumberFormatting`, `DateTimeFormatting`, `UiTextResolver`), the one place to replace at the KMP move.
- Only KMP libraries in shared code. In use today: Koin, kotlinx.coroutines, kotlinx.serialization,
  kotlinx.collections.immutable, kotlinx-datetime, androidx lifecycle ViewModel, Room, DataStore, Navigation Compose,
  Coil 3, Ktor client.
- A non-KMP library is allowed only inside a data module or an Android-only zone. Plans must flag every non-KMP
  dependency they add.
- No `@Parcelize`, no `Serializable` from `java.io`. Use `@Serializable` (kotlinx) where something has to be encoded.

---

## 2. Modules

### Feature modules

A feature lives under `mobile/feature/<name>/` and owns only the modules it needs:

| Module | Holds | Visibility |
|---|---|---|
| `api` | Contracts and models: use case and repository interfaces, `data class` models in `api/model/`. No implementations, no IO | public |
| `domain` | Business rules and use case implementations. Pure Kotlin: no IO, no Android, no `core:database`/`core:datastore` | `internal` (only the Koin module is public) |
| `data` | IO-backed implementations of `api` contracts: repositories, persistence facade, mappers (Room entities and DAOs stay in `core:database`) | `internal` (only the Koin module is public) |
| `ui` | Compose screens, ViewModels, state classes, state factory, screen resources, the feature's navigation entry | `internal` (only the route, nav entry, navigation events and Koin module are public) |

Current features:

| Feature | `api` | `domain` | `data` | `ui` |
|---|---|---|---|---|
| `product` | yes | | yes | yes |
| `analysis` | yes | yes | | |
| `history` | yes | | yes | yes |
| `favourites` | yes | | yes | yes |
| `preferences` | yes | | yes | yes |
| `home` | | | | yes |
| `scanner` | | | | yes |
| `about` | | | | yes |
| `onboarding` | | | | yes |
| `report` | yes | | yes | yes |

- `preferences/api` has `DietPreferencesRepository` (read only, for everyone who needs the diet) and
  `ProfileSettingsRepository` (the diet and "Open details right away", read and saved together), used only by Diet
  profile and Scan.
- `preferences/api` also holds `OnboardingRepository` (the one-time setup flag and the pending first-use tips, stored in
  the preferences DataStore), so `onboarding` has no `api` or `data` module of its own. Only `completeSetup` makes the
  tips pending; the scanner clears each one when it has been shown.
- `preferences/api` also holds `ReviewPromptRepository`: the run of successful full-data lookups in a row and "review
  already requested", kept by its own `ReviewPromptPersistence` in the preferences DataStore. Scan records each lookup; claiming the request checks and marks it
  in one DataStore edit, so the app asks once per install.
- `report/data` is an Android library (no `core:database`), with the packages `waiting`, `delivery` and `photo`. On
  Send, `ReportRepositoryImpl` gives the report a new id, saves it with copies of its photos as a waiting report
  (`waiting/WaitingReportStoreImpl`, `filesDir/waiting-reports/<id>/`; a folder counts only once `report.json` is
  written, and it is removed first) and schedules it (`delivery/ReportScheduler`). The form shows success at once; it
  fails only when saving fails. `ReportWorker` (WorkManager) only calls `ReportDelivery`, which holds every rule:
  prepare the photos (`PhotoEncoder`), take the install id (`InstallIdPersistence` in `core:datastore`), send through
  `CarbPeekReportApi`, one report at a time. At most 10 tries (WorkManager's `runAttemptCount`, also counting tries
  the process didn't survive; pauses from 10 minutes doubling, about a day in all); 400, 413, 415 and
  `AppError.Storage` drop the report at once. Sent or dropped, the folder is deleted. A report counts as sent only when
  the server's answer holds its id. WorkManager starts on demand (its startup initializer is removed); the app start
  runs `ResumeWaitingReportsTask`, which deletes incomplete folders and schedules the others again (`KEEP`). Nothing
  from a report is logged: no text, id, install id or file name. The ViewModels run the save in the application scope,
  so leaving the form doesn't cancel it. The module also holds
  `ReportPhotoStoreImpl` (the `ReportPhotoStore` from `report/api`), the only class that creates or deletes draft
  photo files: they live in `filesDir/report-photos`, are addressed as `file://` uris, and all operations run on
  `dispatchers.io` under one mutex. The class itself uses `java.io.File`/`InputStream` but no Android API; the Android
  `Context` and `ContentResolver` are injected only in `reportDataModule`. `report/ui` uses
  `androidx.activity.compose.BackHandler` outside its `camera/` package (in `IssueReportScreen` and
  `MissingProductScreen`), and `product/ui` uses it in `ProductSheet`; swap it for the Compose Multiplatform
  equivalent at the KMP move.

- **Start small.** A new feature starts as `ui` (plus `data` if it loads or saves anything). Add `domain` only when
  the feature has business rules beyond loading and saving, and split out `api` only when another feature needs its
  contracts. A plan that adds a module says why.
- No per-feature shared component module. Composables shared between features go to `core:designsystem`.

### Dependency direction

- `ui` → `api`. `domain` → `api`. `data` → `api`.
- `domain` and `data` don't depend on each other. A use case that needs data (e.g. `AnalyzeProduct`) lives in `domain`
  and reaches the data through a repository interface in `api`, which `data` implements.
- `ui` never depends on `domain` or `data`.
- A feature depends on another feature's `api` only, never its `domain`, `data` or `ui`.
- `app` is the composition root: the only module that sees every `domain`, `data` and `ui`. It starts Koin and builds
  the NavHost.
- Four standalone modules sit beside the features:
  - `carbpeekapi`, the client for our server, is pure Kotlin. It is used by `mobile/feature/product/data`,
    `mobile/feature/report/data` and `app`, and depends on `mobile/feature/product/api`, `core:common` and `shared/contract`;
  - `openfoodapi` is used by `mobile/feature/product/data` and `app`, and depends on `mobile/feature/product/api` for the models it returns;
  - `barcodescanner` is used by `mobile/feature/scanner/ui` (section 9);
  - `photocamera` is used by `mobile/feature/report/ui` (section 9).

### Core modules

| Module | Holds | KMP |
|---|---|---|
| `core:model` | Shared vocabulary: `Barcode` value class, `ProductCategory` | ready |
| `core:common` | Pure Kotlin utilities: `AppDispatchers`, `AppError`, `Outcome` / `outcomeOf`, `AppErrorException`, `mapFailures`, `catchAppError`, `retryOnAppError`, `AppLogger`, `ErrorReporter`, `EventQueue`, `ProgressTracker`, `SingleFlight` (one running job per key), `APPLICATION_SCOPE`, `StartupTask` and `StartupTaskRunner` (work at app start, see section 10) | ready |
| `core:designsystem` | Theme, tokens, `Ui.*` components, icons, `UiText` and its resolution, app-wide `AppEvents`, `ObserveEvents` | Android Compose now; strings and formatters swap at the KMP move |
| `core:database` | Room `AppDatabase`, entities, DAOs, exported schemas | Android-only now, Room is KMP-capable |
| `core:datastore` | DataStore factory, the legacy `KetoSPreferences` migration and `InstallIdPersistence` (the random id of this installation, made on first use; sent only with reports). No feature logic | Android-only now, DataStore is KMP-capable |
| `core:testing` | `TestAppDispatchers`, `FakeAppLogger`, `FakeClock`, `FakeErrorReporter` | ready |

- `core:database` and `core:datastore` are consumed only by `data` modules.
- There is no `core:network`. The Ktor clients live in `carbpeekapi` and `openfoodapi`, and `app` supplies the one
  OkHttp engine and builds them. The two clients share only that engine, so shared setup gets no module of its own.

---

## 3. Contracts (`api`)

- A use case is a single-method interface:

  ```kotlin
  interface AnalyzeProduct {
      operator fun invoke(barcode: String): Flow<ProductAnalysis>
  }
  ```

- A broader capability is one interface with several methods: `suspend fun` returning `Outcome` for actions,
  `fun observeX(): Flow<T>` for streams, which emit plain values and fail with `AppErrorException`.
- **An interface is for a boundary, not for every class.** Use one when another module consumes it, when the
  implementation is IO or platform-specific, or when there are real alternative implementations. A pure class
  used only inside its own module (a rules engine, a mapper) stays a concrete class; test it directly.
- Models are plain `data class` declarations in `api/model/`.
- Barcodes are mixed today: routes, `AnalyzeProduct` and `ProductRepository` pass `String`, while the favourites contract
  uses the `Barcode` value class. New contracts use `Barcode`.
- Models never cross navigation. Routes carry ids; the destination loads the model (section 7).

---

## 4. Implementations (`domain` and `data`)

- Interface `Foo` is implemented by `FooImpl`: `internal`, constructor-injected (Koin), no service locator calls inside.
- **Threading is the implementation's job.** `data` runs IO in `withContext(dispatchers.io)`; `domain` runs heavy
  computation, if any, in `withContext(dispatchers.default)`. Both use the injected `AppDispatchers` from
  `core:common`, never `kotlinx.coroutines.Dispatchers` directly. This ban covers `domain` and `data`; UI plumbing in
  `core:designsystem`, such as `ObserveEvents` collecting on `Dispatchers.Main.immediate`, may use `Dispatchers`.

### `domain`
- Use case implementations and business rules. Rules are plain classes or functions (`DietAnalysisEngine`,
  `KetoScorer`, `LowCarbScorer`), tested directly, with no interface unless they need one (`DietScorer` has real
  alternatives).
- Gets data only through repository interfaces from `api`. Never imports an entity, DAO or HTTP type.
- Pure Kotlin under the KMP rules (section 1).

### `data`
- **Mapping** lives in lowercase files of top-level extension functions (`entityMapper.kt`) exposing `toDomain()`,
  `toEntity()`. List variants delegate:

  ```kotlin
  internal fun List<FooEntity>.toDomain(): List<Foo> = map(FooEntity::toDomain)
  ```

- **Storage** goes through the feature's own `FooPersistence` interface (`FooPersistenceImpl`), whether it's backed by
  Room or DataStore. The rest of the feature never touches a DAO or a `DataStore` directly.
- **Network**: `ProductNetworkSource` in `mobile/feature/product/api` is the interface. `CarbPeekProductSource`
  (`carbpeekapi`, our server) and `OpenFoodFactsProductSource` (`openfoodapi`) implement it, and
  `ServerFirstProductSource` in `mobile/feature/product/data` chooses between them.
  - Our server is asked first, with 2 s to connect and 3 s in total. Only a product or our own `NOT_FOUND` envelope ends
    the lookup; every other answer or failure is logged without the barcode, and Open Food Facts is asked.
  - `createCarbPeekHttpClient` turns every answer that is not a success into an `AppErrorException` once, through
    `HttpResponseValidator` and `errorMapper.kt`. A new endpoint maps no error statuses of its own. Thrown errors stay
    `AppError.Unknown` there, because they are only logged before the fallback.
  - The DTOs of our server come from `shared/contract`. Those of Open Food Facts are named after its API (`ApiProduct`,
    `ApiNutriments`, `GetProductResponse`) and live in `openfoodapi`. Each client maps its own to `Product`.
- **Response classes and entities stay in the data layer.** They never reach `api`, `domain` or `ui`. Repositories
  return `api` models.
- Stored history and favourite rows hold product identity only; verdicts are derived on read through `AnalyzeProducts`,
  never stored.
- Enums decoded from responses get a fallback value for unknown entries, so a new backend value can't fail the whole
  response.
- **Room**: entities and DAOs in `core:database`. Schemas are exported and committed. Version 9 is the first version with
  a promise: from there every schema change raises the version and ships a migration, an auto-migration where Room can
  express it. A hand-written migration also gets a `MigrationTestHelper` test. There is no destructive fallback, and the
  exported schemas from 9 on are never edited or deleted. A list that is always read
  whole with its row (the cached product's ingredients) is stored as a JSON text column, encoded and decoded with
  kotlinx.serialization in the feature's `data` module, not as a separate table.

### Koin module per module

Each `domain`, `data` and `ui` module exposes exactly one Koin module. Use the DSL; it needs no code generation and
works the same on every KMP target. Prefer constructor references, and write the lambda form only when a qualifier or a
computed argument is needed:

```kotlin
val productDataModule = module {
    singleOf(::ProductPersistenceImpl) bind ProductPersistence::class
    single<ProductRepository> { ProductRepositoryImpl(get(), get(), get(), get(), get(named(APPLICATION_SCOPE))) }
}
```

| Scope | Here (Koin) | Use for |
|---|---|---|
| singleton | `single` / `singleOf` | stores, repositories, clients |
| new each time | `factory` / `factoryOf` | stateless helpers, use cases, state factories, screen resources |
| ViewModel | `viewModelOf(::FooViewModel)`, or `viewModel { ... }` when it needs a qualifier or route argument | ViewModels |
| application scope | `single<CoroutineScope>(named(APPLICATION_SCOPE))`, defined in `app` | work that must outlive a screen |

---

## 5. Screen pattern

Every screen has the same set of files, with screen-specific composables in `component/`:

```
FooDestination.kt           FooUiModule.kt
FooScreen.kt                FooViewModel.kt          FooResources.kt
event/FooAction.kt          event/FooEvent.kt
state/FooStatePrototype.kt  state/FooState.kt        state/FooStateFactory.kt
```

Data flows in one direction:

```
FooAction ──▶ FooViewModel ──▶ FooStatePrototype ──▶ FooStateFactory ──▶ FooState ──▶ FooScreen
 (view)        (logic)          (logic-shaped)         (pure mapping)     (render-shaped)  (renders)
                   │
                   └──▶ FooEvent (navigation, one-off effects) ──▶ FooScreen
```

### Prototype: logic-shaped state

- Holds domain models and raw flags, usually with defaults, or a `companion object` with a `Default` value.
- `@Immutable data class`.
- May carry small pure helpers, such as building request parameters.
- Never formats anything for display.
- A screen whose logic state *is* its render state (`mobile/feature/about/ui`) skips the prototype, factory and state files.

### State: render-shaped state

- A top-level `@Immutable data class` for screen-wide fields.
- An `@Immutable sealed interface` for content variants, such as `InitialLoad`, `Empty`, `ShowItems`, `Error`.
- Lists are `PersistentList` (kotlinx.collections.immutable).
- **Every dynamic text is a `UiText`** (see Resources below), already decided by the factory. The view never sees a
  domain type, a raw number to format, or a nullable it has to interpret.
- Item states get an empty `companion object`, so preview `example(...)` extensions can be declared on them.

### StateFactory: the only place that decides what is shown

- `internal class FooStateFactory(private val resources: FooResources)`, registered with `factoryOf`.
- Exposes `fun createFor(prototype: FooStatePrototype): FooState`. Pure and synchronous: no IO, no coroutines.
- Internals are private extension functions on the prototype. Each branches in a `when { }` from the most specific
  case to the fallback.
- It is the most-tested class of every screen: every branch gets a test (section 8).

### ViewModel

- `internal class FooViewModel(...) : ViewModel()`.
- Holds the prototype and derives the state from it:

  ```kotlin
  private val statePrototype = MutableStateFlow(Prototype.Default)

  val state: StateFlow<FooState> = statePrototype.map(stateFactory::createFor).stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = stateFactory.createFor(statePrototype.value),
  )
  ```

- Every user interaction enters through one function, including lifecycle signals:

  ```kotlin
  fun onAction(action: FooAction) {
      when (action) {
          OnStart -> refresh()
          OnBackClicked -> screenEvents send NavigateBack
          OnRetryClicked -> retry()
      }
  }
  ```

- Also standard:
  - loading from visible state in the prototype, or from `ProgressTracker` when several operations overlap;
  - failures go to the injected `ErrorReporter` (`isReportable` filters expected ones such as no network), and messages
    to the user go through `AppEvents` or an `Error` content variant;
  - failing streams use `catchAppError` to show an error, or `retryOnAppError` to retry. Cancellation is never caught.
- Collectors live in private `observeX()` functions, started from an `init` block at the bottom of the class.
- **Per-visit work** runs on `FooAction.OnStart`, sent by the screen's `LifecycleStartEffect`. No
  `DefaultLifecycleObserver` registrations.
- **Process death**: values that must survive it (a query, a permission state, which sheet is open) go through
  `SavedStateHandle`. Navigation arguments are read with `savedStateHandle.toRoute<FooRoute>()` in the Koin module.
- Work that must outlive the screen uses the injected application scope.

### Action and Event

- `FooAction`: a `sealed interface` of `data object` and `data class` members, view → ViewModel. Named `OnXClicked`,
  `OnRefresh`, `OnStart`.
- `FooEvent`: ViewModel → view, for navigation and one-off effects. Named imperatively: `NavigateBack`,
  `NavigateToProduct(barcode)`.
- Events go through `EventQueue<FooEvent>(viewModelScope)` from `core:common` (a buffered `Channel` exposed as a `Flow`),
  sent with `screenEvents send X`. The screen collects them with `ObserveEvents`, which runs on
  `Dispatchers.Main.immediate` while the screen is started, so an event sent while it is stopped is delivered on return.
- **App-wide effects** go through `AppEvents` in `core:designsystem`: `AppEvent.ShowMessage` (snackbar) and
  `AppEvent.HideKeyboard`. `AppViewModel` and `CarbPeekApp` in `app` handle them. `AppEvent.RequestStoreReview` is
  sent by Scan and Home after a successful claim; `AppEventsEffect` hands it to `PlayStoreReview` with the Activity.

### Shared sub-state

A flow used by more than one screen of a module can be a sub-state with its own file set instead of living in one
screen's files. The example is the report photo capture in `mobile/feature/report/ui/capture/`: `PhotoCaptureDelegate` is a
plain class built by each host ViewModel (`IssueReportViewModel`, `MissingProductViewModel`) with its
`viewModelScope`. It has its own prototype (`PhotoCapturePrototype`),
state and factory (`PhotoCaptureState`, `PhotoCaptureStateFactory`), resources, actions, events (its own `EventQueue`)
and `SavedStateHandle` keys. The host only calls `open()`, receives results through a callback (`onPhotoAccepted`),
embeds the sub-state in its own state through its factory (passing a `PhotoCaptureRequest`), wraps the sub-state
actions in one host action (`OnCapture(action)`), and exposes the sub-state events next to its own
(`captureEvents`), which the screen handles in `camera/PhotoCaptureEffects`.
`mobile/feature/report/ui` also has one route for two screens: the `kind` of `ReportRoute` (`ReportKind.ISSUE` or
`MISSING_PRODUCT`) picks `IssueReportScreen` or `MissingProductScreen`, and both share one `ReportEvent` because their
only events are the same navigation events.

### Screen

- `internal fun FooScreen(onNavigation: (FooNavigation) -> Unit)` does the following:
  1. resolves the ViewModel with `koinViewModel()`;
  2. sends `OnStart` from `LifecycleStartEffect`;
  3. collects state (`collectAsStateWithLifecycle`) and events (`ObserveEvents`);
  4. delegates to `private fun ScreenContent(state, onAction)`.
- `FooNavigation` is the subset of `FooEvent` that leaves the feature (a nested sealed interface). The screen passes
  it up; `AppNavHost` maps it to `navController` calls. Features never touch `navController`.
- Composables below `FooScreen` are private, or `internal` in `component/`, and take state and callbacks only.
- They make no decisions: they branch on the sealed content state and render. No formatting, no domain types,
  no business conditionals.

### Resources: `UiText` and `FooResources`

- `UiText` (in `core:designsystem`) is a sealed type: `Res` (a string resource with arguments), `Plural`, or `Raw` (a
  dynamic value such as a product name from the API).
- Arguments are `UiArg`s: `Text`, `Nested` (another `UiText`), `Time`, `Date`, `Weekday`, or a raw number with a format
  style under `UiArg.Numeric` (`Grams`, `Kcal`, `Count`, `WholeNumber`, `Percent`, `Ratio`).
- `FooResources` (`internal`, `factoryOf`) has one method per piece of dynamic text and returns `UiText`. It decides
  *which* text and *which* number style, but formats nothing:

  ```kotlin
  internal class HomeResources {
      fun carbs(grams: Double?): UiText =
          if (grams == null) {
              UiText.Res(R.string.home_carbs_missing)
          } else {
              UiText.Res(R.string.home_carbs, UiArg.Numeric.Grams(grams))
          }
  }
  ```

- Composables resolve it with `text.resolve()` at render time. Strings *and* numbers are formatted there with the
  current locale, so a language change applies to both immediately. Outside composition, `rememberUiTextResolver()`
  does the same.
- Only the state factory and `FooResources` build dynamic text. Static labels in composables use `stringResource(...)`.
- Factory tests assert on `UiText` values, so they need no resources or locale.
- `AppError.toUiText()` in `core:designsystem` is the shared error message mapping.

**Where strings live, now and after the KMP move.** Until the KMP move, strings stay in Android
`res/values/strings.xml` and `UiText.Res` wraps an Android `@StringRes Int`. The KMP move then swaps `UiText.Res` to
Compose Multiplatform resources (`composeResources/`, `Res.string.…`). Only `FooResources` and composables mention
string ids, so that swap is mechanical.

### Previews

- Private `@Preview` functions at the bottom of the screen file, one per content variant.
- Each calls `ScreenContent` with hand-built state and `example(...)` helpers. Larger screens keep them in a
  `FooPreviewData.kt`.

---

## 6. Design system (`core:designsystem`)

- Everything visual that is shared lives here. Feature modules consume it and keep only screen-specific composables.
- One theme root publishes token groups through CompositionLocals: `colors`, `typography`, `spacing`, `sizes`, `shapes`,
  `borders`, `motion`.
- Feature code reads semantic tokens only (`AppTheme.colors.text.default`, `AppTheme.spacing.m`). Never raw
  `Color(0x...)` or `.dp` literals.
- `AppTheme.typography.micro` (12 sp) is only for the bottom bar labels and the trip strip names. Containers with text use
  minimum heights, and `isTextSpaceTight()` is the one check for arrangements that change with large fonts. The Home card alone measures: its
  frame gets the room beside the title (`heroIllustrationWidth`).
- Animation durations, springs and distances come from `AppTheme.motion`. Shared effects are in `MotionEffects` and
  `ContentCrossfade`.
- Reusable components are extension functions on a marker object, called as `Ui.TopBar(...)`, `Ui.VerdictBanner(...)`.
- Icons are vector drawables behind the typed `AppIcon` handle (`AppIcons`, `CategoryIcons`).
- Images load through Coil 3 with the `ImageLoader` built in `app`. Images of the report use `Ui.ProductImage(...)`. The
  product photo on Result uses `Ui.RetryingImage(...)` with `RetryingImageState`, which tries again after a failure; the
  screen draws what stands in place of the photo from the state's status.
- Result's bottom sheets use Material3 `ModalBottomSheet` through `ProductSheet` in `product/ui`, the only place with the
  experimental Material3 opt-in.

### Layout and insets
- The app is edge-to-edge.
- The app-level `Scaffold` in `CarbPeekApp` owns the bottom bar and snackbars. The bar is drawn over the pages: the
  NavHost ignores the Scaffold's `innerPadding` (hence `@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")`) and
  gets only `windowInsetsPadding(WindowInsets.navigationBars)`, whether the bar is shown or not. So a page keeps its
  height and scroll range while the bar hides for a full-screen route (the product page was clamped 91 dp after
  coming back from the report form). While the bar is shown, the NavHost also consumes the bar's height from the
  insets, so `imePadding()` doesn't leave a gap above the keyboard. Page content may show in the bar's rounded corners
  (a deliberate choice). `LocalBottomBarOverlap` is constant: the bar height measured by `Ui.AnimatedBottomBar`
  (`onHeightChanged`, kept in `rememberSaveable`) plus the raised Scan button's lift. `Ui.Screen` does not add it to its content padding, so scroll containers reach the top of the bar;
  each screen applies it with `bottomBarClearance()` / `PaddingValues.withBottomBarClearance()` from the design system:
  inside the scrollable content (the end of a `LazyColumn`'s `contentPadding`, the padding inside a `verticalScroll`
  column), and as outer padding for content that does not scroll but sits at the bottom (centred loading, empty and
  error states, fixed bottom buttons, the Scan screen's overlays).
- Whether the bar is shown is `AppViewModel.bottomBar` state (`BottomBarState`), derived from the start and the reported
  route presentation. `CarbPeekApp` only wires the shell; its parts live in `mobile/app/.../ui/component/` (`AppBottomBar`,
  `AppEventsEffect`, `AppNavigationEffect`, `DestinationEffect`, `AppStartPlaceholder`). The show/hide animation is in
  the design system: `Ui.AnimatedBottomBar` expands/shrinks unclipped and fades through a `ModulateAlpha` layer (so the
  raised Scan button is not clipped), and `rememberBottomBarOverlap` animates only the snackbar padding with the same
  `AppTheme.motion` spec. Page layout never follows the bar's animation.
- Each screen's own top area uses `Ui.Screen(...)`, which handles the safe-drawing insets. Feature code doesn't read
  `WindowInsets` itself.
- Exceptions are explicit: the camera preview draws behind the system bars, while its controls respect the insets.
- Screens with text input apply `imePadding()` and send `AppEvent.HideKeyboard` on submit. The shell also hides the
  keyboard whenever the destination changes.

---

## 7. Navigation

- Navigation Compose with type-safe routes: each destination is a public `@Serializable` `data object` or `data class`
  carrying ids only (`ProductRoute(barcode: String)`), declared in the feature's `FooDestination.kt`.
- Each `ui` module exposes one public `NavGraphBuilder.fooDestination(onNavigation)`.
- `AppNavHost` in `app` is the only place that sees every route. The bottom bar is `Ui.BottomBar` from
  `core:designsystem`, driven by `BottomNavSection` in `app`.
- Transitions are set once on the NavHost, with durations from `AppTheme.motion`.
- Route presentation (`STANDARD`, `PUSHED`, `FULL_SCREEN`) lives in one table in `mobile/app/navigation/RoutePresentation.kt`,
  read by the NavHost transitions (pushed routes slide in) and by the shell (full-screen routes hide the bottom bar). A
  new route that slides in or hides the bar is added there; feature modules know nothing about the bar.

---

## 8. Errors and testing

### Errors
- `data` maps failures (network, HTTP status, parsing, database) to a sealed `AppError` from `core:common`. One-off
  `suspend` calls return `Outcome<T>` (success or `AppError`). Streams emit plain values; on failure they throw one
  `AppErrorException(error)` (through `mapFailures`) and end. `domain` passes both through. The only exceptions that
  reach `ui` are `AppErrorException`, which collectors handle with `catchAppError` or `retryOnAppError`, and
  `CancellationException`, which is always rethrown.
- The state factory turns an `AppError` into an `Error` content variant or a message `UiText`. Nothing else decides
  how an error looks.

### Tests
- One `FooTest` per subject, names like `` `when <condition> then <expectation>` ``, `runTest`, fixtures in a private
  companion object.
- `kotlin.test` assertions and hand-written fakes, with shared ones in `core:testing`. No Mockito or Truth.
  `carbpeekapi` and `openfoodapi` use Ktor `MockEngine`.
- Priority order: state factory (every branch), ViewModel (action → prototype → state, events), `domain` rules (every
  branch) and use cases with fake repositories, then `data` (mappers, repositories with fake persistence and API).
- Dispatchers in tests come from `core:testing` (`TestAppDispatchers`).

### UI tests
- **No automated UI tests through the app.** Screens are verified by state factory tests and previews, and on the
  emulator by the tester.
- **No Compose UI tests by default.** State factory tests cover what is shown and previews cover how it looks. A Compose
  UI test is added only for interaction logic that lives in a composable and can't be tested through the ViewModel, and
  the plan has to say why.

---

## 9. Android-only zones

These stay Android-specific. A KMP move replaces them per platform:

| Zone | Where | Notes |
|---|---|---|
| Barcode scanning (CameraX + ML Kit) | `barcodescanner`, the `BarcodeCamera` composable | Called directly by `mobile/feature/scanner/ui/camera/CameraPreview.kt`. There is no `BarcodeScanner` interface: the isolated module is enough until a second platform exists |
| Camera preview and permission | `mobile/feature/scanner/ui`, package `camera/` only | Permission handling uses the Activity Result API. The state is `CameraPermission`, part of the screen state and kept in `SavedStateHandle` |
| Photo capture (CameraX, no ML Kit) | `photocamera`, `PhotoCamera` + `PhotoCameraState` | Called by `mobile/feature/report/ui/camera/CameraViewfinder.kt`; `PhotoCameraState` is a plain handle the screen holds to take a picture into a given file |
| Report camera, permission, photo picker and status bar effect | `mobile/feature/report/ui`, package `camera/` only | Camera permission (a copy of the scanner's handler), torch capability, system photo picker through the Activity Result API (`PickVisualMedia`), `PhotoCaptureEffects`, `LightStatusBarIconsEffect` for the dark capture overlay |
| Report photos as clean JPEGs | `mobile/feature/report/data`, `CoilPhotoEncoder` | Behind the internal interface `PhotoEncoder`; uses Android's `Bitmap` and `Canvas` |
| Sending reports in the background (WorkManager) | `mobile/feature/report/data/delivery`: `WorkManagerReportScheduler`, `ReportWorker`, the WorkManager `Configuration` from `reportDataModule`; `app`: the `Configuration.Provider` line and the manifest entry that removes WorkManager's initializer | Behind the internal interface `ReportScheduler`; all rules are in `ReportDelivery`, which knows nothing of WorkManager |
| Persistence setup | `core:database`, `core:datastore` | The libraries are KMP-capable; the modules aren't converted yet |
| HTTP engine and shell | `app` | OkHttp engine, `MainActivity`, `CarbPeekApplication` (start Koin, then `StartupTaskRunner`), splash screen (core-splashscreen, `Theme.CarbPeek.Starting`) |
| Debug tooling | `app` | LeakCanary, debug-only |
| In-app review (Play `review-ktx`) | `app`, `PlayStoreReview` | Reached only through `AppEvent.RequestStoreReview`; does nothing in debug builds |

Only `mobile/feature/scanner/ui/camera/`, `mobile/feature/report/ui/camera/` and the two camera modules (`barcodescanner`,
`photocamera`) touch the camera or the permission, so `core:designsystem` stays free of them.
`barcodescanner` and `photocamera` are the expected exceptions to "`ui` → `api`". The rest of the scanner feature (ViewModel, prototype,
factory, state, non-camera composables) follows the KMP rules like any other feature.

---

## 10. Cross-cutting conventions

- `internal` by default in `domain`, `data`, `ui` and `app`. Only `api` types, Koin modules and nav entries are public.
- Constructor injection everywhere. `KoinComponent`/`inject()` only where the framework owns the constructor
  (`Application`, `Activity`, a WorkManager worker such as `ReportWorker`).
- Work at app start is a `StartupTask` (`core:common`) that a feature's Koin module registers with
  `bind StartupTask::class`. `CarbPeekApplication` knows no feature: after `startKoin` it calls `StartupTaskRunner`,
  which runs every task in the application scope. A task does its own IO in the background and logs its own expected
  failures; an unexpected one is logged once by the runner and stops no other task.
- Nested sealed members are imported individually, so `when` branches read as bare names.
- The prototype is imported as an alias: `import ...FooStatePrototype as Prototype`.
- No comments or KDoc, except where the code would be actively misleading without them.

---

## 11. Open issues

Open issues are tracked as tasks, not listed here.

---
