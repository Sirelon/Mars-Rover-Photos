#!/usr/bin/env node
// Turns a release on in the `release-notes` Firestore collection once the public can install it.
// Runs on a schedule from .github/workflows/activate-live-releases.yml; safe to run by hand and to
// run repeatedly.
//
//   node scripts/activate-live-releases.mjs [--dry-run] [--project <id>]
//
// A version counts as live on a store when the newest version that store serves is the same or
// newer: Play's production track (status `completed` or `inProgress`), the App Store's versions in
// READY_FOR_DISTRIBUTION. A version Apple approved but nobody released (PENDING_DEVELOPER_RELEASE)
// fails the run, so GitHub emails the owner. `activeAndroid` turns on when Play serves it, `activeIos` when the App
// Store does, `active` when both do (see FLAGS). For each flag, only releases newer than the newest
// one with that flag on are candidates, so an older release switched off by hand stays off.
//
// The script writes only these flags and `pushSentAt`. publish-release-notes.mjs keeps any flag it
// finds true in Firestore, and `pushSentAt`, so the two scripts never undo each other.
//
// A release with a `push` map ({ title, body, link }) is announced once: when `active` is on (both
// stores serve it), `pushSentAt` is not set and the time is inside PUSH_WINDOW, the run sends it to the
// FCM topic `mars-updates`, then stamps `pushSentAt`. Outside the window the push waits for a later run;
// the flags do not wait. A send that fails is retried by the next run. See docs/PUSH_NOTIFICATIONS.md.
//
// Credentials come from the environment in CI and from the gitignored fastlane/ files locally:
//   GOOGLE_PLAY_KEY_JSON   Play service account JSON (default: fastlane/google-play-key.json)
//   FIRESTORE_KEY_JSON     service account with Firestore write and FCM send access (default: your gcloud login)
//   ASC_PRIVATE_KEY        App Store Connect .p8 contents (default: fastlane/AuthKey_<ASC_KEY_ID>.p8)
// No npm install needed (Node 18+).

import { readFileSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { createPrivateKey, createSign, sign } from 'node:crypto'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const REPO = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const PACKAGE = 'com.sirelon.marsroverphotos'
const ASC_KEY_ID = 'G5TTXS7GV3' // also in fastlane/Fastfile
const ASC_ISSUER_ID = '8873b38c-775e-4a3e-baf5-4e2bada765a8'
const COLLECTION = 'release-notes'
const PUSH_TOPIC = 'mars-updates' // the app subscribes here on opt-in (PushNotifications)
// Evening in Kyiv, morning to early afternoon in the US. `to` is exclusive. The workflow's second cron
// covers these hours in UTC, in summer and in winter; change both together.
const PUSH_WINDOW = { timeZone: 'Europe/Kyiv', from: 17, to: 22 }

// Each flag and the store version that must reach a release before the flag turns on. The app reads
// its own store's flag (ReleaseDto.isActiveOn); `active` is for builds without store flags, and
// desktop, so it waits for both stores.
const FLAGS = [
  { field: 'activeAndroid', label: 'Play', live: ({ play }) => play },
  { field: 'activeIos', label: 'the App Store', live: ({ appStore }) => appStore },
  {
    field: 'active',
    label: 'both stores',
    live: ({ play, appStore }) => (play && appStore ? (compareVersions(play, appStore) <= 0 ? play : appStore) : null),
  },
]

const args = process.argv.slice(2)
const dryRun = args.includes('--dry-run')
const projectId = args.includes('--project') ? args[args.indexOf('--project') + 1] : 'mars-rover-photos'

const fromEnvOrFile = (name, file) => process.env[name] || readFileSync(resolve(REPO, file), 'utf8')
const b64url = (value) => Buffer.from(typeof value === 'string' ? value : JSON.stringify(value)).toString('base64url')

/** -1, 0 or 1 for dotted numeric versions; missing segments count as 0. */
function compareVersions(a, b) {
  const pa = a.split('.').map(Number)
  const pb = b.split('.').map(Number)
  for (let i = 0; i < Math.max(pa.length, pb.length); i++) {
    const d = (pa[i] ?? 0) - (pb[i] ?? 0)
    if (d !== 0) return Math.sign(d)
  }
  return 0
}

/** Whether a release push may go out at `date` (see PUSH_WINDOW). */
function inPushWindow(date) {
  const { timeZone, from, to } = PUSH_WINDOW
  const hour = Number(new Intl.DateTimeFormat('en-GB', { timeZone, hour: '2-digit', hourCycle: 'h23' }).format(date))
  return hour >= from && hour < to
}

const newest = (versions) => versions.reduce((max, v) => (max && compareVersions(max, v) >= 0 ? max : v), null)

async function request(url, init, what) {
  const response = await fetch(url, init)
  if (!response.ok) throw new Error(`${what} failed (${response.status}): ${await response.text()}`)
  return response.status === 204 ? null : response.json()
}

/** OAuth access token for a Google service account (JWT bearer grant). */
async function googleToken(serviceAccountJson, scope) {
  const account = JSON.parse(serviceAccountJson)
  const now = Math.floor(Date.now() / 1000)
  const unsigned = `${b64url({ alg: 'RS256', typ: 'JWT' })}.${b64url({
    iss: account.client_email,
    scope,
    aud: 'https://oauth2.googleapis.com/token',
    iat: now,
    exp: now + 600,
  })}`
  const signature = createSign('RSA-SHA256').update(unsigned).sign(account.private_key).toString('base64url')
  const { access_token } = await request(
    'https://oauth2.googleapis.com/token',
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({
        grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
        assertion: `${unsigned}.${signature}`,
      }),
    },
    'Google token exchange',
  )
  return access_token
}

