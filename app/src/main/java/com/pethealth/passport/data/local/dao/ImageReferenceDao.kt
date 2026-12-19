package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Query

@Dao
interface ImageReferenceDao {
    @Query(
        "SELECT " +
            "(SELECT COUNT(*) FROM pets WHERE photoUri IN (:normalizedUri, :prefixedUri)) + " +
            "(SELECT COUNT(*) FROM medical_records WHERE photoUri IN (:normalizedUri, :prefixedUri)) + " +
            "(SELECT COUNT(*) FROM posts WHERE imageUri IN (:normalizedUri, :prefixedUri)) + " +
            "(SELECT COUNT(*) FROM post_images WHERE imageUri IN (:normalizedUri, :prefixedUri)) + " +
            "(SELECT COUNT(*) FROM meetup_images WHERE imageUri IN (:normalizedUri, :prefixedUri)) + " +
            "(SELECT COUNT(*) FROM memory_images WHERE imageUri IN (:normalizedUri, :prefixedUri)) + " +
            "(SELECT COUNT(*) FROM pet_stories WHERE imageUri IN (:normalizedUri, :prefixedUri)) + " +
            "(SELECT COUNT(*) FROM quick_statuses WHERE imageUri IN (:normalizedUri, :prefixedUri)) + " +
            "(SELECT COUNT(*) FROM pet_profiles WHERE imageUri IN (:normalizedUri, :prefixedUri)) + " +
            "(SELECT COUNT(*) FROM adoption_listings WHERE imageUri IN (:normalizedUri, :prefixedUri)) + " +
            "(SELECT COUNT(*) FROM lost_found_reports WHERE imageUri IN (:normalizedUri, :prefixedUri)) + " +
            "(SELECT COUNT(*) FROM lost_found_sightings WHERE imageUri IN (:normalizedUri, :prefixedUri))"
    )
    suspend fun countReferences(normalizedUri: String, prefixedUri: String): Int
}
