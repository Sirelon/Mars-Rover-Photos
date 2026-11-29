// Tests firestore.rules in the Firestore emulator. Run with `npm test` from this folder
// (see docs/FIRESTORE.md). Each write below copies what a shipped app version sends.

import { readFileSync } from 'node:fs'
import { after, before, beforeEach, describe, test } from 'node:test'
import assert from 'node:assert/strict'
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
} from '@firebase/rules-unit-testing'
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  increment,
  limit,
  orderBy,
  query,
  setDoc,
  updateDoc,
} from 'firebase/firestore'

const PROJECT = 'demo-mars-rover-photos'
const [HOST, PORT] = (process.env.FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8080').split(':')

const CONTENT = ['release-notes', 'announcements', 'rover-missions', 'educational_facts', 'rovers']
const COUNTERS = ['seeCounter', 'scaleCounter', 'saveCounter', 'shareCounter', 'favoriteCounter']
const PHOTOS = 'mars-rover-photos'

let env
let db

before(async () => {
  env = await initializeTestEnvironment({
    projectId: PROJECT,
    firestore: { rules: readFileSync(new URL('../../firestore.rules', import.meta.url), 'utf8'), host: HOST, port: Number(PORT) },
  })
})

after(async () => env?.cleanup())

beforeEach(async () => {
  await env.clearFirestore()
  db = env.unauthenticatedContext().firestore()
})

/** Writes as an admin (rules off), the way the console and service credentials do. */
const seed = (path, data) => env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), path), data))
const read = async (path) => {
  let data
  await env.withSecurityRulesDisabled(async (ctx) => {
    data = (await getDoc(doc(ctx.firestore(), path))).data()
  })
  return data
}

/** A photo as the current app builds it (MarsImage). */
const image = {
  id: '1254321',
  sol: 4102,
  name: 'NLB_123',
  imageUrl: 'https://mars.nasa.gov/msl-raw-images/proj/msl/redops/ods/surface/sol/04102/opgs/edr/ncam/NLB_123.JPG',
  earthDate: '2024-02-14',
  roverId: 5,
}

/** FirebasePhotosImpl.bump from 5.6.0 on: one set(merge) with an increment per counter. */
function currentAppBump(photo, counter, delta = 1) {
  const data = {
    id: photo.id,
    sol: photo.sol,
    name: photo.name ?? '',
    imageUrl: photo.imageUrl,
    earthDate: photo.earthDate,
  }
  if (photo.roverId) data.roverId = photo.roverId
  for (const field of COUNTERS) data[field] = increment(field === counter ? delta : 0)
  return setDoc(doc(db, PHOTOS, photo.id), data, { merge: true })
}

/** FirebasePhotosImpl from 3.0.0 to 5.5.0: read the document, add 1, write absolute values. */
async function readModifyWriteBump(photo, counter, delta = 1) {
  const snapshot = await getDoc(doc(db, PHOTOS, photo.id))
  const old = snapshot.exists() ? snapshot.data() : {}
  const fp = {
    id: typeof old.id === 'string' ? old.id : photo.id,
    sol: old.sol ?? photo.sol,
    name: old.name ?? photo.name ?? '',
    imageUrl: old.imageUrl ?? photo.imageUrl,
    earthDate: old.earthDate ?? photo.earthDate,
    roverId: old.roverId || photo.roverId || 0,
  }
  for (const field of COUNTERS) fp[field] = old[field] ?? 0
  fp[counter] = counter === 'favoriteCounter' ? Math.max(0, fp[counter] + delta) : fp[counter] + delta
  return setDoc(doc(db, PHOTOS, photo.id), fp, { merge: true })
}

/** FirestorePhotos in 2.x: create the photo with zero counters, then merge the bumped object. */
async function legacyAndroidBump(photo, counter) {
  const ref = doc(db, PHOTOS, photo.id)
  const snapshot = await getDoc(ref)
  let fp = snapshot.exists() ? snapshot.data() : null
  if (!fp) {
    fp = { id: photo.id, sol: photo.sol, name: photo.name ?? '', imageUrl: photo.imageUrl, earthDate: photo.earthDate }
    for (const field of COUNTERS) fp[field] = 0
    await setDoc(ref, fp, { merge: true })
  }
  fp = { ...fp, id: photo.id, name: fp.name ?? '', [counter]: (fp[counter] ?? 0) + 1 }
  return setDoc(ref, fp, { merge: true })
}

