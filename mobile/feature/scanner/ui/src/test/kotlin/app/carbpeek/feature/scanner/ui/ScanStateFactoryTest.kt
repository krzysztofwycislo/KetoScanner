package app.carbpeek.feature.scanner.ui

import app.carbpeek.core.common.AppError
import app.carbpeek.core.designsystem.component.Rating
import app.carbpeek.core.designsystem.component.ScanFrameMode
import app.carbpeek.core.designsystem.icon.AppIcons
import app.carbpeek.core.designsystem.text.UiArg
import app.carbpeek.core.designsystem.text.UiText
import app.carbpeek.core.designsystem.text.toUiText
import app.carbpeek.core.model.ProductCategory
import app.carbpeek.feature.analysis.api.model.DietRate
import app.carbpeek.feature.analysis.api.model.MacronutrientAnalysisResult
import app.carbpeek.feature.analysis.api.model.ProductAnalysis
import app.carbpeek.feature.analysis.api.model.RatingReason
import app.carbpeek.feature.history.api.model.ProductAnalysisHistoryEntry
import app.carbpeek.feature.preferences.api.model.DietMode
import app.carbpeek.feature.preferences.api.model.DietPreferences
import app.carbpeek.feature.preferences.api.model.OnboardingTip
import app.carbpeek.feature.preferences.api.model.ProfileSettings
import app.carbpeek.feature.product.api.model.Product
import app.carbpeek.feature.product.api.model.ProductNutriments
import app.carbpeek.feature.scanner.ui.state.CameraHintState
import app.carbpeek.feature.scanner.ui.state.CameraPermission
import app.carbpeek.feature.scanner.ui.state.CameraState
import app.carbpeek.feature.scanner.ui.state.FoundCardState
import app.carbpeek.feature.scanner.ui.state.NotFoundCardState
import app.carbpeek.feature.scanner.ui.state.ScanStateFactory
import app.carbpeek.feature.scanner.ui.state.TorchButtonState
import app.carbpeek.feature.scanner.ui.state.TripItemState
import kotlinx.collections.immutable.persistentListOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import app.carbpeek.feature.scanner.ui.state.ScanStatePrototype as Prototype

class ScanStateFactoryTest {

    private val factory = ScanStateFactory(ScanResources())

    @Test
    fun `when permission is unchecked or requesting then camera is hidden`() {
        assertEquals(CameraState.Hidden, camera(Prototype(cameraPermission = CameraPermission.Unchecked)))
        assertEquals(CameraState.Hidden, camera(Prototype(cameraPermission = CameraPermission.Requesting)))
    }

    @Test
    fun `when permission is granted and nothing pauses then preview is not paused`() {
        assertEquals(preview(isPaused = false), camera(granted()))
    }

    @Test
    fun `when permission is granted and scan is paused then preview is paused`() {
        assertEquals(preview(isPaused = true, frame = ScanFrameMode.Idle), camera(granted().copy(isScanPaused = true)))
    }

    @Test
    fun `when permission is granted and a search runs then preview is paused`() {
        assertEquals(
            preview(isPaused = true, frame = ScanFrameMode.Searching, hint = SEARCHING_HINT),
            camera(granted().copy(isSearching = true)),
        )
    }

    @Test
    fun `when the type sheet is open then preview shows it and is paused`() {
        assertEquals(
            preview(isPaused = true, isTypeSheetOpen = true, frame = ScanFrameMode.Idle),
            camera(granted().copy(isTypeSheetOpen = true)),
        )
    }

    @Test
    fun `when the device has no torch then torch is unavailable even if it was turned on`() {
        assertEquals(preview(torch = null), camera(granted().copy(hasTorch = false, isTorchOn = true)))
    }

    @Test
    fun `when the device has a torch then torch follows its on state`() {
        assertEquals(preview(torch = TORCH_OFF), camera(granted().copy(hasTorch = true, isTorchOn = false)))
        assertEquals(
            preview(torch = TORCH_ON, isTorchOn = true),
            camera(granted().copy(hasTorch = true, isTorchOn = true)),
        )
    }

