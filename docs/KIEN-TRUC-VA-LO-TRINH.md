# Sổ khám thú cưng — Kiến trúc hệ thống và lộ trình

Tài liệu này phản ánh trạng thái mã nguồn sau khi tích hợp đầy đủ bốn feature:
Pet Journey, Pet Meetup, Adoption và Lost & Found.

---

## 1. Tổng quan

Ứng dụng Android quản lý hồ sơ sức khỏe thú cưng, chạy offline-first:
- Hồ sơ nhiều thú cưng, tiêm phòng/tẩy giun, bệnh án, biểu đồ cân nặng.
- Nhắc nhở tiêm phòng bằng WorkManager, QR hồ sơ offline.
- Cẩm nang chăm sóc, trắc nghiệm, danh bạ phòng khám, bảng tin cộng đồng.
- **Pet Journey**: kỷ niệm theo thú cưng, nhiều ảnh, privacy, chia sẻ lên Community.
- **Pet Meetup**: tạo buổi gặp mặt, gửi/duyệt yêu cầu tham gia, giới hạn người tham gia.
- **Adoption**: đăng tin nhận nuôi, gửi/duyệt/từ chối/hủy đơn nhận nuôi.
- **Lost & Found**: báo thất lạc/tìm thấy, ghi nhận lần nhìn thấy, đánh dấu đoàn tụ/đóng tin.

Thông tin kỹ thuật:
- Package: `com.pethealth.passport`
- Kotlin 2.0.21, JVM 17, AGP 8.7.3, Gradle 8.9 (wrapper), KSP 2.0.21-1.0.28.
- compileSdk/targetSdk 35, minSdk 24.
- ViewBinding + XML, Material 3, Navigation Component 2.8.4, Room 2.6.1, Coroutines/Flow.
- Coil 2.7.0, MPAndroidChart 3.1.0, ZXing 3.5.3, WorkManager 2.9.1.
- Firebase chỉ là optional cho đồng bộ Community; không có Firebase Auth/Storage, Maps SDK.

---

## 2. Kiến trúc phân tầng

```
UI (Fragment + Adapter + ViewBinding)
        ↓ collectFlow / StateFlow
ViewModel (viewModelScope, stateIn WhileSubscribed)
        ↓
Repository (Pet, Health, Community, Content, Settings,
            Journey, Meetup, Adoption, LostFound)
        ↓                              ↓
Room DAO / SharedPreferences       Firebase Firestore (tuỳ chọn)
        ↓
SQLite pet_health_passport.db (version 9) + filesDir/images
```

- DI thủ công qua `AppContainer`, tạo một lần trong `PetHealthApp`.
- `ImageStore` triển khai interface `ImageStorage`; ảnh được copy vào
  `filesDir/images/img_<uuid>.jpg`, DB lưu đường dẫn.
- `ImageReferenceChecker` + `ImageReferenceDao` kiểm tra ảnh còn được tham chiếu
  bởi bất kỳ bảng nào (Pet, MedicalRecord, Post, PostImage, MeetupImage, MemoryImage,
  AdoptionListing, LostFoundReport, LostFoundSighting) trước khi xóa file ảnh; việc xóa
  là best-effort và chạy sau khi thao tác DB hoàn tất.
- **Feed xã hội (version 9, điều chỉnh ở Phase 1)**: `FeedItem` là chỉ mục thống nhất
  (type, sourceId) trỏ tới `Post`/`Meetup`/`AdoptionListing`/`LostFoundReport` (không lưu
  nội dung, không FK đa hình); `FeedRepository` ghép dữ liệu từ các domain repository và
  sắp xếp mới nhất trước. Community chỉ hiển thị `COMMUNITY_TYPES` = POST/ADOPTION/LOST/FOUND
  (Event có tab riêng, không trộn vào feed Community; dữ liệu `feed_items` TYPE_MEETUP cũ giữ nguyên).
