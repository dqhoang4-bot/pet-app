package com.pethealth.passport.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.pethealth.passport.data.local.dao.AdoptionDao
import com.pethealth.passport.data.local.dao.BookmarkDao
import com.pethealth.passport.data.local.dao.CommunityDao
import com.pethealth.passport.data.local.dao.FeedDao
import com.pethealth.passport.data.local.dao.HealthDao
import com.pethealth.passport.data.local.dao.ImageReferenceDao
import com.pethealth.passport.data.local.dao.JourneyDao
import com.pethealth.passport.data.local.dao.LostFoundDao
import com.pethealth.passport.data.local.dao.MeetupDao
import com.pethealth.passport.data.local.dao.NotificationDao
import com.pethealth.passport.data.local.dao.PetDao
import com.pethealth.passport.data.local.dao.ReactionDao
import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.Bookmark
import com.pethealth.passport.data.local.entity.Comment
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.LostFoundSighting
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.MeetupImage
import com.pethealth.passport.data.local.entity.MeetupInterest
import com.pethealth.passport.data.local.entity.MeetupRequest
import com.pethealth.passport.data.local.entity.MemoryImage
import com.pethealth.passport.data.local.entity.MedicalRecord
import com.pethealth.passport.data.local.entity.Notification
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.PetMemory
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.PostImage
import com.pethealth.passport.data.local.entity.Reaction
import com.pethealth.passport.data.local.entity.Vaccination
import com.pethealth.passport.data.local.entity.WeightEntry

