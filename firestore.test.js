import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} from '@firebase/rules-unit-testing';
import {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  query,
  where,
  getDocs,
  serverTimestamp,
  Timestamp,
} from 'firebase/firestore';

const PROJECT_ID = 'gen-lang-client-0407823988';
const DATABASE_ID = 'ai-studio-android-jarvisai-840c4d30-f8b0-4a5c-b6b5-f479b5f84034';
const RULES = fs.readFileSync('firestore.rules', 'utf8');

function validConfig(uid, overrides = {}) {
  return {
    versionNumber: 2,
    minAppVersionCode: 1,
    aiModel: 'gemini-2.5-flash',
    systemPrompt: 'You are JARVIS, a helpful native Android assistant.',
    temperature: 0.4,
    enableCrossAppAutomation: true,
    enableCreativeStudio: true,
    enableElevenLabsVoice: true,
    enableStreamingChat: true,
    enableOverlayAssistant: true,
    themePreset: 'crimson_glass',
    primaryHex: '#FF3B30',
    orangeHex: '#FF8A24',
    status: 'published',
    notes: 'Initial cloud sync configuration',
    publishedByUid: uid,
    publisherLabel: 'JARVIS Release Admin',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

function validRelease(uid, overrides = {}) {
  const { status, updatedAt, ...base } = validConfig(uid);
  return {
    ...base,
    action: 'publish',
    ...overrides,
  };
}

function validUserProfile(uid, overrides = {}) {
  return {
    userId: uid,
    displayName: 'Test User',
    syncEnabled: true,
    lastAppVersionCode: 1,
    lastSyncedConfigVersion: 2,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

function validDiagnostic(uid, overrides = {}) {
  return {
    userId: uid,
    deviceModel: 'SM-X110',
    androidVersion: '16',
    appVersionCode: 1,
    appliedConfigVersion: 2,
    compatibilityStatus: 'compatible',
    remoteConfigActive: true,
    lastSyncMessage: 'Synced successfully',
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides,
  };
}

test('JARVIS Firestore security rules', async (t) => {
  const env = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      databaseId: DATABASE_ID,
      rules: RULES,
    },
  });

  t.after(async () => {
    await env.cleanup();
  });

  const adminCtx = env.authenticatedContext('admin-uid', {
    email: 'bantuakarsh46@gmail.com',
    email_verified: true,
  });
  const spoofAdminCtx = env.authenticatedContext('spoof-uid', {
    email: 'bantuakarsh46@gmail.com',
    email_verified: false,
  });
  const userACtx = env.authenticatedContext('user-a', {
    email: 'alice@example.com',
    email_verified: true,
  });
  const userBCtx = env.authenticatedContext('user-b', {
    email: 'bob@example.com',
    email_verified: true,
  });
  const unauthCtx = env.unauthenticatedContext();

  await t.test('unauthenticated users cannot read or write any collection', async () => {
    const db = unauthCtx.firestore(DATABASE_ID);
    await assertFails(getDoc(doc(db, 'cloud_configs', 'active')));
    await assertFails(getDoc(doc(db, 'config_releases', 'v1')));
    await assertFails(getDoc(doc(db, 'users', 'user-a')));
    await assertFails(getDoc(doc(db, 'device_diagnostics', 'dev-a')));
    await assertFails(setDoc(doc(db, 'cloud_configs', 'active'), validConfig('anon')));
  });

  await t.test('verified admin can publish cloud config and immutable release snapshot', async () => {
    const db = adminCtx.firestore(DATABASE_ID);
    await assertSucceeds(setDoc(doc(db, 'cloud_configs', 'active'), validConfig('admin-uid')));
    await assertSucceeds(setDoc(doc(db, 'config_releases', 'rel_v2'), validRelease('admin-uid')));
    await assertFails(updateDoc(doc(db, 'config_releases', 'rel_v2'), { notes: 'tampered' }));
    await assertFails(deleteDoc(doc(db, 'config_releases', 'rel_v2')));
    await assertFails(deleteDoc(doc(db, 'cloud_configs', 'active')));
  });

  await t.test('spoofed unverified admin email is rejected', async () => {
    const db = spoofAdminCtx.firestore(DATABASE_ID);
    await assertFails(setDoc(doc(db, 'cloud_configs', 'active'), validConfig('spoof-uid')));
    await assertFails(getDoc(doc(db, 'config_releases', 'rel_v2')));
  });

  await t.test('standard users can read active config but cannot modify config or read release history', async () => {
    const db = userACtx.firestore(DATABASE_ID);
    await assertSucceeds(getDoc(doc(db, 'cloud_configs', 'active')));
    await assertFails(setDoc(doc(db, 'cloud_configs', 'active'), validConfig('user-a')));
    await assertFails(getDoc(doc(db, 'config_releases', 'rel_v2')));
  });

  await t.test('schema validation rejects bad hex colors, future timestamps, and extra fields', async () => {
    const db = adminCtx.firestore(DATABASE_ID);
    await assertFails(setDoc(doc(db, 'cloud_configs', 'bad_hex'), validConfig('admin-uid', { primaryHex: 'not-a-color' })));
    await assertFails(setDoc(doc(db, 'cloud_configs', 'bad_extra'), validConfig('admin-uid', { rogue: true })));
    const futureTs = Timestamp.fromMillis(Date.now() + 86400 * 1000);
    await assertFails(setDoc(doc(db, 'cloud_configs', 'bad_ts'), validConfig('admin-uid', { updatedAt: futureTs })));
  });

  await t.test('user profiles and device diagnostics are strictly owner-scoped', async () => {
    const dbA = userACtx.firestore(DATABASE_ID);
    const dbB = userBCtx.firestore(DATABASE_ID);
    await assertSucceeds(setDoc(doc(dbA, 'users', 'user-a'), validUserProfile('user-a')));
    await assertSucceeds(getDoc(doc(dbA, 'users', 'user-a')));
    await assertFails(getDoc(doc(dbB, 'users', 'user-a')));
    await assertFails(updateDoc(doc(dbB, 'users', 'user-a'), { displayName: 'Hijacked' }));

    await assertSucceeds(setDoc(doc(dbA, 'device_diagnostics', 'dev_a'), validDiagnostic('user-a')));
    await assertFails(getDoc(doc(dbB, 'device_diagnostics', 'dev_a')));
    const ownQ = query(collection(dbA, 'device_diagnostics'), where('userId', '==', 'user-a'));
    await assertSucceeds(getDocs(ownQ));

    // Admin can audit rollout diagnostics
    const adminDb = adminCtx.firestore(DATABASE_ID);
    await assertSucceeds(getDoc(doc(adminDb, 'device_diagnostics', 'dev_a')));
  });

  await t.test('clients cannot self-promote into admins collection', async () => {
    const dbA = userACtx.firestore(DATABASE_ID);
    await assertFails(setDoc(doc(dbA, 'admins', 'user-a'), { role: 'admin' }));
  });
});