    @Test
    fun `when the torch is off then its button is inactive and offers to turn it on`() {
        assertEquals(TORCH_OFF, torchButton(granted().copy(hasTorch = true, isTorchOn = false)))
    }

    @Test
    fun `when the torch is on then its button is active and offers to turn it off`() {
        assertEquals(TORCH_ON, torchButton(granted().copy(hasTorch = true, isTorchOn = true)))
    }

    @Test
    fun `when the device has no torch then there is no torch button and the torch stays off`() {
        val camera = assertIs<CameraState.Preview>(camera(granted().copy(hasTorch = false, isTorchOn = true)))

        assertNull(camera.torchButton)
        assertFalse(camera.isTorchOn)
    }

    @Test
    fun `when no search runs then the hint asks to aim`() {
        assertEquals(AIM_HINT, hint(granted()))
        assertEquals(AIM_HINT, hint(granted().copy(isScanPaused = true)))
        assertEquals(AIM_HINT, hint(granted().withFoundAnalysis()))
        assertEquals(AIM_HINT, hint(granted().copy(notFoundBarcode = BARCODE)))
    }

    @Test
    fun `when a search runs or a found barcode waits for its analysis then the hint says it is searching`() {
        assertEquals(SEARCHING_HINT, hint(granted().copy(isSearching = true)))
        assertEquals(SEARCHING_HINT, hint(granted().copy(foundBarcode = BARCODE)))
    }

    @Test
    fun `when the first scan hint is pending in keto mode then the hint shows the first scan texts for keto`() {
        val prototype = granted().copy(
            pendingTips = setOf(OnboardingTip.FIRST_SCAN_HINT),
            profileSettings = ProfileSettings(dietPreferences = DietPreferences(40, DietMode.KETO)),
        )

        assertEquals(FIRST_HINT_KETO, hint(prototype))
    }

    @Test
    fun `when the first scan hint is pending in low carb mode then the subtitle is for low carb`() {
        val prototype = granted().copy(
            pendingTips = setOf(OnboardingTip.FIRST_SCAN_HINT),
            profileSettings = ProfileSettings(dietPreferences = DietPreferences(100, DietMode.LOW_CARB)),
        )

        assertEquals(
            CameraHintState(
                text = UiText.Res(R.string.scan_first_hint_title),
                supportingText = UiText.Res(R.string.scan_first_hint_body_low_carb),
            ),
            hint(prototype),
        )
    }

    @Test
    fun `when the first scan hint is pending without a diet then the subtitle promises no verdict`() {
        val prototype = granted().copy(
            pendingTips = setOf(OnboardingTip.FIRST_SCAN_HINT),
            profileSettings = ProfileSettings(dietPreferences = DietPreferences.NoDiet),
        )

        assertEquals(
            CameraHintState(
                text = UiText.Res(R.string.scan_first_hint_title),
                supportingText = UiText.Res(R.string.scan_first_hint_body_no_diet),
            ),
            hint(prototype),
        )
    }

    @Test
    fun `when the first scan hint is pending without loaded preferences then the subtitle is for keto`() {
        assertEquals(FIRST_HINT_KETO, hint(granted().copy(pendingTips = setOf(OnboardingTip.FIRST_SCAN_HINT))))
    }

    @Test
    fun `when a search runs while the first scan hint is pending then the hint says it is searching`() {
        val prototype = granted().copy(pendingTips = setOf(OnboardingTip.FIRST_SCAN_HINT), isSearching = true)

        assertEquals(SEARCHING_HINT, hint(prototype))
    }

    @Test
    fun `when only the verdict tip is pending then the hint asks to aim without supporting text`() {
        assertEquals(AIM_HINT, hint(granted().copy(pendingTips = setOf(OnboardingTip.VERDICT_TIP))))
    }

    @Test
    fun `when the verdict tip is pending and a rated analysis is found then the card shows the tip`() {
        val prototype = granted().copy(
            pendingTips = setOf(OnboardingTip.VERDICT_TIP),
            foundBarcode = BARCODE,
            foundAnalysis = rated(DietRate.NOT_ADVISED, DietMode.KETO),
        )

        assertTrue(assertNotNull(factory.createFor(prototype).found).showVerdictTip)
    }

