// Remote demo seed for Pet Health Passport.
// Usage: node firebase/seed-demo.mjs
// Requires app/google-services.json (gitignored). No npm dependencies.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const gsPath = path.resolve(here, '../app/google-services.json');
const gs = JSON.parse(fs.readFileSync(gsPath, 'utf8'));
const projectId = gs.project_info.project_id;
const apiKey = gs.client[0].api_key[0].current_key;
const base = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents`;
const authBase = 'https://identitytoolkit.googleapis.com/v1';
const DEMO_PASSWORD = process.env.DEMO_SEED_PASSWORD || 'DemoPet123!';
const FIXED_TS = 1735689600000; // stable createdAt for idempotent re-runs
const now = Date.now();
const day = 24 * 60 * 60 * 1000;

const S = (v) => ({ stringValue: v });
const I = (v) => ({ integerValue: String(v) });
const D = (v) => ({ doubleValue: v });
const Bool = (v) => ({ booleanValue: v });
const Null = () => ({ nullValue: null });

async function http(method, url, token, body) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  const res = await fetch(url, { method, headers, body: body ? JSON.stringify(body) : undefined });
  let text = '';
  try { text = await res.text(); } catch {}
  return { status: res.status, text };
}

async function authPost(pathSuffix, body) {
  return http('POST', `${authBase}/${pathSuffix}?key=${apiKey}`, null, body);
}

async function ensureDemoUser(email, displayName) {
  let res = await authPost('accounts:signUp', {
    email, password: DEMO_PASSWORD, returnSecureToken: true
  });
  if (res.status !== 200) {
    const parsed = JSON.parse(res.text || '{}');
    const code = parsed?.error?.message;
    if (code === 'EMAIL_EXISTS') {
      res = await authPost('accounts:signInWithPassword', {
        email, password: DEMO_PASSWORD, returnSecureToken: true
      });
    }
    if (res.status !== 200) throw new Error(`Auth failed for ${email}: ${res.status} ${res.text}`);
  }
  const data = JSON.parse(res.text);
  await authPost('accounts:update', { idToken: data.idToken, displayName });
  return { uid: data.localId, token: data.idToken, email, displayName };
}

async function fsGet(token, docPath) {
  return http('GET', `${base}/${docPath}`, token);
}

async function fsPatch(token, docPath, fields, mask) {
  let url = `${base}/${docPath}`;
  if (mask && mask.length) {
    url += '?' + mask.map((m) => `updateMask.fieldPaths=${encodeURIComponent(m)}`).join('&');
  }
  return http('PATCH', url, token, { fields });
}

async function ensureDoc(token, docPath, fields, opts = {}) {
  const existing = await fsGet(token, docPath);
  if (existing.status === 200) {
    if (opts.updateMask && opts.updateFields) {
      const r = await fsPatch(token, docPath, opts.updateFields, opts.updateMask);
      if (r.status !== 200) throw new Error(`Update ${docPath} failed: ${r.status} ${r.text}`);
    }
    return false;
  }
  if (existing.status !== 404 && existing.status !== 403) {
    // 403 still means missing/unreadable for some subcollection docs; try create below.
  }
  const res = await fsPatch(token, docPath, fields);
  if (res.status !== 200) throw new Error(`Create ${docPath} failed: ${res.status} ${res.text}`);
  return true;
}

async function readIntField(token, docPath, field) {
  const res = await fsGet(token, docPath);
  if (res.status !== 200) return 0;
  const doc = JSON.parse(res.text);
  const v = doc?.fields?.[field];
  return v ? Number(v.integerValue ?? 0) : 0;
}

async function ensureCounterIncrement(token, postPath, field) {
  const current = await readIntField(token, postPath, field);
  const res = await fsPatch(token, postPath, { [field]: I(current + 1) }, [field]);
  if (res.status !== 200) {
    console.warn(`Counter update ${postPath}.${field} skipped: ${res.status}`);
  }
}

async function main() {
  console.log(`Seeding demo data into project ${projectId} ...`);

  const lan = await ensureDemoUser('demo.lan@example.com', 'Lan Nguyễn');
  const minh = await ensureDemoUser('demo.minh@example.com', 'Minh Trần');
  const ha = await ensureDemoUser('demo.ha@example.com', 'Hà Phạm');

  for (const user of [lan, minh, ha]) {
    const r = await fsPatch(user.token, `users/${user.uid}`, {
      displayName: S(user.displayName),
      updatedAt: I(FIXED_TS)
    });
    if (r.status !== 200) throw new Error(`users/${user.uid} failed: ${r.status} ${r.text}`);
  }

  // Pets (private owner docs; needed for events/requests validation).
  const pets = [
    { user: lan, doc: 'demo-pet-lan', name: 'Mochi', species: 'dog', breed: 'Corgi', gender: 'male', weightKg: 11.2, color: 'Vàng trắng' },
    { user: minh, doc: 'demo-pet-minh', name: 'Bơ', species: 'cat', breed: 'Mèo Anh lông ngắn', gender: 'female', weightKg: 4.1, color: 'Xám' },
    { user: ha, doc: 'demo-pet-ha', name: 'Socola', species: 'dog', breed: 'Poodle', gender: 'female', weightKg: 5.4, color: 'Nâu' }
  ];
  for (const p of pets) {
    const r = await fsPatch(p.user.token, `pets/${p.doc}`, {
      ownerUid: S(p.user.uid),
      name: S(p.name),
      species: S(p.species),
      breed: S(p.breed),
      gender: S(p.gender),
      birthDate: I(FIXED_TS - 365 * day),
      weightKg: D(p.weightKg),
      color: S(p.color),
      ownerName: S(p.user.displayName),
      createdAt: I(FIXED_TS)
    });
    if (r.status !== 200) throw new Error(`pets/${p.doc} failed: ${r.status} ${r.text}`);
  }

  // Public pet profiles.
  const profiles = [
    { user: lan, doc: 'demo-profile-lan', petName: 'Mochi', species: 'dog', breed: 'Corgi', bio: 'Mochi thích đi dạo công viên và ăn vặt.' },
    { user: minh, doc: 'demo-profile-minh', petName: 'Bơ', species: 'cat', breed: 'Mèo Anh lông ngắn', bio: 'Bơ lười biếng nhưng rất quấn người.' },
    { user: ha, doc: 'demo-profile-ha', petName: 'Socola', species: 'dog', breed: 'Poodle', bio: 'Socola đang tìm mái ấm mới.' }
  ];
  for (const p of profiles) {
    const r = await fsPatch(p.user.token, `petProfiles/${p.doc}`, {
      ownerUid: S(p.user.uid),
      ownerName: S(p.user.displayName),
      petName: S(p.petName),
      species: S(p.species),
      breed: S(p.breed),
      bio: S(p.bio),
      createdAt: I(FIXED_TS)
    });
    if (r.status !== 200) throw new Error(`petProfiles/${p.doc} failed: ${r.status} ${r.text}`);
  }

  // Public posts + one quick status.
  const posts = [
    {
      user: lan, doc: 'demo-post-1', petName: 'Mochi', speciesTag: 'dog', contentType: 'post',
      content: 'Mochi nhà mình vừa học được lệnh bắt tay. Cuối tuần này cả nhà đi dạo công viên nhé!'
    },
    {
      user: minh, doc: 'demo-post-2', petName: 'Bơ', speciesTag: 'cat', contentType: 'post',
      content: 'Bơ mới tắm xong, nằm sưởi nắng cả buổi chiều. Ai cũng bảo Bơ giống cục bông.'
    },
    {
      user: ha, doc: 'demo-post-3', petName: 'Socola', speciesTag: 'dog', contentType: 'quick_status',
      content: 'Hôm nay trời đẹp quá, Socola được đi dạo và gặp nhiều bạn mới!'
    }
  ];
  for (const p of posts) {
    const fields = {
      authorUid: S(p.user.uid),
      authorName: S(p.user.displayName),
      petName: S(p.petName),
      speciesTag: S(p.speciesTag),
      content: S(p.content),
      contentType: S(p.contentType),
      visibility: S('public'),
      createdAt: I(FIXED_TS),
      likeCount: I(0),
      commentCount: I(0)
    };
    if (p.contentType === 'quick_status') fields.statusKey = S('happy');
    const created = await ensureDoc(p.user.token, `posts/${p.doc}`, fields);
    if (created) console.log(`created posts/${p.doc}`);
  }

  // Comment by Minh on Lan's post (+ counter).
  const commentCreated = await ensureDoc(minh.token, 'posts/demo-post-1/comments/demo-comment-1', {
    authorUid: S(minh.uid),
    authorName: S(minh.displayName),
    content: S('Mochi giỏi quá! Cho Bơ theo học với nhé 😄'),
    parentId: Null(),
    createdAt: I(FIXED_TS + 60_000)
  });
  if (commentCreated) {
    await ensureCounterIncrement(minh.token, 'posts/demo-post-1', 'commentCount');
    console.log('created comment on demo-post-1');
  }

  // Reaction by Ha on Lan's post (+ counter).
  const reactionCreated = await ensureDoc(ha.token, `posts/demo-post-1/reactions/${ha.uid}`, {
    userId: S(ha.uid),
    type: S('like'),
    createdAt: I(FIXED_TS + 120_000)
  });
  if (reactionCreated) {
    await ensureCounterIncrement(ha.token, 'posts/demo-post-1', 'likeCount');
    console.log('created reaction on demo-post-1');
  }

  // Follows.
  const follows = [
    { follower: lan, targetType: 'OWNER', targetId: minh.uid, ownerUid: minh.uid },
    { follower: minh, targetType: 'OWNER', targetId: lan.uid, ownerUid: lan.uid },
    { follower: minh, targetType: 'PET', targetId: 'demo-profile-lan', ownerUid: lan.uid },
    { follower: ha, targetType: 'PET', targetId: 'demo-profile-lan', ownerUid: lan.uid }
  ];
  for (const f of follows) {
    const docId = `${f.follower.uid}_${f.targetType}_${f.targetId}`;
    const created = await ensureDoc(f.follower.token, `follows/${docId}`, {
      followerUid: S(f.follower.uid),
      targetType: S(f.targetType),
      targetId: S(f.targetId),
      ownerUid: S(f.ownerUid),
      createdAt: I(FIXED_TS)
    });
    if (created) console.log(`created follows/${docId}`);
  }

  // Events (public).
  const events = [
    {
      user: lan, doc: 'demo-event-1', hostPetId: 'demo-pet-lan',
      title: 'Dạo bộ sáng Chủ nhật cùng Mochi', description: 'Gặp gỡ các bạn yêu chó mèo, đi dạo quanh hồ và chụp ảnh.',
      activity: 'walk', placeName: 'Công viên Thống Nhất', eventType: 'meetup',
      startAt: now + 3 * day, maxParticipants: 10
    },
    {
      user: minh, doc: 'demo-event-2', hostPetId: 'demo-pet-minh',
      title: 'Workshop chăm sóc thú cưng cơ bản', description: 'Chia sẻ kinh nghiệm tắm, chải lông và dinh dưỡng cho chó mèo.',
      activity: 'other', placeName: 'Trung tâm cộng đồng quận 1', eventType: 'workshop',
      startAt: now + 5 * day, maxParticipants: 20
    },
    {
      user: ha, doc: 'demo-event-3', hostPetId: 'demo-pet-ha',
      title: 'Giao lưu thú cưng cuối tháng', description: 'Buổi gặp gỡ vui vẻ cho các bé và chủ nuôi.',
      activity: 'socialize', placeName: 'Sân chơi công viên Lê Văn Tám', eventType: 'gathering',
      startAt: now + 7 * day, maxParticipants: 15
    }
  ];
  for (const e of events) {
    const fields = {
      ownerUid: S(e.user.uid),
      hostPetId: S(e.hostPetId),
      title: S(e.title),
      description: S(e.description),
      activity: S(e.activity),
      placeName: S(e.placeName),
      startAt: I(e.startAt),
      maxParticipants: I(e.maxParticipants),
      status: S('open'),
      eventType: S(e.eventType),
      createdAt: I(FIXED_TS)
    };
    const created = await ensureDoc(e.user.token, `events/${e.doc}`, fields, {
      updateMask: ['startAt'],
      updateFields: { startAt: I(e.startAt) }
    });
    if (created) console.log(`created events/${e.doc}`);
  }

  // Interests.
  const interests = [
    { user: minh, event: 'demo-event-1', status: 'attending' },
    { user: ha, event: 'demo-event-1', status: 'interested' },
    { user: lan, event: 'demo-event-2', status: 'attending' }
  ];
  for (const it of interests) {
    const created = await ensureDoc(it.user.token, `events/${it.event}/interests/${it.user.uid}`, {
      userId: S(it.user.uid),
      status: S(it.status),
      createdAt: I(FIXED_TS),
      updatedAt: I(FIXED_TS)
    });
    if (created) console.log(`created interest ${it.user.displayName} -> ${it.event}`);
  }

  // Legacy request: Minh requests to join Lan's event with pet Bơ.
  const requestDoc = `demo-event-1_${minh.uid}`;
  const requestCreated = await ensureDoc(minh.token, `events/demo-event-1/requests/${requestDoc}`, {
    requesterUid: S(minh.uid),
    requesterPetId: S('demo-pet-minh'),
    message: S('Cho Bơ tham gia cùng với nhé!'),
    status: S('pending'),
    createdAt: I(FIXED_TS)
  });
  if (requestCreated) console.log('created join request demo-event-1');

  // Adoption listing by Ha + application by Minh.
  const listingCreated = await ensureDoc(ha.token, 'adoptionListings/demo-listing-1', {
    ownerUid: S(ha.uid),
    ownerName: S(ha.displayName),
    title: S('Tìm mái ấm yêu thương cho Socola'),
    petName: S('Socola'),
    species: S('dog'),
    breed: S('Poodle'),
    ageMonths: I(18),
    gender: S('female'),
    description: S('Socola thân thiện, đã tiêm phòng đầy đủ, thích trẻ em và các bé khác.'),
    reason: S('Gia đình chuyển nhà, chưa thể chăm sóc tốt nhất.'),
    requirements: S('Có thời gian chăm sóc, nuôi trong nhà.'),
    contactPhone: S('0900000002'),
    contactEmail: S('demo.ha@example.com'),
    status: S('available'),
    createdAt: I(FIXED_TS),
    updatedAt: I(FIXED_TS)
  });
  if (listingCreated) console.log('created adoptionListings/demo-listing-1');

  const applicationCreated = await ensureDoc(minh.token, `adoptionApplications/demo-listing-1_${minh.uid}`, {
    listingId: S('demo-listing-1'),
    ownerUid: S(ha.uid),
    applicantUid: S(minh.uid),
    applicantName: S(minh.displayName),
    contactPhone: S('0900000001'),
    contactEmail: S('demo.minh@example.com'),
    message: S('Mình rất muốn đón Socola về làm bạn với Bơ.'),
    status: S('pending'),
    createdAt: I(FIXED_TS),
    updatedAt: I(FIXED_TS)
  });
  if (applicationCreated) console.log('created adoption application by Minh');

  // Lost & found report by Ha + sighting by Minh.
  const reportCreated = await ensureDoc(ha.token, 'lostFoundReports/demo-report-1', {
    ownerUid: S(ha.uid),
    kind: S('lost'),
    status: S('active'),
    petName: S('Bông'),
    species: S('cat'),
    breed: S('Mèo ta'),
    color: S('Trắng đốm cam'),
    distinguishingFeatures: S('Đeo vòng cổ màu đỏ'),
    location: S('Khu vực phường Bến Nghé, Quận 1'),
    occurredAt: I(FIXED_TS + day),
    description: S('Bé Bông đi lạc từ tối qua, mong mọi người giúp đỡ.'),
    contactPhone: S('0900000002'),
    contactEmail: S('demo.ha@example.com'),
    createdAt: I(FIXED_TS),
    updatedAt: I(FIXED_TS)
  });
  if (reportCreated) console.log('created lostFoundReports/demo-report-1');

  const sightingCreated = await ensureDoc(minh.token, 'lostFoundReports/demo-report-1/sightings/demo-sighting-1', {
    reporterUid: S(minh.uid),
    reporterName: S(minh.displayName),
    description: S('Mình thấy một bé mèo trắng đốm cam gần công viên, có vòng cổ đỏ.'),
    location: S('Gần công viên Lê Văn Tám'),
    contactPhone: S('0900000001'),
    contactEmail: S('demo.minh@example.com'),
    createdAt: I(FIXED_TS + 2 * day)
  });
  if (sightingCreated) console.log('created sighting on demo-report-1');

  console.log('Done. Demo accounts:');
  for (const u of [lan, minh, ha]) {
    console.log(`- ${u.displayName}: ${u.email} / ${DEMO_PASSWORD} (uid=${u.uid})`);
  }
  console.log('All signed-in app accounts will pull these public posts/events/listings/reports on sync.');
}

main().catch((err) => {
  console.error('SEED_ERROR', err.message);
  process.exitCode = 1;
});