/** Document shapes found in the live collection (sampled 2026-11-30, 267,600 documents). */
const LEGACY_DOCS = {
  // 138k documents store `id` as a number, 142k store `name` as null.
  numericIdNullName: {
    id: 1254321, sol: 4102, name: null, imageUrl: 'http://mars.jpl.nasa.gov/msl-raw-images/a.JPG', earthDate: '2024-02-14',
    seeCounter: 7, scaleCounter: 2, saveCounter: 1, shareCounter: 0, viewId: 3, viewType: 1,
  },
  // 2,290 documents have no `name` and no favoriteCounter.
  noNameNoFavorite: {
    id: '1254321', sol: 4102, imageUrl: 'http://mars.nasa.gov/a.JPG', earthDate: '2024-02-14',
    seeCounter: 1, scaleCounter: 0, saveCounter: 0, shareCounter: 0,
  },
  // A few documents carry idStr instead of id.
  idStr: {
    idStr: '1254321', sol: 4102, name: 'x', imageUrl: 'https://mars.nasa.gov/a.JPG', earthDate: '2024-02-14',
    seeCounter: 0, scaleCounter: 0, saveCounter: 0, shareCounter: 0, viewType: 2,
  },
}

describe('content collections', () => {
  for (const name of CONTENT) {
    test(`${name}: clients can get and list`, async () => {
      await seed(`${name}/doc1`, { title: 'hello', active: true })
      await assertSucceeds(getDoc(doc(db, name, 'doc1')))
      const all = await assertSucceeds(getDocs(collection(db, name)))
      assert.equal(all.size, 1)
    })

    test(`${name}: clients cannot create, update or delete`, async () => {
      await seed(`${name}/doc1`, { title: 'hello' })
      await assertFails(setDoc(doc(db, name, 'new'), { title: 'spam' }))
      await assertFails(setDoc(doc(db, name, 'doc1'), { title: 'changed' }, { merge: true }))
      await assertFails(updateDoc(doc(db, name, 'doc1'), { title: 'changed' }))
      await assertFails(deleteDoc(doc(db, name, 'doc1')))
    })
  }

  test('release-notes: a client cannot force an update', async () => {
    await seed('release-notes/5.7.0', { version: '5.7.0', active: true, forceUpdate: false })
    await assertFails(updateDoc(doc(db, 'release-notes', '5.7.0'), { forceUpdate: true }))
    assert.equal((await read('release-notes/5.7.0')).forceUpdate, false)
  })

  test('announcements: a client cannot publish a card', async () => {
    await assertFails(setDoc(doc(db, 'announcements', 'phish'), { title: 'Free prize', url: 'https://evil.example' }))
  })

  test('subcollections of content are denied', async () => {
    await seed('rover-missions/5/extra/a', { x: 1 })
    await assertFails(getDoc(doc(db, 'rover-missions/5/extra/a')))
    await assertFails(setDoc(doc(db, 'rover-missions/5/extra/b'), { x: 1 }))
  })
})

describe('unlisted paths', () => {
  test('educational_facts_v2 and unknown collections are closed', async () => {
    await seed('educational_facts_v2/a', { text: 'x' })
    await assertFails(getDoc(doc(db, 'educational_facts_v2/a')))
    await assertFails(getDocs(collection(db, 'educational_facts_v2')))
    await assertFails(setDoc(doc(db, 'anything/a'), { x: 1 }))
    await assertFails(getDoc(doc(db, 'anything/a')))
  })
})

describe('mars-rover-photos: reads', () => {
  test('the Popular query runs', async () => {
    await seed(`${PHOTOS}/a`, { ...image, id: 'a', seeCounter: 1, scaleCounter: 0, saveCounter: 0, shareCounter: 3, favoriteCounter: 0 })
    const popular = query(
      collection(db, PHOTOS),
      orderBy('shareCounter', 'desc'),
      orderBy('saveCounter', 'desc'),
      orderBy('scaleCounter', 'desc'),
      orderBy('seeCounter', 'desc'),
      limit(30),
    )
    const page = await assertSucceeds(getDocs(popular))
    assert.equal(page.size, 1)
    await assertSucceeds(getDoc(doc(db, PHOTOS, 'a')))
  })
})

