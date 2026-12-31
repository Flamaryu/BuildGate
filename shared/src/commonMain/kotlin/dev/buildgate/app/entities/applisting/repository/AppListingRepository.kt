package dev.buildgate.app.entities.applisting.repository

import dev.buildgate.app.entities.applisting.model.AppBoostType
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.testerprofile.model.DeveloperProfileLookupResult
import dev.buildgate.app.entities.testerprofile.model.DeveloperShowcaseItem
import dev.buildgate.app.entities.testerprofile.model.PublicDeveloperProfile
import dev.buildgate.app.entities.testerprofile.model.SocialLinks
import dev.buildgate.app.entities.testerprofile.model.TestedApp
import dev.buildgate.app.entities.testerprofile.model.TesterRecord
import dev.buildgate.app.entities.testmission.model.TestMission
import dev.buildgate.app.shared.time.BuildGateClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

data class GraduationResult(
    val verifiedPlayTitle: String? = null,
    val notifiedTesters: Int = 0,
    val notifiedCommunity: Int = 0,
    val bonusesAwardedCount: Int = 0,
    val totalBonusKarma: Int = 0
)

data class AiPlayPacketContext(
    val appId: String? = null,
    val appTitle: String,
    val category: String,
    val shortSummary: String,
    val buildVersion: String,
    val targetDays: Int,
    val buildGateTesters: Int,
    val externalTesters: Int,
    val completedTesters: Int,
    val totalVerifiedSessions: Int,
    val missionTitles: List<String>,
    val bugCount: Int,
    val uxCount: Int,
    val ideaCount: Int,
    val fixedTitles: List<String>,
    val openCount: Int,
    val distinctDevices: List<String>
)

data class AiPolishedPacket(
    val answers: List<String>,
    val remainingToday: Int? = null
)

data class AiMissionSuggestion(
    val title: String,
    val instructions: String,
    val isRequired: Boolean = false
)

data class AiGeneratedMissions(
    val missions: List<AiMissionSuggestion>,
    val remainingToday: Int? = null
)

interface AppListingRepository {
    fun getListings(): Flow<List<AppListing>>
    /** Loads the latest from the server; on failure the current data stays. */
    suspend fun refresh() {}
    fun observeListingByIdOrPackage(idOrPackage: String): Flow<AppListing?>
    suspend fun getListingById(id: String): AppListing?
    suspend fun getListingByPackage(packageName: String): AppListing?
    suspend fun createListing(listing: AppListing): AppListing
    suspend fun updateListing(listing: AppListing): AppListing
    fun getMissionsForApp(appId: String): Flow<List<TestMission>>
    suspend fun createMission(mission: TestMission)
    suspend fun updateMission(mission: TestMission)
    suspend fun deleteMission(missionId: String)
    suspend fun toggleMissionCompletion(missionId: String)
    suspend fun spendKarmaForBoost(appId: String, boostType: AppBoostType): Result<Int>
    suspend fun uploadAppIcon(
        packageName: String,
        bytes: ByteArray,
        fileName: String,
        mimeType: String
    ): Result<String>
    suspend fun startPlayCohortClock(appId: String, externalTestersCount: Int = 0): Result<Unit>
    suspend fun markAppGraduated(
        appId: String,
        productionPlayUrl: String? = null,
        graduationNote: String? = null
    ): Result<GraduationResult>
    suspend fun updateGraduatedAppNote(
        appId: String,
        graduationNote: String? = null
    ): Result<Unit>
    /** Ends the test and pays its testers prorated Karma. */
    suspend fun closeAppTesting(appId: String): Result<Unit>
    suspend fun reopenAppForBetaTesting(
        appId: String,
        newBuildVersion: String? = null,
        targetDays: Int? = null
    ): Result<Unit>
    suspend fun polishPlayPacketWithAi(context: AiPlayPacketContext): Result<AiPolishedPacket>
    suspend fun generateQaMissionsWithAi(
        appId: String? = null,
        appTitle: String,
        category: String,
        shortSummary: String,
        buildVersion: String,
        releaseNotes: String = "",
        existingMissionTitles: List<String> = emptyList(),
        count: Int = 4
    ): Result<AiGeneratedMissions>
    suspend fun translateText(
        text: String,
        targetLang: String,
        appId: String? = null
    ): Result<String>

