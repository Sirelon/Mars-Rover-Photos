package com.sirelon.marsroverphotos.platform

actual val currentAppStore: AppStore? = AppStore.APP_STORE

/**
 * The app's App Store listing. Apple resolves a listing by its numeric id only; a URL with just the
 * app's name returns 404. The id is `trackId` in
 * `https://itunes.apple.com/lookup?bundleId=com.sirelon.marsroverphotos`.
 */
const val APP_STORE_URL = "https://apps.apple.com/app/id6781330375"