    @Test
    fun `when the verdict tip is pending and an insufficient data analysis is found then the card hides the tip`() {
        val prototype = granted().copy(
            pendingTips = setOf(OnboardingTip.VERDICT_TIP),
            foundBarcode = BARCODE,
            foundAnalysis = ProductAnalysis.InsufficientData(product),
        )

        assertFalse(assertNotNull(factory.createFor(prototype).found).showVerdictTip)
    }

    @Test
    fun `when the verdict tip is not pending then a rated card hides the tip`() {
        val prototype = granted().copy(
            pendingTips = setOf(OnboardingTip.FIRST_SCAN_HINT),
            foundBarcode = BARCODE,
            foundAnalysis = rated(DietRate.GOOD, DietMode.KETO),
        )

        assertFalse(assertNotNull(factory.createFor(prototype).found).showVerdictTip)
    }

    @Test
    fun `when the camera is granted then the not found card offers type it and scan next`() {
        val notFound = assertNotNull(factory.createFor(granted().copy(notFoundBarcode = BARCODE)).notFound)

        assertTrue(notFound.showTypeIt)
        assertEquals(UiText.Res(R.string.scan_next), notFound.dismissLabel)
    }

    @Test
    fun `when the camera is denied or needs rationale then the not found card offers close without type it`() {
        val denied = Prototype(cameraPermission = CameraPermission.Denied, notFoundBarcode = BARCODE)
        val rationale = Prototype(cameraPermission = CameraPermission.Rationale, notFoundBarcode = BARCODE)

        listOf(denied, rationale).forEach { prototype ->
            val notFound = assertNotNull(factory.createFor(prototype).notFound)
            assertFalse(notFound.showTypeIt)
            assertEquals(UiText.Res(R.string.scan_close), notFound.dismissLabel)
        }
    }

    @Test
    fun `when permission needs rationale then panel shows rationale title message and allow camera`() {
        assertEquals(
            CameraState.PermissionPanel(
                title = UiText.Res(R.string.scan_camera_permission_rationale_title),
                message = UiText.Res(R.string.scan_camera_permission_rationale),
                buttonLabel = UiText.Res(R.string.scan_camera_permission_allow),
            ),
            camera(Prototype(cameraPermission = CameraPermission.Rationale)),
        )
    }

    @Test
    fun `when permission is denied then panel shows denied title message and open settings`() {
        assertEquals(
            CameraState.PermissionPanel(
                title = UiText.Res(R.string.scan_camera_permission_denied_title),
                message = UiText.Res(R.string.scan_camera_permission_denied),
                buttonLabel = UiText.Res(R.string.scan_camera_permission_open_settings),
            ),
            camera(Prototype(cameraPermission = CameraPermission.Denied)),
        )
    }

    @Test
    fun `when searching or not then look up is disabled or enabled`() {
        assertFalse(factory.createFor(Prototype(isSearching = true)).isLookUpEnabled)
        assertTrue(factory.createFor(Prototype(isSearching = false)).isLookUpEnabled)
    }

    @Test
    fun `when the prototype has an entry error then the state shows its text`() {
        assertEquals(
            AppError.Network.toUiText(),
            factory.createFor(Prototype(entryError = AppError.Network)).entryError,
        )
        assertNull(factory.createFor(Prototype()).entryError)
    }

    @Test
    fun `when query is set then it is passed through unchanged`() {
        assertEquals(" 590 ", factory.createFor(Prototype(query = " 590 ")).query)
    }

    @Test
    fun `when a barcode is found without an analysis then look up is disabled and the preview is paused`() {
        val state = factory.createFor(granted().copy(foundBarcode = BARCODE))

        assertFalse(state.isLookUpEnabled)
        assertNull(state.found)
        assertEquals(
            preview(isPaused = true, frame = ScanFrameMode.Searching, hint = SEARCHING_HINT),
            state.camera,
        )
    }

    @Test
    fun `when nothing is found then there is no card`() {
        assertNull(factory.createFor(granted()).found)
        assertNull(factory.createFor(granted()).notFound)
    }

