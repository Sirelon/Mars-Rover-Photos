#!/usr/bin/env node
// Generates the website GitHub Pages serves from the repository root (docs/WEBSITE.md):
//   index.html          the app page: store links, screenshots, the newest release's notes, the listing text
//   privacy/index.html  the privacy policy
// Sources: _website/ (templates, CSS, site.json), scripts/release-notes.json, the Play listing text in
// fastlane/listing/android/en-US/, the store screenshots, and store/tools/scenes.json plus
// store/copy/copy.json for their alt text.
//
//   node scripts/build-site.mjs           write both pages
//   node scripts/build-site.mjs --check   write nothing; exit 1 if either page differs from its sources
//
// No dependencies, so it runs anywhere Node 18+ does, CI included.

import { readdirSync, readFileSync, writeFileSync, mkdirSync, existsSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = join(dirname(fileURLToPath(import.meta.url)), '..')
const read = (path) => readFileSync(join(root, path), 'utf8')
const src = (name) => read(join('_website', name))

const config = JSON.parse(src('site.json'))
const releases = JSON.parse(read('scripts/release-notes.json')).releases
const listing = (field) => read(`fastlane/listing/android/en-US/${field}.txt`).trim()
const captions = JSON.parse(read('store/copy/copy.json'))
// Screenshot file 04-viewer.jpg is the phone slot with id "viewer"; its "copy" names the caption.
const slots = Object.fromEntries(JSON.parse(read('store/tools/scenes.json')).phone.map((s) => [s.id, s.copy]))

const escape = (text) =>
  String(text)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')

function fill(template, values) {
  return template.replace(/%%([A-Z_]+)%%/g, (match, key) => {
    if (!(key in values)) throw new Error(`No value for ${match}`)
    return values[key]
  })
}

function formatDate(iso) {
  const [y, m, d] = iso.split('-').map(Number)
  return new Date(Date.UTC(y, m - 1, d)).toLocaleDateString('en-US', {
    year: 'numeric', month: 'long', day: 'numeric', timeZone: 'UTC',
  })
}

// Reads width and height from a baseline or progressive JPEG's SOF marker.
function jpegSize(path) {
  const b = readFileSync(join(root, path))
  let i = 2
  while (i < b.length) {
    if (b[i] !== 0xff) { i++; continue }
    const marker = b[i + 1]
    const length = b.readUInt16BE(i + 2)
    if (marker >= 0xc0 && marker <= 0xcf && ![0xc4, 0xc8, 0xcc].includes(marker)) {
      return { height: b.readUInt16BE(i + 5), width: b.readUInt16BE(i + 7) }
    }
    i += 2 + length
  }
  throw new Error(`No JPEG size in ${path}`)
}

// "Popular: the most-viewed photos" → the term before the colon in bold. Items with no short
// lead term stay plain.
function listItem(text) {
  const m = /^([^:]{2,40}): (.+)$/.exec(text)
  return m ? `<strong>${escape(m[1])}:</strong> ${escape(m[2])}` : escape(text)
}

// The Play full description: <b>…</b> lines are headings, "• " lines are list items, the rest
// paragraphs. Consecutive heading-plus-list groups sit side by side in one .groups grid.
function listingToHtml(text) {
  const out = []
  let groups = null
  let list = null
  const flushList = () => {
    if (!list) return
    const ul = `<ul>\n${list.join('\n')}\n</ul>`
    if (groups) groups[groups.length - 1].push(ul)
    else out.push(ul)
    list = null
  }
  const flushGroups = () => {
    if (!groups) return
    out.push(`<div class="groups">\n${groups.map((g) => `<div>\n${g.join('\n')}\n</div>`).join('\n')}\n</div>`)
    groups = null
  }
  for (const raw of text.split('\n')) {
    const line = raw.trim()
    const bullet = line.startsWith('• ')
    if (!bullet) flushList()
    if (!line) continue
    if (bullet) {
      (list ??= []).push(`  <li>${listItem(line.slice(2))}</li>`)
    } else if (/^<b>.*<\/b>$/.test(line)) {
      (groups ??= []).push([`<h3>${escape(line.slice(3, -4))}</h3>`])
    } else {
      flushGroups()
      out.push(out.length ? `<p>${escape(line)}</p>` : `<p class="lead">${escape(line)}</p>`)
    }
  }
  flushList()
  flushGroups()
  return out.join('\n')
}

// Store logos, drawn on a 24 px grid in currentColor. Google Play and Apple are the Simple Icons
// marks (CC0); the Galaxy Store bag is drawn here.
const storeIcons = {
  google_play: '<path d="M22.018 13.298l-3.919 2.218-3.515-3.493 3.543-3.521 3.891 2.202a1.49 1.49 0 0 1 0 2.594zM1.337.924a1.486 1.486 0 0 0-.112.568v21.017c0 .217.045.419.124.6l11.155-11.087L1.337.924zm12.207 10.065l3.258-3.238L3.45.195a1.466 1.466 0 0 0-.946-.179l11.04 10.973zm0 2.067l-11 10.933c.298.036.612-.016.906-.183l13.324-7.54-3.23-3.21z"/>',
  app_store: '<path d="M12.152 6.896c-.948 0-2.415-1.078-3.96-1.04-2.04.027-3.91 1.183-4.961 3.014-2.117 3.675-.546 9.103 1.519 12.09 1.013 1.454 2.208 3.09 3.792 3.039 1.52-.065 2.09-.987 3.935-.987 1.831 0 2.35.987 3.96.948 1.637-.026 2.676-1.48 3.676-2.948 1.156-1.688 1.636-3.325 1.662-3.415-.039-.013-3.182-1.221-3.22-4.857-.026-3.04 2.48-4.494 2.597-4.559-1.429-2.09-3.623-2.324-4.39-2.376-2-.156-3.675 1.09-4.61 1.09zM15.53 3.83c.843-1.012 1.4-2.427 1.245-3.83-1.207.052-2.662.805-3.532 1.818-.78.896-1.454 2.338-1.273 3.714 1.338.104 2.715-.688 3.559-1.701"/>',
  galaxy_store: '<path d="M4.3 8h15.4a1 1 0 0 1 1 .9l1.25 12.2A1.7 1.7 0 0 1 20.25 23H3.75a1.7 1.7 0 0 1-1.7-1.9L3.3 8.9a1 1 0 0 1 1-.9zM8.4 8V6.6a3.6 3.6 0 0 1 7.2 0V8h-1.9V6.6a1.7 1.7 0 0 0-3.4 0V8z"/>',
}

function storeLinks(placement, indent) {
  return config.stores
    .map((s) => {
      const icon = storeIcons[s.id]
      if (!icon) throw new Error(`No logo for store "${s.id}" in scripts/build-site.mjs`)
      return `${indent}<a class="store" href="${escape(s.url)}" data-store="${s.id}" data-placement="${placement}">` +
        `<svg viewBox="0 0 24 24" width="24" height="24" fill="currentColor" aria-hidden="true">${icon}</svg>` +
        `<span><small>${escape(s.prefix)}</small><strong>${escape(s.label)}</strong></span></a>`
    })
    .join('\n')
}

function screenshots() {
  const dir = config.screenshots
  return readdirSync(join(root, dir))
    .filter((f) => f.endsWith('.jpg'))
    .sort()
    .map((file) => {
      const id = file.replace(/^\d+-/, '').replace(/\.jpg$/, '')
      const caption = captions[slots[id]]
      if (!caption) throw new Error(`No phone slot "${id}" with a caption in store/tools/scenes.json for ${dir}/${file}`)
      const alt = `${caption.headline.replace(/\n/g, ' ')}: ${caption.sub}`
      const { width, height } = jpegSize(`${dir}/${file}`)
      return `  <img src="${dir}/${file}" alt="${escape(alt)}" width="${width}" height="${height}" loading="lazy">`
    })
    .join('\n')
}

function change(c) {
  return `    <li><h3>${escape(c.title)}</h3><p>${escape(c.detail ?? c.summary)}</p></li>`
}

function earlier(list) {
  if (!list.length) return ''
  return list
    .map((r) =>
      `  <details>\n    <summary>Version ${escape(r.version)} · ${formatDate(r.date)}</summary>\n    <ul>\n` +
      r.changes.map((c) => `      <li><strong>${escape(c.title)}</strong>: ${escape(c.summary)}</li>`).join('\n') +
      `\n    </ul>\n  </details>`)
    .join('\n')
}

function page({ path, title, description, content, root: rel }) {
  const ga = config.ga4MeasurementId.trim()
  if (ga && !/^G-[A-Z0-9]+$/.test(ga)) throw new Error(`ga4MeasurementId "${ga}" is not a G-… id`)
  const html = fill(src('layout.html'), {
    TITLE: escape(title),
    DESCRIPTION: escape(description),
    CANONICAL: escape(config.siteUrl + path),
    SITE_URL: escape(config.siteUrl),
    ROOT: rel,
    APP_NAME: escape(appName),
    SOURCE_URL: escape(config.sourceUrl),
    HEAD_EXTRA: path === '' ? jsonLd() : '',
    ANALYTICS: ga ? fill(src('analytics.html'), { GA_ID: ga }) : '',
    CSS: src('site.css'),
    CONTENT: content,
    COOKIE_SETTINGS: ga ? '<button type="button" class="linklike" id="cookie-settings">Cookie settings</button>' : '',
    CONSENT: ga ? fill(src('consent.html'), { ROOT: rel }) : '',
  })
  if (/%%[A-Z_]+%%/.test(html)) throw new Error(`Unfilled placeholder in ${path || 'index'}`)
  return html
}

function jsonLd() {
  const data = {
    '@context': 'https://schema.org',
    '@type': 'MobileApplication',
    name: appName,
    operatingSystem: 'Android, iOS',
    applicationCategory: 'EducationalApplication',
    softwareVersion: latest.version,
    description: tagline,
    url: config.siteUrl,
    offers: { '@type': 'Offer', price: '0', priceCurrency: 'USD' },
  }
  return `<script type="application/ld+json">${JSON.stringify(data)}</script>\n`
}

const appName = listing('title').split(':')[0].trim()
const tagline = listing('short_description')
const [latest, ...older] = releases

const landing = page({
  path: '',
  title: `${appName}: real NASA photos from Mars`,
  description: tagline,
  content: fill(src('landing.html'), {
    APP_NAME: escape(appName),
    TAGLINE: escape(tagline),
    STORES: storeLinks('hero', '      '),
    STORES_BOTTOM: storeLinks('bottom', '    '),
    SCREENSHOTS: screenshots(),
    LATEST_VERSION: escape(latest.version),
    LATEST_DATE: formatDate(latest.date),
    LATEST_CHANGES: latest.changes.map(change).join('\n'),
    EARLIER: earlier(older.slice(0, config.earlierReleases)),
    ABOUT: listingToHtml(listing('full_description')),
  }),
  root: '',
})

const privacy = page({
  path: 'privacy/',
  title: `Privacy Policy · ${appName}`,
  description: `How ${appName} and this website handle your data.`,
  content: src('privacy.html').trim(),
  root: '../',
})

const outputs = { 'index.html': landing, 'privacy/index.html': privacy }

if (process.argv.includes('--check')) {
  const stale = Object.entries(outputs).filter(
    ([file, html]) => !existsSync(join(root, file)) || read(file) !== html)
  if (stale.length) {
    console.error(`Out of date: ${stale.map(([f]) => f).join(', ')}. Run: node scripts/build-site.mjs`)
    process.exit(1)
  }
  console.log('Website is up to date.')
} else {
  for (const [file, html] of Object.entries(outputs)) {
    mkdirSync(dirname(join(root, file)), { recursive: true })
    writeFileSync(join(root, file), html)
    console.log(`wrote ${file}`)
  }
  console.log(`Version ${latest.version}, analytics ${config.ga4MeasurementId ? 'on' : 'off (no ga4MeasurementId)'}`)
}
