# Phase 3 – Firebase CLI setup (Firestore rules/indexes)

Cấu hình CLI nằm ở root project:
- `firebase.json` — trỏ `firestore.rules`, `firestore.indexes.json`, `storage.rules`, cấu hình emulators (firestore/auth/ui).
- `firestore/firestore.rules` — Security Rules (đã hardened).
- `firestore/firestore.indexes.json` — có composite index cho query feed public đang dùng trong app: `posts` (`visibility` ASC, `createdAt` DESC). Các query khác hiện chỉ dùng single-field (tự động) hoặc lọc/sắp xếp phía Room; thêm composite index khi bổ sung query mới.
- `firebase/storage.rules` — đã chuẩn bị nhưng **Storage deferred**: code Android chưa upload ảnh remote (mới thêm dependency); chưa cần bật Blaze/Storage để deploy Firestore rules + indexes.
- `.firebaserc.example` — mẫu; KHÔNG commit project ID thật nếu không muốn. Dùng `firebase use --add` hoặc `copy .firebaserc.example .firebaserc` rồi điền project ID.

## 1. Cấu hình project (không deploy)
```bat
cd D:\proj\pet_app
firebase login
firebase use --add        REM chọn project vừa tạo, alias "default" -> tự tạo .firebaserc
REM hoặc copy .firebaserc.example .firebaserc và thay YOUR_FIREBASE_PROJECT_ID
```
Đã có `app/google-services.json` (gitignored) nên plugin google-services tự áp dụng khi build.

## 2. Kiểm tra trước khi deploy
```bat
firebase projects:list
firebase deploy --only firestore:rules,firestore:indexes --dry-run
```
Test rules cục bộ (không đụng production, cần JDK >= 25 cho firebase-tools 16):
```bat
firebase emulators:exec --only firestore --project demo-pet "echo rules-ok"
```
Máy hiện tại đang dùng JDK 21.0.5 nên emulator chưa chạy được; cài JDK 25+ và trỏ `JAVA_HOME` trước khi test. Static checks không thay thế compile/authorization tests của emulator.

## 3. Deploy an toàn (chỉ Firestore, không cần Storage/Blaze)
```bat
firebase deploy --only firestore:rules,firestore:indexes --project YOUR_FIREBASE_PROJECT_ID
```
**Không** chạy `firebase deploy` không có `--only` cho đến khi bật Storage (thường cần gói Blaze) — khi đó mới:
```bat
firebase deploy --only storage --project YOUR_FIREBASE_PROJECT_ID
```

## 3.1 Seed dữ liệu demo lên Firestore
Không nên nhúng seed remote vào APK vì Security Rules bắt buộc `authorUid/ownerUid == uid()`; thay vào đó chạy script idempotent một lần sau khi deploy (cần `app/google-services.json`):
```bat
cd D:\proj\pet_app
node firebase/seed-demo.mjs
```
Script tạo 3 tài khoản demo (email/password cố định, chỉ dùng cho demo):
- `demo.lan@example.com` / `DemoPet123!` — Lan Nguyễn + pet Mochi
- `demo.minh@example.com` / `DemoPet123!` — Minh Trần + pet Bơ
- `demo.ha@example.com` / `DemoPet123!` — Hà Phạm + pet Socola

Dữ liệu public được tạo trong Firestore: 3 petProfiles, 3 posts (1 quick status), 1 comment, 1 reaction, follow OWNER/PET, 3 events, interests, 1 join request, 1 adoption listing + application, 1 lost report + sighting. Chạy lại script an toàn (không tạo trùng; event được cập nhật `startAt` về tương lai). Sau khi đăng nhập bất kỳ account nào trên app, bấm **Đồng bộ ngay** hoặc refresh Community để pull dữ liệu này về Room.

Lưu ý: bản local seed (`seed-` trong Room) vẫn tách biệt và không upload lên remote.

## 4. Trạng thái code Android hiện tại (audit)
- Đã có Firebase Auth Email/Password (`AuthRepository`/`FirebaseAuthRepository`), UI Tài khoản, ghi `users/{uid}` khi cập nhật tên.
- `CommunityRepository.refreshRemote()` gọi `SyncRepository.syncAll()` để upload/pull dữ liệu social qua `RemoteSyncApi`/`RemoteSyncMapper`; WorkManager `SyncWorker` chạy khi đăng nhập; nút "Đồng bộ ngay" trong Tài khoản.
- Query feed dùng `whereEqualTo("visibility", "public") + orderBy("createdAt", DESC)` và composite index tương ứng; pull applications dùng `ownerUid`/`applicantUid`; pull events/interests/requests dùng rules hiện hành.
- Rules yêu cầu `request.auth` và ownership (`uid()`) cho hầu hết collection; app vẫn chạy offline local khi chưa đăng nhập.

