#!/usr/bin/env node
/**
 * Generates the two bundled photo catalogues of the 1997 Mars Pathfinder mission from the PDS
 * archive: the lander's (Imager for Mars Pathfinder, IMP) and the Sojourner rover's.
 *
 * Neither has a photo API. Like Viking and Phoenix, the archive is a static file tree with PDS3
 * fixed-width indexes, so this script turns the indexes into the compact text resources the app
 * parses at runtime, and *verifies* every derived image URL against the live archive first.
 * The browse images are GIFs; the .jpg next to each is a 50-pixel thumbnail.
 *
 * Lander: 16,661 frames, about 1,200 survive. The filters were set from contact sheets.
 *
 *   1. Only the targets MARS, ROVER and LANDER, plus the SKY sequences in TWILIGHT_SEQUENCES, are
 *      pictures. The rest are the sun, stars, moons, calibration targets, magnets and wind socks.
 *   2. Frames smaller than MIN_IMP_SIDE pixels on a side are photometry crops.
 *   3. Frames with lost packets have black bars across them. Nearly every such view was also
 *      received whole.
 *   4. Frames pointed above MAX_ELEVATION hold no ground, only blank sky, and a GIF under
 *      MIN_IMP_KB has no detail in it.
 *   5. One frame per view. IMP shot each view through up to twelve filters and both eyes, and
 *      watched the rover drive in long runs from one pointing. See viewClusters.
 *
 * Sojourner: 627 exposures. Almost every one that is a picture stays; see buildRover.
 *
 * The dataset has been frozen since 1999; this is expected to run approximately once.
 *
 *   node scripts/generate-pathfinder-catalogs.mjs [--dry-run]
 */

import { writeFile } from 'node:fs/promises'

const IMP_BASE = 'https://pds.nasa.gov/data/mpfl-m-imp-2-edr-v1.0'
const ROVER_BASE = 'https://pds.nasa.gov/data/mpfr-m-rvrcam-2-edr-v1.0/mprv_0001'
const OUT_DIR = 'shared/src/commonMain/composeResources/files'

const IMP_TARGETS = new Set(['MARS', 'ROVER', 'LANDER'])

/** The two SKY sequences that caught clouds and twilight above the hills. */
const TWILIGHT_SEQUENCES = new Set([151, 152])

const MIN_IMP_SIDE = 120
const MIN_IMP_KB = 20

/** Degrees above the local horizontal, at the centre of a frame that is 14 degrees tall. */
const MAX_ELEVATION = 8.5

/** Two frames this close in pointing (degrees) and time (seconds) show the same view. */
const VIEW_TOLERANCE = 3
const VIEW_GAP_SECONDS = 1800

/** In the index but never put in the browse tree. */
const ABSENT_BROWSE_IMAGES = new Set([
    'mpim_0002/browse/mars/seq0290/c1249xxx/i230714r.gif',
    'mpim_0002/browse/mars/seq0290/c1249xxx/i230737r.gif',
    'mpim_0002/browse/mars/seq0290/c1249xxx/i230758r.gif',
])

/** Served by the archive but in no index, so it has no sol or time to file it under. */
const UNINDEXED_BROWSE_IMAGES = new Set(['browse/rvr_edr/rvr_left/r9599185.gif'])

/** Sojourner's short frames are 8-pixel strips from its laser hazard detection. */
const MIN_ROVER_SIDE = 60
const MAX_MISSING_SHARE = 0.1
const EDGE = 8

const dryRun = process.argv.includes('--dry-run')

async function fetchBytes(url) {
    for (let attempt = 1; ; attempt++) {
        try {
            const res = await fetch(url)
            if (!res.ok) throw new Error(`${res.status} ${res.statusText}`)
            return Buffer.from(await res.arrayBuffer())
        } catch (e) {
            if (attempt === 5) throw new Error(`${e.message} for ${url}`)
            await new Promise((resolve) => setTimeout(resolve, 1000 * attempt))
        }
    }
}

const fetchText = async (url) => (await fetchBytes(url)).toString('latin1')

/** Runs [task] over [items] with at most [limit] in flight. */
async function inPool(items, limit, task) {
    const queue = [...items]
    await Promise.all(Array.from({ length: limit }, async () => {
        while (queue.length) await task(queue.shift())
    }))
}

