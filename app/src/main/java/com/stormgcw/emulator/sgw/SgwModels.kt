package com.stormgcw.emulator.sgw

import android.net.Uri
import com.stormgcw.emulator.model.ConsoleSystem
import com.stormgcw.emulator.model.RomEntry
import kotlinx.serialization.Serializable
import ru.stormgames.gcw.NativeCore

enum class SgwPlatform(val platformId: Int, val label: String, val linkedGroup: String) {
    GAMECUBE(193, "Nintendo GameCube", "gc_family"),
    PANASONIC_Q(223, "Panasonic Q", "gc_family"),
    WII(202, "Nintendo Wii", "wii"),
    TRIFORCE(517, "Sega Triforce", "triforce"),
    WII_BASED(431, "Nintendo Wii Based", "wii_based");

    fun matchesFilter(entry: SgwGameEntry): Boolean =
        entry.platform == this || entry.platform.linkedGroup == linkedGroup

    fun matchesPlatform(other: SgwPlatform): Boolean =
        other == this || other.linkedGroup == linkedGroup

    fun toConsoleSystem(): ConsoleSystem = when (this) {
        GAMECUBE -> ConsoleSystem.GAMECUBE
        PANASONIC_Q -> ConsoleSystem.PANASONIC_Q
        WII -> ConsoleSystem.WII
        TRIFORCE -> ConsoleSystem.TRIFORCE
        WII_BASED -> ConsoleSystem.WII_BASED
    }

    companion object {
        fun matchesFilter(filterPlatform: SgwPlatform?, entry: SgwGameEntry): Boolean =
            filterPlatform == null || filterPlatform.matchesFilter(entry)

        fun fromPlatformId(id: Int): SgwPlatform? = entries.firstOrNull { it.platformId == id }

        fun fromConsoleSystem(system: ConsoleSystem): SgwPlatform = when (system) {
            ConsoleSystem.GAMECUBE -> GAMECUBE
            ConsoleSystem.PANASONIC_Q -> PANASONIC_Q
            ConsoleSystem.WII -> WII
            ConsoleSystem.TRIFORCE -> TRIFORCE
            ConsoleSystem.WII_BASED -> WII_BASED
        }

        fun fromNativePlatform(platform: Int): SgwPlatform = when (platform) {
            NativeCore.PLATFORM_PANASONIC_Q -> PANASONIC_Q
            NativeCore.PLATFORM_WII -> WII
            NativeCore.PLATFORM_TRIFORCE -> TRIFORCE
            NativeCore.PLATFORM_WII_BASED -> WII_BASED
            else -> GAMECUBE
        }
    }
}

enum class SgwSourceKind {
    MAIN_CATALOG,
    TRANSLATION,
}

enum class SgwEntryStatus {
    NOT_INSTALLED,
    INSTALLED,
    UPDATE_AVAILABLE,
}

data class SgwTranslationRelease(
    val id: Int,
    val gameId: Int,
    val version: String,
    val translatorTeam: String,
    val notes: String,
    val fileUrl: String,
    val fileSizeBytes: Long,
    val updatedAt: String,
    val translationType: String? = null,
    val progress: Int? = null,
    val fileName: String? = null,
    val chdSha1: String? = null,
    val md5: String? = null,
    val crc: String? = null,
)

data class SgwGameEntry(
    val id: Int,
    val title: String,
    val normalizedTitle: String,
    val platform: SgwPlatform,
    val version: String,
    val releaseYear: Int?,
    val fileSizeBytes: Long,
    val coverUrl: String?,
    val downloadUrl: String,
    val fallbackDownloadUrl: String?,
    val sourceKind: SgwSourceKind,
    val hasTranslation: Boolean = false,
    val translatorTeam: String? = null,
    val translationReleaseId: Int? = null,
    val isStormTeam: Boolean = false,
    val regions: List<String> = emptyList(),
    val codeName: String? = null,
    val serialId: String? = null,
    val translationVersion: String? = null,
    val translationType: String? = null,
    val translationProgress: Int? = null,
    val translationNotes: String? = null,
    val fallbackDownloadUrls: List<String> = emptyList(),
    val md5: String? = null,
    val crc: String? = null,
    val fileName: String? = null,
    val gameVersion: String? = null,
    val chdSha1: String? = null,
) {
    val entryKey: String
        get() = "${platform.name}_${sourceKind.name}_${id}_${translationReleaseId ?: 0}"
}

data class SgwUpdateCandidate(
    val localRom: RomEntry,
    val localVersion: String?,
    val remoteEntry: SgwGameEntry,
    val updateReason: SgwUpdateReason,
)

enum class SgwUpdateReason {
    NEWER_VERSION,
    RUSSIAN_TRANSLATION_AVAILABLE,
    TRANSLATION_UPDATE,
}

data class SgwCatalogSnapshot(
    val gamecubeGames: List<SgwGameEntry> = emptyList(),
    val panasonicQGames: List<SgwGameEntry> = emptyList(),
    val wiiGames: List<SgwGameEntry> = emptyList(),
    val triforceGames: List<SgwGameEntry> = emptyList(),
    val wiiBasedGames: List<SgwGameEntry> = emptyList(),
    val translations: List<SgwGameEntry> = emptyList(),
    val updates: List<SgwUpdateCandidate> = emptyList(),
    val fetchedAtEpochMs: Long = 0L,
    val errorMessage: String? = null,
) {
    val allMainGames: List<SgwGameEntry>
        get() = gamecubeGames + panasonicQGames + wiiGames + triforceGames + wiiBasedGames
}

data class SgwDownloadProgress(
    val entryId: Int,
    val title: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val statusText: String,
    val isCompleted: Boolean = false,
    val isError: Boolean = false,
)

data class SgwReplaceResult(
    val success: Boolean,
    val newRomUri: Uri? = null,
    val newFileName: String? = null,
    val migratedSavesCount: Int = 0,
    val migratedStatesCount: Int = 0,
    val errorMessage: String? = null,
    val httpStatusCode: Int? = null,
)

@Serializable
data class SgwInstalledMeta(
    val uriString: String = "",
    val gameId: Int = 0,
    val releaseId: Int = 0,
    val platform: SgwPlatform? = null,
    val version: String = "",
    val translationVersion: String? = null,
    val internalBuild: Int = 0,
    val md5: String? = null,
    val crc32: String? = null,
    val chdSha1: String? = null,
    val isRussian: Boolean = false,
    val isTranslated: Boolean = false,
    val isStormTeam: Boolean = false,
    val translatorTeam: String? = null,
    val fileName: String = "",
    val regions: List<String> = emptyList(),
    val installedAtEpochMs: Long = 0L,
)