## 5. Firestore collections & remote schema (planned/documented)
- `users/{uid}`: `displayName` (bắt buộc khi create, ≤80), `username` (tùy chọn, phải khớp `usernames/{username}.uid == uid`), `bio`, `photoUrl`, `createdAt`, `updatedAt`. Update whitelist chỉ `displayName,bio,photoUrl,updatedAt`; **username & createdAt immutable**. Delete bị cấm.
  - `users/{uid}/bookmarks/{postId}`: private owner; create cần đọc được post; field tùy chọn `postId,createdAt`.
  - `users/{uid}/notifications/{id}`: owner đọc/xóa/update `read`; create bởi actor với đủ field `recipientUid,actorUid,actorName,type,targetType,targetId,message,read,createdAt`; `actorUid == uid`, `actorName` khớp `users/{uid}.displayName`, `recipientUid != actorUid`, `read == false`, enum `type`/`targetType` giới hạn.
  - `users/{uid}/devices/{token}`: owner; field `token,platform,createdAt,updatedAt`; `platform` ∈ android/web/ios.
- `usernames/{username}`: `uid,createdAt`; create bởi chủ uid; update forbidden; delete chỉ khi profile chưa dùng username đó.
- `pets/{petId}` (private owner-only): `ownerUid,name,species,breed,gender,birthDate,weightKg,color,ownerName,photoUrl,createdAt,updatedAt`. Không lưu health/notes/microchip/ownerPhone.
- `petProfiles/{profileId}` (public read signed-in, owner write, whitelist): `ownerUid,ownerName,petName,species,breed,bio,imageUrl,createdAt,updatedAt`.
- `posts/{postId}`: required `authorUid,authorName,petName,speciesTag,content,contentType(post|quick_status),visibility(public|private),createdAt`; optional `statusKey,imageUrls` (tối đa 6), `updatedAt,likeCount,commentCount` (create chỉ được 0). Owner update chỉ `content,visibility,petName,speciesTag,statusKey,imageUrls,updatedAt`. Non-owner chỉ được đổi ±1 một trong hai counter trên post public.
  - `posts/{postId}/comments/{commentId}`: required `authorUid,content,createdAt`; optional `authorName,parentId` (chỉ reply 1 cấp tới comment gốc cùng post), `updatedAt`; update chỉ `content,updatedAt`. Quyền đọc/ghi phụ thuộc `canReadPost(postId)`.
  - `posts/{postId}/reactions/{uid}` và `posts/{postId}/comments/{commentId}/reactions/{uid}`: field `userId,type('like'),createdAt`; doc id = uid; update forbidden; phụ thuộc `canReadPost(postId)` (comment reaction còn cần comment tồn tại).
- `follows/{followerUid}_{targetType}_{targetId}`: `followerUid,targetType(OWNER|PET),targetId,ownerUid,createdAt`; OWNER không tự follow; PET phải tồn tại `petProfiles/{targetId}` cùng `ownerUid`; update forbidden.
- `petStories/{storyId}`: `authorUid,authorName,petName,species,imageUrl,caption,createdAt,expiresAt`; `createdAt < expiresAt <= createdAt + 24h`; update chỉ caption; expiry lọc ở client/TTL (rules list không lọc theo thời gian).
- `adoptionListings/{id}`: owner write, whitelist field; status `available|adopted|closed`; `ownerUid`,`petId`,`createdAt` immutable.
- `adoptionApplications/{listingId}_{applicantUid}`: `listingId,applicantUid,applicantName,contactPhone,contactEmail,message,status,createdAt,updatedAt`; create pending khi listing `available` và không phải chủ listing; transition chỉ `pending→accepted|rejected` (owner listing, accept cần listing `available`) và `pending→cancelled` (applicant); applicant chỉ xóa khi `pending|cancelled`.
- `lostFoundReports/{id}`: owner write, whitelist field; `kind(lost|found)`, `status(active|reunited|closed)`, `ownerUid/petId/kind/createdAt` immutable.
  - `lostFoundReports/{id}/sightings/{sightingId}`: reporter own; create chỉ khi report tồn tại và `active`; `reporterUid,createdAt` immutable.
- `events/{eventId}`: owner write, whitelist field; `eventType` ∈ meetup/workshop/competition/gathering/other; `status` ∈ open/full/cancelled/completed; `hostPetId` (nếu có) phải thuộc `pets` của owner. Update whitelist không gồm `ownerUid,hostPetId,createdAt`.
  - `events/{eventId}/interests/{uid}`: `userId,status(interested|attending),createdAt,updatedAt,petId`; event phải tồn tại và `open|full`; `petId` phải thuộc user.
  - `events/{eventId}/requests/{eventId}_{requesterUid}`: `requesterUid,requesterPetId,message,status,createdAt,respondedAt`; create khi event `open`, không phải chủ event, `requesterPetId` thuộc user; requester chỉ cancel khi pending; owner chỉ accept/reject khi pending kèm `respondedAt`; requester xóa khi pending.