    suspend fun getPublicDeveloperProfile(handleOrId: String): Result<DeveloperProfileLookupResult>
    suspend fun updateDeveloperProfile(
        bio: String,
        avatarUrl: String?,
        websiteUrl: String?,
        githubUrl: String?,
        xUrl: String?,
        playDeveloperUrl: String?,
        isProfilePublic: Boolean,
        socialLinks: SocialLinks
    ): Result<DeveloperProfileLookupResult>

    /** Null when the profile is private or the server cannot answer yet. */
    suspend fun getTesterRecord(handleOrId: String): TesterRecord?
    suspend fun upsertDeveloperShowcaseItem(
        itemId: String? = null,
        title: String,
        packageName: String? = null,
        playStoreUrl: String,
        shortDescription: String,
        iconUrl: String? = null,
        screenshotUrls: List<String> = emptyList()
    ): Result<String>
    suspend fun deleteDeveloperShowcaseItem(itemId: String): Result<Unit>
    suspend fun reportDeveloperProfile(handle: String, reason: String): Result<Unit>

    /** Pins the profile's featured app. [ref] is `bg:<id>` / `ext:<id>`, or null to clear. */
    suspend fun setFeaturedPortfolioApp(ref: String?): Result<Unit>
}

class DemoAppListingRepository : AppListingRepository {

    private val sampleListings = listOf(
        AppListing(
            id = "app_1",
            ownerId = "tester_1",
            packageName = "com.mkdinteractive.shatterhorde",
            title = "Shatter Horde: Arena Survivor",
            shortSummary = "Fast-paced top-down arena survivor action game with escalating waves, build synergies, and boss encounters.",
            playStoreOptInUrl = "https://play.google.com/apps/testing/com.mkdinteractive.shatterhorde",
            googleGroupUrl = "https://groups.google.com/g/mkd-interactive",
            deepLinkScheme = null,
            currentBuildVersion = "v1.6.0",
            minVersionCode = 7L,
            targetDays = 14,
            targetTesters = 16,
            activeTestersCount = 14,
            completedTestersCount = 4,
            ownerKarmaBalance = 340,
            category = "Action · Arena Survivor",
            createdAtIso = "2026-11-12T10:00:00Z"
        ),
        AppListing(
            id = "app_2",
            ownerId = "tester_1",
            packageName = "com.cozybento.bento_puzzle",
            title = "Bento Neko",
            shortSummary = "Cozy cat-themed bento box puzzle game where you arrange adorable dishes to fit every compartment.",
            playStoreOptInUrl = "https://play.google.com/apps/testing/com.cozybento.bento_puzzle",
            googleGroupUrl = "https://groups.google.com/g/mkd-interactive",
            deepLinkScheme = null,
            currentBuildVersion = "v1.3.1",
            minVersionCode = 7L,
            targetDays = 14,
            targetTesters = 16,
            activeTestersCount = 12,
            completedTestersCount = 3,
            ownerKarmaBalance = 340,
            category = "Puzzle · Cozy",
            createdAtIso = "2026-11-14T10:00:00Z"
        ),
        AppListing(
            id = "app_3",
            ownerId = "tester_1",
            packageName = "com.spacefold.game",
            title = "Spacefold",
            shortSummary = "Sci-fi spatial game built around folding space, navigating cosmic obstacles, and mastering precision movement.",
            playStoreOptInUrl = "https://play.google.com/apps/testing/com.spacefold.game",
            googleGroupUrl = "https://groups.google.com/g/mkd-interactive",
            deepLinkScheme = null,
            currentBuildVersion = "v1.3.0",
            minVersionCode = 8L,
            targetDays = 14,
            targetTesters = 16,
            activeTestersCount = 11,
            completedTestersCount = 2,
            ownerKarmaBalance = 340,
            category = "Arcade · Sci-Fi",
            createdAtIso = "2026-11-15T10:00:00Z"
        )
    )