- **Community UI**: FAB góc dưới-phải mở `BottomSheetDialogFragment` (Bài viết chung / Tin nhận nuôi /
  Tin thất lạc / Tin tìm thấy); mỗi lựa chọn mở composer/form tương ứng rồi quay lại feed, giữ filter.
  Filter chip: Tất cả / Bài viết chung / Nhận nuôi / Thất lạc & Tìm thấy.
- **Event UI**: tab Event (đổi nhãn từ Meetup), filter theo `eventType`, tạo sự kiện từ tab Event
  (form có Title, Description, Loại sự kiện, Hoạt động, Địa điểm, thời gian, ảnh). Giữ nguyên class/DAO
  internal `Meetup*` để giảm rủi ro; `MeetupRequest` legacy và `MeetupInterest` vẫn hoạt động.
- **More**: thêm nhóm "Cá nhân": Bài viết của tôi, Tin nhận nuôi của tôi, Đơn nhận nuôi của tôi,
  Báo tin của tôi, Sự kiện của tôi, Sự kiện tôi tham gia (reuse các màn list hiện có với arg lọc),
  giữ nguyên Profile/Notifications/Settings và các mục nội dung/công cụ cũ. Card Khám phá thú cưng
  nằm trong mục Công cụ.
- **Roadmap local-first (v11)**: Quick Status (preset 1 chạm, card trong feed, filter Bài viết chung
  gồm POST + QUICK_STATUS); Pet Discovery (hồ sơ thú cưng seed + màn chi tiết + Follow/Unfollow,
  unique follower+followee); Following feed (chip "Đang theo dõi" lọc theo authorId đã follow);
  Pet Moments/Stories (thanh story ở đầu Cộng đồng, tạo story ảnh + caption, hết hạn 24h, thả tim
  dùng bảng `reactions` targetType STORY); Quick Meetup (nút "Tạo nhanh" trong tab Sự kiện, tạo
  Meetup trong 1 chạm qua cùng EventRepository, không thêm module mới).
- Không làm backend đa người dùng/Firebase Auth vì chưa có `app/google-services.json`; dữ liệu
  social vẫn local-first (profile/story/follow/status minh họa bằng seed).
- **Phase 2 nâng cấp social**: Quick Status thêm text tự do + ảnh tuỳ chọn + reaction
  (`Reaction` targetType `QUICK_STATUS`) + mở pet/author profile; Pet Discovery thêm filter
  species/breed, ảnh profile; Pet Profile hiển thị follower count + posts/statuses công khai;
  Following list riêng; màn "Bài viết đã lưu" trong More → Cá nhân; click author mở profile;
  Quick Meetup chọn title/place/activity, `MeetupInterest.petId` để hiển thị thú cưng tham gia.
  Seed thêm PetProfile cho pet của local user để link Quick Status → pet profile hoạt động.
  Giới hạn domain: comment/bookmark vẫn gắn FK `postId` nên không áp dụng cho Quick Status/Adoption/LostFound.
- **Phase 2 (social experience, v13)**: Quick Status thống nhất vào `posts` (`contentType=quick_status`,
  `statusKey`) → reply/comment/bookmark/reaction/PostDetail dùng chung; QuickStatusRepository riêng
  đã bỏ, bảng `quick_statuses` cũ chỉ còn legacy. Follow hỗ trợ target `OWNER` và `PET` (follower
  counts thật, Following list target-aware, Following feed lọc owner hoặc pet-name đã follow).
  Thêm `OwnerProfileFragment` (public owner profile: pets, posts/statuses, follower/following
  counts, follow owner) + `FollowersFragment`; PetProfile owner clickable → OwnerProfile;
  feed/PostDetail/comment author → OwnerProfile (của mình → ProfileFragment). Pet Discovery thêm
  search (tên/owner/loài/giống), sort Mới thêm / Nhiều người theo dõi (từ follow thật), badge
  "Demo" cho seed `seed-`, entry point ở tab Thú cưng + More. Comment có nút reaction UI (dùng
  Reaction target COMMENT). Bookmarked posts lọc nội dung đã xoá an toàn. Quick Meetup: chọn
  host pet, time preset, activity, place; hiển thị legacy accepted requests read-only; giữ nguyên
  `MeetupRequest`/capacity. Demo reset an toàn (`DatabaseSeeder.resetDemoData()`): chỉ xoá dữ liệu
  tiền tố `seed-` rồi seed lại demo, giữ nguyên pet/health/journey/bài viết và `localUserId` của
  người dùng; Settings nút "Đặt lại dữ liệu mẫu" gọi reset demo này.