Remote field mapping từ Room: `creatorUserId/ownerId/authorUserId → ownerUid/authorUid`, `imageUri → imageUrl`, `recipientUserId → recipientUid`, timestamp = epoch millis (int > 0), ID quan hệ dùng remote document ID (không dùng tên hiển thị, không dùng numeric Room ID).

## 6. Giới hạn đã biết (client-side rules)
- **Counter bài viết**: rules chỉ cho ±1, một counter/lần, post public; **không có rate limiting** và không đảm bảo counter khớp số reaction/comment thật. App sync cập nhật counter bằng Firestore transaction từng lần ±1 (`incrementPostCounter`), phù hợp để migrate sang Cloud Functions sau.
- **Sync Android (M3–M6)**: thêm `data/remote/RemoteSyncApi`, `RemoteSyncMapper`, `SyncRepository`, `SyncWorker`/`SyncScheduler`, bảng Room `sync_entities` (schema v14) và cột `pets.isRemotePlaceholder` (schema v15). Upload local social data (pets, petProfiles, posts, comments, reactions, bookmarks, follows, stories, adoption listings/applications, lostFound reports/sightings, events/interests/requests) và pull về Room: petProfiles, posts public + comments/reactions, bookmarks, follows, adoptionListings, adoptionApplications (owner + applicant), lostFoundReports + sightings, events + interests + requests, notifications, status application của chính user. Không upload health/vaccination/medical/weight/journey/notes/microchip/ownerPhone. Sync chạy khi đăng nhập (WorkManager), khi kéo refresh Community và nút "Đồng bộ ngay" trong Tài khoản.
- **Events pull**: event từ tài khoản khác dùng pet placeholder (`isRemotePlaceholder=1`, ẩn khỏi tab Pets) nếu pet gốc không có trong local scope; tên pet hiển thị dạng "Thú cưng" vì Firestore không có field tên pet công khai. Interest/request pull giữ nguyên mapping local↔remote, không trùng khi sync lặp.
- **Account scoping cơ bản**: tài khoản đầu tiên claim dữ liệu local (`linkedUid`); tài khoản khác trên cùng máy được cấp local scope UUID riêng, không upload dữ liệu của chủ máy, ẩn pets/health/journey cá nhân và bài private của chủ máy, nhưng vẫn thấy/sync social công khai (posts public, events, adoption, lost&found, profiles, stories). Đăng xuất quay lại scope thiết bị.
- **Chưa sync được (giới hạn hiện tại)**: push notifications từ client chưa bật (chỉ pull notifications của user); ảnh remote vẫn dùng URI local vì Storage deferred (cần Blaze); account thứ hai trên cùng máy là social-only (không thấy pets cá nhân của chủ máy); chưa có test end-to-end 2 thiết bị trên UI.
- **Đã xác minh**: Firebase CLI dry-run + deploy rules/indexes thành công lên project `pet-app-f689e`; script REST 2 tài khoản thật PASS 68/68 case (ownership, private post/comments, counter ±1, adoption/event transitions, lost&found, notifications/bookmarks privacy, query applications owner/applicant, query events/interests/requests, feed query). Emulator vẫn chưa chạy do JDK 21 < 25. Index `posts(visibility, createdAt)` đã sẵn sàng (feed query PASS).
- **Notifications**: client create bị giới hạn field/enum và actorName khớp profile, nhưng vẫn không chống spam tuyệt đối; nên tạo notification từ backend ở milestone sau.
- **Adoption**: rules kiểm tra listing `available` khi accept nhưng không đảm bảo atomic “chỉ một application được accepted” giữa nhiều document; cần transaction/Cloud Function và cập nhật listing status trong cùng nghiệp vụ.
- **Events capacity**: rules không đếm/khóa capacity atomic; kiểm soát capacity/participants là trách nhiệm backend tin cậy.
- **Username**: immutable phía client sau khi profile nhận username; đổi username cần backend transaction xử lý đồng thời `usernames/{old}` và `users/{uid}`.
- **Stories**: không enforce hết hạn khi list; dùng query/filter client + TTL policy.
- **PII**: `adoptionListings` và `lostFoundReports` có contactPhone/contactEmail đọc được bởi mọi user đã đăng nhập (theo nghiệp vụ hiện tại); `pets` private; `petProfiles` chỉ field an toàn; không đưa hồ sơ bệnh án/sức khỏe lên Firestore public.
- `validTimestamp` yêu cầu epoch millis int > 0; nếu sau này dùng `FieldValue.serverTimestamp()` (Timestamp) phải cập nhật rules.
