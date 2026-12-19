package com.pethealth.passport.data.repository

fun interface CommunityPostCreator {
    suspend fun createPost(
        content: String,
        speciesTag: String,
        petName: String,
        imageUri: String?
    ): Long
}