- **Social**: `PostImage` (tối đa 10 ảnh/bài, unique postId+position), `Reaction`
  (unique targetType+targetId+userId), `Bookmark` (unique postId+userId), reply 1 cấp
  (`comments.parentId` + `authorUserId`), `Notification` (local-only), `MeetupInterest`
  (unique meetupId+userId; status interested/attending, không giới hạn sức chứa/không duyệt),
  `MeetupImage`. Bảng `meetup_requests` và cột `meetups.maxParticipants` được giữ nguyên
  để bảo toàn dữ liệu cũ; UI meetup mới dùng MeetupInterest.
- Thêm cột `posts.petId`, `posts.visibility` (mặc định `public`), `posts.authorUserId`
  (legacy null fallback theo `authorName`).
- Bottom navigation 5 tab: Home, Pets, Community (feed trộn + composer inline), Meetup
  (discovery), More; Profile & Notifications mở từ More.

---

## 3. Database — Room version 9

### Entity (21)
- Base: `Pet`, `Vaccination`, `MedicalRecord`, `WeightEntry`, `Post`, `PostImage`, `Comment`.
- Social: `Reaction`, `Bookmark`, `FeedItem`, `Notification`.
- Pet Journey: `PetMemory`, `MemoryImage`.
- Pet Meetup: `Meetup`, `MeetupInterest`, `MeetupImage`, `MeetupRequest` (legacy).
- Adoption: `AdoptionListing`, `AdoptionApplication`.
- Lost & Found: `LostFoundReport`, `LostFoundSighting`.

### DAO (12)
- `PetDao`, `HealthDao`, `CommunityDao`, `ReactionDao`, `BookmarkDao`, `FeedDao`,
  `NotificationDao`.
- `JourneyDao`, `MeetupDao`.
- `AdoptionDao`, `LostFoundDao`.
- `ImageReferenceDao` (đếm tham chiếu ảnh phục vụ cleanup).

### Migration
- `MIGRATION_1_2`: tạo `pet_memories`, `memory_images`, `meetups`, `meetup_requests`
  cùng FK/index (Pet Journey + Pet Meetup).
- `MIGRATION_2_3`: tạo `adoption_listings`, `adoption_applications`,
  `lost_found_reports`, `lost_found_sightings` cùng FK/index (Adoption + LostFound).
- `MIGRATION_3_4`: deduplicate `adoption_applications` theo
  (`listingId`, `applicantUserId`) — ưu tiên giữ `accepted` > `pending` > trạng thái khác,
  rồi `updatedAt`/`id` mới hơn — và thêm unique index
  `index_adoption_applications_listingId_applicantUserId`.
- `MIGRATION_4_5`: tạo `feed_items` (unique `(type, sourceId)`) và backfill từ
  posts/meetups/adoption_listings/lost_found_reports.
- `MIGRATION_5_6`: tạo `post_images`, thêm cột `posts.petId`, `posts.visibility`
  (default `public`), `posts.authorUserId`; backfill ảnh legacy `posts.imageUri` → `post_images`.
- `MIGRATION_6_7`: tạo `reactions`, `bookmarks`; thêm `comments.authorUserId`.
- `MIGRATION_7_8`: tạo `meetup_interests`, `meetup_images`; giữ nguyên `meetup_requests`.
- `MIGRATION_8_9`: tạo `notifications`.
- `MIGRATION_9_10`: thêm cột `meetups.eventType` (default `meetup`) để phân loại Event
  (Meetup/Workshop/Competition/Gathering/Other); dữ liệu meetup cũ giữ nguyên và mặc định là `meetup`.
