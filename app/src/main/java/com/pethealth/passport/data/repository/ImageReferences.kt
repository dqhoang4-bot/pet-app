package com.pethealth.passport.data.repository

import com.pethealth.passport.util.ImageStorage

fun interface ImageReferenceChecker {
    suspend fun isReferenced(imageUri: String): Boolean
}

internal suspend fun cleanupImageIfUnused(
    imageStorage: ImageStorage,
    imageReferences: ImageReferenceChecker,
    imageUri: String?
) {
    val uri = imageUri?.takeIf { it.isNotBlank() } ?: return
    val referenced = runCatching { imageReferences.isReferenced(uri) }.getOrDefault(true)
    if (!referenced) {
        runCatching { imageStorage.delete(uri) }
    }
}
