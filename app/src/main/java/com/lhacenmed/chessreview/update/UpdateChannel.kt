package com.lhacenmed.chessreview.update

/**
 * Which releases the app updates to - Sona's `UpdateChannel`. Chess Review's pre-releases (alpha, beta and
 * release candidates) are its builds ahead of stable.
 */
enum class UpdateChannel {
    /** Releases only. */
    STABLE,

    /**
     * Artifacts too - the alpha, beta and release candidate builds published ahead of each stable release:
     * whichever is newest, artifact or release.
     */
    ARTIFACT,
    ;

    companion object {
        /** What it is until the user chooses otherwise. */
        val Default = STABLE
    }
}
