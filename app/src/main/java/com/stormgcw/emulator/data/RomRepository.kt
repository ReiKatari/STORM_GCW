package com.stormgcw.emulator.data

import com.stormgcw.emulator.utils.StormUserStorage
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.documentfile.provider.DocumentFile
import com.stormgcw.emulator.R
import com.stormgcw.emulator.StormGcwApplication
import com.stormgcw.emulator.model.RomEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import ru.stormgames.gcw.NativeCore
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

object RomRepository {
    private val ROM_EXTENSIONS = setOf("iso", "gcm", "gcz", "rvz", "ciso", "wia", "wbfs", "wad", "dol", "elf", "tgc", "chd", "m3u", "m3u8")
    private val ARCHIVE_EXTENSIONS = setOf("zip", "7z")
    private val AUTO_DISCOVERY_SUBDIRS = listOf(
        "CONSOLES/Nintendo GameCube",
        "CONSOLES/Panasonic Q",
        "CONSOLES/Nintendo Wii",
        "ARCADES/Sega Triforce",
        "ARCADES/Nintendo Wii Based",
        "GameCube",
        "Panasonic Q",
        "Wii",
        "Triforce",
        "Wii Based",
    )
    private val VALID_PLATFORMS = setOf(
        NativeCore.PLATFORM_GAMECUBE,
        NativeCore.PLATFORM_PANASONIC_Q,
        NativeCore.PLATFORM_WII,
        NativeCore.PLATFORM_TRIFORCE,
        NativeCore.PLATFORM_WII_BASED,
    )

    private val GENERIC_ROM_BASENAMES = setOf(
        "disc", "disk", "cd", "cd1", "cd2", "cd3", "cd4",
        "disc1", "disc2", "disc3", "disc4", "disc 1", "disc 2", "disc 3", "disc 4",
        "disk1", "disk2", "disk3", "disk4", "disk 1", "disk 2", "disk 3", "disk 4",
        "game", "rom", "image", "iso", "gcm", "gcz", "rvz", "ciso", "wia", "wbfs", "chd", "tgc",
        "track", "track01", "track 01", "track1", "track 1",
        "title", "boot", "eboot", "main", "start", "launch", "default", "data", "content",
    )

    private val GENERIC_PARENT_FOLDERS = setOf(
        "nintendo gamecube", "gamecube", "panasonic q", "nintendo wii", "wii",
        "sega triforce", "triforce", "nintendo wii based", "wii based",
        "roms", "games", "consoles", "arcades", "handhelds", "personal computers",
        "downloads", "download", "primary", "sdcard", "storage", "emulated", "0", "storm gcw",
        "sys", "files", "disc", "data", "code", "content", "meta",
    )

    fun isGenericRomTitle(raw: String?): Boolean {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return true
        val clean = t.substringAfterLast('/').substringAfterLast('\\')
            .lowercase()
            .replace(Regex("""\.(?:nkit\.)?(?:iso|gcm|gcz|rvz|ciso|wia|wbfs|wad|dol|elf|tgc|chd|m3u|m3u8|cue|zip|7z)$"""), "")
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (clean.isEmpty() || clean in GENERIC_ROM_BASENAMES) return true
        return Regex("""^(?:disc|disk|cd|track)\s*0*\d*$""").matches(clean)
    }

    private fun isGenericParentFolder(folder: String?): Boolean {
        val rawLow = folder?.trim()?.lowercase().orEmpty()
        val clean = rawLow.replace('_', ' ').replace(Regex("""\s+"""), " ").trim()
        return clean.isEmpty() || clean in GENERIC_PARENT_FOLDERS || rawLow in GENERIC_PARENT_FOLDERS
    }