describe('mars-rover-photos: app writes that must pass', () => {
  for (const counter of COUNTERS) {
    test(`current app: new photo, ${counter} +1`, async () => {
      await assertSucceeds(currentAppBump(image, counter))
      const stored = await read(`${PHOTOS}/${image.id}`)
      for (const field of COUNTERS) assert.equal(stored[field], field === counter ? 1 : 0)
      assert.equal(stored.roverId, 5)
    })
  }

  test('current app: repeated bumps keep counting', async () => {
    for (let i = 0; i < 3; i++) await assertSucceeds(currentAppBump(image, 'seeCounter'))
    await assertSucceeds(currentAppBump(image, 'favoriteCounter', 1))
    await assertSucceeds(currentAppBump(image, 'favoriteCounter', -1))
    await assertSucceeds(currentAppBump(image, 'favoriteCounter', -1))
    const stored = await read(`${PHOTOS}/${image.id}`)
    assert.equal(stored.seeCounter, 3)
    assert.equal(stored.favoriteCounter, -1)
  })

  test('current app: a photo without a rover id (roverId omitted)', async () => {
    await assertSucceeds(currentAppBump({ ...image, roverId: 0, name: null }, 'shareCounter'))
  })

  for (const [shape, data] of Object.entries(LEGACY_DOCS)) {
    test(`current app: bumps a live legacy document (${shape}) and rewrites its identity`, async () => {
      await seed(`${PHOTOS}/${image.id}`, data)
      await assertSucceeds(currentAppBump(image, 'saveCounter'))
      const stored = await read(`${PHOTOS}/${image.id}`)
      assert.equal(stored.id, image.id)
      assert.equal(stored.saveCounter, (data.saveCounter ?? 0) + 1)
      assert.equal(stored.roverId, 5)
    })
  }

  for (const counter of COUNTERS) {
    test(`3.0.0-5.5.0: read-modify-write, ${counter} on a new and an existing photo`, async () => {
      await assertSucceeds(readModifyWriteBump(image, counter))
      await assertSucceeds(readModifyWriteBump(image, counter))
      assert.equal((await read(`${PHOTOS}/${image.id}`))[counter], 2)
    })
  }

  test('3.0.0-5.5.0: unfavorite is clamped at zero', async () => {
    await assertSucceeds(readModifyWriteBump(image, 'favoriteCounter', 1))
    await assertSucceeds(readModifyWriteBump(image, 'favoriteCounter', -1))
    await assertSucceeds(readModifyWriteBump(image, 'favoriteCounter', -1))
    assert.equal((await read(`${PHOTOS}/${image.id}`)).favoriteCounter, 0)
  })

  test('3.0.0-5.5.0: photo with roverId 0', async () => {
    await assertSucceeds(readModifyWriteBump({ ...image, roverId: 0 }, 'seeCounter'))
  })

  test('3.0.0-5.5.0: bumps a document that has no name', async () => {
    await seed(`${PHOTOS}/${image.id}`, LEGACY_DOCS.noNameNoFavorite)
    await assertSucceeds(readModifyWriteBump(image, 'scaleCounter'))
  })

  test('2.x Android: create with zeros, then merge the bumped photo', async () => {
    const { roverId, ...photo } = image
    await assertSucceeds(legacyAndroidBump(photo, 'shareCounter'))
    await assertSucceeds(legacyAndroidBump(photo, 'shareCounter'))
    assert.equal((await read(`${PHOTOS}/${image.id}`)).shareCounter, 2)
  })

  for (const imageUrl of [
    'https://mars.nasa.gov/mars2020-multimedia/a.png',
    'http://mars.jpl.nasa.gov/msl-raw-images/a.JPG',
    'https://images-assets.nasa.gov/image/PIA0001/PIA0001~orig.jpg',
    'https://planetarydata.jpl.nasa.gov/img/data/viking/a.png',
    'https://pds-imaging.jpl.nasa.gov/data/a.png',
  ]) {
    test(`image host accepted: ${new URL(imageUrl).host}`, async () => {
      await assertSucceeds(currentAppBump({ ...image, imageUrl }, 'seeCounter'))
    })
  }
})