    private val sampleMissions = MutableStateFlow(
        listOf(
            TestMission(
                id = "m1",
                appId = "app_1",
                buildVersion = "v1.6.0",
                title = "Survive 3 Waves & Test Upgrades",
                instructions = "Start an arena run, level up at least twice, select weapon/perk upgrades, and verify HUD & frame rate stay smooth.",
                isRequired = true,
                isCompleted = false
            ),
            TestMission(
                id = "m2",
                appId = "app_1",
                buildVersion = "v1.6.0",
                title = "Pause, Resume & Audio Recovery",
                instructions = "Pause mid-wave, open the floating QA pill briefly, then resume gameplay and verify audio and wave timers recover cleanly.",
                isRequired = false,
                isCompleted = false
            ),
            TestMission(
                id = "m3",
                appId = "app_2",
                buildVersion = "v1.3.1",
                title = "Complete 2 Bento Puzzles",
                instructions = "Drag, rotate, and snap bento dishes into place across two stages and verify touch accuracy near screen edges.",
                isRequired = true,
                isCompleted = false
            ),
            TestMission(
                id = "m4",
                appId = "app_2",
                buildVersion = "v1.3.1",
                title = "Test Undo & Stage Reset",
                instructions = "Trigger undo and reset mid-puzzle to confirm pieces and animations clear without overlapping.",
                isRequired = false,
                isCompleted = false
            ),
            TestMission(
                id = "m5",
                appId = "app_3",
                buildVersion = "v1.3.0",
                title = "Play a 60s Run & Verify Controls",
                instructions = "Start a Spacefold run, test spatial folding/movement controls for at least 60 seconds, and check collision responsiveness.",
                isRequired = true,
                isCompleted = false
            ),
            TestMission(
                id = "m6",
                appId = "app_3",
                buildVersion = "v1.3.0",
                title = "Verify Menu & Retry Transitions",
                instructions = "Cycle between main menu, active run, and retry screen to ensure no UI clipping or stutter.",
                isRequired = false,
                isCompleted = false
            )
        )
    )

    private val listingsState = MutableStateFlow(sampleListings)

    override fun getListings(): Flow<List<AppListing>> =
        listingsState.map { list -> list.sortedByDescending { it.discoveryScore } }

    override fun observeListingByIdOrPackage(idOrPackage: String): Flow<AppListing?> =
        listingsState.map { list ->
            list.find { it.id == idOrPackage || it.packageName == idOrPackage }
        }

    override suspend fun getListingById(id: String): AppListing? =
        listingsState.value.find { it.id == id || it.packageName == id }

    override suspend fun getListingByPackage(packageName: String): AppListing? =
        listingsState.value.find { it.packageName == packageName }

    override suspend fun createListing(listing: AppListing): AppListing {
        val created = listing.copy(
            id = if (listing.id.isBlank()) "app_${listingsState.value.size + 1}" else listing.id,
            createdAtIso = listing.createdAtIso.ifBlank { BuildGateClock.nowIso() }
        )
        listingsState.update { listOf(created) + it }
        return created
    }