    private fun extractParentFolderFromUri(uri: Uri, fileName: String): String? {
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            var dir: File? = File(uri.path!!).parentFile
            var steps = 0
            while (dir != null && steps < 3) {
                val n = dir.name.trim()
                if (n.isNotBlank() && !isGenericParentFolder(n)) return n
                dir = dir.parentFile
                steps++
            }
            return File(uri.path!!).parentFile?.name
        }
        val decoded = runCatching { Uri.decode(uri.lastPathSegment ?: uri.toString()) }.getOrNull().orEmpty()
        val normalized = decoded.substringAfterLast(':').replace('\\', '/')
        val parts = normalized.split('/').filter { it.isNotBlank() }
        if (parts.isEmpty()) return null
        val startIdx = if (parts.last().equals(fileName, ignoreCase = true)) parts.size - 2 else parts.size - 1
        var checked = 0
        for (idx in startIdx downTo 0) {
            if (checked >= 3) break
            val seg = parts[idx].trim()
            if (seg.isNotBlank() && !isGenericParentFolder(seg)) return seg
            checked++
        }
        return if (startIdx >= 0) parts[startIdx].takeIf { it.isNotBlank() } else null
    }

    fun resolveGenericRomTitle(
        uri: Uri,
        fileName: String,
        candidateTitle: String?,
        parentFolderHint: String? = null,
    ): String {
        val trimmedCandidate = candidateTitle?.trim().orEmpty()
        if (!isGenericRomTitle(trimmedCandidate) && !isGenericRomTitle(fileName)) {
            return trimmedCandidate
        }
        val fromHint = parentFolderHint?.trim()?.takeIf { !isGenericParentFolder(it) }
        if (fromHint != null) return fromHint
        val fromUri = extractParentFolderFromUri(uri, fileName)?.trim()?.takeIf { !isGenericParentFolder(it) }
        if (fromUri != null) return fromUri
        if (!isGenericRomTitle(trimmedCandidate)) return trimmedCandidate
        return fileName.substringBeforeLast('.').replace('_', ' ').replace(Regex("""\s+"""), " ").trim().ifBlank { fileName }
    }

    fun getDefaultFallbackRomsDir(context: Context): File =
        StormUserStorage.resolveSubdir(context, "roms")

    fun hasLocalFallbackRoms(context: Context): Boolean {
        val dir = StormUserStorage.resolveSubdir(context, "roms")
        val legacyDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "roms")
        if (legacyDir.isDirectory && legacyDir.listFiles()?.any { f -> f.isFile && f.extension.lowercase() in (ROM_EXTENSIONS + ARCHIVE_EXTENSIONS) } == true) return true
        if (!dir.isDirectory) return false
        return dir.listFiles()?.any { f ->
            f.isFile && f.extension.lowercase() in (ROM_EXTENSIONS + ARCHIVE_EXTENSIONS)
        } == true
    }

    fun getAutoDiscoveredDirs(context: Context? = null): List<File> {
        val gamesRoots = buildList {
            add(File("/storage/emulated/0/GAMES"))
            runCatching { Environment.getExternalStorageDirectory() }.getOrNull()?.let { ext ->
                add(File(ext, "GAMES"))
            }
            if (context != null) {
                com.stormgcw.emulator.utils.RemovableStorageHelper.listStorageVolumes(context).forEach { vol ->
                    vol.path?.takeIf { it.isNotBlank() }?.let { volPath ->
                        add(File(volPath, "GAMES"))
                        add(File(volPath, "ROMs"))
                        add(File(volPath, "ROMS"))
                    }
                }
            }
        }.distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }

        val out = mutableListOf<File>()
        val seenPaths = HashSet<String>()
        for (root in gamesRoots) {
            if (!root.isDirectory || !root.canRead()) continue
            for (rel in AUTO_DISCOVERY_SUBDIRS) {
                val dir = File(root, rel)
                if (dir.isDirectory && dir.canRead()) {
                    val key = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                    if (seenPaths.add(key)) {
                        out.add(dir)
                    }
                }
            }
        }
        return out
    }

    fun hasAnyScanSource(context: Context): Boolean =
        GcwPrefs.getRomFolders().isNotEmpty() ||
            hasLocalFallbackRoms(context) ||
            getAutoDiscoveredDirs(context).isNotEmpty()

    suspend fun scanFolders(context: Context, forceRescan: Boolean = false): List<RomEntry> = withContext(Dispatchers.IO) {
        val existingByUri = GcwPrefs.getCachedRoms().associateBy { it.uriString }
        val result = mutableListOf<RomEntry>()
        val folders = GcwPrefs.getRomFolders()
        val scannedLocalDirKeys = HashSet<String>()

        for (folderStr in folders) {
            val treeUri = runCatching { Uri.parse(folderStr) }.getOrNull() ?: continue
            if (treeUri.scheme == "file") {
                val dir = treeUri.path?.let { File(it) } ?: continue
                if (dir.isDirectory && dir.canRead()) {
                    val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
                    if (scannedLocalDirKeys.add(canonical)) {
                        scanLocalDir(context, dir, existingByUri, result, depth = 0, forceRescan = forceRescan)
                    }
                }
                continue
            }
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: continue
            if (!rootDoc.exists() || !rootDoc.isDirectory) continue
            scanDocumentDir(
                context = context,
                dir = rootDoc,
                existingByUri = existingByUri,
                out = result,
                depth = 0,
                forceRescan = forceRescan,
            )
        }

        val userRomsDir = StormUserStorage.resolveSubdir(context, "roms")
        if (userRomsDir.isDirectory && userRomsDir.canRead()) {
            val canonical = runCatching { userRomsDir.canonicalPath }.getOrDefault(userRomsDir.absolutePath)
            if (scannedLocalDirKeys.add(canonical)) {
                scanLocalDir(context, userRomsDir, existingByUri, result, depth = 0, forceRescan = forceRescan)
            }
        }
        val fallbackDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "roms")
        if (fallbackDir.isDirectory && fallbackDir.canRead()) {
            val canonical = runCatching { fallbackDir.canonicalPath }.getOrDefault(fallbackDir.absolutePath)
            if (scannedLocalDirKeys.add(canonical)) {
                scanLocalDir(context, fallbackDir, existingByUri, result, depth = 0, forceRescan = forceRescan)
            }
        }

        for (autoDir in getAutoDiscoveredDirs(context)) {
            val canonical = runCatching { autoDir.canonicalPath }.getOrDefault(autoDir.absolutePath)
            if (scannedLocalDirKeys.add(canonical)) {
                scanLocalDir(context, autoDir, existingByUri, result, depth = 0, forceRescan = forceRescan)
            }
        }

        val seenUris = HashSet<String>(result.size)
        val seenPhysicalKeys = HashSet<String>(result.size)
        val deduped = ArrayList<RomEntry>(result.size)
        for (entry in result) {
            if (!seenUris.add(entry.uriString)) continue
            val physicalKey = resolvePhysicalPathKey(entry.uriString)
            if (physicalKey != null && !seenPhysicalKeys.add(physicalKey)) continue
            deduped.add(entry)
        }
        GcwPrefs.saveCachedRoms(deduped)
        deduped
    }

    private fun resolvePhysicalPathKey(uriString: String): String? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        if (uri.scheme == "file") {
            val p = uri.path ?: return null
            return runCatching { File(p).canonicalPath }.getOrDefault(p)
        }
        if (uri.scheme == "content" && uri.authority == "com.android.externalstorage.documents") {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
            if (docId.startsWith("primary:")) {
                val rel = docId.removePrefix("primary:").trimStart('/')
                val f = File("/storage/emulated/0", rel)
                return runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
            }
        }
        return null
    }

    private fun parseM3uReferencedFiles(text: String): Set<String> {
        val out = HashSet<String>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val base = line.replace('\\', '/').substringAfterLast('/').lowercase()
            if (base.isNotEmpty()) out.add(base)
        }
        return out
    }

    private fun scanLocalDir(
        context: Context,
        dir: File,
        existingByUri: Map<String, RomEntry>,
        out: MutableList<RomEntry>,
        depth: Int,
        forceRescan: Boolean,
    ) {
        if (depth > 8) return
        val children = dir.listFiles() ?: return
        val files = children.filter { it.isFile }
        val dirs = children.filter { it.isDirectory }
        val m3uReferenced = HashSet<String>()
        for (f in files) {
            val fExt = f.extension.lowercase()
            if (fExt == "m3u" || fExt == "m3u8") {
                val txt = runCatching { f.readText() }.getOrNull() ?: continue
                m3uReferenced.addAll(parseM3uReferencedFiles(txt))
            }
        }
        for (sub in dirs) {
            scanLocalDir(context, sub, existingByUri, out, depth + 1, forceRescan)
        }
        for (child in files) {
            val name = child.name
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in ROM_EXTENSIONS && ext !in ARCHIVE_EXTENSIONS) continue
            if (ext != "m3u" && ext != "m3u8" && name.lowercase() in m3uReferenced) continue
            val uri = Uri.fromFile(child)
            val uriStr = uri.toString()
            val isArchive = ext in ARCHIVE_EXTENSIONS
            val childSize = child.length()
            val prev = existingByUri[uriStr]
            if (!forceRescan && prev != null && prev.platform in VALID_PLATFORMS && prev.md5.isNotBlank() && !isGenericRomTitle(prev.internalTitle) && (isArchive || childSize <= 0L || prev.romSize == childSize)) {
                out.add(prev)
                continue
            }
            val inspected = inspectUri(context, uri, name, folderHint = dir.name)?.let { fresh ->
                if (prev != null) {
                    fresh.copy(
                        isFavorite = prev.isFavorite,
                        coreOverride = prev.coreOverride,
                        softPatchUri = prev.softPatchUri,
                        customName = prev.customName,
                        lastPlayedEpochMs = prev.lastPlayedEpochMs,
                        totalPlaySeconds = prev.totalPlaySeconds,
                    )
                } else {
                    fresh
                }
            }
            if (inspected != null) {
                out.add(inspected)
            }
        }
    }

    private fun scanDocumentDir(
        context: Context,
        dir: DocumentFile,
        existingByUri: Map<String, RomEntry>,
        out: MutableList<RomEntry>,
        depth: Int,
        forceRescan: Boolean,
    ) {
        if (depth > 8) return
        val children = dir.listFiles()
        val namedFiles = ArrayList<Pair<DocumentFile, String>>()
        val namedDirs = ArrayList<DocumentFile>()
        val m3uReferenced = HashSet<String>()
        for (child in children) {
            val childName = child.name ?: continue
            if (child.isDirectory) {
                namedDirs.add(child)
            } else {
                namedFiles.add(child to childName)
                val cExt = childName.substringAfterLast('.', "").lowercase()
                if (cExt == "m3u" || cExt == "m3u8") {
                    val txt = runCatching {
                        context.contentResolver.openInputStream(child.uri)?.use { readUpTo(it, 65536).toString(Charsets.UTF_8) }
                    }.getOrNull()
                    if (!txt.isNullOrBlank()) m3uReferenced.addAll(parseM3uReferencedFiles(txt))
                }
            }
        }
        for (sub in namedDirs) {
            scanDocumentDir(context, sub, existingByUri, out, depth + 1, forceRescan)
        }
        for ((child, childName) in namedFiles) {
            val ext = childName.substringAfterLast('.', "").lowercase()
            if (ext !in ROM_EXTENSIONS && ext !in ARCHIVE_EXTENSIONS) continue
            if (ext != "m3u" && ext != "m3u8" && childName.lowercase() in m3uReferenced) continue

            val uriStr = child.uri.toString()
            val isArchive = ext in ARCHIVE_EXTENSIONS
            val childSize = child.length()
            val prev = existingByUri[uriStr]
            if (!forceRescan && prev != null && prev.platform in VALID_PLATFORMS && prev.md5.isNotBlank() && !isGenericRomTitle(prev.internalTitle) && (isArchive || childSize <= 0L || prev.romSize == childSize)) {
                out.add(prev)
                continue
            }

            val inspected = inspectUri(context, child.uri, childName, folderHint = dir.name)?.let { fresh ->
                if (prev != null) {
                    fresh.copy(
                        isFavorite = prev.isFavorite,
                        coreOverride = prev.coreOverride,
                        softPatchUri = prev.softPatchUri,
                        customName = prev.customName,
                        lastPlayedEpochMs = prev.lastPlayedEpochMs,
                        totalPlaySeconds = prev.totalPlaySeconds,
                    )
                } else {
                    fresh
                }
            }
            if (inspected != null) {
                out.add(inspected)
            }
        }
    }

    fun inspectUri(
        context: Context,
        uri: Uri,
        fileNameHint: String? = null,
        folderHint: String? = null,
    ): RomEntry? {
        val name = fileNameHint ?: resolveFileName(context, uri)
        val ext = name.substringAfterLast('.', "").lowercase()
        val totalSize = if (uri.scheme == "file") {
            uri.path?.let { File(it).length() } ?: 0L
        } else {
            DocumentFile.fromSingleUri(context, uri)?.length() ?: 0L
        }
        val headBytesPair = runCatching { extractRomHeadBytes(context, uri, name, ext) }.getOrNull() ?: return null
        val (bytes, innerName, archiveUncompSize) = headBytesPair
        val baseHint = uri.path?.takeIf { it.isNotBlank() } ?: folderHint?.takeIf { it.isNotBlank() } ?: ""
        val fullHint = listOfNotNull(
            folderHint?.takeIf { it.isNotBlank() && !baseHint.contains(it, ignoreCase = true) },
            baseHint.takeIf { it.isNotBlank() },
            innerName,
        ).joinToString("/")
        val info = NativeCore.inspectRomBuffer(bytes, fullHint) ?: return null
        if (info.platform == NativeCore.PLATFORM_NONE) return null

        val effectiveSize = if (archiveUncompSize > 0L) archiveUncompSize else if (totalSize > 0L) totalSize else info.romSize
        val resolvedTitle = resolveGenericRomTitle(
            uri = uri,
            fileName = name,
            candidateTitle = info.title,
            parentFolderHint = folderHint,
        )
        return RomEntry(
            uriString = uri.toString(),
            fileName = name,
            internalTitle = resolvedTitle,
            platform = info.platform,
            gameCode = info.gameCode,
            region = resolveNormalizedRomRegion(info.region, name),
            crc32 = info.crc32,
            md5 = info.md5,
            romSize = effectiveSize,
            hwFlags = info.hwFlags,
            discNumber = info.discNumber,
            romFormat = info.romFormat,
        )
    }

    fun resolveFileName(context: Context, uri: Uri): String {
        DocumentFile.fromSingleUri(context, uri)?.name?.let { return it }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "game.iso"
    }

    suspend fun materializeRomToCache(context: Context, rom: RomEntry): File? = withContext(Dispatchers.IO) {
        val uri = Uri.parse(rom.uriString)
        val ext = rom.fileName.substringAfterLast('.', "").lowercase()
        if (uri.scheme == "file" && ext !in ARCHIVE_EXTENSIONS) {
            val f = uri.path?.let { File(it) }
            if (f != null && f.isFile && f.canRead()) return@withContext f
        }
        if (ext !in ARCHIVE_EXTENSIONS && uri.scheme == "content" && uri.authority == "com.android.externalstorage.documents") {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
            if (docId != null && docId.startsWith("primary:")) {
                val rel = docId.removePrefix("primary:").trimStart('/')
                val direct = File("/storage/emulated/0", rel)
                if (direct.isFile && direct.canRead()) return@withContext direct
            }
        }
        val cacheDir = File(context.cacheDir, "active_roms").apply { mkdirs() }
        if (ext in ARCHIVE_EXTENSIONS) {
            return@withContext runCatching {
                extractArchiveToCache(context, uri, rom.fileName, ext, cacheDir)
            }.onFailure { t ->
                android.util.Log.e("StormGcwBoot", "extractArchiveToCache threw for ${rom.fileName} ($uri): ${t.message}", t)
            }.getOrNull().also { res ->
                if (res == null) {
                    android.util.Log.e("StormGcwBoot", "extractArchiveToCache returned null for ${rom.fileName} ($uri)")
                }
            }
        }
        val safeName = rom.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val outFile = File(cacheDir, safeName)
        if (outFile.isFile && rom.romSize > 0L && outFile.length() == rom.romSize) {
            return@withContext outFile
        }
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output, bufferSize = 65536) }
            } ?: return@withContext null
            outFile
        }.getOrNull()
    }

    suspend fun materializeUriToCache(context: Context, uri: Uri, prefix: String): File? = withContext(Dispatchers.IO) {
        val name = resolveFileName(context, uri).replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dir = File(context.cacheDir, prefix).apply { mkdirs() }
        val outFile = File(dir, name)
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output, bufferSize = 65536) }
            } ?: return@withContext null
            outFile
        }.getOrNull()
    }

    private fun readUpTo(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val buf = ByteArray(maxBytes)
        var off = 0
        while (off < maxBytes) {
            val rd = stream.read(buf, off, maxBytes - off)
            if (rd <= 0) break
            off += rd
        }
        return if (off == maxBytes) buf else buf.copyOf(off)
    }

    private data class HeadProbeResult(
        val bytes: ByteArray,
        val innerName: String,
        val uncompressedSize: Long = 0L,
    )

    private fun resolveDirectReadableFile(uri: Uri): File? {
        if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
            return File(uri.path!!).takeIf { it.isFile && it.canRead() }
        }
        if (uri.scheme == "content" && uri.authority == "com.android.externalstorage.documents") {
            val docId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
            if (docId.startsWith("primary:")) {
                val rel = docId.removePrefix("primary:").trimStart('/')
                return File("/storage/emulated/0", rel).takeIf { it.isFile && it.canRead() }
            }
        }
        return null
    }

    private fun shortUriHash(uri: Uri): String {
        val md = MessageDigest.getInstance("SHA-1").digest(uri.toString().toByteArray())
        return md.take(4).joinToString("") { "%02x".format(it) }
    }

    private fun extractRomHeadBytes(context: Context, uri: Uri, name: String, ext: String): HeadProbeResult? {
        val headMax = 65536
        if (ext == "zip") {
            val directZip = resolveDirectReadableFile(uri)
            if (directZip != null) {
                runCatching {
                    java.util.zip.ZipFile(directZip).use { zf ->
                        for (entry in zf.entries()) {
                            if (entry.isDirectory) continue
                            val inner = entry.name.replace('\\', '/').substringAfterLast('/')
                            val eExt = inner.substringAfterLast('.', "").lowercase()
                            if (eExt in ROM_EXTENSIONS) {
                                val head = zf.getInputStream(entry).use { readUpTo(it, headMax) }
                                return HeadProbeResult(
                                    bytes = head,
                                    innerName = inner,
                                    uncompressedSize = entry.size.coerceAtLeast(0L),
                                )
                            }
                        }
                    }
                }.onFailure { /* fall back to ZipInputStream below */ }
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val inner = entry.name.replace('\\', '/').substringAfterLast('/')
                        val eExt = inner.substringAfterLast('.', "").lowercase()
                        if (eExt in ROM_EXTENSIONS) {
                            return HeadProbeResult(
                                bytes = readUpTo(zis, headMax),
                                innerName = inner,
                                uncompressedSize = entry.size.coerceAtLeast(0L),
                            )
                        }
                    }
                }
            }
            return null
        }

        if (ext == "7z") {
            val tmpArchive = File.createTempFile("storm_gcw_", ".7z", context.cacheDir)
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tmpArchive).use { output -> input.copyTo(output, bufferSize = 65536) }
                } ?: return null
                SevenZFile.builder().setFile(tmpArchive).get().use { sz ->
                    while (true) {
                        val entry = sz.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val eExt = entry.name.substringAfterLast('.', "").lowercase()
                        if (eExt in ROM_EXTENSIONS) {
                            val toRead = minOf(entry.size, headMax.toLong()).toInt().coerceAtLeast(1)
                            val bytes = ByteArray(toRead)
                            var offset = 0
                            while (offset < bytes.size) {
                                val rd = sz.read(bytes, offset, bytes.size - offset)
                                if (rd <= 0) break
                                offset += rd
                            }
                            return HeadProbeResult(
                                bytes = if (offset == bytes.size) bytes else bytes.copyOf(offset),
                                innerName = entry.name.substringAfterLast('/'),
                                uncompressedSize = entry.size.coerceAtLeast(0L),
                            )
                        }
                    }
                }
            } finally {
                tmpArchive.delete()
            }
            return null
        }

        val bytes = context.contentResolver.openInputStream(uri)?.use { readUpTo(it, headMax) } ?: return null
        return HeadProbeResult(bytes, name, 0L)
    }

    private fun extractArchiveToCache(context: Context, uri: Uri, name: String, ext: String, cacheDir: File): File? {
        val uriPrefix = shortUriHash(uri)
        if (ext == "zip") {
            val directZip = resolveDirectReadableFile(uri)
            if (directZip != null) {
                val fromZipFile = runCatching {
                    java.util.zip.ZipFile(directZip).use { zf ->
                        for (entry in zf.entries()) {
                            if (entry.isDirectory) continue
                            val inner = entry.name.replace('\\', '/').substringAfterLast('/')
                            val eExt = inner.substringAfterLast('.', "").lowercase()
                            if (eExt in ROM_EXTENSIONS) {
                                val safeName = "${uriPrefix}_${inner.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
                                val outFile = File(cacheDir, safeName)
                                val expectedSize = entry.size
                                if (outFile.isFile && expectedSize > 0L && outFile.length() == expectedSize) {
                                    return@use outFile
                                }
                                if (expectedSize > 0L && cacheDir.usableSpace in 1L..(expectedSize + 64L * 1024L * 1024L)) {
                                    android.util.Log.e("StormGcwBoot", "Not enough space for $inner ($expectedSize bytes, free=${cacheDir.usableSpace})")
                                    return@use null
                                }
                                val tmpFile = File(cacheDir, "$safeName.tmp")
                                try {
                                    zf.getInputStream(entry).use { input ->
                                        FileOutputStream(tmpFile).use { output -> input.copyTo(output, bufferSize = 262144) }
                                    }
                                    if (outFile.exists()) outFile.delete()
                                    return@use if (tmpFile.renameTo(outFile)) outFile else {
                                        tmpFile.copyTo(outFile, overwrite = true)
                                        tmpFile.delete()
                                        outFile
                                    }
                                } catch (t: Throwable) {
                                    tmpFile.delete()
                                    throw t
                                }
                            }
                        }
                        null
                    }
                }.onFailure { t ->
                    android.util.Log.e("StormGcwBoot", "ZipFile failed for $directZip: ${t.message}", t)
                }.getOrNull()
                if (fromZipFile != null) return fromZipFile
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val inner = entry.name.replace('\\', '/').substringAfterLast('/')
                        val eExt = inner.substringAfterLast('.', "").lowercase()
                        if (eExt in ROM_EXTENSIONS) {
                            val safeName = "${uriPrefix}_${inner.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
                            val outFile = File(cacheDir, safeName)
                            val expectedSize = entry.size
                            if (outFile.isFile && expectedSize > 0L && outFile.length() == expectedSize) {
                                return outFile
                            }
                            if (expectedSize > 0L && cacheDir.usableSpace in 1L..(expectedSize + 64L * 1024L * 1024L)) {
                                return null
                            }
                            val tmpFile = File(cacheDir, "$safeName.tmp")
                            return try {
                                FileOutputStream(tmpFile).use { output -> zis.copyTo(output, bufferSize = 262144) }
                                if (outFile.exists()) outFile.delete()
                                if (tmpFile.renameTo(outFile)) outFile else {
                                    tmpFile.copyTo(outFile, overwrite = true)
                                    tmpFile.delete()
                                    outFile
                                }
                            } catch (_: Throwable) {
                                tmpFile.delete()
                                null
                            }
                        }
                    }
                }
            }
            return null
        }
        if (ext == "7z") {
            val direct7z = resolveDirectReadableFile(uri)
            val tmpArchive = if (direct7z == null) File.createTempFile("storm_gcw_", ".7z", context.cacheDir) else null
            try {
                val archiveFile = if (direct7z != null) {
                    direct7z
                } else {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tmpArchive!!).use { output -> input.copyTo(output, bufferSize = 262144) }
                    } ?: return null
                    tmpArchive!!
                }
                SevenZFile.builder().setFile(archiveFile).get().use { sz ->
                    while (true) {
                        val entry = sz.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val inner = entry.name.replace('\\', '/').substringAfterLast('/')
                        val eExt = inner.substringAfterLast('.', "").lowercase()
                        if (eExt in ROM_EXTENSIONS) {
                            val safeName = "${uriPrefix}_${inner.replace(Regex("[^A-Za-z0-9._-]"), "_")}"
                            val outFile = File(cacheDir, safeName)
                            val expectedSize = entry.size
                            if (outFile.isFile && expectedSize > 0L && outFile.length() == expectedSize) {
                                return outFile
                            }
                            if (expectedSize > 0L && cacheDir.usableSpace in 1L..(expectedSize + 64L * 1024L * 1024L)) {
                                return null
                            }
                            val tmpFile = File(cacheDir, "$safeName.tmp")
                            return try {
                                FileOutputStream(tmpFile).use { output ->
                                    val buf = ByteArray(262144)
                                    while (true) {
                                        val rd = sz.read(buf)
                                        if (rd <= 0) break
                                        output.write(buf, 0, rd)
                                    }
                                }
                                if (outFile.exists()) outFile.delete()
                                if (tmpFile.renameTo(outFile)) outFile else {
                                    tmpFile.copyTo(outFile, overwrite = true)
                                    tmpFile.delete()
                                    outFile
                                }
                            } catch (_: Throwable) {
                                tmpFile.delete()
                                null
                            }
                        }
                    }
                }
            } finally {
                tmpArchive?.delete()
            }
        }
        return null
    }

    fun getRomStorageKey(rom: RomEntry): String {
        val seed = if (rom.md5.isNotBlank()) rom.md5 else rom.uriString
        val md = MessageDigest.getInstance("SHA-1").digest(seed.toByteArray())
        return md.take(12).joinToString("") { "%02x".format(it) }
    }

    fun getSaveDir(context: Context): File =
        StormUserStorage.resolveSubdir(context, "saves")

    fun getStateDir(context: Context): File =
        StormUserStorage.resolveSubdir(context, "states")

    fun getSramFile(context: Context, rom: RomEntry): File =
        File(getSaveDir(context), "${getRomStorageKey(rom)}.sav")

    fun getStateFile(context: Context, rom: RomEntry, slot: Int): File =
        File(getStateDir(context), "${getRomStorageKey(rom)}_slot$slot.ss")

    fun getStateThumbFile(context: Context, rom: RomEntry, slot: Int): File =
        File(getStateDir(context), "${getRomStorageKey(rom)}_slot$slot.png")

    suspend fun deleteRomFromDevice(context: Context, rom: RomEntry): Boolean = withContext(Dispatchers.IO) {
        if (rom.isCloudSgw) return@withContext false
        val uri = runCatching { Uri.parse(rom.uriString) }.getOrNull() ?: return@withContext false
        val deleted = com.stormgcw.emulator.sgw.RomFileReplacementManager.deleteDocumentSafely(context, uri)
        if (deleted) {
            val remaining = GcwPrefs.getCachedRoms().filterNot { it.uriString == rom.uriString }
            GcwPrefs.saveCachedRoms(remaining)
            GcwPrefs.removeSgwInstalledMeta(rom.uriString)
        }
        deleted
    }

    fun updateRomInCache(uriString: String, transform: (RomEntry) -> RomEntry): List<RomEntry> {
        val current = GcwPrefs.getCachedRoms()
        val updated = current.map { entry ->
            if (entry.uriString == uriString) transform(entry) else entry
        }
        GcwPrefs.saveCachedRoms(updated)
        return updated
    }

    @StringRes
    fun regionRes(rawRegion: String): Int? = when (rawRegion.trim().lowercase()) {
        "usa", "us", "u" -> R.string.region_usa
        "europe", "eur", "eu", "e" -> R.string.region_europe
        "japan", "jpn", "jp", "j" -> R.string.region_japan
        "russia", "rus", "ru" -> R.string.region_russia
        "world", "ww", "wld", "w" -> R.string.region_world
        else -> null
    }

    private fun canonicalRegionCode(rawRegion: String): String = when (rawRegion.trim().uppercase()) {
        "USA", "US", "U" -> "USA"
        "EUROPE", "EUR", "EU", "E" -> "EUR"
        "JAPAN", "JPN", "JP", "J" -> "JPN"
        "RUSSIA", "RUS", "RU", "R" -> "RUS"
        "KOREA", "KOR", "KR" -> "KOR"
        "CHINA", "CHN", "CN" -> "CHN"
        "GERMANY", "GER", "DE" -> "GER"
        "FRANCE", "FRA", "FR" -> "FRA"
        "ITALY", "ITA", "IT" -> "ITA"
        "SPAIN", "SPA", "ES" -> "SPA"
        "AUSTRALIA", "AUS", "AU" -> "AUS"
        "TAIWAN", "TWN", "TW" -> "TWN"
        "BRAZIL", "BRA", "BR" -> "BRA"
        "WORLD", "WW", "WLD", "W", "" -> "WW"
        else -> rawRegion.trim().uppercase()
    }

    fun localizeRegion(rawRegion: String): String {
        val resId = regionRes(rawRegion)
        return if (resId != null) StormGcwApplication.appString(resId) else canonicalRegionCode(rawRegion)
    }

    @Composable
    fun localizedRegion(rawRegion: String): String {
        val resId = regionRes(rawRegion)
        return if (resId != null) stringResource(resId) else canonicalRegionCode(rawRegion)
    }

    internal fun resolveNormalizedRomRegion(headerRegion: String, fileName: String): String {
        val u = fileName.uppercase()
        if ("[RUS]" in u || "[M. RUS]" in u || "(RU)" in u || "[RU]" in u || "(RUSSIA)" in u) {
            return "RUS"
        }
        val clean = headerRegion.trim()
        if (clean.isBlank() || clean.equals("WW", ignoreCase = true) ||
            clean.equals("WLD", ignoreCase = true) || clean.equals("World", ignoreCase = true)
        ) {
            return detectRegionFallback(fileName)
        }
        return clean
    }

    private fun detectRegionFallback(fileName: String): String {
        val u = fileName.uppercase()
        return when {
            "[RUS]" in u || "[M. RUS]" in u || "(RU)" in u || "[RU]" in u || "(RUS" in u || "(RUSSIA" in u -> "RUS"
            "(USA" in u || "(U)" in u || "[U]" in u || "[US]" in u -> "USA"
            "(EUR" in u || "(E)" in u || "[E]" in u || "[EU]" in u || "(EUROPE" in u -> "EUR"
            "(JPN" in u || "(JAPAN" in u || "(J)" in u || "[J]" in u || "[JP]" in u -> "JPN"
            "(AUS" in u || "(AUSTRALIA" in u || "(A)" in u -> "AUS"
            "(GER" in u || "(GERMANY" in u -> "GER"
            "(FRA" in u || "(FRANCE" in u -> "FRA"
            "(ITA" in u || "(ITALY" in u -> "ITA"
            "(SPA" in u || "(SPAIN" in u -> "SPA"
            else -> "WW"
        }
    }
}