@Database(
    entities = [
        Pet::class,
        Vaccination::class,
        MedicalRecord::class,
        WeightEntry::class,
        Post::class,
        PostImage::class,
        Comment::class,
        Reaction::class,
        Bookmark::class,
        FeedItem::class,
        Notification::class,
        PetMemory::class,
        MemoryImage::class,
        Meetup::class,
        MeetupInterest::class,
        MeetupImage::class,
        MeetupRequest::class,
        AdoptionListing::class,
        AdoptionApplication::class,
        LostFoundReport::class,
        LostFoundSighting::class
    ],
    version = 9,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun petDao(): PetDao
    abstract fun healthDao(): HealthDao
    abstract fun communityDao(): CommunityDao
    abstract fun reactionDao(): ReactionDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun feedDao(): FeedDao
    abstract fun notificationDao(): NotificationDao
    abstract fun journeyDao(): JourneyDao
    abstract fun meetupDao(): MeetupDao
    abstract fun adoptionDao(): AdoptionDao
    abstract fun lostFoundDao(): LostFoundDao
    abstract fun imageReferenceDao(): ImageReferenceDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pet_memories` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, " +
                        "`petId` INTEGER NOT NULL, " +
                        "`ownerId` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`description` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, " +
                        "`occurredAt` INTEGER NOT NULL, " +
                        "`privacy` TEXT NOT NULL, " +
                        "`linkedPostId` INTEGER, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`petId`) REFERENCES `pets`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_pet_memories_petId` " +
                        "ON `pet_memories` (`petId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_pet_memories_petId_occurredAt` " +
                        "ON `pet_memories` (`petId`, `occurredAt`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `memory_images` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, " +
                        "`memoryId` INTEGER NOT NULL, " +
                        "`imageUri` TEXT NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`memoryId`) REFERENCES `pet_memories`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_memory_images_memoryId_position` " +
                        "ON `memory_images` (`memoryId`, `position`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `meetups` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, " +
                        "`hostPetId` INTEGER NOT NULL, " +
                        "`ownerId` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`description` TEXT NOT NULL, " +
                        "`activity` TEXT NOT NULL, " +
                        "`placeName` TEXT NOT NULL, " +
                        "`latitude` REAL, " +
                        "`longitude` REAL, " +
                        "`startAt` INTEGER NOT NULL, " +
                        "`endAt` INTEGER, " +
                        "`maxParticipants` INTEGER, " +
                        "`status` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`hostPetId`) REFERENCES `pets`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_meetups_hostPetId` " +
                        "ON `meetups` (`hostPetId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_meetups_status` " +
                        "ON `meetups` (`status`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_meetups_status_startAt` " +
                        "ON `meetups` (`status`, `startAt`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `meetup_requests` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, " +
                        "`meetupId` INTEGER NOT NULL, " +
                        "`requesterPetId` INTEGER NOT NULL, " +
                        "`requesterId` TEXT NOT NULL, " +
                        "`message` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`respondedAt` INTEGER, " +
                        "FOREIGN KEY(`meetupId`) REFERENCES `meetups`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(`requesterPetId`) REFERENCES `pets`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_meetup_requests_meetupId` " +
                        "ON `meetup_requests` (`meetupId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_meetup_requests_requesterPetId` " +
                        "ON `meetup_requests` (`requesterPetId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_meetup_requests_meetupId_requesterId` " +
                        "ON `meetup_requests` (`meetupId`, `requesterId`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `adoption_listings` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, " +
                        "`petId` INTEGER, " +
                        "`creatorUserId` TEXT NOT NULL, " +
                        "`creatorName` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`petName` TEXT NOT NULL, " +
                        "`species` TEXT NOT NULL, " +
                        "`breed` TEXT NOT NULL, " +
                        "`ageMonths` INTEGER, " +
                        "`gender` TEXT NOT NULL, " +
                        "`description` TEXT NOT NULL, " +
                        "`reason` TEXT NOT NULL, " +
                        "`requirements` TEXT NOT NULL, " +
                        "`contactPhone` TEXT NOT NULL, " +
                        "`contactEmail` TEXT NOT NULL, " +
                        "`imageUri` TEXT, " +
                        "`status` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`petId`) REFERENCES `pets`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE SET NULL )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_adoption_listings_petId` " +
                        "ON `adoption_listings` (`petId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `adoption_applications` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, " +
                        "`listingId` INTEGER NOT NULL, " +
                        "`applicantUserId` TEXT NOT NULL, " +
                        "`applicantName` TEXT NOT NULL, " +
                        "`contactPhone` TEXT NOT NULL, " +
                        "`contactEmail` TEXT NOT NULL, " +
                        "`message` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`listingId`) REFERENCES `adoption_listings`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_adoption_applications_listingId` " +
                        "ON `adoption_applications` (`listingId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `lost_found_reports` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, " +
                        "`kind` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`petId` INTEGER, " +
                        "`creatorUserId` TEXT NOT NULL, " +
                        "`petName` TEXT NOT NULL, " +
                        "`species` TEXT NOT NULL, " +
                        "`breed` TEXT NOT NULL, " +
                        "`color` TEXT NOT NULL, " +
                        "`distinguishingFeatures` TEXT NOT NULL, " +
                        "`imageUri` TEXT, " +
                        "`location` TEXT NOT NULL, " +
                        "`occurredAt` INTEGER, " +
                        "`description` TEXT NOT NULL, " +
                        "`contactPhone` TEXT NOT NULL, " +
                        "`contactEmail` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`petId`) REFERENCES `pets`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE SET NULL )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_lost_found_reports_petId` " +
                        "ON `lost_found_reports` (`petId`)"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `lost_found_sightings` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, " +
                        "`reportId` INTEGER NOT NULL, " +
                        "`reporterUserId` TEXT NOT NULL, " +
                        "`reporterName` TEXT NOT NULL, " +
                        "`location` TEXT NOT NULL, " +
                        "`sightedAt` INTEGER, " +
                        "`description` TEXT NOT NULL, " +
                        "`imageUri` TEXT, " +
                        "`contactPhone` TEXT NOT NULL, " +
                        "`contactEmail` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`reportId`) REFERENCES `lost_found_reports`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_lost_found_sightings_reportId` " +
                        "ON `lost_found_sightings` (`reportId`)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "DELETE FROM `adoption_applications` WHERE EXISTS (" +
                        "SELECT 1 FROM `adoption_applications` AS `better` " +
                        "WHERE `better`.`listingId` = `adoption_applications`.`listingId` " +
                        "AND `better`.`applicantUserId` = `adoption_applications`.`applicantUserId` " +
                        "AND `better`.`id` != `adoption_applications`.`id` " +
                        "AND (" +
                        "CASE `better`.`status` WHEN 'accepted' THEN 0 WHEN 'pending' THEN 1 ELSE 2 END " +
                        "< CASE `adoption_applications`.`status` WHEN 'accepted' THEN 0 WHEN 'pending' THEN 1 ELSE 2 END " +
                        "OR (" +
                        "CASE `better`.`status` WHEN 'accepted' THEN 0 WHEN 'pending' THEN 1 ELSE 2 END " +
                        "= CASE `adoption_applications`.`status` WHEN 'accepted' THEN 0 WHEN 'pending' THEN 1 ELSE 2 END " +
                        "AND (`better`.`updatedAt` > `adoption_applications`.`updatedAt` " +
                        "OR (`better`.`updatedAt` = `adoption_applications`.`updatedAt` " +
                        "AND `better`.`id` > `adoption_applications`.`id`))" +
                        ")))"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_adoption_applications_listingId_applicantUserId` " +
                        "ON `adoption_applications` (`listingId`, `applicantUserId`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `feed_items` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`sourceId` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_feed_items_type_sourceId` " +
                        "ON `feed_items` (`type`, `sourceId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_feed_items_createdAt` " +
                        "ON `feed_items` (`createdAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_feed_items_type_createdAt` " +
                        "ON `feed_items` (`type`, `createdAt`)"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `feed_items` (`type`, `sourceId`, `createdAt`, `updatedAt`) " +
                        "SELECT 'POST', `id`, `createdAt`, `createdAt` FROM `posts`"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `feed_items` (`type`, `sourceId`, `createdAt`, `updatedAt`) " +
                        "SELECT 'MEETUP', `id`, `createdAt`, `createdAt` FROM `meetups`"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `feed_items` (`type`, `sourceId`, `createdAt`, `updatedAt`) " +
                        "SELECT 'ADOPTION', `id`, `createdAt`, `createdAt` FROM `adoption_listings`"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `feed_items` (`type`, `sourceId`, `createdAt`, `updatedAt`) " +
                        "SELECT 'LOST', `id`, `createdAt`, `createdAt` FROM `lost_found_reports` " +
                        "WHERE `kind` = 'lost'"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `feed_items` (`type`, `sourceId`, `createdAt`, `updatedAt`) " +
                        "SELECT 'FOUND', `id`, `createdAt`, `createdAt` FROM `lost_found_reports` " +
                        "WHERE `kind` = 'found'"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `post_images` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`postId` INTEGER NOT NULL, " +
                        "`imageUri` TEXT NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`postId`) REFERENCES `posts`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_post_images_postId` " +
                        "ON `post_images` (`postId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_post_images_postId_position` " +
                        "ON `post_images` (`postId`, `position`)"
                )
                db.execSQL("ALTER TABLE `posts` ADD COLUMN `petId` INTEGER")
                db.execSQL(
                    "ALTER TABLE `posts` ADD COLUMN `visibility` TEXT NOT NULL DEFAULT 'public'"
                )
                db.execSQL("ALTER TABLE `posts` ADD COLUMN `authorUserId` TEXT")
                db.execSQL(
                    "INSERT INTO `post_images` (`postId`, `imageUri`, `position`) " +
                        "SELECT `id`, `imageUri`, 0 FROM `posts` " +
                        "WHERE `imageUri` IS NOT NULL AND `imageUri` != ''"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reactions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`targetType` TEXT NOT NULL, " +
                        "`targetId` INTEGER NOT NULL, " +
                        "`userId` TEXT NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_reactions_targetType_targetId` " +
                        "ON `reactions` (`targetType`, `targetId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_reactions_targetType_targetId_userId` " +
                        "ON `reactions` (`targetType`, `targetId`, `userId`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bookmarks` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`postId` INTEGER NOT NULL, " +
                        "`userId` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`postId`) REFERENCES `posts`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_bookmarks_postId` " +
                        "ON `bookmarks` (`postId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_bookmarks_postId_userId` " +
                        "ON `bookmarks` (`postId`, `userId`)"
                )
                db.execSQL("ALTER TABLE `comments` ADD COLUMN `authorUserId` TEXT")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `meetup_interests` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`meetupId` INTEGER NOT NULL, " +
                        "`userId` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`meetupId`) REFERENCES `meetups`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_meetup_interests_meetupId` " +
                        "ON `meetup_interests` (`meetupId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_meetup_interests_meetupId_userId` " +
                        "ON `meetup_interests` (`meetupId`, `userId`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `meetup_images` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`meetupId` INTEGER NOT NULL, " +
                        "`imageUri` TEXT NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`meetupId`) REFERENCES `meetups`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_meetup_images_meetupId` " +
                        "ON `meetup_images` (`meetupId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS " +
                        "`index_meetup_images_meetupId_position` " +
                        "ON `meetup_images` (`meetupId`, `position`)"
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `notifications` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`recipientUserId` TEXT NOT NULL, " +
                        "`actorUserId` TEXT, " +
                        "`actorName` TEXT NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`targetType` TEXT NOT NULL, " +
                        "`targetId` INTEGER NOT NULL, " +
                        "`message` TEXT NOT NULL, " +
                        "`read` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_notifications_recipientUserId_createdAt` " +
                        "ON `notifications` (`recipientUserId`, `createdAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_notifications_recipientUserId_read` " +
                        "ON `notifications` (`recipientUserId`, `read`)"
                )
            }
        }

        val ALL_MIGRATIONS = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9
        )

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "pet_health_passport.db"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also { instance = it }
            }
    }
}