- `MIGRATION_10_11`: tạo `quick_statuses`, `pet_profiles`, `follows` (unique follower+followee),
  `pet_stories` (có `expiresAt`, 24h) cho Quick Status, Pet Discovery, Follow, Pet Moments/Stories.
- `MIGRATION_11_12`: thêm cột nullable `quick_statuses.imageUri`, `pet_profiles.imageUri`,
  `meetup_interests.petId` (Phase 2: ảnh Quick Status/Pet Profile, pet tham gia event).
- `MIGRATION_12_13`: thêm `posts.contentType/statusKey/legacyStatusId`; copy toàn bộ
  `quick_statuses` sang `posts` (contentType='quick_status'), remap `feed_items` & `reactions`
  sang POST; rebuild `follows` thành target `OWNER`/`PET` (targetId string, ownerUserId
  denormalized, unique follower+targetType+targetId; dữ liệu cũ thành OWNER); giữ nguyên bảng
  `quick_statuses` cũ để bảo toàn dữ liệu.
- Schema export tại `app/schemas/com.pethealth.passport.data.local.AppDatabase/13.json`.
- Không dùng `fallbackToDestructiveMigration()`; dữ liệu cũ được giữ khi nâng cấp.
- `FeedDao.cleanupOrphans()` chạy lúc khởi động để dọn feed index mồ côi (cascade xóa pet).

### Quan hệ chính
- `Pet` xóa → dữ liệu sức khỏe, `pet_memories`, `memory_images`, `meetups`,
  `meetup_requests` cascade.
- `adoption_listings.petId` / `lost_found_reports.petId` → `ON DELETE SET NULL`.
- `adoption_applications.listingId` → `ON DELETE CASCADE`.
- `lost_found_sightings.reportId` → `ON DELETE CASCADE`.
- `adoption_applications` có unique index (`listingId`, `applicantUserId`).
- `memory_images` có unique index (`memoryId`, `position`).
- `meetup_requests` có unique index (`meetupId`, `requesterId`).

### SharedPreferences (`pet_health_settings`)
`language`, `owner_name`, `reminder_enabled`, `reminder_hour`, `seeded`,
`local_user_id`.

`SettingsRepository.localUserId` là nguồn duy nhất sinh UUID và lưu bền; được
`JourneyRepository`, `MeetupRepository`, `AdoptionRepository`,
`LostFoundRepository` dùng chung thông qua `AppContainer` để kiểm tra quyền sở hữu.
`ownerName` chỉ là tên hiển thị, không dùng làm khóa quyền sở hữu trong bốn feature.

---

## 4. Repository và nghiệp vụ

### Pet Journey (`JourneyRepository`)
- CRUD kỷ niệm theo `petId`, timeline sắp xếp `occurredAt` giảm dần.
- Nhiều ảnh có thứ tự (`position`), xóa ảnh cũ khi cập nhật/xóa nếu không còn tham chiếu.
- Privacy `private`/`shared`; chia sẻ tạo Post Community và đánh dấu đã chia sẻ.
- Kiểm tra owner qua `ownerId == localUserId`; transaction cho thao tác nhiều bảng.

### Pet Meetup (`MeetupRepository`)
- Tạo meetup (activity mặc định `walk`), trạng thái `open/full/cancelled/completed`.
- Request lifecycle `pending/accepted/rejected/cancelled`; chủ meetup duyệt/từ chối.
- Giới hạn `maxParticipants`; không tự tham gia meetup của mình; chống trùng request.
- Transaction cho join/respond/cancel; tự đánh dấu `completed` khi quá giờ.

### Adoption (`AdoptionRepository`)
- Listing chuyển giữa `available`, `adopted`, `closed`.
- Chỉ owner được sửa/đóng/xóa/duyệt đơn; khóa sửa listing đã `adopted`/`closed`.
- Một applicant tối đa một application cho mỗi listing (Repository + unique index DB).
- Gửi lại sau `rejected`/`cancelled` được phép: tái kích hoạt chính application cũ sang
  `pending` với thông tin mới (không tạo bản ghi trùng).