/** Newest version name on Play's production track that users are being served. */
async function playLiveVersion() {
  const token = await googleToken(
    fromEnvOrFile('GOOGLE_PLAY_KEY_JSON', 'fastlane/google-play-key.json'),
    'https://www.googleapis.com/auth/androidpublisher',
  )
  const base = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${PACKAGE}/edits`
  const headers = { Authorization: `Bearer ${token}` }
  // Reading a track needs an edit; it is deleted unchanged, so nothing is ever committed.
  const edit = await request(base, { method: 'POST', headers }, 'Play edit insert')
  try {
    const track = await request(`${base}/${edit.id}/tracks/production`, { headers }, 'Play production track')
    const served = (track.releases ?? []).filter((r) => r.status === 'completed' || r.status === 'inProgress')
    // supply names a release after its versionName; a console-made one may read "59 (5.5.0)".
    return newest(served.map((r) => r.name?.match(/\d+\.\d+\.\d+/)?.[0]).filter(Boolean))
  } finally {
    await fetch(`${base}/${edit.id}`, { method: 'DELETE', headers })
  }
}

/**
 * Newest App Store version in READY_FOR_DISTRIBUTION, plus the versions Apple approved that still
 * wait for someone to press Release (PENDING_DEVELOPER_RELEASE).
 */
async function appStoreVersions() {
  const key = createPrivateKey(fromEnvOrFile('ASC_PRIVATE_KEY', `fastlane/AuthKey_${ASC_KEY_ID}.p8`))
  const now = Math.floor(Date.now() / 1000)
  const unsigned = `${b64url({ alg: 'ES256', kid: ASC_KEY_ID, typ: 'JWT' })}.${b64url({
    iss: ASC_ISSUER_ID,
    iat: now,
    exp: now + 600,
    aud: 'appstoreconnect-v1',
  })}`
  const signature = sign('sha256', Buffer.from(unsigned), { key, dsaEncoding: 'ieee-p1363' }).toString('base64url')
  const headers = { Authorization: `Bearer ${unsigned}.${signature}` }
  const api = 'https://api.appstoreconnect.apple.com/v1'
  const apps = await request(`${api}/apps?filter[bundleId]=${PACKAGE}`, { headers }, 'App Store app lookup')
  const appId = apps.data?.[0]?.id
  if (!appId) throw new Error(`No App Store app with bundle id ${PACKAGE}`)
  const versions = await request(
    `${api}/apps/${appId}/appStoreVersions?filter[platform]=IOS&limit=50` +
      '&fields[appStoreVersions]=versionString,appVersionState',
    { headers },
    'App Store versions',
  )
  const inState = (state) =>
    versions.data.filter((v) => v.attributes.appVersionState === state).map((v) => v.attributes.versionString)
  return { live: newest(inState('READY_FOR_DISTRIBUTION')), awaitingRelease: inState('PENDING_DEVELOPER_RELEASE') }
}

const serviceToken = async (scope) =>
  process.env.FIRESTORE_KEY_JSON
    ? googleToken(process.env.FIRESTORE_KEY_JSON, scope)
    : execFileSync('gcloud', ['auth', 'print-access-token'], { encoding: 'utf8' }).trim()
const firestoreToken = () => serviceToken('https://www.googleapis.com/auth/datastore')

const documentsUrl = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents`

const [play, { live: appStore, awaitingRelease }, token] = await Promise.all([
  playLiveVersion(),
  appStoreVersions(),
  firestoreToken(),
])
console.log(`Live on Play: ${play ?? 'none'}  ·  live on the App Store: ${appStore ?? 'none'}`)
// An approved version that nobody released never goes live on its own. Fail the run so GitHub
// emails the owner; activation below still runs.
if (awaitingRelease.length > 0) {
  console.log(
    `::error::App Store ${awaitingRelease.join(', ')} is approved but waits for a manual release. ` +
      'Press "Release this version" in App Store Connect.',
  )
  process.exitCode = 1
}

const { documents = [] } = await request(
  `${documentsUrl}/${COLLECTION}?pageSize=300` +
    [...FLAGS.map((f) => f.field), 'push', 'pushSentAt'].map((f) => `&mask.fieldPaths=${f}`).join(''),
  { headers: { Authorization: `Bearer ${token}` } },
  'Firestore list',
)
const releases = documents.map((d) => {
  const read = (field) => d.fields?.[field]?.booleanValue
  const active = read('active') ?? true // the app reads a missing `active` as true
  // A missing store flag falls back to `active`, exactly as ReleaseDto.isActiveOn does in the app.
  const push = d.fields?.push?.mapValue?.fields
  return {
    version: d.name.split('/').pop(),
    flags: { active, activeAndroid: read('activeAndroid') ?? active, activeIos: read('activeIos') ?? active },
    push: push && {
      title: push.title?.stringValue,
      body: push.body?.stringValue,
      link: push.link?.stringValue,
    },
    pushSent: d.fields?.pushSentAt !== undefined,
  }
})

// version → the flags to set true on it
const updates = new Map()
for (const { field, label, live } of FLAGS) {
  const liveVersion = live({ play, appStore })
  const newestOn = newest(releases.filter((r) => r.flags[field]).map((r) => r.version))
  const candidates = releases.filter(
    (r) => !r.flags[field] && (!newestOn || compareVersions(r.version, newestOn) > 0),
  )
  for (const r of candidates) {
    if (liveVersion && compareVersions(liveVersion, r.version) >= 0) {
      updates.set(r.version, [...(updates.get(r.version) ?? []), field])
    } else {
      console.log(`  ${r.version}: not live on ${label} yet`)
    }
  }
}

const summary = [...updates].map(([version, fields]) => `${version} (${fields.join(', ')})`).join('; ')
// Releases whose push is due once this run's flags land: on in both stores, not announced yet.
const duePushes = releases.filter(
  (r) => r.push && !r.pushSent && (r.flags.active || updates.get(r.version)?.includes('active')),
)
for (const r of releases.filter((r) => r.push && !(r.push.title && r.push.body))) {
  console.log(`::error::${r.version}: push needs a title and a body; it will not be sent.`)
  process.exitCode = 1
}
const complete = duePushes.filter((r) => r.push.title && r.push.body)
const sendable = inPushWindow(new Date()) ? complete : []
if (sendable.length < complete.length) {
  const { timeZone, from, to } = PUSH_WINDOW
  console.log(`Push for ${complete.map((r) => r.version).join(', ')} waits for ${from}:00-${to}:00 ${timeZone}.`)
}

if (updates.size === 0 && sendable.length === 0) {
  console.log('Nothing to activate.')
  process.exit()
}
if (dryRun) {
  if (updates.size > 0) console.log(`[dry run] would set: ${summary}`)
  for (const r of sendable) console.log(`[dry run] would push ${r.version} to ${PUSH_TOPIC}: ${JSON.stringify(r.push)}`)
  process.exit()
}

if (updates.size > 0) {
  const result = await request(
    `${documentsUrl}:commit`,
    {
      method: 'POST',
      headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({
        writes: [...updates].map(([version, fields]) => ({
          update: {
            name: `${documentsUrl.split('/v1/')[1]}/${COLLECTION}/${version}`,
            fields: Object.fromEntries(fields.map((f) => [f, { booleanValue: true }])),
          },
          updateMask: { fieldPaths: fields },
          currentDocument: { exists: true },
        })),
      }),
    },
    'Firestore commit',
  )
  console.log(`Set ${result.writeResults?.length ?? 0} document(s): ${summary}`)
}

// Sent before the stamp: a failed stamp repeats the push on the next run, a failed send is retried.
if (sendable.length > 0) {
  const fcmToken = await serviceToken('https://www.googleapis.com/auth/firebase.messaging')
  for (const { version, push } of sendable) {
    const message = {
      topic: PUSH_TOPIC,
      notification: { title: push.title, body: push.body },
      ...(push.link ? { data: { link: push.link } } : {}),
    }
    const sent = await request(
      `https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`,
      {
        method: 'POST',
        headers: { Authorization: `Bearer ${fcmToken}`, 'Content-Type': 'application/json' },
        body: JSON.stringify({ message }),
      },
      `FCM send for ${version}`,
    )
    await request(
      `${documentsUrl}/${COLLECTION}/${version}?updateMask.fieldPaths=pushSentAt&currentDocument.exists=true`,
      {
        method: 'PATCH',
        headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
        body: JSON.stringify({ fields: { pushSentAt: { timestampValue: new Date().toISOString() } } }),
      },
      `Firestore pushSentAt for ${version}`,
    )
    console.log(`Pushed ${version} to ${PUSH_TOPIC}: ${sent.name}`)
  }
}
