package com.sirelon.marsroverphotos.domain.models

/**
 * A user interaction with one photo that feeds the shared engagement counters behind the Popular
 * ranking (see `IFirebasePhotos`). Favorites are separate: they are a state, not an event.
 */
enum class PhotoInteraction { Seen, Zoomed, Saved, Shared }