describe('mars-rover-photos: writes that must fail', () => {
  const existing = { ...image, seeCounter: 10, scaleCounter: 4, saveCounter: 3, shareCounter: 2, favoriteCounter: 1 }
  const ref = () => doc(db, PHOTOS, image.id)

  beforeEach(async () => seed(`${PHOTOS}/${image.id}`, existing))

  test('delete', async () => {
    await assertFails(deleteDoc(ref()))
  })

  test('jump a counter', async () => {
    await assertFails(setDoc(ref(), { shareCounter: increment(1000) }, { merge: true }))
    await assertFails(updateDoc(ref(), { shareCounter: 999999 }))
    await assertFails(updateDoc(ref(), { seeCounter: 12 }))
  })

  test('lower a counter', async () => {
    await assertFails(updateDoc(ref(), { seeCounter: increment(-1) }))
    await assertFails(updateDoc(ref(), { seeCounter: 0 }))
    await assertFails(updateDoc(ref(), { favoriteCounter: increment(-2) }))
  })

  test('make a counter a non-integer', async () => {
    await assertFails(updateDoc(ref(), { seeCounter: '11' }))
    await assertFails(updateDoc(ref(), { seeCounter: 10.5 }))
  })

  test('add a field the app does not write', async () => {
    await assertFails(updateDoc(ref(), { admin: true }))
    await assertFails(setDoc(ref(), { ...image, link: 'https://evil.example' }, { merge: true }))
    await assertFails(setDoc(doc(db, PHOTOS, 'new1'), { ...image, id: 'new1', seeCounter: 0, scaleCounter: 0, saveCounter: 0, shareCounter: 0, extra: 1 }))
  })

  test('point a photo at a non-NASA image', async () => {
    for (const imageUrl of [
      'https://evil.example/a.jpg',
      'https://nasa.gov.evil.example/a.jpg',
      'https://evilnasa.gov/a.jpg',
      'https://evil.example/https://mars.nasa.gov/a.jpg',
      'javascript:alert(1)//nasa.gov/',
    ]) {
      await assertFails(updateDoc(ref(), { imageUrl }))
    }
  })

  test('break identity fields', async () => {
    await assertFails(updateDoc(ref(), { id: 'other' }))
    await assertFails(updateDoc(ref(), { sol: '4102' }))
    await assertFails(updateDoc(ref(), { name: 'x'.repeat(301) }))
    await assertFails(updateDoc(ref(), { roverId: 'curiosity' }))
  })

  test('create a photo without counters or with a wrong id', async () => {
    await assertFails(setDoc(doc(db, PHOTOS, 'new2'), { ...image, id: 'new2' }))
    await assertFails(setDoc(doc(db, PHOTOS, 'new3'), { ...image, id: 'other', seeCounter: 0, scaleCounter: 0, saveCounter: 0, shareCounter: 0 }))
    await assertFails(setDoc(doc(db, PHOTOS, 'new4'), { ...image, id: 'new4', seeCounter: 50, scaleCounter: 0, saveCounter: 0, shareCounter: 0 }))
  })

  test('write a subcollection under a photo', async () => {
    await assertFails(setDoc(doc(db, PHOTOS, image.id, 'extra', 'a'), { x: 1 }))
  })

  test('the stored photo is unchanged after all attempts', async () => {
    await assertFails(updateDoc(ref(), { shareCounter: 999999 }))
    assert.deepEqual(await read(`${PHOTOS}/${image.id}`), existing)
  })
})

describe('service credentials', () => {
  // The scripts write through the REST API with an OAuth token. In the emulator, the token
  // `owner` stands for that: an admin credential that skips the rules, as in production.
  const commit = (body) =>
    fetch(`http://${HOST}:${PORT}/v1/projects/${PROJECT}/databases/(default)/documents:commit`, {
      method: 'POST',
      headers: { Authorization: 'Bearer owner', 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    })
  const name = (path) => `projects/${PROJECT}/databases/(default)/documents/${path}`

  test('publish-release-notes style write to release-notes and announcements succeeds', async () => {
    const response = await commit({
      writes: [
        { update: { name: name('release-notes/5.7.0'), fields: { version: { stringValue: '5.7.0' }, forceUpdate: { booleanValue: false } } } },
        { update: { name: name('announcements/welcome'), fields: { title: { stringValue: 'Hello' } } } },
        { delete: name(`${PHOTOS}/stale`) },
      ],
    })
    assert.equal(response.status, 200, await response.text())
    assert.equal((await read('release-notes/5.7.0')).version, '5.7.0')
    assert.equal((await read('announcements/welcome')).title, 'Hello')
  })

  test('the same write without credentials is denied', async () => {
    const response = await fetch(`http://${HOST}:${PORT}/v1/projects/${PROJECT}/databases/(default)/documents:commit`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ writes: [{ update: { name: name('release-notes/5.7.0'), fields: { forceUpdate: { booleanValue: true } } } }] }),
    })
    assert.equal(response.status, 403)
  })
})
