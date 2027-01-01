package com.mcloudmusic.app

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Navigation state for the Music tab, hoisted above the Now Playing overlay so
 * closing the player returns to the album or folder the user actually came
 * from instead of resetting to the top-level folder list.
 */
@Stable
class MusicNavigationState {
    var picking by mutableStateOf(false)
    var selectedFolderFid by mutableStateOf<String?>(null)
    var selectedAlbumId by mutableStateOf<String?>(null)

    fun backToFolderList() {
        picking = false
        selectedFolderFid = null
        selectedAlbumId = null
    }
}

/** Navigation state for the Video tab; preserved while Now Playing is open. */
@Stable
class VideoNavigationState {
    var picking by mutableStateOf(false)
    var selectedFolderFid by mutableStateOf<String?>(null)
    var selectedVideoId by mutableStateOf<String?>(null)

    fun backToFolderList() {
        picking = false
        selectedFolderFid = null
        selectedVideoId = null
    }
}
