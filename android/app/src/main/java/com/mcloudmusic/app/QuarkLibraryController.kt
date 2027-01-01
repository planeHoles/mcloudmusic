package com.mcloudmusic.app

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Persists only metadata (never a cookie or direct link) for instant startup. */
object QuarkIndexStore {
    private const val LEGACY_FILE_NAME = "quark-index.json"
    private const val PREFIX = "quark-index-"

    private fun fileFor(context: Context, rootFid: String): File =
        File(context.filesDir, "$PREFIX${folderCacheKey(rootFid)}.json")

    private fun read(file: File): QuarkIndex? {
        if (!file.isFile || file.length() <= 0L) return null
        return parseQuarkIndex(runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null)
    }

    fun load(context: Context, expectedRootFid: String): QuarkIndex? {
        val fid = expectedRootFid.trim()
        if (fid.isEmpty()) return null
        val own = read(fileFor(context, fid))
        if (own != null && own.rootFid == fid) return own
        // Migrate the pre-v0.10 single-root cache into the per-folder store.
        val legacy = read(File(context.filesDir, LEGACY_FILE_NAME))
        if (legacy != null && legacy.rootFid == fid) {
            runCatching { save(context, legacy) }
            return legacy
        }
        return null
    }

    fun save(context: Context, index: QuarkIndex) {
        val dir = context.filesDir
        dir.mkdirs()
        val target = fileFor(context, index.rootFid)
        val tmp = File(dir, "${target.name}.tmp")
        tmp.writeText(index.toJson(), Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(index.toJson(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun clearForFid(context: Context, rootFid: String) {
        val target = fileFor(context, rootFid)
        target.delete()
        File(context.filesDir, "${target.name}.tmp").delete()
    }

    fun clear(context: Context) {
        context.filesDir.listFiles()?.forEach { file ->
            val name = file.name
            if (name == LEGACY_FILE_NAME || name == "$LEGACY_FILE_NAME.tmp" ||
                (name.startsWith(PREFIX) && (name.endsWith(".json") || name.endsWith(".json.tmp")))
            ) {
                file.delete()
            }
        }
    }
}

object QuarkScanner {
    private data class FolderNode(
        val fid: String,
        val name: String,
        val path: List<String>,
    )

    /**
     * Breadth-first scan with a small concurrent batch. Each artist/album
     * folder is listed once, paginated completely, and its sibling `cover.*`
     * and `.lrc` files are attached to the audio files in that folder.
     */
    suspend fun scan(
        cookie: String,
        rootFid: String,
        rootName: String,
        client: QuarkClient = QuarkRuntime.client,
        concurrency: Int = 6,
        pageSize: Int = QuarkClient.DEFAULT_PAGE_SIZE,
        maxFolders: Int = 4000,
        maxTracks: Int = 12000,
        clock: () -> Long = { System.currentTimeMillis() },
        onProgress: (QuarkScanProgress) -> Unit = {},
    ): QuarkIndex = coroutineScope {
        val tracks = mutableListOf<Song>()
        val visited = mutableSetOf<String>()
        val queue = ArrayDeque<FolderNode>()
        val start = FolderNode(rootFid, rootName, emptyList())
        visited.add(rootFid)
        queue.add(start)
        var foldersScanned = 0
        var failedFolders = 0
        var incomplete = false
        var lastError: String = ""
        var hitLimit = false
        val listeners = onProgress

        fun publish(current: String) {
            listeners(
                QuarkScanProgress(
                    foldersScanned = foldersScanned,
                    foldersQueued = foldersScanned + queue.size,
                    tracks = tracks.size,
                    failedFolders = failedFolders,
                    currentFolder = current,
                ),
            )
        }

        publish(rootName)

        while (queue.isNotEmpty() && foldersScanned < maxFolders && tracks.size < maxTracks) {
            currentCoroutineContext().ensureActive()
            val batch = mutableListOf<FolderNode>()
            while (batch.size < concurrency && queue.isNotEmpty()) {
                batch.add(queue.removeFirst())
            }
            val results = batch.map { node ->
                async {
                    val outcome = try {
                        Result.success(client.listFolderBlocking(cookie, node.fid, pageSize))
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        Result.failure(error)
                    }
                    node to outcome
                }
            }.awaitAll()

            for ((node, outcome) in results) {
                currentCoroutineContext().ensureActive()
                foldersScanned++
                val listing = outcome.getOrNull()
                if (listing == null) {
                    val error = outcome.exceptionOrNull()
                    if (error is QuarkAuthException) throw error
                    failedFolders++
                    lastError = error?.message ?: "目录读取失败"
                    continue
                }
                if (!listing.complete) {
                    incomplete = true
                    if (lastError.isBlank()) lastError = listing.incompleteReason
                }
                val files = listing.items.filterNot { it.isDir }
                val directories = listing.items.filter { it.isDir }
                val audioFiles = files.filter { isAudioFile(it.name) }
                val imageFiles = files.filter { isImageFile(it.name) }
                val lyricFiles = files.filter { isLyricFile(it.name) }
                if (audioFiles.isNotEmpty()) {
                    val built = buildQuarkTracks(
                        folderFid = node.fid,
                        folderName = node.name,
                        folderPath = node.path,
                        rootName = rootName,
                        audioFiles = audioFiles,
                        imageFiles = imageFiles,
                        lyricFiles = lyricFiles,
                    )
                    for (track in built) {
                        if (tracks.size >= maxTracks) {
                            hitLimit = true
                            break
                        }
                        tracks.add(track)
                    }
                }
                for (directory in directories) {
                    if (visited.add(directory.fid)) {
                        queue.add(FolderNode(directory.fid, directory.name, node.path + directory.name))
                    }
                }
            }
            publish(batch.lastOrNull()?.name ?: rootName)
        }

        if (queue.isNotEmpty()) hitLimit = true
        val sorted = tracks.sortedWith(
            compareBy<Song> { it.artist.lowercase() }
                .thenBy { it.album.lowercase() }
                .thenBy { it.title.lowercase() },
        )
        val complete = !hitLimit && !incomplete && failedFolders == 0 && queue.isEmpty()
        QuarkIndex(
            rootFid = rootFid,
            rootName = rootName,
            scannedAt = clock(),
            complete = complete,
            foldersScanned = foldersScanned,
            failedFolders = failedFolders,
            tracks = sorted,
        )
    }
}

object QuarkAssets {
    private val coverLocks = ConcurrentHashMap<String, Mutex>()
    private val lyricLocks = ConcurrentHashMap<String, Mutex>()

    private fun coverDir(context: Context): File = File(context.filesDir, "quark-covers").apply { mkdirs() }
    private fun lyricDir(context: Context): File = File(context.filesDir, "quark-lyrics").apply { mkdirs() }

    private fun coverFileRaw(context: Context, fid: String): File = File(coverDir(context), "$fid.img")
    private fun lyricFileRaw(context: Context, fid: String): File = File(lyricDir(context), "$fid.lrc")

    fun cachedCoverFile(context: Context, fid: String?): File? {
        if (fid.isNullOrBlank()) return null
        return coverFileRaw(context, fid).takeIf { it.isFile && it.length() > 0L }
    }

    private fun writeAtomic(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.writeBytes(bytes)
            tmp.delete()
        }
    }

    suspend fun coverFile(context: Context, fid: String?): File? {
        if (fid.isNullOrBlank()) return null
        cachedCoverFile(context, fid)?.let { return it }
        val cookie = QuarkRuntime.cookie
        if (cookie.isBlank()) return null
        val lock = coverLocks.getOrPut(fid) { Mutex() }
        return lock.withLock {
            cachedCoverFile(context, fid)?.let { return@withLock it }
            runCatching {
                val bytes = QuarkRuntime.client.fetchAsset(cookie, fid, maxBytes = 20 * 1024 * 1024)
                val target = coverFileRaw(context, fid)
                writeAtomic(target, bytes)
                target
            }.getOrNull()
        }
    }

    suspend fun lyrics(context: Context, fid: String?): LyricsData? {
        if (fid.isNullOrBlank()) return null
        val cookie = QuarkRuntime.cookie
        if (cookie.isBlank()) return null
        val lock = lyricLocks.getOrPut(fid) { Mutex() }
        return lock.withLock {
            val target = lyricFileRaw(context, fid)
            val text = if (target.isFile && target.length() > 0L) {
                runCatching { target.readText(Charsets.UTF_8) }.getOrNull()
            } else {
                val fetched = runCatching {
                    val bytes = QuarkRuntime.client.fetchAsset(cookie, fid, maxBytes = 4 * 1024 * 1024)
                    writeAtomic(target, bytes)
                    String(bytes, Charsets.UTF_8)
                }.getOrNull()
                fetched
            }
            text?.let { LrcParser.parse(it) }
        }
    }

    /** Drops per-file cached cover/lyrics after the file itself was deleted from the cloud. */
    fun clearTrack(context: Context, fid: String) {
        val normalized = fid.trim()
        if (normalized.isEmpty()) return
        runCatching { coverFileRaw(context, normalized).delete() }
        runCatching { lyricFileRaw(context, normalized).delete() }
        coverLocks.remove(normalized)
        lyricLocks.remove(normalized)
    }

    fun clear(context: Context) {
        coverDir(context).deleteRecursively()
        lyricDir(context).deleteRecursively()
        coverLocks.clear()
        lyricLocks.clear()
    }
}

data class QuarkFolderState(
    val folder: LibraryFolder,
    val index: QuarkIndex? = null,
    val scanning: Boolean = false,
    val progress: QuarkScanProgress = QuarkScanProgress(),
    val error: String? = null,
)

data class QuarkUiState(
    val cookie: String = "",
    val folders: List<QuarkFolderState> = emptyList(),
) {
    val loggedIn: Boolean get() = cookie.isNotBlank()
}

/**
 * App-wide Quark music library state. Each user-added folder has its own
 * cached index and scan state; tabs stay usable while folders sync in the
 * background. No folder is required before using the Video tab.
 */
object QuarkLibraryController {
    private const val AUTO_REFRESH_MS = 6 * 60 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(QuarkUiState())
    val state: StateFlow<QuarkUiState> = _state.asStateFlow()
    private var appContext: Context? = null
    private val scanJobs = ConcurrentHashMap<String, Job>()
    private val scanMutex = Mutex()

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        installCookieRotationHandler()
        reloadInternal(autoScan = true)
    }

    /** Re-reads settings/cache. Used at startup and by the debug cookie harness. */
    @Synchronized
    fun reload(context: Context) {
        appContext = context.applicationContext
        installCookieRotationHandler()
        cancelAllScans()
        reloadInternal(autoScan = true)
    }

    private fun cancelAllScans() {
        scanJobs.values.forEach { it.cancel() }
        scanJobs.clear()
    }

    /**
     * Quark rotates `__puus` on list/download responses. Keep the in-memory
     * runtime and the Keystore-encrypted copy in sync; a debug log is never used.
     */
    private fun installCookieRotationHandler() {
        QuarkRuntime.client.onCookieRotated = { rotated ->
            val normalized = normalizeQuarkCookie(rotated)
            if (normalized.isNotBlank()) {
                QuarkRuntime.cookie = normalized
                val context = appContext
                if (context != null && _state.value.cookie.isNotBlank()) {
                    runCatching { SettingsStore(context).quarkCookie = normalized }
                }
            }
        }
    }

    private fun reloadInternal(autoScan: Boolean) {
        val context = appContext ?: return
        val settings = SettingsStore(context)
        val cookie = normalizeQuarkCookie(settings.quarkCookie)
        val folders = settings.musicFolders
        cancelAllScans()
        val states = folders.map { folder ->
            val cached = if (cookie.isNotBlank()) {
                QuarkIndexStore.load(context, folder.fid)?.let {
                    filterHiddenTracks(it, settings.hiddenMusicIds(folder.fid))
                }
            } else null
            QuarkFolderState(folder = folder, index = cached)
        }
        QuarkRuntime.cookie = cookie
        _state.value = QuarkUiState(cookie = cookie, folders = states)
        if (autoScan && cookie.isNotBlank()) {
            states.filter { shouldAutoRefresh(it.index) }.forEach { folderState ->
                startScan(context, folderState.folder.fid, force = true)
            }
        }
    }

    private fun shouldAutoRefresh(cached: QuarkIndex?): Boolean {
        if (cached == null) return true
        if (!cached.complete) return true
        return System.currentTimeMillis() - cached.scannedAt > AUTO_REFRESH_MS
    }

    /** Saves an already validated cookie. Existing folders start refreshing. */
    fun saveCookie(raw: String) {
        val context = appContext ?: return
        val cookie = normalizeQuarkCookie(raw)
        if (cookie.isBlank()) return
        val settings = SettingsStore(context)
        settings.quarkCookie = cookie
        QuarkRuntime.cookie = cookie
        _state.update { it.copy(cookie = cookie) }
        QuarkVideoController.reload(context)
        _state.value.folders.forEach { folderState ->
            startScan(context, folderState.folder.fid, force = true)
        }
    }

    /** Adds a folder to the list (duplicates are ignored and refreshed instead). */
    fun addFolder(fid: String, name: String) {
        val context = appContext ?: return
        val normalized = fid.trim()
        if (normalized.isEmpty()) return
        val displayName = name.trim().ifEmpty { "夸克网盘" }
        val settings = SettingsStore(context)
        val existing = _state.value.folders.firstOrNull { it.folder.fid == normalized }
        if (existing != null) {
            if (existing.folder.name != displayName) {
                settings.musicFolders = settings.musicFolders.map {
                    if (it.fid == normalized) LibraryFolder(normalized, displayName) else it
                }
                updateFolder(normalized) { it.copy(folder = LibraryFolder(normalized, displayName)) }
            }
            startScan(context, normalized, force = true)
            return
        }
        val stored = settings.musicFolders
        if (stored.none { it.fid == normalized }) {
            settings.musicFolders = stored + LibraryFolder(normalized, displayName)
        }
        val cached = QuarkIndexStore.load(context, normalized)
        _state.update { current ->
            if (current.folders.any { it.folder.fid == normalized }) current
            else current.copy(
                folders = current.folders + QuarkFolderState(
                    folder = LibraryFolder(normalized, displayName),
                    index = cached,
                ),
            )
        }
        startScan(context, normalized, force = true)
    }

    /**
     * Removes a folder from this device's library list only: its cache index,
     * persisted hidden entries and list entry are cleared. It never deletes
     * any file from Quark Drive.
     */
    fun removeFolder(fid: String) {
        val context = appContext ?: return
        val normalized = fid.trim()
        if (normalized.isEmpty()) return
        scanJobs.remove(normalized)?.cancel()
        val settings = SettingsStore(context)
        settings.musicFolders = settings.musicFolders.filterNot { it.fid == normalized }
        settings.clearHiddenMusic(normalized)
        QuarkIndexStore.clearForFid(context, normalized)
        _state.update { current ->
            current.copy(folders = current.folders.filterNot { it.folder.fid == normalized })
        }
    }

    /** Refresh one folder, or all folders when [fid] is null. */
    fun refresh(fid: String? = null) {
        val context = appContext ?: return
        val snapshot = _state.value
        if (snapshot.cookie.isBlank()) return
        if (fid != null) {
            if (snapshot.folders.any { it.folder.fid == fid }) startScan(context, fid, force = true)
        } else {
            snapshot.folders.forEach { startScan(context, it.folder.fid, force = true) }
        }
    }

    /**
     * Local bookkeeping used after a successful permanent cloud deletion:
     * drops the track from the lists/cache and persists its hidden state for
     * this imported folder. Never called as a standalone delete action.
     */
    private fun removeTrackFromList(folderFid: String, trackId: String) {
        val context = appContext ?: return
        val folder = folderFid.trim()
        val normalized = trackId.trim()
        if (folder.isEmpty() || normalized.isEmpty()) return
        val settings = SettingsStore(context)
        settings.hideMusic(folder, normalized)
        val changedIndexes = ArrayList<QuarkIndex>()
        _state.update { current ->
            current.copy(
                folders = current.folders.map { folderState ->
                    if (folderState.folder.fid != folder) return@map folderState
                    val index = folderState.index ?: return@map folderState
                    if (index.tracks.none { it.id == normalized }) return@map folderState
                    val filtered = index.copy(tracks = index.tracks.filterNot { it.id == normalized })
                    changedIndexes += filtered
                    folderState.copy(index = filtered)
                },
            )
        }
        changedIndexes.forEach { index ->
            scope.launch { runCatching { QuarkIndexStore.save(context, index) } }
        }
    }

    /** Permanently deletes a track file from Quark Drive, then removes it locally. */
    suspend fun deleteTrackFromCloud(folderFid: String, trackId: String) {
        val context = appContext ?: return
        val folder = folderFid.trim()
        val normalized = trackId.trim()
        if (folder.isEmpty() || normalized.isEmpty()) return
        val cookie = QuarkRuntime.cookie.ifBlank { _state.value.cookie }
        if (cookie.isBlank()) throw QuarkAuthException("夸克网盘登录凭据已失效，请重新登录")
        QuarkRuntime.client.deleteFile(cookie, normalized)
        QuarkAssets.clearTrack(context, normalized)
        removeTrackFromList(folder, normalized)
    }

    fun logout() {
        val context = appContext ?: return
        cancelAllScans()
        val settings = SettingsStore(context)
        settings.quarkCookie = ""
        settings.musicFolders = emptyList()
        settings.clearAllHiddenMusic()
        QuarkIndexStore.clear(context)
        QuarkAssets.clear(context)
        QuarkEmbeddedAssets.clear(context)
        QuarkRuntime.cookie = ""
        QuarkRuntime.client.invalidateAll()
        _state.value = QuarkUiState()
        QuarkVideoController.logout(context)
    }

    private fun startScan(context: Context, folderFid: String, force: Boolean) {
        val snapshot = _state.value
        val folderState = snapshot.folders.firstOrNull { it.folder.fid == folderFid } ?: return
        if (!force && folderState.scanning) return
        if (snapshot.cookie.isBlank()) return
        scanJobs.remove(folderFid)?.cancel()
        updateFolder(folderFid) { it.copy(scanning = true, error = null, progress = QuarkScanProgress()) }
        val folder = folderState.folder
        val cookie = QuarkRuntime.cookie.ifBlank { snapshot.cookie }
        val job = scope.launch {
            try {
                scanMutex.withLock {
                    val index = QuarkScanner.scan(
                        cookie = cookie,
                        rootFid = folder.fid,
                        rootName = folder.name,
                        onProgress = { progress ->
                            updateFolder(folder.fid) { it.copy(progress = progress) }
                        },
                    )
                    val filtered = filterHiddenTracks(index, SettingsStore(context).hiddenMusicIds(folder.fid))
                    QuarkIndexStore.save(context, filtered)
                    updateFolder(folder.fid) { it.copy(index = filtered, scanning = false, error = null) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateFolder(folder.fid) {
                    it.copy(scanning = false, error = friendlyQuarkError(error))
                }
            }
        }
        scanJobs[folderFid] = job
    }

    private fun filterHiddenTracks(index: QuarkIndex, hidden: Set<String>): QuarkIndex =
        if (hidden.isEmpty()) index else index.copy(tracks = index.tracks.filterNot { it.id in hidden })

    private fun updateFolder(fid: String, transform: (QuarkFolderState) -> QuarkFolderState) {
        _state.update { current ->
            if (current.folders.none { it.folder.fid == fid }) current
            else current.copy(
                folders = current.folders.map { if (it.folder.fid == fid) transform(it) else it },
            )
        }
    }

    private fun friendlyQuarkError(error: Throwable): String {
        val message = error.message?.trim().orEmpty()
        return when {
            error is QuarkAuthException -> message.ifEmpty { "夸克网盘登录凭据已失效，请重新登录" }
            error is QuarkRateLimitException -> message.ifEmpty { "夸克网盘请求过于频繁，请稍候再试" }
            message.isBlank() -> "夸克目录读取失败，请稍后重试"
            else -> message.take(240)
        }
    }
}
