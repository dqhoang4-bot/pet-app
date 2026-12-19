package com.pethealth.passport.data.local

import android.database.Cursor
import android.database.sqlite.SQLiteException
import androidx.room.migration.AutoMigrationSpec
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {
    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
        emptyList<AutoMigrationSpec>(),
        FrameworkSQLiteOpenHelperFactory()
    )

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "app_database_migration_test.db"

    @After
    fun cleanUp() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun migrate1To4_preservesExistingDataAndValidatesSchema() {
        createLegacyDatabase(version = 1) { db ->
            BASE_V1_SQL.forEach(db::execSQL)
        }
        insertDogAndPost()

        val db = helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            AppDatabase.MIGRATION_1_2,
            AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4
        )
        try {
            assertEquals(1, db.query("SELECT COUNT(*) FROM pets").use { it.singleInt() })
            assertEquals(
                "Milo",
                db.query("SELECT name FROM pets WHERE id = 1").use {
                    it.moveToFirst()
                    it.getString(0)
                }
            )
            assertEquals(1, db.query("SELECT COUNT(*) FROM posts").use { it.singleInt() })
            for (table in listOf(
                "pet_memories",
                "memory_images",
                "meetups",
                "meetup_requests",
                "adoption_listings",
                "adoption_applications",
                "lost_found_reports",
                "lost_found_sightings"
            )) {
                assertEquals(
                    "missing table $table",
                    1,
                    db.query(
                        "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = ?",
                        arrayOf<Any>(table)
                    ).use { it.singleInt() }
                )
            }

            assertTrue(hasIndex(db, "adoption_applications", "index_adoption_applications_listingId_applicantUserId", unique = true))
            assertTrue(hasIndex(db, "meetups", "index_meetups_status_startAt", unique = false))
            assertTrue(hasIndex(db, "memory_images", "index_memory_images_memoryId_position", unique = true))
            assertTrue(hasForeignKey(db, "adoption_applications", "adoption_listings", "listingId", "CASCADE"))
            assertTrue(hasForeignKey(db, "adoption_listings", "pets", "petId", "SET NULL"))
            assertTrue(hasForeignKey(db, "lost_found_sightings", "lost_found_reports", "reportId", "CASCADE"))
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate3To4_deduplicatesApplicationsAndAddsUniqueConstraint() {
        createLegacyDatabase(version = 3) { db ->
            BASE_V1_SQL.forEach(db::execSQL)
            AppDatabase.MIGRATION_1_2.migrate(db)
            AppDatabase.MIGRATION_2_3.migrate(db)
        }
        val db = openRawDatabase(3)
        try {
            db.execSQL(
                "INSERT INTO pets (id, name, species, breed, gender, birthDate, weightKg, " +
                    "color, microchip, ownerName, ownerPhone, photoUri, notes, createdAt) " +
                    "VALUES (1, 'Milo', 'dog', 'Golden', 'male', 0, 12.5, 'Gold', 'chip', " +
                    "'Owner', 'phone', NULL, 'note', 1000)"
            )
            db.execSQL(
                "INSERT INTO adoption_listings (id, petId, creatorUserId, creatorName, title, " +
                    "petName, species, breed, ageMonths, gender, description, reason, requirements, " +
                    "contactPhone, contactEmail, imageUri, status, createdAt, updatedAt) " +
                    "VALUES (1, 1, 'owner', 'Owner', 'Adopt Milo', 'Milo', 'dog', '', NULL, " +
                    "'male', 'Friendly', '', '', '', '', NULL, 'available', 100, 100)"
            )
            // applicant-a: accepted must win over newer pending rows
            db.execSQL(applicationInsert(1, 1, "applicant-a", "pending", 100))
            db.execSQL(applicationInsert(2, 1, "applicant-a", "accepted", 90))
            db.execSQL(applicationInsert(3, 1, "applicant-a", "pending", 200))
            // applicant-b: pending must win over newer rejected row
            db.execSQL(applicationInsert(4, 1, "applicant-b", "rejected", 300))
            db.execSQL(applicationInsert(5, 1, "applicant-b", "pending", 250))
        } finally {
            db.close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            AppDatabase.MIGRATION_3_4
        )
        try {
            assertEquals(
                1,
                migrated.query(
                    "SELECT COUNT(*) FROM adoption_applications WHERE applicantUserId = 'applicant-a'"
                ).use { it.singleInt() }
            )
            migrated.query(
                "SELECT id, status FROM adoption_applications WHERE applicantUserId = 'applicant-a'"
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals(2L, it.getLong(0))
                assertEquals("accepted", it.getString(1))
            }
            migrated.query(
                "SELECT id, status FROM adoption_applications WHERE applicantUserId = 'applicant-b'"
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals(5L, it.getLong(0))
                assertEquals("pending", it.getString(1))
            }
            assertEquals(
                1,
                migrated.query("SELECT COUNT(*) FROM adoption_listings WHERE id = 1")
                    .use { it.singleInt() }
            )
            assertEquals(
                1,
                migrated.query("SELECT COUNT(*) FROM pets WHERE id = 1")
                    .use { it.singleInt() }
            )
            assertTrue(
                hasIndex(
                    migrated,
                    "adoption_applications",
                    "index_adoption_applications_listingId_applicantUserId",
                    unique = true
                )
            )
            assertThrows(SQLiteException::class.java) {
                migrated.execSQL(applicationInsert(10, 1, "applicant-a", "pending", 400))
            }
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migrate12To13_unifiesQuickStatusIntoPostsAndRebuildsFollows() {
        createLegacyDatabase(version = 12) { db ->
            BASE_V1_SQL.forEach(db::execSQL)
            AppDatabase.MIGRATION_1_2.migrate(db)
            AppDatabase.MIGRATION_2_3.migrate(db)
            AppDatabase.MIGRATION_3_4.migrate(db)
            AppDatabase.MIGRATION_4_5.migrate(db)
            AppDatabase.MIGRATION_5_6.migrate(db)
            AppDatabase.MIGRATION_6_7.migrate(db)
            AppDatabase.MIGRATION_7_8.migrate(db)
            AppDatabase.MIGRATION_8_9.migrate(db)
            AppDatabase.MIGRATION_9_10.migrate(db)
            AppDatabase.MIGRATION_10_11.migrate(db)
            AppDatabase.MIGRATION_11_12.migrate(db)
        }
        val db = openRawDatabase(12)
        try {
            db.execSQL(
                "INSERT INTO pets (id, name, species, breed, gender, birthDate, weightKg, " +
                    "color, microchip, ownerName, ownerPhone, photoUri, notes, createdAt) " +
                    "VALUES (1, 'Milo', 'dog', 'Golden', 'male', 0, 12.5, 'Gold', 'chip', " +
                    "'Owner', 'phone', NULL, 'note', 1000)"
            )
            db.execSQL(
                "INSERT INTO posts (id, authorName, authorUserId, petName, speciesTag, content, " +
                    "imageUri, createdAt, likeCount, likedByMe, commentCount, pendingSync, " +
                    "visibility) VALUES (1, 'Owner', 'seed-a', 'Milo', 'dog', 'Normal post', " +
                    "NULL, 1500, 0, 0, 0, 0, 'public')"
            )
            db.execSQL(
                "INSERT INTO quick_statuses (id, authorUserId, authorName, petId, petName, " +
                    "species, statusKey, content, createdAt, imageUri) VALUES " +
                    "(5, 'seed-b', 'B', 1, 'Milo', 'dog', 'walking', 'Walking now', 2000, 'stored/s.jpg')"
            )
            db.execSQL(
                "INSERT INTO feed_items (type, sourceId, createdAt, updatedAt) " +
                    "VALUES ('QUICK_STATUS', 5, 2000, 2000)"
            )
            db.execSQL(
                "INSERT INTO reactions (targetType, targetId, userId, type, createdAt) " +
                    "VALUES ('QUICK_STATUS', 5, 'user-1', 'like', 2500)"
            )
            db.execSQL(
                "INSERT INTO follows (id, followerUserId, followeeUserId, createdAt) " +
                    "VALUES (1, 'user-1', 'seed-a', 3000)"
            )
        } finally {
            db.close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            13,
            true,
            AppDatabase.MIGRATION_12_13
        )
        try {
            // Legacy quick_statuses table preserved.
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM quick_statuses").use { it.singleInt() })
            // Existing normal post preserved + quick status copied into posts.
            assertEquals(2, migrated.query("SELECT COUNT(*) FROM posts").use { it.singleInt() })
            val newPostId: Long
            migrated.query(
                "SELECT id, content, imageUri, statusKey, authorUserId, legacyStatusId " +
                    "FROM posts WHERE contentType = 'quick_status'"
            ).use {
                assertTrue(it.moveToFirst())
                newPostId = it.getLong(0)
                assertEquals("Walking now", it.getString(1))
                assertEquals("stored/s.jpg", it.getString(2))
                assertEquals("walking", it.getString(3))
                assertEquals("seed-b", it.getString(4))
                assertEquals(5L, it.getLong(5))
            }
            migrated.query(
                "SELECT type, sourceId FROM feed_items"
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals("POST", it.getString(0))
                assertEquals(newPostId, it.getLong(1))
            }
            migrated.query(
                "SELECT targetType, targetId, userId FROM reactions"
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals("POST", it.getString(0))
                assertEquals(newPostId, it.getLong(1))
                assertEquals("user-1", it.getString(2))
            }
            migrated.query(
                "SELECT followerUserId, targetType, targetId, ownerUserId FROM follows WHERE id = 1"
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals("user-1", it.getString(0))
                assertEquals("OWNER", it.getString(1))
                assertEquals("seed-a", it.getString(2))
                assertEquals("seed-a", it.getString(3))
            }
            assertTrue(
                hasIndex(
                    migrated,
                    "follows",
                    "index_follows_followerUserId_targetType_targetId",
                    unique = true
                )
            )
            assertThrows(SQLiteException::class.java) {
                migrated.execSQL(
                    "INSERT INTO follows (followerUserId, targetType, targetId, ownerUserId, createdAt) " +
                        "VALUES ('user-1', 'OWNER', 'seed-a', 'seed-a', 4000)"
                )
            }
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migrate11To12_addsOptionalImageAndPetColumnsPreservingData() {
        createLegacyDatabase(version = 11) { db ->
            BASE_V1_SQL.forEach(db::execSQL)
            AppDatabase.MIGRATION_1_2.migrate(db)
            AppDatabase.MIGRATION_2_3.migrate(db)
            AppDatabase.MIGRATION_3_4.migrate(db)
            AppDatabase.MIGRATION_4_5.migrate(db)
            AppDatabase.MIGRATION_5_6.migrate(db)
            AppDatabase.MIGRATION_6_7.migrate(db)
            AppDatabase.MIGRATION_7_8.migrate(db)
            AppDatabase.MIGRATION_8_9.migrate(db)
            AppDatabase.MIGRATION_9_10.migrate(db)
            AppDatabase.MIGRATION_10_11.migrate(db)
        }
        val db = openRawDatabase(11)
        try {
            db.execSQL(
                "INSERT INTO pets (id, name, species, breed, gender, birthDate, weightKg, " +
                    "color, microchip, ownerName, ownerPhone, photoUri, notes, createdAt) " +
                    "VALUES (1, 'Milo', 'dog', 'Golden', 'male', 0, 12.5, 'Gold', 'chip', " +
                    "'Owner', 'phone', NULL, 'note', 1000)"
            )
            db.execSQL(
                "INSERT INTO quick_statuses (id, authorUserId, authorName, petId, petName, " +
                    "species, statusKey, content, createdAt) VALUES " +
                    "(1, 'u1', 'Owner', 1, 'Milo', 'dog', 'walking', 'Walk', 2000)"
            )
            db.execSQL(
                "INSERT INTO pet_profiles (id, ownerUserId, ownerName, petName, species, " +
                    "breed, bio, createdAt) VALUES " +
                    "(1, 'seed-x', 'X', 'Bông', 'cat', '', 'bio', 3000)"
            )
            db.execSQL(
                "INSERT INTO meetups (id, hostPetId, ownerId, title, description, activity, " +
                    "placeName, latitude, longitude, startAt, endAt, maxParticipants, status, " +
                    "createdAt, eventType) VALUES (1, 1, 'owner', 'Walk', '', 'walk', 'Park', " +
                    "NULL, NULL, 9000000000000, NULL, NULL, 'open', 3000, 'meetup')"
            )
            db.execSQL(
                "INSERT INTO meetup_interests (id, meetupId, userId, status, createdAt, updatedAt) " +
                    "VALUES (1, 1, 'u1', 'attending', 4000, 4000)"
            )
        } finally {
            db.close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            12,
            true,
            AppDatabase.MIGRATION_11_12
        )
        try {
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM quick_statuses").use { it.singleInt() })
            migrated.query(
                "SELECT content, imageUri FROM quick_statuses WHERE id = 1"
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals("Walk", it.getString(0))
                assertTrue(it.isNull(1))
            }
            migrated.query(
                "SELECT petName, imageUri FROM pet_profiles WHERE id = 1"
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals("Bông", it.getString(0))
                assertTrue(it.isNull(1))
            }
            migrated.query(
                "SELECT status, petId FROM meetup_interests WHERE id = 1"
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals("attending", it.getString(0))
                assertTrue(it.isNull(1))
            }
            // New columns accept values after migration.
            migrated.execSQL(
                "UPDATE quick_statuses SET imageUri = 'stored/a.jpg' WHERE id = 1"
            )
            migrated.execSQL(
                "UPDATE meetup_interests SET petId = 1 WHERE id = 1"
            )
            assertEquals(
                "stored/a.jpg",
                migrated.query("SELECT imageUri FROM quick_statuses WHERE id = 1").use {
                    it.moveToFirst()
                    it.getString(0)
                }
            )
            assertEquals(
                1L,
                migrated.query("SELECT petId FROM meetup_interests WHERE id = 1").use {
                    it.moveToFirst()
                    it.getLong(0)
                }
            )
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migrate10To11_createsRoadmapTablesAndPreservesExistingData() {
        createLegacyDatabase(version = 10) { db ->
            BASE_V1_SQL.forEach(db::execSQL)
            AppDatabase.MIGRATION_1_2.migrate(db)
            AppDatabase.MIGRATION_2_3.migrate(db)
            AppDatabase.MIGRATION_3_4.migrate(db)
            AppDatabase.MIGRATION_4_5.migrate(db)
            AppDatabase.MIGRATION_5_6.migrate(db)
            AppDatabase.MIGRATION_6_7.migrate(db)
            AppDatabase.MIGRATION_7_8.migrate(db)
            AppDatabase.MIGRATION_8_9.migrate(db)
            AppDatabase.MIGRATION_9_10.migrate(db)
        }
        val db = openRawDatabase(10)
        try {
            db.execSQL(
                "INSERT INTO pets (id, name, species, breed, gender, birthDate, weightKg, " +
                    "color, microchip, ownerName, ownerPhone, photoUri, notes, createdAt) " +
                    "VALUES (1, 'Milo', 'dog', 'Golden', 'male', 0, 12.5, 'Gold', 'chip', " +
                    "'Owner', 'phone', NULL, 'note', 1000)"
            )
            db.execSQL(
                "INSERT INTO posts (id, authorName, authorUserId, petName, speciesTag, content, " +
                    "imageUri, createdAt, likeCount, likedByMe, commentCount, pendingSync, visibility) " +
                    "VALUES (1, 'Owner', 'seed-minhanh', 'Milo', 'dog', 'Hello', NULL, 2000, 3, 1, 2, 0, 'public')"
            )
            db.execSQL(
                "INSERT INTO meetups (id, hostPetId, ownerId, title, description, activity, " +
                    "placeName, latitude, longitude, startAt, endAt, maxParticipants, status, " +
                    "createdAt, eventType) VALUES (1, 1, 'owner', 'Walk', '', 'walk', 'Park', " +
                    "NULL, NULL, 9000000000000, NULL, NULL, 'open', 3000, 'workshop')"
            )
        } finally {
            db.close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            11,
            true,
            AppDatabase.MIGRATION_10_11
        )
        try {
            for (table in listOf(
                "quick_statuses", "pet_profiles", "follows", "pet_stories"
            )) {
                assertEquals(
                    "missing table $table",
                    1,
                    migrated.query(
                        "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = ?",
                        arrayOf<Any>(table)
                    ).use { it.singleInt() }
                )
            }
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM pets").use { it.singleInt() })
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM posts").use { it.singleInt() })
            migrated.query("SELECT eventType FROM meetups WHERE id = 1").use {
                assertTrue(it.moveToFirst())
                assertEquals("workshop", it.getString(0))
            }
            assertTrue(hasIndex(migrated, "follows", "index_follows_followerUserId_followeeUserId", unique = true))
            assertTrue(hasIndex(migrated, "pet_stories", "index_pet_stories_expiresAt", unique = false))
            assertTrue(hasIndex(migrated, "quick_statuses", "index_quick_statuses_createdAt", unique = false))
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migrate9To10_defaultsExistingMeetupsToMeetupType() {
        createLegacyDatabase(version = 9) { db ->
            BASE_V1_SQL.forEach(db::execSQL)
            AppDatabase.MIGRATION_1_2.migrate(db)
            AppDatabase.MIGRATION_2_3.migrate(db)
            AppDatabase.MIGRATION_3_4.migrate(db)
            AppDatabase.MIGRATION_4_5.migrate(db)
            AppDatabase.MIGRATION_5_6.migrate(db)
            AppDatabase.MIGRATION_6_7.migrate(db)
            AppDatabase.MIGRATION_7_8.migrate(db)
            AppDatabase.MIGRATION_8_9.migrate(db)
        }
        val db = openRawDatabase(9)
        try {
            db.execSQL(
                "INSERT INTO pets (id, name, species, breed, gender, birthDate, weightKg, " +
                    "color, microchip, ownerName, ownerPhone, photoUri, notes, createdAt) " +
                    "VALUES (1, 'Milo', 'dog', 'Golden', 'male', 0, 12.5, 'Gold', 'chip', " +
                    "'Owner', 'phone', NULL, 'note', 1000)"
            )
            db.execSQL(
                "INSERT INTO meetups (id, hostPetId, ownerId, title, description, activity, " +
                    "placeName, latitude, longitude, startAt, endAt, maxParticipants, status, createdAt) " +
                    "VALUES (1, 1, 'owner', 'Legacy meetup', '', 'walk', 'Park', NULL, NULL, " +
                    "9000000000000, NULL, 5, 'open', 3000)"
            )
            db.execSQL(
                "INSERT INTO meetup_requests (id, meetupId, requesterPetId, requesterId, message, " +
                    "status, createdAt, respondedAt) VALUES (1, 1, 1, 'guest', 'hi', 'pending', 3100, NULL)"
            )
        } finally {
            db.close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            10,
            true,
            AppDatabase.MIGRATION_9_10
        )
        try {
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM pets").use { it.singleInt() })
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM meetups").use { it.singleInt() })
            migrated.query(
                "SELECT title, eventType, maxParticipants FROM meetups WHERE id = 1"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Legacy meetup", cursor.getString(0))
                assertEquals("meetup", cursor.getString(1))
                assertEquals(5, cursor.getInt(2))
            }
            // Historical join requests are preserved untouched.
            assertEquals(
                1,
                migrated.query("SELECT COUNT(*) FROM meetup_requests WHERE id = 1").use { it.singleInt() }
            )
            // New event types can be stored after migration.
            migrated.execSQL(
                "INSERT INTO meetups (id, hostPetId, ownerId, title, description, activity, " +
                    "placeName, latitude, longitude, startAt, endAt, maxParticipants, status, " +
                    "createdAt, eventType) VALUES (2, 1, 'owner', 'Workshop', '', 'socialize', " +
                    "'Hall', NULL, NULL, 9000000000000, NULL, NULL, 'open', 4000, 'workshop')"
            )
            assertEquals(
                "workshop",
                migrated.query("SELECT eventType FROM meetups WHERE id = 2").use {
                    it.moveToFirst()
                    it.getString(0)
                }
            )
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migrate4To10_preservesDataAndBackfillsFeedAndImages() {
        createLegacyDatabase(version = 4) { db ->
            BASE_V1_SQL.forEach(db::execSQL)
            AppDatabase.MIGRATION_1_2.migrate(db)
            AppDatabase.MIGRATION_2_3.migrate(db)
            AppDatabase.MIGRATION_3_4.migrate(db)
        }
        val db = openRawDatabase(4)
        try {
            db.execSQL(
                "INSERT INTO pets (id, name, species, breed, gender, birthDate, weightKg, " +
                    "color, microchip, ownerName, ownerPhone, photoUri, notes, createdAt) " +
                    "VALUES (1, 'Milo', 'dog', 'Golden', 'male', 0, 12.5, 'Gold', 'chip', " +
                    "'Owner', 'phone', NULL, 'note', 1000)"
            )
            db.execSQL(
                "INSERT INTO posts (id, authorName, petName, speciesTag, content, imageUri, " +
                    "createdAt, likeCount, likedByMe, commentCount, pendingSync) " +
                    "VALUES (1, 'Owner', 'Milo', 'dog', 'Hello', 'stored/a.jpg', 2000, 3, 1, 2, 0)"
            )
            db.execSQL(
                "INSERT INTO comments (id, postId, parentId, authorName, content, createdAt) " +
                    "VALUES (1, 1, NULL, 'Friend', 'Nice', 2100)"
            )
            db.execSQL(
                "INSERT INTO meetups (id, hostPetId, ownerId, title, description, activity, " +
                    "placeName, latitude, longitude, startAt, endAt, maxParticipants, status, createdAt) " +
                    "VALUES (1, 1, 'owner', 'Walk', '', 'walk', 'Park', NULL, NULL, 5000, NULL, NULL, 'open', 3000)"
            )
            db.execSQL(
                "INSERT INTO meetup_requests (id, meetupId, requesterPetId, requesterId, message, " +
                    "status, createdAt, respondedAt) VALUES (1, 1, 1, 'other', 'hi', 'pending', 3100, NULL)"
            )
            db.execSQL(
                "INSERT INTO adoption_listings (id, petId, creatorUserId, creatorName, title, " +
                    "petName, species, breed, ageMonths, gender, description, reason, requirements, " +
                    "contactPhone, contactEmail, imageUri, status, createdAt, updatedAt) " +
                    "VALUES (1, 1, 'owner', 'Owner', 'Adopt', 'Milo', 'dog', '', NULL, 'male', " +
                    "'Friendly', '', '', '', '', 'stored/b.jpg', 'available', 4000, 4000)"
            )
            db.execSQL(
                "INSERT INTO lost_found_reports (id, kind, status, petId, creatorUserId, petName, " +
                    "species, breed, color, distinguishingFeatures, imageUri, location, occurredAt, " +
                    "description, contactPhone, contactEmail, createdAt, updatedAt) " +
                    "VALUES (1, 'lost', 'active', 1, 'owner', 'Milo', 'dog', '', '', '', NULL, " +
                    "'Park', NULL, 'Lost', '', '', 5000, 5000)"
            )
        } finally {
            db.close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            10,
            true,
            AppDatabase.MIGRATION_4_5,
            AppDatabase.MIGRATION_5_6,
            AppDatabase.MIGRATION_6_7,
            AppDatabase.MIGRATION_7_8,
            AppDatabase.MIGRATION_8_9,
            AppDatabase.MIGRATION_9_10
        )
        try {
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM pets WHERE id = 1").use { it.singleInt() })
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM posts WHERE id = 1").use { it.singleInt() })
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM comments WHERE id = 1").use { it.singleInt() })
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM meetups WHERE id = 1").use { it.singleInt() })
            assertEquals(
                "meetup",
                migrated.query("SELECT eventType FROM meetups WHERE id = 1").use {
                    it.moveToFirst()
                    it.getString(0)
                }
            )
            assertEquals(
                1,
                migrated.query("SELECT COUNT(*) FROM meetup_requests WHERE id = 1").use { it.singleInt() }
            )
            assertEquals(
                1,
                migrated.query("SELECT COUNT(*) FROM adoption_listings WHERE id = 1").use { it.singleInt() }
            )
            assertEquals(
                1,
                migrated.query("SELECT COUNT(*) FROM lost_found_reports WHERE id = 1").use { it.singleInt() }
            )

            for (table in listOf(
                "feed_items", "post_images", "reactions", "bookmarks",
                "meetup_interests", "meetup_images", "notifications"
            )) {
                assertEquals(
                    "missing table $table",
                    1,
                    migrated.query(
                        "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = ?",
                        arrayOf<Any>(table)
                    ).use { it.singleInt() }
                )
            }

            // Feed items backfilled from existing posts/meetups/adoption/lostfound.
            assertEquals(4, migrated.query("SELECT COUNT(*) FROM feed_items").use { it.singleInt() })
            migrated.query(
                "SELECT type, sourceId, createdAt FROM feed_items ORDER BY type"
            ).use { cursor ->
                val rows = mutableMapOf<String, Pair<Long, Long>>()
                while (cursor.moveToNext()) {
                    rows[cursor.getString(0)] = cursor.getLong(1) to cursor.getLong(2)
                }
                assertEquals(1L, rows["POST"]?.first)
                assertEquals(2000L, rows["POST"]?.second)
                assertEquals(1L, rows["MEETUP"]?.first)
                assertEquals(3000L, rows["MEETUP"]?.second)
                assertEquals(1L, rows["ADOPTION"]?.first)
                assertEquals(4000L, rows["ADOPTION"]?.second)
                assertEquals(1L, rows["LOST"]?.first)
                assertEquals(5000L, rows["LOST"]?.second)
            }

            // Legacy single image backfilled into post_images and post defaults preserved.
            migrated.query(
                "SELECT postId, imageUri, position FROM post_images"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1L, cursor.getLong(0))
                assertEquals("stored/a.jpg", cursor.getString(1))
                assertEquals(0, cursor.getInt(2))
                assertEquals(1, cursor.count)
            }
            migrated.query(
                "SELECT visibility, authorUserId, petId FROM posts WHERE id = 1"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("public", cursor.getString(0))
                assertTrue(cursor.isNull(1))
                assertTrue(cursor.isNull(2))
            }
            assertEquals(0, migrated.query("SELECT COUNT(*) FROM reactions").use { it.singleInt() })
            assertEquals(0, migrated.query("SELECT COUNT(*) FROM meetup_interests").use { it.singleInt() })

            assertTrue(
                hasIndex(migrated, "feed_items", "index_feed_items_type_sourceId", unique = true)
            )
            assertTrue(
                hasIndex(
                    migrated,
                    "reactions",
                    "index_reactions_targetType_targetId_userId",
                    unique = true
                )
            )
            assertTrue(hasIndex(migrated, "bookmarks", "index_bookmarks_postId_userId", unique = true))
            assertTrue(
                hasIndex(
                    migrated,
                    "meetup_interests",
                    "index_meetup_interests_meetupId_userId",
                    unique = true
                )
            )

            // Unique constraints reject duplicates.
            assertThrows(SQLiteException::class.java) {
                migrated.execSQL(
                    "INSERT INTO feed_items (type, sourceId, createdAt, updatedAt) " +
                        "VALUES ('POST', 1, 1, 1)"
                )
            }
            migrated.execSQL(
                "INSERT INTO reactions (targetType, targetId, userId, type, createdAt) " +
                    "VALUES ('POST', 1, 'u1', 'like', 100)"
            )
            assertThrows(SQLiteException::class.java) {
                migrated.execSQL(
                    "INSERT INTO reactions (targetType, targetId, userId, type, createdAt) " +
                        "VALUES ('POST', 1, 'u1', 'like', 101)"
                )
            }
        } finally {
            migrated.close()
        }
    }

    @Test
    fun migrate1To15_preservesBaseDataAndValidatesLatestSchema() {
        createLegacyDatabase(version = 1) { db ->
            BASE_V1_SQL.forEach(db::execSQL)
        }
        insertDogAndPost()
        val migrated = helper.runMigrationsAndValidate(
            dbName,
            15,
            true,
            *AppDatabase.ALL_MIGRATIONS
        )
        try {
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM pets").use { it.singleInt() })
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM posts").use { it.singleInt() })
            assertEquals(1, migrated.query("SELECT COUNT(*) FROM feed_items").use { it.singleInt() })
            assertEquals(0, migrated.query("SELECT COUNT(*) FROM post_images").use { it.singleInt() })
            assertEquals(0, migrated.query("SELECT COUNT(*) FROM sync_entities").use { it.singleInt() })
        } finally {
            migrated.close()
        }
    }

    private fun createLegacyDatabase(
        version: Int,
        onCreate: (SupportSQLiteDatabase) -> Unit
    ) {
        context.deleteDatabase(dbName)
        val callback = object : SupportSQLiteOpenHelper.Callback(version) {
            override fun onCreate(db: SupportSQLiteDatabase) = onCreate(db)

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(callback)
            .build()
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(configuration)
        openHelper.writableDatabase.close()
        openHelper.close()
    }

    private fun openRawDatabase(version: Int): SupportSQLiteDatabase {
        val callback = object : SupportSQLiteOpenHelper.Callback(version) {
            override fun onCreate(db: SupportSQLiteDatabase) = Unit
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(callback)
            .build()
        return FrameworkSQLiteOpenHelperFactory().create(configuration).writableDatabase
    }

    private fun insertDogAndPost() {
        val db = openRawDatabase(1)
        try {
            db.execSQL(
                "INSERT INTO pets (id, name, species, breed, gender, birthDate, weightKg, " +
                    "color, microchip, ownerName, ownerPhone, photoUri, notes, createdAt) " +
                    "VALUES (1, 'Milo', 'dog', 'Golden', 'male', 0, 12.5, 'Gold', 'chip', " +
                    "'Owner', 'phone', NULL, 'note', 1000)"
            )
            db.execSQL(
                "INSERT INTO posts (authorName, petName, speciesTag, content, imageUri, " +
                    "createdAt, likeCount, likedByMe, commentCount, pendingSync) " +
                "VALUES ('Owner', 'Milo', 'dog', 'Hello', NULL, 1000, 0, 0, 0, 0)"
            )
        } finally {
            db.close()
        }
    }

    private fun applicationInsert(
        id: Long,
        listingId: Long,
        applicantUserId: String,
        status: String,
        updatedAt: Long
    ): String =
        "INSERT INTO adoption_applications (id, listingId, applicantUserId, applicantName, " +
            "contactPhone, contactEmail, message, status, createdAt, updatedAt) VALUES (" +
            "$id, $listingId, '$applicantUserId', 'Applicant', '', '', '', " +
            "'$status', $updatedAt, $updatedAt)"

    private fun hasIndex(
        db: SupportSQLiteDatabase,
        table: String,
        indexName: String,
        unique: Boolean
    ): Boolean {
        db.query("PRAGMA index_list(`$table`)").use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(cursor.getColumnIndexOrThrow("name"))
                val isUnique = cursor.getInt(cursor.getColumnIndexOrThrow("unique")) == 1
                if (name == indexName) return isUnique == unique
            }
        }
        return false
    }

    private fun hasForeignKey(
        db: SupportSQLiteDatabase,
        table: String,
        parentTable: String,
        childColumn: String,
        onDelete: String
    ): Boolean {
        db.query("PRAGMA foreign_key_list(`$table`)").use { cursor ->
            while (cursor.moveToNext()) {
                val parent = cursor.getString(cursor.getColumnIndexOrThrow("table"))
                val from = cursor.getString(cursor.getColumnIndexOrThrow("from"))
                val deleteAction = cursor.getString(cursor.getColumnIndexOrThrow("on_delete"))
                if (parent == parentTable && from == childColumn && deleteAction == onDelete) {
                    return true
                }
            }
        }
        return false
    }

    private fun Cursor.singleInt(): Int {
        moveToFirst()
        return getInt(0)
    }

    private companion object {
        val BASE_V1_SQL = listOf(
            "CREATE TABLE IF NOT EXISTS `pets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `species` TEXT NOT NULL, `breed` TEXT NOT NULL, " +
                "`gender` TEXT NOT NULL, `birthDate` INTEGER NOT NULL, `weightKg` REAL NOT NULL, " +
                "`color` TEXT NOT NULL, `microchip` TEXT NOT NULL, `ownerName` TEXT NOT NULL, " +
                "`ownerPhone` TEXT NOT NULL, `photoUri` TEXT, `notes` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `vaccinations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT " +
                "NOT NULL, `petId` INTEGER NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                "`date` INTEGER NOT NULL, `nextDueDate` INTEGER, `clinic` TEXT NOT NULL, " +
                "`vetName` TEXT NOT NULL, `note` TEXT NOT NULL, `reminderEnabled` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, FOREIGN KEY(`petId`) REFERENCES `pets`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_vaccinations_petId` ON `vaccinations` (`petId`)",
            "CREATE TABLE IF NOT EXISTS `medical_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT " +
                "NOT NULL, `petId` INTEGER NOT NULL, `date` INTEGER NOT NULL, `clinic` TEXT NOT NULL, " +
                "`vetName` TEXT NOT NULL, `diagnosis` TEXT NOT NULL, `prescription` TEXT NOT NULL, " +
                "`note` TEXT NOT NULL, `photoUri` TEXT, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`petId`) REFERENCES `pets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_medical_records_petId` ON `medical_records` (`petId`)",
            "CREATE TABLE IF NOT EXISTS `weight_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT " +
                "NOT NULL, `petId` INTEGER NOT NULL, `date` INTEGER NOT NULL, " +
                "`weightKg` REAL NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`petId`) REFERENCES `pets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_weight_entries_petId` ON `weight_entries` (`petId`)",
            "CREATE TABLE IF NOT EXISTS `posts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`remoteId` TEXT, `authorName` TEXT NOT NULL, `petName` TEXT NOT NULL, " +
                "`speciesTag` TEXT NOT NULL, `content` TEXT NOT NULL, `imageUri` TEXT, " +
                "`createdAt` INTEGER NOT NULL, `likeCount` INTEGER NOT NULL, " +
                "`likedByMe` INTEGER NOT NULL, `commentCount` INTEGER NOT NULL, " +
                "`pendingSync` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `comments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`postId` INTEGER NOT NULL, `parentId` INTEGER, `authorName` TEXT NOT NULL, " +
                "`content` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`postId`) REFERENCES `posts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_comments_postId` ON `comments` (`postId`)"
        )
    }
}