/** Reads a PDS3 table into one object per row. START_BYTE is 1-based and points past the quote. */
async function readIndex(url) {
    const [label, table] = await Promise.all([fetchText(`${url}.lbl`), fetchText(`${url}.tab`)])
    const columns = []
    for (const [, block] of label.matchAll(/OBJECT\s*=\s*COLUMN(.*?)END_OBJECT\s*=\s*COLUMN/gs)) {
        const value = (key) => new RegExp(`\\b${key}\\s*=\\s*"?([^\\s"]+)`).exec(block)?.[1]
        columns.push({ name: value('NAME'), start: Number(value('START_BYTE')) - 1, length: Number(value('BYTES')) })
    }
    return table.split('\n').filter((line) => line.trim()).map((line) => Object.fromEntries(
        columns.map((c) => [c.name, line.substring(c.start, c.start + c.length).replace(/"/g, '').trim()])
    ))
}

/** Apache prints sizes as `512`, `8.4K`, `1.2M`. */
function toKb(size) {
    const value = parseFloat(size)
    if (size.endsWith('K')) return value
    if (size.endsWith('M')) return value * 1024
    return value / 1024
}

/** Every GIF the server holds in [dirs], as `dir/name` with its size in KB. */
async function servedGifs(base, dirs) {
    const served = new Map()
    await inPool(dirs, 4, async (dir) => {
        const html = await fetchText(`${base}/${dir}/`)
        const entries = html.matchAll(/<a href="([0-9a-z_]+\.gif)">[^<]*<\/a>\s*<\/td>\s*<td[^>]*>[^<]*<\/td>\s*<td[^>]*>\s*([\d.]+[KM]?)/g)
        for (const [, name, size] of entries) served.set(`${dir}/${name}`, toKb(size))
    })
    return served
}

/** Fails unless the URLs derived from the index are exactly the images the archive serves. */
function verifyUrls(name, rows, served, absent = new Set()) {
    const derived = new Set(rows.map((r) => r.path))
    if (derived.size !== rows.length) throw new Error(`${name}: ${rows.length} rows collapsed to ${derived.size} URLs`)
    const missing = [...derived].filter((p) => !served.has(p) && !absent.has(p))
    const unclaimed = [...served.keys()].filter((p) => !derived.has(p) && !UNINDEXED_BROWSE_IMAGES.has(p))
    if (missing.length || unclaimed.length) {
        throw new Error(
            `${name}: ${missing.length} derived but absent (${missing.slice(0, 5).join(', ')}), ` +
            `${unclaimed.length} served but underived (${unclaimed.slice(0, 5).join(', ')})`
        )
    }
    console.log(`  ✓ ${served.size} browse images match the index`)
}

/** `1997-07-04T22:49:51.233Z` -> `1997-07-04T22:49:51Z`. */
function utcSeconds(row) {
    const time = `${row.IMAGE_TIME.substring(0, 19)}Z`
    if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$/.test(time)) throw new Error(`${row.PRODUCT_ID}: bad time ${row.IMAGE_TIME}`)
    return time
}

const receivedShare = (row) => Number(row.RECEIVED_PACKETS) / Math.max(1, Number(row.EXPECTED_PACKETS))

/**
 * Groups frames into views: same sol, same pointing within VIEW_TOLERANCE, and no more than
 * VIEW_GAP_SECONDS since the view's last frame. Pan steps are about 13 degrees, so neighbours
 * in a panorama stay separate.
 */
function viewClusters(rows) {
    const views = []
    let open = []
    for (const row of [...rows].sort((a, b) => a.sclk - b.sclk)) {
        open = open.filter((view) => row.sclk - view.at(-1).sclk <= VIEW_GAP_SECONDS)
        let view = open.find(([first]) => {
            const turn = Math.abs(first.azimuth - row.azimuth)
            return first.sol === row.sol &&
                Math.min(turn, 360 - turn) <= VIEW_TOLERANCE &&
                Math.abs(first.elevation - row.elevation) <= VIEW_TOLERANCE
        })
        if (!view) {
            view = []
            views.push(view)
            open.push(view)
        }
        view.push(row)
    }
    return views
}

async function buildLander() {
    console.log('\nPathfinder lander: reading index')
    // Every volume carries the same mission-wide edrindex.
    const rows = (await readIndex(`${IMP_BASE}/mpim_0001/index/edrindex`)).map((row) => {
        const file = row.FILE_NAME.toLowerCase().replace(/\.\w+$/, '')
        return {
            ...row,
            file,
            dir: `${row.VOLUME_ID.toLowerCase()}/browse/${row.PATH_NAME.toLowerCase().replace(/\/$/, '')}`,
            get path() { return `${this.dir}/${this.file}.gif` },
            sol: Number(row.PLANET_DAY_NUMBER),
            sclk: Number(row.SPACECRAFT_CLOCK_START_COUNT),
            sequence: Number(row.COMMAND_SEQUENCE_NUMBER),
            azimuth: Number(row.INSTRUMENT_AZIMUTH),
            elevation: Number(row.INSTRUMENT_ELEVATION),
        }
    })
    console.log(`  ${rows.length} rows; verifying derived URLs against the live browse tree…`)
    const served = await servedGifs(IMP_BASE, new Set(rows.map((r) => r.dir)))
    verifyUrls('lander', rows, served, ABSENT_BROWSE_IMAGES)

    const pictures = rows.filter((r) => {
        const twilight = r.TARGET_NAME === 'SKY' && TWILIGHT_SEQUENCES.has(r.sequence)
        const kb = served.get(r.path) ?? 0
        return r.IMAGE_OBSERVATION_TYPE === 'REGULAR' &&
            (IMP_TARGETS.has(r.TARGET_NAME) ? kb >= MIN_IMP_KB : twilight) &&
            Math.min(Number(r.LINES), Number(r.LINE_SAMPLES)) >= MIN_IMP_SIDE &&
            receivedShare(r) >= 1 &&
            Number(r.SURFACE_BASED_INST_ELEVATION) <= MAX_ELEVATION
    })
    const views = viewClusters(pictures)
    // The largest GIF of a view is the frame with the most detail: the best exposed, least compressed.
    const kept = views.map((view) => view.reduce((best, r) => (served.get(r.path) > served.get(best.path) ? r : best)))
    console.log(`  keeping ${kept.length} of ${rows.length}: ${pictures.length} whole pictures of ${views.length} views`)

    return kept.map((r) => {
        // `IMP_EDR-1246747799-REGULAR-0022120002`, stored as `I747799L` under `LANDER/SEQ0022/C1246XXX`.
        const [, clock, , image] = r.PRODUCT_ID.split('-')
        const eye = r.file.at(-1).toUpperCase()
        const derived = `${r.TARGET_NAME.toLowerCase()}/seq${image.substring(0, 4)}/c${clock.substring(0, 4)}xxx/i${clock.substring(4)}${eye.toLowerCase()}.gif`
        if (!r.path.endsWith(`/browse/${derived}`)) throw new Error(`${r.PRODUCT_ID}: app would derive ${derived}, archive has ${r.path}`)
        // `L965_R670` names the filter in front of each eye; `R-DIOPTER` is a close-up lens.
        const filter = r.FILTER_NAME.split('_').find((name) => name.startsWith(eye)).substring(1).replace(/\D/g, '')
        return { ...r, line: [r.PRODUCT_ID, r.sol, utcSeconds(r), filter, eye, r.VOLUME_ID.at(-1), r.TARGET_NAME].join('|') }
    })
}

/** Decodes a non-interlaced GIF87a frame to palette indexes. Enough for this archive, no more. */
function decodeGif(bytes) {
    const colors = 2 << (bytes[10] & 7)
    const palette = bytes.subarray(13, 13 + colors * 3)
    let at = 13 + colors * 3
    while (bytes[at] === 0x21) {
        at += 2
        while (bytes[at]) at += bytes[at] + 1
        at++
    }
    if (bytes[at] !== 0x2c || bytes[at + 9] & 0xc0) throw new Error('unsupported GIF layout')
    const width = bytes.readUInt16LE(at + 5)
    const height = bytes.readUInt16LE(at + 7)
    const minBits = bytes[at + 10]
    const chunks = []
    for (at += 11; bytes[at]; at += bytes[at] + 1) chunks.push(bytes.subarray(at + 1, at + 1 + bytes[at]))
    const data = Buffer.concat(chunks)

    const clear = 1 << minBits
    const pixels = []
    let table, bits, previous
    const reset = () => {
        table = Array.from({ length: clear + 2 }, (_, i) => (i < clear ? [i] : []))
        bits = minBits + 1
        previous = null
    }
    reset()
    let buffer = 0
    let held = 0
    for (const byte of data) {
        buffer |= byte << held
        held += 8
        while (held >= bits) {
            const code = buffer & ((1 << bits) - 1)
            buffer >>>= bits
            held -= bits
            if (code === clear) { reset(); continue }
            if (code === clear + 1) return { width, height, palette, pixels }
            const entry = table[code] ?? [...previous, previous[0]]
            for (const pixel of entry) pixels.push(pixel)
            if (previous && table.length < 4096) table.push([...previous, entry[0]])
            if (table.length === 1 << bits && bits < 12) bits++
            previous = entry
        }
    }
    return { width, height, palette, pixels }
}

/**
 * Mean and spread of the brightness (0-1) inside a margin that skips the bright line many color
 * images have along the left edge, and the share of pure black pixels (lost packets) in the whole.
 */
function measure(gif) {
    const { width, height, palette, pixels } = gif
    let sum = 0
    let squares = 0
    let counted = 0
    let black = 0
    for (let i = 0; i < pixels.length; i++) {
        const p = pixels[i]
        const [r, g, b] = [palette[p * 3], palette[p * 3 + 1], palette[p * 3 + 2]]
        if (r + g + b === 0) black++
        const [x, y] = [i % width, Math.floor(i / width)]
        if (Math.min(x, y, width - 1 - x, height - 1 - y) < EDGE) continue
        const light = (r + g + b) / 765
        sum += light
        squares += light * light
        counted++
    }
    const mean = sum / counted
    return { mean, spread: Math.sqrt(Math.max(0, squares / counted - mean * mean)), black: black / pixels.length }
}

/**
 * Sojourner had two black-and-white cameras in front and one color camera behind. The archive holds
 * each rear exposure twice: as the raw sensor mosaic (REAR) and as a color image (COLOR). The color
 * one is kept. Four rear exposures were compressed by mistake and exist only as REAR.
 */
async function buildRover() {
    console.log('\nSojourner: reading index')
    const rows = (await readIndex(`${ROVER_BASE}/index/rveindex`)).map((row) => ({
        ...row,
        path: `browse/${(row.PATH_NAME + row.FILE_NAME).toLowerCase().replace(/\.img$/, '.gif')}`,
        sol: Number(row.PLANET_DAY_NUMBER),
        sclk: Number(row.SPACECRAFT_CLOCK_START_COUNT),
        kind: row.PRODUCT_ID.split('-').at(-1),
    }))
    const dirs = new Set(rows.map((r) => r.path.substring(0, r.path.lastIndexOf('/'))))
    verifyUrls('rover', rows, await servedGifs(ROVER_BASE, dirs))

    const inColor = new Set(rows.filter((r) => r.kind === 'COLOR').map((r) => r.sclk))
    const exposures = rows.filter((r) => r.kind !== 'REAR' || !inColor.has(r.sclk))
    const dropped = { strip: 0, missing: 0, dark: 0 }
    const kept = []
    await inPool(exposures, 6, async (r) => {
        const gif = decodeGif(await fetchBytes(`${ROVER_BASE}/${r.path}`))
        if (gif.pixels.length !== gif.width * gif.height) throw new Error(`${r.path}: ${gif.pixels.length} pixels for ${gif.width}x${gif.height}`)
        const { mean, spread, black } = measure(gif)
        if (Math.min(gif.width, gif.height) < MIN_ROVER_SIDE) dropped.strip++
        else if (1 - receivedShare(r) > MAX_MISSING_SHARE || black > MAX_MISSING_SHARE) dropped.missing++
        else if (mean < 0.28 && spread < 0.03) dropped.dark++
        else kept.push(r)
    })
    console.log(`  keeping ${kept.length} of ${exposures.length} exposures (${rows.length} rows); dropped ${JSON.stringify(dropped)}`)

    return kept.map((r) => {
        const [, clock] = r.PRODUCT_ID.split('-')
        const dir = { LEFT: 'rvr_left', RIGHT: 'rvrright', REAR: 'rvr_rear', COLOR: 'rvr_clr' }[r.kind]
        const derived = `browse/rvr_edr/${dir}/r${clock.substring(3)}.gif`
        if (r.path !== derived) throw new Error(`${r.PRODUCT_ID}: app would derive ${derived}, archive has ${r.path}`)
        return { ...r, line: [r.PRODUCT_ID, r.sol, utcSeconds(r)].join('|') }
    })
}

async function writeCatalog(name, photos) {
    photos.sort((a, b) => a.sclk - b.sclk || a.PRODUCT_ID.localeCompare(b.PRODUCT_ID))
    const ids = new Set(photos.map((p) => p.PRODUCT_ID))
    if (ids.size !== photos.length) throw new Error(`${name}: ${photos.length} rows, ${ids.size} distinct product ids`)
    const sols = photos.map((p) => p.sol)
    if (sols.some((sol, i) => sol < 1 || sol < sols[i - 1])) throw new Error(`${name}: sols are not in time order from 1`)
    const body = [`${name}-catalog v1 rows=${photos.length}`, ...photos.map((p) => p.line)].join('\n') + '\n'
    const out = `${OUT_DIR}/${name}_catalog.txt`
    console.log(`\n✓ ${name}: ${photos.length} photos, sols ${sols[0]}-${sols.at(-1)}, ${new Set(sols).size} populated, ${photos[0].IMAGE_TIME} to ${photos.at(-1).IMAGE_TIME}`)
    if (!dryRun) await writeFile(out, body)
    console.log(`${dryRun ? '[dry-run] would write' : 'wrote'} ${out} (${(body.length / 1024).toFixed(0)} KB)`)
}

const [lander, rover] = await Promise.all([buildLander(), buildRover()])
await writeCatalog('pathfinder', lander)
await writeCatalog('sojourner', rover)
