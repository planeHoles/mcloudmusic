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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class VideoItem(
    val id: String,
    val title: String,
    val collection: String,
    val path: String,
    val suffix: String,
    val sizeBytes: Long = 0L,
    val coverFid: String? = null,
    val subtitleFid: String? = null,
    val subtitleName: String? = null,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoRotation: Int = 0,
) {
    /** True when Quark's metadata (or later the player) identifies a portrait video. */
    val isPortraitVideo: Boolean
        get() = isPortraitVideoSize(videoWidth, videoHeight, videoRotation)

    val subtitleMime: String?
        get() = when (subtitleName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)) {
            "vtt" -> "text/vtt"
            "ass", "ssa" -> "text/x-ssa"
            "srt" -> "application/x-subrip"
            else -> null
        }
}

/**
 * Returns true for a display-oriented portrait video. Some phone clips store
 * landscape-coded frames with a 90/270 degree rotation flag, so the rotation
 * is applied before comparing dimensions.
 */
internal fun isPortraitVideoSize(width: Int, height: Int, rotationDegrees: Int = 0): Boolean {
    if (width <= 0 || height <= 0) return false
    val rotated = rotationDegrees % 180 != 0
    val displayWidth = if (rotated) height else width
    val displayHeight = if (rotated) width else height
    return displayHeight > displayWidth
}

data class VideoIndex(
    val rootFid: String,
    val rootName: String,
    val scannedAt: Long,
    val complete: Boolean,
    val foldersScanned: Int,
    val failedFolders: Int,
    val videos: List<VideoItem>,
)

data class VideoScanProgress(
    val foldersScanned: Int = 0,
    val foldersQueued: Int = 0,
    val videos: Int = 0,
    val failedFolders: Int = 0,
    val currentFolder: String = "",
) {
    val fraction: Float
        get() = if (foldersQueued <= 0) 0f else (foldersScanned.toFloat() / foldersQueued.toFloat()).coerceIn(0f, 0.96f)
}

data class VideoFolderState(
    val folder: LibraryFolder,
    val index: VideoIndex? = null,
    val scanning: Boolean = false,
    val progress: VideoScanProgress = VideoScanProgress(),
    val error: String? = null,
)

data class QuarkVideoUiState(
    val cookie: String = "",
    val folders: List<VideoFolderState> = emptyList(),
)

private val VIDEO_EXTENSIONS = setOf(
    "mp4", "mkv", "webm", "mov", "m4v", "avi", "ts", "m2ts", "flv", "wmv",
    "3gp", "mpg", "mpeg", "ogv", "rmvb", "rm",
)
private val SUBTITLE_EXTENSIONS = setOf("srt", "vtt", "ass", "ssa")

internal fun isVideoFile(name: String): Boolean = fileExtension(name) in VIDEO_EXTENSIONS
internal fun isSubtitleFile(name: String): Boolean = fileExtension(name) in SUBTITLE_EXTENSIONS

internal fun buildVideoItems(
    folderFid: String,
    folderName: String,
    folderPath: List<String>,
    rootName: String,
    videoFiles: List<QuarkItem>,
    imageFiles: List<QuarkItem>,
    subtitleFiles: List<QuarkItem>,
): List<VideoItem> {
    if (videoFiles.isEmpty()) return emptyList()
    val cover = imageFiles.sortedWith(
        compareBy<QuarkItem> { item ->
            val base = item.name.substringBeforeLast('.', item.name).lowercase(Locale.ROOT)
            when (base) {
                "cover", "folder", "front", "poster", "thumb" -> 0
                else -> 1
            }
        }.thenBy { it.name },
    ).firstOrNull()
    val collection = folderPath.lastOrNull()?.takeIf { it.isNotBlank() }
        ?: rootName.ifBlank { folderName }.ifBlank { "夸克网盘" }
    return videoFiles.map { file ->
        val base = file.name.substringBeforeLast('.', file.name)
        val subtitle = subtitleFiles.firstOrNull {
            it.name.substringBeforeLast('.', it.name).equals(base, ignoreCase = true)
        } ?: subtitleFiles.firstOrNull()
        VideoItem(
            id = file.fid,
            title = titleFromFileName(file.name),
            collection = collection,
            path = (folderPath + file.name).joinToString("/"),
            suffix = fileExtension(file.name).uppercase(Locale.ROOT),
            sizeBytes = file.size,
            coverFid = cover?.fid,
            subtitleFid = subtitle?.fid,
            subtitleName = subtitle?.name,
            videoWidth = file.videoWidth,
            videoHeight = file.videoHeight,
            videoRotation = file.videoRotation,
        )
    }
}

