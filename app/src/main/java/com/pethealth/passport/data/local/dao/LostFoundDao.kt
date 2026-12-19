package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.LostFoundSighting
import kotlinx.coroutines.flow.Flow

@Dao
interface LostFoundDao {
    @Query(
        "SELECT * FROM lost_found_reports " +
            "WHERE (:kind IS NULL OR kind = :kind) ORDER BY createdAt DESC"
    )
    fun observeReports(kind: String? = null): Flow<List<LostFoundReport>>

    @Query("SELECT * FROM lost_found_reports WHERE id = :id")
    fun observeReport(id: Long): Flow<LostFoundReport?>

    @Query("SELECT * FROM lost_found_reports WHERE id = :id")
    suspend fun getReport(id: Long): LostFoundReport?

    @Query("SELECT * FROM lost_found_reports ORDER BY id ASC")
    suspend fun getAllReports(): List<LostFoundReport>

    @Insert
    suspend fun insertReport(report: LostFoundReport): Long

    @Update
    suspend fun updateReport(report: LostFoundReport)

    @Delete
    suspend fun deleteReport(report: LostFoundReport)

    @Query(
        "UPDATE lost_found_reports SET status = :status, updatedAt = :now WHERE id = :reportId"
    )
    suspend fun updateReportStatus(reportId: Long, status: String, now: Long): Int

    @Query(
        "SELECT * FROM lost_found_sightings " +
            "WHERE reportId = :reportId ORDER BY createdAt DESC"
    )
    fun observeSightings(reportId: Long): Flow<List<LostFoundSighting>>

    @Query(
        "SELECT * FROM lost_found_sightings " +
            "WHERE reportId = :reportId ORDER BY createdAt DESC"
    )
    suspend fun getSightings(reportId: Long): List<LostFoundSighting>

    @Query("SELECT * FROM lost_found_sightings ORDER BY id ASC")
    suspend fun getAllSightings(): List<LostFoundSighting>

    @Query("SELECT * FROM lost_found_sightings WHERE id = :id")
    suspend fun getSighting(id: Long): LostFoundSighting?

    @Insert
    suspend fun insertSighting(sighting: LostFoundSighting): Long

    @Update
    suspend fun updateSighting(sighting: LostFoundSighting)

    @Delete
    suspend fun deleteSighting(sighting: LostFoundSighting)

    @Query("DELETE FROM lost_found_sightings")
    suspend fun deleteAllSightings()

    @Query("DELETE FROM lost_found_reports WHERE creatorUserId LIKE 'seed-%'")
    suspend fun deleteDemoReports()

    @Query("DELETE FROM lost_found_reports")
    suspend fun deleteAllReports()
}