    override suspend fun updateListing(listing: AppListing): AppListing {
        listingsState.update { list ->
            list.map { existing ->
                if (existing.id == listing.id || existing.packageName == listing.packageName) {
                    existing.copy(
                        title = listing.title,
                        shortSummary = listing.shortSummary,
                        playStoreOptInUrl = listing.playStoreOptInUrl,
                        googleGroupUrl = listing.googleGroupUrl,
                        deepLinkScheme = listing.deepLinkScheme,
                        currentBuildVersion = listing.currentBuildVersion,
                        minVersionCode = listing.minVersionCode,
                        targetDays = listing.targetDays,
                        targetTesters = listing.targetTesters,
                        category = listing.category
                    )
                } else existing
            }
        }
        return listingsState.value.find { it.id == listing.id || it.packageName == listing.packageName } ?: listing
    }

    override fun getMissionsForApp(appId: String): Flow<List<TestMission>> =
        sampleMissions.map { list -> list.filter { it.appId == appId } }

    override suspend fun createMission(mission: TestMission) {
        sampleMissions.update { it + mission }
    }

    override suspend fun updateMission(mission: TestMission) {
        sampleMissions.update { list ->
            list.map { existing ->
                if (existing.id == mission.id) {
                    existing.copy(
                        title = mission.title,
                        instructions = mission.instructions,
                        buildVersion = mission.buildVersion,
                        isRequired = mission.isRequired
                    )
                } else existing
            }
        }
    }

    override suspend fun deleteMission(missionId: String) {
        sampleMissions.update { list -> list.filterNot { it.id == missionId } }
    }

    override suspend fun toggleMissionCompletion(missionId: String) {
        sampleMissions.update { list ->
            list.map { if (it.id == missionId) it.copy(isCompleted = !it.isCompleted) else it }
        }
    }

    override suspend fun spendKarmaForBoost(appId: String, boostType: AppBoostType): Result<Int> {
        val target = listingsState.value.find { it.id == appId }
            ?: return Result.failure(IllegalArgumentException("App not found"))
        if (target.ownerKarmaBalance < boostType.costKarma) {
            return Result.failure(IllegalStateException("Not enough Karma: need ${boostType.costKarma}⚡, you have ${target.ownerKarmaBalance}⚡"))
        }
        val remaining = target.ownerKarmaBalance - boostType.costKarma
        val nowIso = BuildGateClock.nowIso()
        listingsState.update { list ->
            list.map { item ->
                if (item.id == appId) {
                    when (boostType) {
                        AppBoostType.FEATURED_SPOTLIGHT -> item.copy(ownerKarmaBalance = remaining, featuredUntilIso = nowIso)
                        AppBoostType.PRIORITY_BOUNTY_POOL -> item.copy(ownerKarmaBalance = remaining, priorityBountyRemaining = item.priorityBountyRemaining + 2)
                        AppBoostType.BUILD_RETEST_PING -> item.copy(ownerKarmaBalance = remaining, retestPingUntilIso = nowIso)
                        AppBoostType.VETERAN_WAVE -> item.copy(ownerKarmaBalance = remaining, veteranWaveUntilIso = nowIso)
                    }
                } else item
            }
        }
        return Result.success(remaining)
    }

    override suspend fun uploadAppIcon(
        packageName: String,
        bytes: ByteArray,
        fileName: String,
        mimeType: String
    ): Result<String> = Result.success("demo://icon/$packageName/$fileName")

    override suspend fun startPlayCohortClock(appId: String, externalTestersCount: Int): Result<Unit> = runCatching {
        val nowIso = BuildGateClock.nowIso()
        listingsState.update { list ->
            list.map { item ->
                if (item.id == appId) {
                    item.copy(
                        cohortStartedAtIso = item.cohortStartedAtIso ?: nowIso,
                        cohortEndsAtIso = item.cohortEndsAtIso ?: nowIso,
                        externalTestersCount = externalTestersCount.coerceIn(0, 50)
                    )
                } else item
            }
        }
    }

