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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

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
) {
    val subtitleMime: String?
        get() = when (subtitleName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)) {
            "vtt" -> "text/vtt"
            "ass", "ssa" -> "text/x-ssa"
            "srt" -> "application/x-subrip"
            else -> null
        }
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

data class QuarkVideoUiState(
    val cookie: String = "",
    val rootFid: String = "",
    val rootName: String = "",
    val index: VideoIndex? = null,
    val scanning: Boolean = false,
    val progress: VideoScanProgress = VideoScanProgress(),
    val error: String? = null,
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
        )
    }
}

object QuarkVideoIndexStore {
    private const val FILE_NAME = "quark-video-index.json"

    fun load(context: Context, expectedRootFid: String): VideoIndex? {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.isFile || file.length() <= 0L) return null
        val parsed = parseVideoIndex(runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null) ?: return null
        if (expectedRootFid.isNotBlank() && parsed.rootFid != expectedRootFid) return null
        return parsed
    }

    fun save(context: Context, index: VideoIndex) {
        val dir = context.filesDir
        dir.mkdirs()
        val tmp = File(dir, "$FILE_NAME.tmp")
        val target = File(dir, FILE_NAME)
        val text = index.toJson()
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(text, Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun clear(context: Context) {
        File(context.filesDir, FILE_NAME).delete()
        File(context.filesDir, "$FILE_NAME.tmp").delete()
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
                .put("subtitleName", video.subtitleName ?: ""),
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
    private var scanJob: Job? = null

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        reloadInternal(autoScan = true)
    }

    @Synchronized
    fun reload(context: Context) {
        appContext = context.applicationContext
        scanJob?.cancel()
        scanJob = null
        reloadInternal(autoScan = true)
    }

    private fun reloadInternal(autoScan: Boolean) {
        val context = appContext ?: return
        val settings = SettingsStore(context)
        val cookie = normalizeQuarkCookie(settings.quarkCookie)
        val rootFid = settings.videoRootFid.trim()
        val rootName = settings.videoRootName.trim()
        val cached = if (rootFid.isNotBlank() && cookie.isNotBlank()) QuarkVideoIndexStore.load(context, rootFid) else null
        _state.value = QuarkVideoUiState(
            cookie = cookie,
            rootFid = rootFid,
            rootName = rootName,
            index = cached,
        )
        if (autoScan && cookie.isNotBlank() && rootFid.isNotBlank() && shouldAutoRefresh(cached)) {
            startScan(force = true)
        }
    }

    private fun shouldAutoRefresh(cached: VideoIndex?): Boolean {
        if (cached == null) return true
        if (!cached.complete) return true
        return System.currentTimeMillis() - cached.scannedAt > AUTO_REFRESH_MS
    }

    fun selectFolder(fid: String, name: String) {
        val context = appContext ?: return
        val normalizedFid = fid.trim()
        if (normalizedFid.isBlank()) return
        val settings = SettingsStore(context)
        settings.videoRootFid = normalizedFid
        settings.videoRootName = name.trim().ifEmpty { "夸克网盘" }
        scanJob?.cancel()
        scanJob = null
        val cached = QuarkVideoIndexStore.load(context, normalizedFid)
        _state.update {
            it.copy(
                rootFid = normalizedFid,
                rootName = name.trim().ifEmpty { "夸克网盘" },
                index = cached,
                scanning = false,
                progress = VideoScanProgress(),
                error = null,
            )
        }
        startScan(force = true)
    }

    fun refresh() {
        if (_state.value.cookie.isBlank() || _state.value.rootFid.isBlank()) return
        startScan(force = true)
    }

    fun logout(context: Context) {
        scanJob?.cancel()
        scanJob = null
        val settings = SettingsStore(context)
        settings.videoRootFid = ""
        settings.videoRootName = ""
        QuarkVideoIndexStore.clear(context)
        _state.value = QuarkVideoUiState()
    }

    private fun startScan(force: Boolean) {
        val context = appContext ?: return
        val snapshot = _state.value
        if (!force && snapshot.scanning) return
        if (snapshot.cookie.isBlank() || snapshot.rootFid.isBlank()) return
        scanJob?.cancel()
        _state.update { it.copy(scanning = true, error = null, progress = VideoScanProgress()) }
        val cookie = QuarkRuntime.cookie.ifBlank { snapshot.cookie }
        val rootFid = snapshot.rootFid
        val rootName = snapshot.rootName
        scanJob = scope.launch {
            try {
                val index = QuarkVideoScanner.scan(
                    cookie = cookie,
                    rootFid = rootFid,
                    rootName = rootName,
                    onProgress = { progress ->
                        _state.update { current ->
                            if (current.rootFid == rootFid) current.copy(progress = progress) else current
                        }
                    },
                )
                if (_state.value.rootFid == rootFid) {
                    QuarkVideoIndexStore.save(context, index)
                    _state.update { it.copy(index = index, scanning = false) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _state.update { current ->
                    if (current.rootFid != rootFid) current
                    else current.copy(
                        scanning = false,
                        error = error.message?.takeIf { it.isNotBlank() }?.take(240) ?: "夸克视频目录读取失败，请稍后重试",
                    )
                }
            }
        }
    }
}