    @Test
    fun `when a barcode is not found then the card shows the barcode and the message and the preview is paused`() {
        val state = factory.createFor(granted().copy(notFoundBarcode = BARCODE))

        assertEquals(
            NotFoundCardState(
                barcode = UiText.Res(R.string.scan_not_found_barcode, UiArg.Text(BARCODE)),
                message = UiText.Res(R.string.scan_not_found_message),
                showTypeIt = true,
                dismissLabel = UiText.Res(R.string.scan_next),
            ),
            state.notFound,
        )
        assertNull(state.found)
        assertTrue(state.isLookUpEnabled)
        assertEquals(preview(isPaused = true, frame = ScanFrameMode.NotFound), state.camera)
    }

    @Test
    fun `when nothing blocks the scan then the frame aims`() {
        assertEquals(ScanFrameMode.Aiming, frame(granted()))
    }

    @Test
    fun `when the type sheet is open the scan is paused or resuming after an error then the frame is idle`() {
        assertEquals(ScanFrameMode.Idle, frame(granted().copy(isTypeSheetOpen = true)))
        assertEquals(ScanFrameMode.Idle, frame(granted().copy(isScanPaused = true)))
    }

    @Test
    fun `when a search runs or a found barcode waits for its analysis then the frame is searching`() {
        assertEquals(ScanFrameMode.Searching, frame(granted().copy(isSearching = true)))
        assertEquals(ScanFrameMode.Searching, frame(granted().copy(foundBarcode = BARCODE)))
    }

    @Test
    fun `when an analysis is found then the frame is found`() {
        assertEquals(ScanFrameMode.Found, frame(granted().withFoundAnalysis()))
    }

    @Test
    fun `when the scan is resuming then the frame waits the preview is paused and the hint and the trip stay`() {
        val prototype = withTrip(entry(1), preferences = DietPreferences.NoDiet).copy(isResuming = true)

        assertEquals(ScanFrameMode.Waiting, frame(prototype))
        assertEquals(AIM_HINT, hint(prototype))
        assertEquals(1, trip(prototype).size)
        assertTrue(assertIs<CameraState.Preview>(camera(prototype)).isPaused)
        assertTrue(factory.createFor(prototype).isLookUpEnabled)
    }

    @Test
    fun `when the scan is resuming then a search and a not found barcode come before the waiting frame`() {
        val resuming = granted().copy(isResuming = true)

        assertEquals(ScanFrameMode.Waiting, frame(resuming.copy(isScanPaused = true)))
        assertEquals(ScanFrameMode.Waiting, frame(resuming.copy(isTypeSheetOpen = true)))
        assertEquals(ScanFrameMode.Searching, frame(resuming.copy(isSearching = true)))
        assertEquals(ScanFrameMode.NotFound, frame(resuming.copy(notFoundBarcode = BARCODE)))
        assertEquals(ScanFrameMode.Found, frame(resuming.withFoundAnalysis()))
    }

    @Test
    fun `when a product is found without a diet then the search look stays until the page opens`() {
        listOf(
            ProductAnalysis.Unrated(product),
            ProductAnalysis.InsufficientData(product = product, hasDiet = false),
        ).forEach { analysis ->
            val state = factory.createFor(
                granted().copy(
                    foundBarcode = BARCODE,
                    foundAnalysis = analysis,
                    profileSettings = ProfileSettings(dietPreferences = DietPreferences.NoDiet),
                ),
            )

            assertNull(state.found)
            assertFalse(state.isLookUpEnabled)
            assertEquals(
                preview(isPaused = true, frame = ScanFrameMode.Searching, hint = SEARCHING_HINT),
                state.camera,
            )
        }
    }

    @Test
    fun `when a product is found with details right away then the search look stays until the page opens`() {
        listOf(
            rated(rate = DietRate.GOOD, mode = DietMode.KETO),
            ProductAnalysis.InsufficientData(product),
            ProductAnalysis.Unrated(product),
        ).forEach { analysis ->
            val state = factory.createFor(
                granted().copy(
                    foundBarcode = BARCODE,
                    foundAnalysis = analysis,
                    profileSettings = ProfileSettings(
                        dietPreferences = DietPreferences.Default,
                        opensDetailsRightAway = true,
                    ),
                ),
            )

            assertNull(state.found)
            assertFalse(state.isLookUpEnabled)
            assertEquals(
                preview(isPaused = true, frame = ScanFrameMode.Searching, hint = SEARCHING_HINT),
                state.camera,
            )
        }
    }

