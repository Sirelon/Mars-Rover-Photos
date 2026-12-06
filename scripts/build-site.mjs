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
      (list ??= []).push(`  <li>${escape(line.slice(2))}</li>`)
    } else if (/^<b>.*<\/b>$/.test(line)) {
      (groups ??= []).push([`<h3>${escape(line.slice(3, -4))}</h3>`])
    } else {
      flushGroups()
      out.push(`<p>${escape(line)}</p>`)
    }
  }
  flushList()
  flushGroups()
  return out.join('\n')
}

function storeLinks(placement, indent) {
  return config.stores
    .map((s) =>
      `${indent}<a class="store" href="${escape(s.url)}" data-store="${s.id}" data-placement="${placement}">` +
      `<small>${escape(s.prefix)}</small><strong>${escape(s.label)}</strong></a>`)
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
