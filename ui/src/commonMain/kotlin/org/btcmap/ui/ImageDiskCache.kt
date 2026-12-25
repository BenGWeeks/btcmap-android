package org.btcmap.ui

import coil3.ImageLoader
import coil3.disk.DiskCache
import okio.Path

/**
 * Ceiling for Coil's disk cache. Coil's 2%-of-free-space formula and 10 MiB
 * minimum stay in effect; only its default 250 MiB upper bound is raised so
 * hosts with plenty of free space can keep more images cached.
 */
const val IMAGE_DISK_CACHE_MAX_BYTES: Long = 1024L * 1024 * 1024

/**
 * Configures Coil's disk cache at [diskCacheDirectory] with the raised upper
 * bound. The cache is still limited to 2% of the filesystem's remaining free
 * space between the default minimum and [IMAGE_DISK_CACHE_MAX_BYTES].
 *
 * Hosts pass their platform cache directory so the cache survives restarts,
 * and must create it before the loader is built: Coil reads the free space of
 * this path when building the cache, and a missing path reports zero, silently
 * falling back to the 10 MiB minimum.
 *
 * Do not call this on the browser: Coil's JS/Wasm file system throws on every
 * operation, so a configured disk cache makes every image load fail. Leave the
 * browser's default empty cache in place.
 */
fun ImageLoader.Builder.withImageDiskCacheLimit(
    diskCacheDirectory: Path,
): ImageLoader.Builder =
    diskCache {
        DiskCache.Builder()
            .directory(diskCacheDirectory)
            .maximumMaxSizeBytes(IMAGE_DISK_CACHE_MAX_BYTES)
            .build()
    }