    @Test
    fun `when details open right away but nothing is found then the frame aims and not found keeps its card`() {
        val prototype = granted().copy(
            profileSettings = ProfileSettings(
                dietPreferences = DietPreferences.Default,
                opensDetailsRightAway = true,
            ),
        )

        assertEquals(preview(), camera(prototype))
        assertEquals(ScanFrameMode.NotFound, frame(prototype.copy(notFoundBarcode = BARCODE)))
    }

    @Test
    fun `when a barcode is not found then the frame is not found`() {
        assertEquals(ScanFrameMode.NotFound, frame(granted().copy(notFoundBarcode = BARCODE)))
    }

    @Test
    fun `when a rated analysis is found in keto mode then each rate maps to its rating title and carbs`() {
        val expected = mapOf(
            DietRate.GOOD to (Rating.Positive to R.string.scan_verdict_good_keto),
            DietRate.NEUTRAL to (Rating.Neutral to R.string.scan_verdict_neutral),
            DietRate.NOT_ADVISED to (Rating.Negative to R.string.scan_verdict_not_advised_keto),
        )
        expected.forEach { (rate, ratingAndTitle) ->
            assertEquals(
                FoundCardState(
                    name = UiText.Raw("Nutella"),
                    icon = AppIcons.Jar,
                    brand = UiText.Raw("Ferrero"),
                    rating = ratingAndTitle.first,
                    title = UiText.Res(ratingAndTitle.second),
                    detail = UiText.Res(R.string.scan_found_carbs_per_100g, UiArg.Numeric.Grams(57.5)),
                    showVerdictTip = false,
                ),
                found(rated(rate, DietMode.KETO)),
            )
        }
    }

    @Test
    fun `when a rated analysis is found in low carb mode then titles are low carb`() {
        assertEquals(
            UiText.Res(R.string.scan_verdict_good_low_carb),
            found(rated(DietRate.GOOD, DietMode.LOW_CARB))?.title,
        )
        assertEquals(
            UiText.Res(R.string.scan_verdict_neutral),
            found(rated(DietRate.NEUTRAL, DietMode.LOW_CARB))?.title,
        )
        assertEquals(
            UiText.Res(R.string.scan_verdict_not_advised_low_carb),
            found(rated(DietRate.NOT_ADVISED, DietMode.LOW_CARB))?.title,
        )
    }

    @Test
    fun `when a rated analysis has reasons then the detail shows the first reason`() {
        val reasons = listOf(
            RatingReason.HighCarbEnergyShare(1.0, DietRate.NOT_ADVISED),
            RatingReason.HighSugars(10.6, DietRate.NOT_ADVISED),
        )

        assertEquals(
            UiText.Res(R.string.scan_found_reason_carb_energy_share, UiArg.Numeric.Percent(1.0)),
            found(rated(DietRate.NOT_ADVISED, DietMode.KETO, reasons))?.detail,
        )
    }

    @Test
    fun `when a rated analysis has a reason then each reason maps to its text`() {
        val resources = ScanResources()
        val expected = mapOf(
            RatingReason.HighCarbs(13.5, DietRate.NOT_ADVISED) to
                UiText.Res(R.string.scan_found_carbs_per_100g, UiArg.Numeric.Grams(13.5)),
            RatingReason.HighCarbEnergyShare(0.8, DietRate.NEUTRAL) to
                UiText.Res(R.string.scan_found_reason_carb_energy_share, UiArg.Numeric.Percent(0.8)),
            RatingReason.LowFatAndProteinToCarbRatio(0.4, DietRate.NOT_ADVISED) to
                UiText.Res(R.string.scan_found_reason_low_fat_and_protein_to_carb_ratio),
            RatingReason.HighSugars(10.6, DietRate.NEUTRAL) to
                UiText.Res(R.string.scan_found_reason_high_sugars, UiArg.Numeric.Grams(10.6)),
            RatingReason.HighCarbsPerServing(330.0, 35.0, DietRate.NOT_ADVISED) to
                UiText.Res(
                    R.string.scan_found_reason_high_carbs_per_serving,
                    UiArg.Numeric.Grams(35.0),
                    UiArg.Numeric.Grams(330.0),
                ),
        )
        expected.forEach { (reason, text) ->
            val result = MacronutrientAnalysisResult(
                dietMode = DietMode.KETO,
                rate = reason.rate,
                reasons = listOf(reason),
                carbsPer100g = 57.5,
                dailyCarbConsumption = 40,
            )
            assertEquals(text, resources.foundDetail(result))
        }
    }

