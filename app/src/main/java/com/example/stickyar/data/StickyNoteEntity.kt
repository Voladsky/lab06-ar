package com.example.stickyar.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.ar.core.Anchor

@Entity(tableName = "sticky_notes")
data class StickyNoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    /** HTML produced by the contenteditable editor. */
    val html: String,
    val latitude: Double?,
    val longitude: Double?,
    val altitude: Double?,
    /**
     * Last ARCore session pose. These values are useful for diagnostics and same-session state,
     * but are NOT a durable world anchor across a new ARCore Session.
     */
    val anchorTx: Float? = null,
    val anchorTy: Float? = null,
    val anchorTz: Float? = null,
    val anchorQx: Float? = null,
    val anchorQy: Float? = null,
    val anchorQz: Float? = null,
    val anchorQw: Float? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

fun StickyNoteEntity.withSessionAnchor(anchor: Anchor): StickyNoteEntity {
    val pose = anchor.pose
    val t = pose.translation
    val q = pose.rotationQuaternion
    return copy(
        anchorTx = t[0], anchorTy = t[1], anchorTz = t[2],
        anchorQx = q[0], anchorQy = q[1], anchorQz = q[2], anchorQw = q[3],
        updatedAt = System.currentTimeMillis()
    )
}