- `acceptApplicationTransaction`: accept đơn pending, chuyển listing sang `adopted`,
  reject các đơn pending còn lại trong cùng transaction Room.
- Ảnh listing được copy qua `ImageStorage`; ảnh cũ/ảnh listing khi xóa được cleanup an toàn.

### Lost & Found (`LostFoundRepository`)
- Report `lost`/`found`, trạng thái `active/reunited/closed`.
- Chỉ owner được sửa/đổi trạng thái/xóa report; khóa sửa report sau khi `reunited`/`closed`.
- Sighting chỉ thêm được cho report `active`; lưu người báo theo `localUserId`.
- Xóa report sẽ dọn ảnh report + ảnh sighting nếu không còn tham chiếu ở nơi khác.
- Ảnh thay thế khi sửa report được cleanup an toàn qua `ImageReferenceChecker`.

---

## 5. Navigation và UI

- Một `nav_graph.xml` với 30 destination; bottom navigation 4 tab:
  Home, PetList, Community, More.
- Pet Journey: vào từ `PetDetailFragment` → `journeyFragment`, `memoryEditFragment`.
- Pet Meetup: vào từ More → `meetupListFragment`, `meetupCreateFragment`,
  `meetupDetailFragment`.
- Adoption: vào từ More → `adoptionListFragment`, `adoptionMyApplicationsFragment`,
  `adoptionDetailFragment`, `adoptionEditFragment`.
- Lost & Found: vào từ More → `lostFoundListFragment`,
  `lostFoundDetailFragment`, `lostFoundEditFragment`.
- Ảnh lỗi/không truy cập được dùng placeholder/error của Coil.
- Form có validation cơ bản; nút Edit bị ẩn khi listing/report đã đóng; view chi tiết
  và lịch sử vẫn xem được.
- String đầy đủ tiếng Việt (`values/`) và tiếng Anh (`values-en/`).

---

## 6. Kiểm thử

Unit test JVM (`app/src/test/.../data/repository/`):
- `JourneyRepositoryTest`: 7 test (CRUD, timeline, ảnh, privacy/share, owner, cleanup ảnh).
- `MeetupRepositoryTest`: 9 test (validation/default activity, request lifecycle,
  capacity, transaction, owner, completed).
- `AdoptionRepositoryTest`: 9 test (owner, listing update/cleanup ảnh, duplicate/reapply,
  accept transaction, khóa sửa sau đóng, flows).
- `LostFoundRepositoryTest`: 7 test (report CRUD, sighting, reunited/closed, khóa sửa,
  cleanup ảnh report/sighting).
- `CommunityRepositoryTest`: 7 test (composer nhiều ảnh, giới hạn 10 ảnh/rollback ảnh,
  reaction unique, bookmark unique, reply 1 cấp, notification, xóa bài dọn dữ liệu).
- `FeedRepositoryTest`: 4 test (tổng hợp feed + filter, chống trùng FeedItem, status đổi
  xóa card, bỏ orphan/private của người khác).
- `MeetupInterestTest`: 4 test (toggle/switch interest unique, không giới hạn sức chứa,
  ảnh + feed index, chặn meetup đã hủy).
- `RoadmapFeaturesTest`: 6 test (Quick Status tạo/index/xoá owner + ảnh/reaction/rollback,
  Follow toggle unique + follower count, Stories tạo/hết hạn/reaction/xoá ảnh, PetProfile lookup).
- Tổng: **55 unit test**, dùng fake DAO/ImageStorage/ImageReferenceChecker (không dùng
  `sun.misc.Unsafe`). MVP local-first, không có đồng bộ mạng xã hội đa thiết bị.
- Phase 2 cập nhật test: Quick Status là Post support reply/bookmark/reaction/delete cleanup,
  Follow target OWNER+PET (duplicate/self/counts/followed names), PetProfile lookup, Stories;
  migration tests thêm 12→13 (unify quick status + remap feed/reactions + rebuild follows).