    @Test
    fun `when an analysis with insufficient data is found then the card shows unknown with the insufficient texts`() {
        assertEquals(
            FoundCardState(
                name = UiText.Raw("Nutella"),
                icon = AppIcons.Jar,
                brand = UiText.Raw("Ferrero"),
                rating = Rating.Unknown,
                title = UiText.Res(R.string.scan_verdict_insufficient_data),
                detail = UiText.Res(R.string.scan_found_insufficient_detail),
                showVerdictTip = false,
            ),
            found(ProductAnalysis.InsufficientData(product)),
        )
    }

    @Test
    fun `when a product is found without a diet then there is no card`() {
        val noDiet = ProfileSettings(dietPreferences = DietPreferences.NoDiet)

        assertNull(found(analysis = ProductAnalysis.Unrated(product), settings = noDiet))
        assertNull(
            found(
                analysis = ProductAnalysis.InsufficientData(product = product, hasDiet = false),
                settings = noDiet,
            ),
        )
    }

    @Test
    fun `when the found product has a blank name and brand then it is unnamed without a brand`() {
        val card = found(ProductAnalysis.InsufficientData(product.copy(name = " ", brand = "")))

        assertEquals(UiText.Res(R.string.scan_found_unnamed), card?.name)
        assertNull(card?.brand)
    }

    @Test
    fun `when a found analysis is shown then look up is enabled`() {
        assertTrue(
            factory.createFor(
                granted().copy(foundBarcode = BARCODE, foundAnalysis = ProductAnalysis.InsufficientData(product))
            ).isLookUpEnabled
        )
    }

    @Test
    fun `when trip entries are inside the window then each maps to an item with its category icon`() {
        val items = trip(
            withTrip(
                entry(1, rate = DietRate.GOOD, carbs = 3.6, category = ProductCategory.CHEESE),
                entry(2, name = " ", rate = DietRate.NEUTRAL, carbs = null),
                entry(3, rate = null, carbs = 1.0),
            )
        )

        assertEquals(
            listOf(
                TripItemState(
                    barcode = "barcode-1",
                    name = UiText.Raw("Name 1"),
                    icon = AppIcons.Cheese,
                    rating = Rating.Positive,
                    carbs = UiText.Res(R.string.scan_trip_carbs, UiArg.Numeric.Grams(3.6)),
                    description = UiText.Res(
                        R.string.scan_trip_verdict_with_carbs,
                        UiArg.Nested(UiText.Res(R.string.scan_verdict_good_keto)),
                        UiArg.Nested(UiText.Res(R.string.scan_found_carbs_per_100g, UiArg.Numeric.Grams(3.6))),
                    ),
                ),
                TripItemState(
                    barcode = "barcode-2",
                    name = UiText.Res(R.string.scan_found_unnamed),
                    icon = AppIcons.Bag,
                    rating = Rating.Neutral,
                    carbs = UiText.Res(R.string.scan_trip_carbs_missing),
                    description = UiText.Res(R.string.scan_verdict_neutral),
                ),
                TripItemState(
                    barcode = "barcode-3",
                    name = UiText.Raw("Name 3"),
                    icon = AppIcons.Bag,
                    rating = Rating.Unknown,
                    carbs = UiText.Res(R.string.scan_trip_carbs, UiArg.Numeric.Grams(1.0)),
                    description = UiText.Res(
                        R.string.scan_trip_verdict_with_carbs,
                        UiArg.Nested(UiText.Res(R.string.scan_verdict_insufficient_data)),
                        UiArg.Nested(UiText.Res(R.string.scan_found_carbs_per_100g, UiArg.Numeric.Grams(1.0))),
                    ),
                ),
            ),
            items,
        )
    }

