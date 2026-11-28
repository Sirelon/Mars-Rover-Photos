package com.sirelon.marsroverphotos.platform

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.firestore.Direction
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.FieldValue
import dev.gitlive.firebase.firestore.firestore
import com.sirelon.marsroverphotos.data.database.entities.MarsImage
import com.sirelon.marsroverphotos.domain.models.EducationalFact
import com.sirelon.marsroverphotos.domain.models.FirebasePhoto
import com.sirelon.marsroverphotos.domain.models.toFirebasePhoto
import com.sirelon.marsroverphotos.utils.Logger
import kotlinx.coroutines.CancellationException

class FirebasePhotosImpl : IFirebasePhotos {

    private val firestore get() = Firebase.firestore

    private fun photosCollection() = firestore.collection("mars-rover-photos")

    private companion object {
        val COUNTER_FIELDS = listOf("seeCounter", "scaleCounter", "saveCounter", "shareCounter", "favoriteCounter")
    }

    override suspend fun updatePhotoShareCounter(photo: MarsImage) = bump(photo, "shareCounter", 1)

    override suspend fun updatePhotoSaveCounter(photo: MarsImage) = bump(photo, "saveCounter", 1)

    override suspend fun updatePhotoScaleCounter(photo: MarsImage) = bump(photo, "scaleCounter", 1)

    override suspend fun updatePhotoSeenCounter(photo: MarsImage) = bump(photo, "seeCounter", 1)

    override suspend fun updatePhotoFavoriteCounter(photo: MarsImage, increment: Boolean) =
        bump(photo, "favoriteCounter", if (increment) 1 else -1)

    /**
     * One atomic `set(merge)` per interaction, no read: [FieldValue.increment] bumps [counter] on
     * the server, so concurrent users never overwrite each other. The identity fields create the
     * document when it is new (and backfill `roverId` on an old one), and every other counter is
     * incremented by zero so a fresh document carries all five fields — the Popular query orders
     * by four of them and Firestore drops a document that lacks any ordered field.
     */
    private suspend fun bump(photo: MarsImage, counter: String, delta: Int) {
        try {
            val data = buildMap<String, Any> {
                put("id", photo.id)
                put("sol", photo.sol)
                put("name", photo.name ?: "")
                put("imageUrl", photo.imageUrl)
                put("earthDate", photo.earthDate)
                if (photo.roverId != 0L) put("roverId", photo.roverId)
                for (field in COUNTER_FIELDS) put(field, FieldValue.increment(if (field == counter) delta else 0))
            }
            photosCollection().document(photo.id).set(data, merge = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e("FirebasePhotosImpl", e) { "$counter update failed for ${photo.id}" }
        }
    }

    override suspend fun loadPopularPhotos(count: Int, cursor: IFirebasePhotos.PopularCursor?): List<FirebasePhoto> {
        var query = photosCollection()
            .orderBy("shareCounter", Direction.DESCENDING)
            .orderBy("saveCounter", Direction.DESCENDING)
            .orderBy("scaleCounter", Direction.DESCENDING)
            .orderBy("seeCounter", Direction.DESCENDING)
            .limit(count)
        if (cursor != null) {
            // Anchoring on the document itself continues after that exact document; a field-value
            // cursor would skip every document tied with it on all four counters (common in the
            // long tail). Falls back to the field values when the anchor is gone.
            val anchor = cursor.docId.takeIf { it.isNotBlank() }
                ?.let { photosCollection().document(it).get() }
                ?.takeIf { it.exists }
            query = if (anchor != null) {
                query.startAfter(anchor)
            } else {
                query.startAfterFieldValues {
                    add(cursor.shareCounter)
                    add(cursor.saveCounter)
                    add(cursor.scaleCounter)
                    add(cursor.seeCounter)
                }
            }
        }
        return query.get().documents.map { it.toFirebasePhoto() }
    }

    override suspend fun loadEducationalFacts(): List<EducationalFact> {
        return try {
            firestore.collection("educational_facts").get().documents.mapNotNull { doc ->
                val text = doc.get<String>("text")
                if (!text.isNullOrBlank()) EducationalFact(id = doc.id, text = text) else null
            }
        } catch (e: Exception) {
            Logger.e("FirebasePhotosImpl", e) { "loadEducationalFacts failed" }
            emptyList()
        }
    }

    override suspend fun deletePhoto(photoId: String) {
        photosCollection().document(photoId).delete()
    }

}

private fun DocumentSnapshot.toFirebasePhoto() = FirebasePhoto(
    id = get<String?>("id") ?: id,
    sol = get<Long?>("sol") ?: 0L,
    name = get<String?>("name") ?: "",
    imageUrl = get<String?>("imageUrl") ?: "",
    earthDate = get<String?>("earthDate") ?: "",
    seeCounter = get<Long?>("seeCounter") ?: 0L,
    scaleCounter = get<Long?>("scaleCounter") ?: 0L,
    saveCounter = get<Long?>("saveCounter") ?: 0L,
    shareCounter = get<Long?>("shareCounter") ?: 0L,
    favoriteCounter = get<Long?>("favoriteCounter") ?: 0L,
    roverId = get<Long?>("roverId") ?: 0L
)