- Bổ sung test: `createMeetup_defaultsToMeetupTypeAndValidatesEventType`,
  `communityTypes_excludeMeetupCards`, `myPosts_returnsOnlyPostsOwnedByCurrentUser`,
  `RoadmapFeaturesTest` (6 test: Quick Status ảnh/reaction/rollback, Follow + follower count,
  Stories, PetProfile lookup), bookmark list + MeetupInterest petId.

Instrumentation test (`app/src/androidTest/.../data/local/AppDatabaseMigrationTest.kt`):
- `migrate1To4_preservesExistingDataAndValidatesSchema`: tạo DB v1 thô, nâng cấp
  `1→2→3→4` bằng `MigrationTestHelper`, kiểm tra bảo toàn dữ liệu, schema, index, FK.
- `migrate3To4_deduplicatesApplicationsAndAddsUniqueConstraint`: tạo DB v3 có dữ liệu
  trùng application, nâng cấp lên v4, kiểm tra dedup, unique index và lỗi khi chèn trùng.
- `migrate4To10_preservesDataAndBackfillsFeedAndImages`: tạo DB v4 có dữ liệu các bảng
  cũ, nâng cấp 4→10, kiểm tra bảo toàn bản ghi, backfill feed/post_images, cột mới
  (kể cả `meetups.eventType`), unique index và lỗi khi chèn trùng.
- `migrate1To12_preservesBaseDataAndValidatesLatestSchema`: nâng cấp thẳng 1→12.
- `migrate9To10_defaultsExistingMeetupsToMeetupType`: nâng cấp 9→10, kiểm tra meetup cũ nhận
  `eventType='meetup'`, `meetup_requests` còn nguyên và lưu được event type mới.
- `migrate10To11_createsRoadmapTablesAndPreservesExistingData`: nâng cấp 10→11, kiểm tra 4 bảng
  mới + index unique/expiry, dữ liệu pets/posts/meetups giữ nguyên.
- `migrate11To12_addsOptionalImageAndPetColumnsPreservingData`: nâng cấp 11→12, kiểm tra 3 cột
  nullable mới, dữ liệu cũ giữ nguyên và ghi được ảnh/petId sau nâng cấp.
- Yêu cầu chạy trên emulator/thiết bị với `room-testing:2.6.1`.

Lệnh kiểm tra:
```
gradlew.bat :app:clean
gradlew.bat :app:testDebugUnitTest
gradlew.bat :app:assembleDebug
gradlew.bat :app:lintDebug
gradlew.bat :app:connectedDebugAndroidTest
```

---

## 7. Giới hạn và hướng phát triển

- Dữ liệu cục bộ một người dùng trên thiết bị (một `localUserId`); chưa có đăng nhập đa
  người dùng, Firebase Auth/Storage/Auth đồng bộ hồ sơ.
- Community vẫn dùng `ownerName` cho quyền xóa bài (pre-existing, ngoài phạm vi bốn feature).
- Ảnh cleanup chỉ xét các bảng ảnh hiện có và so khớp đường dẫn chuẩn hóa; một số trường hợp
  URI legacy không chuẩn có thể được giữ lại an toàn thay vì bị xóa.
- Adoption/LostFound chưa hỗ trợ mở lại record sau khi đóng; chưa có UI xóa report
  LostFound (repository có `deleteReport` cho owner).
- Chưa có push notification (chỉ Notification nội bộ trong app), Maps SDK, phân trang feed,
  retry sync, backup/restore, Follow/Following filter (không làm trong MVP local-first).
- Visibility `private` chỉ ẩn bài khỏi feed của người khác trên cùng thiết bị; không có backend
  xác thực nên đây là quy ước dữ liệu cục bộ, không phải bảo mật đa người dùng.
- Meetup legacy `meetup_requests`/`maxParticipants` vẫn tồn tại trong DB và repository
  (phục vụ test/compat dữ liệu) nhưng UI mới không dùng luồng duyệt/giới hạn sức chứa.
- Lint còn cảnh báo không nghiêm trọng (unused resource, contentDescription, hardcoded
  emoji/ký hiệu có sẵn từ base).