    @Test
    fun `when a not advised entry is in the trip then its rating is negative`() {
        assertEquals(Rating.Negative, trip(withTrip(entry(1, rate = DietRate.NOT_ADVISED))).single().rating)
    }

    @Test
    fun `when an entry is older than the window then it is dropped and the boundary is kept`() {
        val items = trip(
            withTrip(
                entry(1, age = 1.hours),
                entry(2, age = Prototype.TRIP_WINDOW),
                entry(3, age = Prototype.TRIP_WINDOW + 1.seconds),
            )
        )

        assertEquals(listOf("barcode-1", "barcode-2"), items.map { it.barcode })
    }

    @Test
    fun `when more entries than the limit are given then at most three are shown in the given order`() {
        val items = trip(withTrip(entry(4), entry(2), entry(9), entry(1)))

        assertEquals(listOf("barcode-4", "barcode-2", "barcode-9"), items.map { it.barcode })
        assertEquals(3, Prototype.TRIP_LIMIT)
        assertEquals(3.hours, Prototype.TRIP_WINDOW)
    }

    @Test
    fun `when the type sheet is open or a found or not found barcode is set then the trip is empty`() {
        assertTrue(trip(withTrip(entry(1)).copy(isTypeSheetOpen = true)).isEmpty())
        assertTrue(trip(withTrip(entry(1)).copy(foundBarcode = BARCODE)).isEmpty())
        assertTrue(trip(withTrip(entry(1)).copy(notFoundBarcode = BARCODE)).isEmpty())
        assertTrue(
            trip(
                withTrip(entry(1)).copy(
                    foundBarcode = BARCODE,
                    foundAnalysis = ProductAnalysis.InsufficientData(product),
                )
            ).isEmpty()
        )
    }

    @Test
    fun `when the diet mode changes then the trip description follows it`() {
        val keto = DietPreferences(40, DietMode.KETO)
        val lowCarb = DietPreferences(40, DietMode.LOW_CARB)

        assertEquals(
            UiText.Res(R.string.scan_verdict_good_keto),
            trip(withTrip(entry(1, carbs = null), preferences = keto)).single().description,
        )
        assertEquals(
            UiText.Res(R.string.scan_verdict_good_low_carb),
            trip(withTrip(entry(1, carbs = null), preferences = lowCarb)).single().description,
        )
        assertEquals(
            UiText.Res(R.string.scan_verdict_not_advised_low_carb),
            trip(withTrip(entry(1, rate = DietRate.NOT_ADVISED, carbs = null), preferences = lowCarb))
                .single().description,
        )
        assertEquals(
            UiText.Res(R.string.scan_verdict_good_keto),
            trip(withTrip(entry(1, carbs = null), preferences = null)).single().description,
        )
    }

    @Test
    fun `when the rate is missing and carbs are missing then the description is not enough data`() {
        assertEquals(
            UiText.Res(R.string.scan_verdict_insufficient_data),
            trip(withTrip(entry(1, rate = null, carbs = null))).single().description,
        )
    }

    @Test
    fun `when there is no diet then trip items are grey and speak only the carbs whatever the rate`() {
        (DietRate.entries + null).forEach { rate ->
            val item = trip(
                withTrip(entry(id = 1, rate = rate, carbs = 3.6), preferences = DietPreferences.NoDiet),
            ).single()

            assertEquals(Rating.Unknown, item.rating)
            assertEquals(UiText.Res(R.string.scan_trip_carbs, UiArg.Numeric.Grams(3.6)), item.carbs)
            assertEquals(
                UiText.Res(R.string.scan_found_carbs_per_100g, UiArg.Numeric.Grams(3.6)),
                item.description,
            )
        }
    }

    @Test
    fun `when there is no diet and carbs are missing then trip items speak not enough data`() {
        (DietRate.entries + null).forEach { rate ->
            val item = trip(
                withTrip(entry(id = 1, rate = rate, carbs = null), preferences = DietPreferences.NoDiet),
            ).single()

            assertEquals(Rating.Unknown, item.rating)
            assertEquals(UiText.Res(R.string.scan_trip_carbs_missing), item.carbs)
            assertEquals(UiText.Res(R.string.scan_verdict_insufficient_data), item.description)
        }
    }