object QuarkVideoIndexStore {
    private const val LEGACY_FILE_NAME = "quark-video-index.json"
    private const val PREFIX = "quark-video-index-"

    private fun fileFor(context: Context, rootFid: String): File =
        File(context.filesDir, "$PREFIX${folderCacheKey(rootFid)}.json")

    private fun read(file: File): VideoIndex? {
        if (!file.isFile || file.length() <= 0L) return null
        return parseVideoIndex(runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null)
    }

    fun load(context: Context, expectedRootFid: String): VideoIndex? {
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

    fun save(context: Context, index: VideoIndex) {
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

internal fun VideoIndex.toJson(): String {
    val root = JSONObject()
    root.put("version", 1)
    root.put("rootFid", rootFid)
    root.put("rootName", rootName)
    root.put("scannedAt", scannedAt)
    root.put("complete", complete)
    root.put("foldersScanned", foldersScanned)
    root.put("failedFolders", failedFolders)
    val array = JSONArray()
    for (video in videos) {
        array.put(
            JSONObject()
                .put("id", video.id)
                .put("title", video.title)
                .put("collection", video.collection)
                .put("path", video.path)
                .put("suffix", video.suffix)
                .put("sizeBytes", video.sizeBytes)
                .put("coverFid", video.coverFid ?: "")
                .put("subtitleFid", video.subtitleFid ?: "")
                .put("subtitleName", video.subtitleName ?: "")
                .put("videoWidth", video.videoWidth)
                .put("videoHeight", video.videoHeight)
                .put("videoRotation", video.videoRotation),
        )
    }
    root.put("videos", array)
    return root.toString()
}

internal fun parseVideoIndex(raw: String): VideoIndex? = try {
    val root = JSONObject(raw)
    val array = root.optJSONArray("videos") ?: JSONArray()
    val videos = buildList {
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val id = obj.optString("id").trim()
            if (id.isEmpty()) continue
            add(
                VideoItem(
                    id = id,
                    title = obj.optString("title", "未命名视频").ifBlank { "未命名视频" },
                    collection = obj.optString("collection", "夸克网盘").ifBlank { "夸克网盘" },
                    path = obj.optString("path"),
                    suffix = obj.optString("suffix", "MP4").uppercase(Locale.ROOT),
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    coverFid = obj.optString("coverFid").takeIf { it.isNotBlank() },
                    subtitleFid = obj.optString("subtitleFid").takeIf { it.isNotBlank() },
                    subtitleName = obj.optString("subtitleName").takeIf { it.isNotBlank() },
                    videoWidth = obj.optInt("videoWidth", 0).coerceAtLeast(0),
                    videoHeight = obj.optInt("videoHeight", 0).coerceAtLeast(0),
                    videoRotation = obj.optInt("videoRotation", 0),
                ),
            )
        }
    }
    VideoIndex(
        rootFid = root.optString("rootFid"),
        rootName = root.optString("rootName"),
        scannedAt = root.optLong("scannedAt", 0L),
        complete = root.optBoolean("complete", true),
        foldersScanned = root.optInt("foldersScanned", 0),
        failedFolders = root.optInt("failedFolders", 0),
        videos = videos,
    )
} catch (_: Exception) {
    null
}

object QuarkVideoScanner {
    private data class FolderNode(val fid: String, val name: String, val path: List<String>)

    suspend fun scan(
        cookie: String,
        rootFid: String,
        rootName: String,
        client: QuarkClient = QuarkRuntime.client,
        concurrency: Int = 6,
        pageSize: Int = QuarkClient.DEFAULT_PAGE_SIZE,
        maxFolders: Int = 4000,
        maxVideos: Int = 3000,
        clock: () -> Long = { System.currentTimeMillis() },
        onProgress: (VideoScanProgress) -> Unit = {},
    ): VideoIndex = coroutineScope {
        val videos = mutableListOf<VideoItem>()
        val visited = mutableSetOf<String>()
        val queue = ArrayDeque<FolderNode>()
        visited.add(rootFid)
        queue.add(FolderNode(rootFid, rootName, emptyList()))
        var foldersScanned = 0
        var failedFolders = 0
        var incomplete = false
        var hitLimit = false

        fun publish(current: String) {
            onProgress(
                VideoScanProgress(
                    foldersScanned = foldersScanned,
                    foldersQueued = foldersScanned + queue.size,
                    videos = videos.size,
                    failedFolders = failedFolders,
                    currentFolder = current,
                ),
            )
        }
        publish(rootName)

        while (queue.isNotEmpty() && foldersScanned < maxFolders && videos.size < maxVideos) {
            currentCoroutineContext().ensureActive()
            val batch = mutableListOf<FolderNode>()
            while (batch.size < concurrency && queue.isNotEmpty()) batch.add(queue.removeFirst())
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
                    continue
                }
                if (!listing.complete) incomplete = true
                val files = listing.items.filterNot { it.isDir }
                val directories = listing.items.filter { it.isDir }
                val videoFiles = files.filter { isVideoFile(it.name) }
                val imageFiles = files.filter { isImageFile(it.name) }
                val subtitleFiles = files.filter { isSubtitleFile(it.name) }
                if (videoFiles.isNotEmpty()) {
                    val built = buildVideoItems(
                        folderFid = node.fid,
                        folderName = node.name,
                        folderPath = node.path,
                        rootName = rootName,
                        videoFiles = videoFiles,
                        imageFiles = imageFiles,
                        subtitleFiles = subtitleFiles,
                    )
                    for (video in built) {
                        if (videos.size >= maxVideos) {
                            hitLimit = true
                            break
                        }
                        videos.add(video)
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
        val sorted = videos.sortedWith(compareBy<VideoItem> { it.path.lowercase() }.thenBy { it.title.lowercase() })
        val complete = !hitLimit && !incomplete && failedFolders == 0 && queue.isEmpty()
        VideoIndex(
            rootFid = rootFid,
            rootName = rootName,
            scannedAt = clock(),
            complete = complete,
            foldersScanned = foldersScanned,
            failedFolders = failedFolders,
            videos = sorted,
        )
    }
}

/** Separate Quark video index so music and video can point at different folders. */
object QuarkVideoController {
    private const val AUTO_REFRESH_MS = 6 * 60 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(QuarkVideoUiState())
    val state: StateFlow<QuarkVideoUiState> = _state.asStateFlow()
    private var appContext: Context? = null
    private val scanJobs = ConcurrentHashMap<String, Job>()
    private val scanMutex = Mutex()

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        reloadInternal(autoScan = true)
    }

    @Synchronized
    fun reload(context: Context) {
        appContext = context.applicationContext
        cancelAllScans()
        reloadInternal(autoScan = true)
    }

    private fun cancelAllScans() {
        scanJobs.values.forEach { it.cancel() }
        scanJobs.clear()
    }

    private fun reloadInternal(autoScan: Boolean) {
        val context = appContext ?: return
        val settings = SettingsStore(context)
        val cookie = normalizeQuarkCookie(settings.quarkCookie)
        val folders = settings.videoFolders
        cancelAllScans()
        val states = folders.map { folder ->
            val cached = if (cookie.isNotBlank()) {
                QuarkVideoIndexStore.load(context, folder.fid)?.let {
                    filterHiddenVideos(it, settings.hiddenVideoIds(folder.fid))
                }
            } else null
            VideoFolderState(folder = folder, index = cached)
        }
        _state.value = QuarkVideoUiState(cookie = cookie, folders = states)
        if (autoScan && cookie.isNotBlank()) {
            states.filter { shouldAutoRefresh(it.index) }.forEach { folderState ->
                startScan(context, folderState.folder.fid, force = true)
            }
        }
    }

    private fun shouldAutoRefresh(cached: VideoIndex?): Boolean {
        if (cached == null) return true
        if (!cached.complete) return true
        return System.currentTimeMillis() - cached.scannedAt > AUTO_REFRESH_MS
    }

    /** Adds a folder to the video list; duplicates are ignored and refreshed instead. */
    fun addFolder(fid: String, name: String) {
        val context = appContext ?: return
        val normalized = fid.trim()
        if (normalized.isEmpty()) return
        val displayName = name.trim().ifEmpty { "夸克网盘" }
        val settings = SettingsStore(context)
        val existing = _state.value.folders.firstOrNull { it.folder.fid == normalized }
        if (existing != null) {
            if (existing.folder.name != displayName) {
                settings.videoFolders = settings.videoFolders.map {
                    if (it.fid == normalized) LibraryFolder(normalized, displayName) else it
                }
                updateFolder(normalized) { it.copy(folder = LibraryFolder(normalized, displayName)) }
            }
            startScan(context, normalized, force = true)
            return
        }
        val stored = settings.videoFolders
        if (stored.none { it.fid == normalized }) {
            settings.videoFolders = stored + LibraryFolder(normalized, displayName)
        }
        val cached = QuarkVideoIndexStore.load(context, normalized)
        _state.update { current ->
            if (current.folders.any { it.folder.fid == normalized }) current
            else current.copy(
                folders = current.folders + VideoFolderState(
                    folder = LibraryFolder(normalized, displayName),
                    index = cached,
                ),
            )
        }
        startScan(context, normalized, force = true)
    }

    /**
     * Removes a folder from this device's video library list only: its cache
     * index, persisted hidden entries and list entry are cleared. It never
     * deletes any file from Quark Drive.
     */
    fun removeFolder(fid: String) {
        val context = appContext ?: return
        val normalized = fid.trim()
        if (normalized.isEmpty()) return
        scanJobs.remove(normalized)?.cancel()
        val settings = SettingsStore(context)
        settings.videoFolders = settings.videoFolders.filterNot { it.fid == normalized }
        settings.clearHiddenVideo(normalized)
        QuarkVideoIndexStore.clearForFid(context, normalized)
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
     * drops the video from the lists/cache and persists its hidden state for
     * this imported folder. Never called as a standalone delete action.
     */
    private fun removeVideoFromList(folderFid: String, videoId: String) {
        val context = appContext ?: return
        val folder = folderFid.trim()
        val normalized = videoId.trim()
        if (folder.isEmpty() || normalized.isEmpty()) return
        val settings = SettingsStore(context)
        settings.hideVideo(folder, normalized)
        val changedIndexes = ArrayList<VideoIndex>()
        _state.update { current ->
            current.copy(
                folders = current.folders.map { folderState ->
                    if (folderState.folder.fid != folder) return@map folderState
                    val index = folderState.index ?: return@map folderState
                    if (index.videos.none { it.id == normalized }) return@map folderState
                    val filtered = index.copy(videos = index.videos.filterNot { it.id == normalized })
                    changedIndexes += filtered
                    folderState.copy(index = filtered)
                },
            )
        }
        changedIndexes.forEach { index ->
            scope.launch { runCatching { QuarkVideoIndexStore.save(context, index) } }
        }
    }

    /** Permanently deletes a video file from Quark Drive, then removes it locally. */
    suspend fun deleteVideoFromCloud(folderFid: String, videoId: String) {
        val context = appContext ?: return
        val folder = folderFid.trim()
        val normalized = videoId.trim()
        if (folder.isEmpty() || normalized.isEmpty()) return
        val cookie = QuarkRuntime.cookie.ifBlank { _state.value.cookie }
        if (cookie.isBlank()) throw QuarkAuthException("夸克网盘登录凭据已失效，请重新登录")
        QuarkRuntime.client.deleteFile(cookie, normalized)
        VideoThumbnails.remove(context, normalized)
        removeVideoFromList(folder, normalized)
    }

    fun logout(context: Context) {
        cancelAllScans()
        val settings = SettingsStore(context)
        settings.videoFolders = emptyList()
        settings.clearAllHiddenVideos()
        QuarkVideoIndexStore.clear(context)
        VideoThumbnails.clear(context)
        _state.value = QuarkVideoUiState()
    }

    private fun startScan(context: Context, folderFid: String, force: Boolean) {
        val snapshot = _state.value
        val folderState = snapshot.folders.firstOrNull { it.folder.fid == folderFid } ?: return
        if (!force && folderState.scanning) return
        if (snapshot.cookie.isBlank()) return
        scanJobs.remove(folderFid)?.cancel()
        updateFolder(folderFid) { it.copy(scanning = true, error = null, progress = VideoScanProgress()) }
        val folder = folderState.folder
        val cookie = QuarkRuntime.cookie.ifBlank { snapshot.cookie }
        val job = scope.launch {
            try {
                scanMutex.withLock {
                    val index = QuarkVideoScanner.scan(
                        cookie = cookie,
                        rootFid = folder.fid,
                        rootName = folder.name,
                        onProgress = { progress ->
                            updateFolder(folder.fid) { it.copy(progress = progress) }
                        },
                    )
                    val filtered = filterHiddenVideos(index, SettingsStore(context).hiddenVideoIds(folder.fid))
                    QuarkVideoIndexStore.save(context, filtered)
                    updateFolder(folder.fid) { it.copy(index = filtered, scanning = false, error = null) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                updateFolder(folder.fid) {
                    it.copy(
                        scanning = false,
                        error = error.message?.takeIf { message -> message.isNotBlank() }?.take(240)
                            ?: "夸克视频目录读取失败，请稍后重试",
                    )
                }
            }
        }
        scanJobs[folderFid] = job
    }

    private fun filterHiddenVideos(index: VideoIndex, hidden: Set<String>): VideoIndex =
        if (hidden.isEmpty()) index else index.copy(videos = index.videos.filterNot { it.id in hidden })

    private fun updateFolder(fid: String, transform: (VideoFolderState) -> VideoFolderState) {
        _state.update { current ->
            if (current.folders.none { it.folder.fid == fid }) current
            else current.copy(
                folders = current.folders.map { if (it.folder.fid == fid) transform(it) else it },
            )
        }
    }
}