    override suspend fun markAppGraduated(
        appId: String,
        productionPlayUrl: String?,
        graduationNote: String?
    ): Result<GraduationResult> = runCatching {
        val nowIso = BuildGateClock.nowIso()
        listingsState.update { list ->
            list.map { item ->
                if (item.id == appId) {
                    item.copy(
                        graduatedAtIso = item.graduatedAtIso ?: nowIso,
                        playVerifiedAtIso = nowIso,
                        productionPlayUrl = productionPlayUrl?.takeIf { it.isNotBlank() }
                            ?: "https://play.google.com/store/apps/details?id=${item.packageName}",
                        graduationNote = graduationNote?.takeIf { it.isNotBlank() }
                    )
                } else item
            }
        }
        GraduationResult(notifiedTesters = 12, notifiedCommunity = 25, bonusesAwardedCount = 4, totalBonusKarma = 200)
    }

    override suspend fun updateGraduatedAppNote(
        appId: String,
        graduationNote: String?
    ): Result<Unit> = runCatching {
        listingsState.update { list ->
            list.map { item ->
                if (item.id == appId) {
                    item.copy(graduationNote = graduationNote?.takeIf { it.isNotBlank() })
                } else item
            }
        }
    }

    override suspend fun closeAppTesting(appId: String): Result<Unit> = runCatching {
        listingsState.update { list ->
            list.map { if (it.id == appId) it.copy(testingClosedAtIso = BuildGateClock.nowIso()) else it }
        }
    }

    override suspend fun reopenAppForBetaTesting(
        appId: String,
        newBuildVersion: String?,
        targetDays: Int?
    ): Result<Unit> = runCatching {
        listingsState.update { list ->
            list.map { item ->
                if (item.id == appId) {
                    item.copy(
                        graduatedAtIso = null,
                        liveOnPlayAtIso = null,
                        testingClosedAtIso = null,
                        graduationNote = null,
                        cohortStartedAtIso = null,
                        cohortEndsAtIso = null,
                        currentBuildVersion = newBuildVersion?.takeIf { it.isNotBlank() } ?: item.currentBuildVersion,
                        targetDays = targetDays?.coerceIn(14, 30) ?: item.targetDays
                    )
                } else item
            }
        }
    }

    override suspend fun polishPlayPacketWithAi(context: AiPlayPacketContext): Result<AiPolishedPacket> =
        Result.failure(IllegalStateException("Sign in to a live BuildGate account to use Gemini AI Polish."))

    override suspend fun generateQaMissionsWithAi(
        appId: String?,
        appTitle: String,
        category: String,
        shortSummary: String,
        buildVersion: String,
        releaseNotes: String,
        existingMissionTitles: List<String>,
        count: Int
    ): Result<AiGeneratedMissions> = Result.success(
        AiGeneratedMissions(
            missions = listOf(
                AiMissionSuggestion(
                    title = "Test first-run onboarding & permissions",
                    instructions = "Launch $appTitle cold, step through onboarding, and verify permission prompts behave cleanly.",
                    isRequired = true
                ),
                AiMissionSuggestion(
                    title = "Verify core $category workflow end-to-end",
                    instructions = "Complete the main user flow on $buildVersion, background the app for 15s, and resume to check state persistence.",
                    isRequired = true
                ),
                AiMissionSuggestion(
                    title = "Check offline & rotation edge cases",
                    instructions = "Toggle Airplane Mode briefly and rotate the screen during active use to confirm graceful error handling.",
                    isRequired = false
                )
            ).take(count)
        )
    )

    override suspend fun translateText(
        text: String,
        targetLang: String,
        appId: String?
    ): Result<String> = Result.success(text)

    private var ownDemoProfile = PublicDeveloperProfile(
        id = "tester_1",
        username = "AlexDeveloper",
        bio = "Indie Android creator shipping cozy games & productivity tools with Kotlin Multiplatform.",
        githubUrl = "https://github.com/AlexDeveloper",
        blueskyUrl = "https://bsky.app/profile/alexdeveloper.bsky.social",
        mastodonUrl = "https://mastodon.social/@alexdeveloper",
        redditUrl = "https://www.reddit.com/user/AlexDeveloper",
        karmaPoints = 340,
        trustedScore = 4.95,
        appsPublishedCount = 3,
        appsGraduatedCount = 2,
        playVerifiedCount = 2,
        bugsTriagedCount = 14,
        testersHelpedCount = 3,
        founderNumber = 7
    )