    private fun found(analysis: ProductAnalysis, settings: ProfileSettings? = null): FoundCardState? =
        factory.createFor(
            granted().copy(foundBarcode = BARCODE, foundAnalysis = analysis, profileSettings = settings),
        ).found

    private fun rated(rate: DietRate, mode: DietMode, reasons: List<RatingReason> = emptyList()) =
        ProductAnalysis.Rated(
            product = product,
            macronutrients = MacronutrientAnalysisResult(
                dietMode = mode,
                rate = rate,
                reasons = reasons,
                carbsPer100g = 57.5,
                dailyCarbConsumption = 40,
            ),
        )

    private fun granted() = Prototype(cameraPermission = CameraPermission.Granted)

    private fun Prototype.withFoundAnalysis() =
        copy(foundBarcode = BARCODE, foundAnalysis = rated(DietRate.GOOD, DietMode.KETO))

    private fun preview(
        isPaused: Boolean = false,
        torch: TorchButtonState? = null,
        isTorchOn: Boolean = false,
        isTypeSheetOpen: Boolean = false,
        frame: ScanFrameMode = ScanFrameMode.Aiming,
        hint: CameraHintState = AIM_HINT,
    ) = CameraState.Preview(
        isPaused = isPaused,
        isTorchOn = isTorchOn,
        torchButton = torch,
        isTypeSheetOpen = isTypeSheetOpen,
        trip = persistentListOf(),
        frame = frame,
        hint = hint,
    )

    private fun camera(prototype: Prototype): CameraState = factory.createFor(prototype).camera

    private fun frame(prototype: Prototype): ScanFrameMode = assertIs<CameraState.Preview>(camera(prototype)).frame

    private fun hint(prototype: Prototype): CameraHintState = assertIs<CameraState.Preview>(camera(prototype)).hint

    private fun torchButton(prototype: Prototype): TorchButtonState? =
        assertIs<CameraState.Preview>(camera(prototype)).torchButton

    private fun trip(prototype: Prototype): List<TripItemState> =
        assertIs<CameraState.Preview>(camera(prototype)).trip

    private fun withTrip(vararg entries: ProductAnalysisHistoryEntry, preferences: DietPreferences? = null) =
        granted().copy(
            tripEntries = entries.toList(),
            now = NOW,
            profileSettings = preferences?.let { ProfileSettings(dietPreferences = it) },
        )

    private fun entry(
        id: Long,
        age: Duration = 10.minutes,
        name: String = "Name $id",
        rate: DietRate? = DietRate.GOOD,
        carbs: Double? = 3.6,
        category: ProductCategory = ProductCategory.OTHER,
    ) = ProductAnalysisHistoryEntry(
        id = id,
        productName = name,
        productBarcode = "barcode-$id",
        productBrand = "Brand",
        updateTime = NOW - age,
        dietRate = rate,
        carbsPer100g = carbs,
        category = category,
    )

    private companion object {
        const val BARCODE = "590"
        val NOW = Instant.parse("2026-10-30T12:00:00Z")
        val AIM_HINT = CameraHintState(text = UiText.Res(R.string.scan_aim_hint), supportingText = null)
        val SEARCHING_HINT = CameraHintState(text = UiText.Res(R.string.scan_searching_hint), supportingText = null)
        val FIRST_HINT_KETO = CameraHintState(
            text = UiText.Res(R.string.scan_first_hint_title),
            supportingText = UiText.Res(R.string.scan_first_hint_body_keto),
        )
        val TORCH_OFF = TorchButtonState(isActive = false, contentDescription = UiText.Res(R.string.scan_torch_on))
        val TORCH_ON = TorchButtonState(isActive = true, contentDescription = UiText.Res(R.string.scan_torch_off))

        val product = Product(
            name = "Nutella",
            barcode = BARCODE,
            brand = "Ferrero",
            nutriments = ProductNutriments(null, null, null, null, null, null, null, 57.5, null, null),
            imageUrl = null,
            servingAmount = null,
            category = ProductCategory.SPREADS,
        )
    }
}
