#!/usr/bin/env node
// Finds documents in the `mars-rover-photos` Firestore collection whose image no longer loads, and
// deletes them on request. Popular shows these documents, so a dead image is a blank tile there.
// App clients cannot delete photos (see docs/FIRESTORE.md), so this script is the cleanup tool.
//
//   node scripts/prune-stale-photos.mjs [--delete] [--limit <n>] [--concurrency <n>] [--out <file>] [--project <id>]
//
// Without --delete it only reports. A photo is stale when its image URL answers 403, 404 or 410,
// or answers with something that is not an image (mars.nasa.gov answers 403 for a missing file).
// Every stale answer is checked a second time, slowly, and a photo counts as stale only when both
// answers agree. Any other failure (a timeout, a 5xx, a network error) counts as an error: it is
// reported but never deleted, because the image may load again later.
// --limit checks only the first n documents, for a quick trial. --out writes every stale and
// failed photo to a JSON file.
//
// Auth is your gcloud login (`gcloud auth print-access-token`), an admin credential that bypasses
// the security rules. No npm install needed (Node 18+ for global fetch).

import { writeFileSync } from 'node:fs'
import { execFileSync } from 'node:child_process'

const COLLECTION = 'mars-rover-photos'
const PAGE_SIZE = 1000
const HEAD_TIMEOUT_MS = 15_000
const DELETE_BATCH = 500 // Firestore's limit of writes per commit

const args = process.argv.slice(2)
const option = (name, fallback) => (args.includes(name) ? args[args.indexOf(name) + 1] : fallback)
const doDelete = args.includes('--delete')
const limit = Number(option('--limit', Infinity))
const concurrency = Number(option('--concurrency', 20))
const outFile = option('--out', null)
const projectId = option('--project', 'mars-rover-photos')

const token = execFileSync('gcloud', ['auth', 'print-access-token'], { encoding: 'utf8' }).trim()
const DOCUMENTS = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents`
const authHeaders = { Authorization: `Bearer ${token}`, 'x-goog-user-project': projectId }

/** Every photo's document name and image URL, page by page, up to --limit. */
async function listPhotos() {
  const photos = []
  let pageToken = ''
  do {
    const url = new URL(`${DOCUMENTS}/${COLLECTION}`)
    url.searchParams.set('pageSize', String(Math.min(PAGE_SIZE, limit - photos.length)))
    url.searchParams.append('mask.fieldPaths', 'imageUrl')
    if (pageToken) url.searchParams.set('pageToken', pageToken)
    const response = await fetch(url, { headers: authHeaders })
    if (!response.ok) throw new Error(`Firestore list failed (${response.status}): ${await response.text()}`)
    const page = await response.json()
    for (const document of page.documents ?? []) {
      photos.push({ name: document.name, id: document.name.split('/').pop(), imageUrl: document.fields?.imageUrl?.stringValue ?? '' })
    }
    pageToken = page.nextPageToken
    process.stderr.write(`\rListed ${photos.length} photos`)
  } while (pageToken && photos.length < limit)
  process.stderr.write('\n')
  return photos
}

/** 'ok', 'stale' or 'error', with the reason for anything but ok. */
async function check(imageUrl) {
  if (!imageUrl) return { status: 'stale', reason: 'no imageUrl' }
  try {
    const response = await fetch(imageUrl, { method: 'HEAD', redirect: 'follow', signal: AbortSignal.timeout(HEAD_TIMEOUT_MS) })
    const contentType = response.headers.get('content-type') ?? ''
    if ([403, 404, 410].includes(response.status)) return { status: 'stale', reason: `HTTP ${response.status}` }
    if (!response.ok) return { status: 'error', reason: `HTTP ${response.status}` }
    if (!contentType.startsWith('image/')) return { status: 'stale', reason: `content-type ${contentType || 'missing'}` }
    return { status: 'ok' }
  } catch (e) {
    return { status: 'error', reason: e.name === 'TimeoutError' ? 'timeout' : e.message }
  }
}

/** Runs check() over all photos, at most `concurrency` at a time. */
async function checkAll(photos, concurrency) {
  const results = new Array(photos.length)
  let next = 0
  let done = 0
  const worker = async () => {
    while (next < photos.length) {
      const index = next++
      results[index] = { ...photos[index], ...(await check(photos[index].imageUrl)) }
      if (++done % 100 === 0 || done === photos.length) process.stderr.write(`\rChecked ${done}/${photos.length}`)
    }
  }
  await Promise.all(Array.from({ length: concurrency }, worker))
  process.stderr.write('\n')
  return results
}

async function deleteAll(stale) {
  let deleted = 0
  for (let i = 0; i < stale.length; i += DELETE_BATCH) {
    const writes = stale.slice(i, i + DELETE_BATCH).map((photo) => ({ delete: photo.name }))
    const response = await fetch(`${DOCUMENTS}:commit`, {
      method: 'POST',
      headers: { ...authHeaders, 'Content-Type': 'application/json' },
      body: JSON.stringify({ writes }),
    })
    if (!response.ok) throw new Error(`Firestore delete failed after ${deleted} (${response.status}): ${await response.text()}`)
    deleted += writes.length
    process.stderr.write(`\rDeleted ${deleted}/${stale.length}`)
  }
  process.stderr.write('\n')
  return deleted
}

const results = await checkAll(await listPhotos(), concurrency)
const firstStale = results.filter((r) => r.status === 'stale')
if (firstStale.length) {
  console.error(`Checking ${firstStale.length} stale answers again`)
  const confirmed = new Map((await checkAll(firstStale, 2)).map((r) => [r.id, r]))
  for (const result of results) {
    const again = confirmed.get(result.id)
    if (again && again.status !== 'stale') Object.assign(result, again.status === 'ok' ? { status: 'ok', reason: undefined } : again)
  }
}
const stale = results.filter((r) => r.status === 'stale')
const errors = results.filter((r) => r.status === 'error')
console.log(`${results.length} checked: ${results.length - stale.length - errors.length} ok, ${stale.length} stale, ${errors.length} errors`)
for (const photo of stale.slice(0, 20)) console.log(`  stale  ${photo.id}  ${photo.reason}  ${photo.imageUrl}`)
if (stale.length > 20) console.log(`  … and ${stale.length - 20} more stale`)

if (outFile) {
  const strip = ({ id, imageUrl, status, reason }) => ({ id, imageUrl, status, reason })
  writeFileSync(outFile, JSON.stringify({ stale: stale.map(strip), errors: errors.map(strip) }, null, 2))
  console.log(`Wrote ${outFile}`)
}

if (!doDelete) {
  if (stale.length) console.log('Report only. Run again with --delete to remove the stale photos.')
} else if (stale.length) {
  console.log(`Deleted ${await deleteAll(stale)} stale photos from ${projectId}/${COLLECTION}.`)
}