    private fun isOwnDemoProfile(handleOrId: String): Boolean =
        handleOrId.trim().removePrefix("@").let { it.isBlank() || it.equals("AlexDeveloper", true) || it == "tester_1" }

    override suspend fun getPublicDeveloperProfile(handleOrId: String): Result<DeveloperProfileLookupResult> {
        val isOwn = isOwnDemoProfile(handleOrId)
        val handle = handleOrId.trim().removePrefix("@")
        return Result.success(
            DeveloperProfileLookupResult(
                found = true,
                isOwner = isOwn,
                profile = if (isOwn) ownDemoProfile else PublicDeveloperProfile(
                    id = "demo_$handle",
                    username = handle,
                    bio = "I test indie games on older phones and write down exactly how to break them.",
                    mastodonUrl = "https://mastodon.social/@$handle",
                    karmaPoints = 510,
                    trustedScore = 4.9,
                    testersHelpedCount = 9
                )
            )
        )
    }

    override suspend fun updateDeveloperProfile(
        bio: String,
        avatarUrl: String?,
        websiteUrl: String?,
        githubUrl: String?,
        xUrl: String?,
        playDeveloperUrl: String?,
        isProfilePublic: Boolean,
        socialLinks: SocialLinks
    ): Result<DeveloperProfileLookupResult> {
        ownDemoProfile = ownDemoProfile.copy(
            bio = bio.trim(),
            avatarUrl = avatarUrl,
            websiteUrl = websiteUrl,
            githubUrl = githubUrl,
            xUrl = xUrl,
            playDeveloperUrl = playDeveloperUrl,
            isProfilePublic = isProfilePublic,
            blueskyUrl = socialLinks.bluesky.ifBlank { null },
            mastodonUrl = socialLinks.mastodon.ifBlank { null },
            redditUrl = socialLinks.reddit?.ifBlank { null }
        )
        return getPublicDeveloperProfile("AlexDeveloper")
    }

    override suspend fun getTesterRecord(handleOrId: String): TesterRecord {
        val apps = listOf(
            TestedApp("demo_t1", "Tide Tables", "Weather", packageName = "com.demo.tides", isLive = true, days = 14, isFinished = true, bugsConfirmed = 3),
            TestedApp("demo_t2", "Pocket Budget", "Finance", packageName = "com.demo.budget", days = 14, isFinished = true, bugsConfirmed = 1),
            TestedApp("demo_t3", "Moss Garden", "Puzzle", packageName = "com.demo.moss", days = 9)
        )
        return if (isOwnDemoProfile(handleOrId)) {
            TesterRecord(bugsConfirmed = 4, bugsFixed = 3, suggestionsAccepted = 2, testsFinished = 2, testDays = 37, appsTested = 3, apps = apps)
        } else {
            TesterRecord(bugsConfirmed = 21, bugsFixed = 16, suggestionsAccepted = 6, testsFinished = 8, testDays = 126, appsTested = 9, apps = apps)
        }
    }

    override suspend fun upsertDeveloperShowcaseItem(
        itemId: String?,
        title: String,
        packageName: String?,
        playStoreUrl: String,
        shortDescription: String,
        iconUrl: String?,
        screenshotUrls: List<String>
    ): Result<String> = Result.success(itemId ?: "demo_showcase_1")

    override suspend fun deleteDeveloperShowcaseItem(itemId: String): Result<Unit> = Result.success(Unit)

    override suspend fun reportDeveloperProfile(handle: String, reason: String): Result<Unit> = Result.success(Unit)

    override suspend fun setFeaturedPortfolioApp(ref: String?): Result<Unit> = Result.success(Unit)
}
