package com.example.stickyar.ui

import android.location.Location
import android.os.SystemClock
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stickyar.data.StickyNoteDao
import com.example.stickyar.data.StickyNoteEntity
import com.example.stickyar.data.withSessionAnchor
import com.example.stickyar.location.bearingFrom
import com.example.stickyar.location.distanceMeters
import com.google.ar.core.Anchor
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.TrackingState
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.rememberOnGestureListener
import io.github.sceneview.rememberViewNodeManager
import io.github.sceneview.ar.ARSceneView
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.atan2

@Composable
fun ARNotesScreen(
    dao: StickyNoteDao,
    notes: List<StickyNoteEntity>,
    currentLocation: Location?,
    headingDegrees: Float?,
    locationEnabled: Boolean,
    onRequestLocation: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val viewNodeWindowManager = rememberViewNodeManager()
    val activeAnchors = remember { mutableStateMapOf<String, Anchor>() }
    val latestFrame = remember { arrayOfNulls<Frame>(1) }
    val lastUiFrameTime = remember { longArrayOf(0L) }

    var sceneSize by remember { mutableStateOf(IntSize.Zero) }
    var sessionReady by remember { mutableStateOf(false) }
    var planeDetected by remember { mutableStateOf(false) }
    var centerSurfaceDetected by remember { mutableStateOf(false) }
    var cameraPose by remember { mutableStateOf<Pose?>(null) }
    var visibleNoteId by remember { mutableStateOf<String?>(null) }
    var dismissedVisibleNoteId by remember { mutableStateOf<String?>(null) }
    var placementMode by remember { mutableStateOf(false) }
    var pendingReattachId by remember { mutableStateOf<String?>(null) }
    var pendingAnchor by remember { mutableStateOf<Anchor?>(null) }
    var editorTarget by remember { mutableStateOf<StickyNoteEntity?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var draftTitle by remember { mutableStateOf("Sticky note") }
    var draftHtml by remember { mutableStateOf("<p>Write something...</p>") }

    val nearbyNotes = remember(notes, currentLocation) {
        if (currentLocation == null) emptyList()
        else notes.mapNotNull { note ->
            val lat = note.latitude ?: return@mapNotNull null
            val lon = note.longitude ?: return@mapNotNull null
            val distance = distanceMeters(currentLocation, lat, lon)
            if (distance <= 100f) note to distance else null
        }.sortedBy { it.second }
    }

    val guidanceTarget = if (visibleNoteId == null) {
        nearbyNotes.firstOrNull()?.first
            ?: notes.firstOrNull { it.id in activeAnchors.keys && it.id != visibleNoteId }
    } else null
    val guidanceAnchor = guidanceTarget?.let { activeAnchors[it.id] }
    val guidanceAngle = remember(guidanceTarget?.id, guidanceAnchor, cameraPose, currentLocation, headingDegrees) {
        when {
            guidanceAnchor != null && cameraPose != null -> relativeBearingDegrees(cameraPose!!, guidanceAnchor.pose)
            guidanceTarget != null && guidanceTarget.latitude != null && guidanceTarget.longitude != null && currentLocation != null && headingDegrees != null -> {
                normalizeDegrees(bearingFrom(currentLocation, guidanceTarget.latitude, guidanceTarget.longitude) - headingDegrees)
            }
            else -> null
        }
    }
    val guidanceDistance = guidanceTarget?.let { note ->
        if (currentLocation != null && note.latitude != null && note.longitude != null) {
            distanceMeters(currentLocation, note.latitude, note.longitude)
        } else null
    }

    val gestureListener = rememberOnGestureListener(
        onSingleTapConfirmed = { event, _ ->
            if (placementMode) {
                val frame = latestFrame[0]
                val hit = runCatching {
                    frame?.hitTest(event)?.firstOrNull { result ->
                        val plane = result.trackable as? Plane
                        plane != null && plane.trackingState == TrackingState.TRACKING &&
                            plane.isPoseInPolygon(result.hitPose)
                    }
                }.getOrNull()

                val newAnchor = runCatching { hit?.createAnchor() }.getOrNull()
                if (newAnchor != null) {
                    val reattachId = pendingReattachId
                    if (reattachId != null) {
                        // The map now points at the fresh anchor; detach its predecessor so it
                        // stops tracking instead of being orphaned in the AR session.
                        activeAnchors[reattachId]?.let { old -> if (old !== newAnchor) old.detach() }
                        activeAnchors[reattachId] = newAnchor
                        val old = notes.firstOrNull { it.id == reattachId }
                        if (old != null) scope.launch { dao.upsert(old.withSessionAnchor(newAnchor)) }
                        pendingReattachId = null
                        placementMode = false
                    } else {
                        pendingAnchor = newAnchor
                        editorTarget = null
                        draftTitle = "Sticky note"
                        draftHtml = "<p>Write something...</p>"
                        editorOpen = true
                    }
                }
            }
        }
    )

    Box(modifier = Modifier.fillMaxSize()) {
        ARSceneView(
            modifier = Modifier.fillMaxSize().onSizeChanged { sceneSize = it },
            viewNodeWindowManager = viewNodeWindowManager,
            planeRenderer = true,
            onGestureListener = gestureListener,
            onSessionFailed = { sessionReady = false },
            onSessionUpdated = { session, frame ->
                latestFrame[0] = frame
                sessionReady = true
                val now = SystemClock.elapsedRealtime()
                if (now - lastUiFrameTime[0] >= 250L) {
                    lastUiFrameTime[0] = now
                    val foundPlane = runCatching {
                        session.getAllTrackables(Plane::class.java).any {
                            it.trackingState == TrackingState.TRACKING && it.subsumedBy == null
                        }
                    }.getOrDefault(false)
                    if (foundPlane != planeDetected) planeDetected = foundPlane
                    cameraPose = frame.camera.pose

                    val nowVisible = activeAnchors.entries.firstOrNull { (_, anchor) ->
                        anchor.trackingState == TrackingState.TRACKING && isPoseInCameraView(frame.camera.pose, anchor.pose)
                    }?.key
                    if (nowVisible != visibleNoteId) {
                        visibleNoteId = nowVisible
                        if (nowVisible == null || nowVisible != dismissedVisibleNoteId) {
                            dismissedVisibleNoteId = null
                        }
                    }
                }
            }
        ) {
            if (placementMode && sceneSize.width > 0 && sceneSize.height > 0) {
                ReticleNode(
                    xPx = sceneSize.width / 2f,
                    yPx = sceneSize.height / 2f,
                    onHitResultChanged = { hit -> centerSurfaceDetected = hit != null }
                ) {
                    SphereNode(radius = 0.012f)
                }
            }

            notes.forEach { note ->
                val anchor = activeAnchors[note.id]
                if (anchor != null) {
                    key(note.id, anchor) {
                        AnchorNode(anchor = anchor) {
                            ViewNode(
                                windowManager = viewNodeWindowManager,
                                unlit = true,
                                position = Position(0f, 0f, 0f),
                                rotation = Rotation(x = -90f),
                                scale = Scale(0.20f)
                            ) {
                                StickyNoteCard3D(
                                    note = note,
                                    onSelect = { dismissedVisibleNoteId = null; visibleNoteId = note.id }
                                )
                            }
                        }
                    }
                }
            }
        }

        ARHud(
            sessionReady = sessionReady,
            planeDetected = planeDetected,
            placementMode = placementMode,
            centerSurfaceDetected = centerSurfaceDetected,
            nearbyCount = nearbyNotes.size,
            guidanceTarget = guidanceTarget,
            guidanceAngle = guidanceAngle,
            guidanceDistanceMeters = guidanceDistance,
            needsReattach = guidanceTarget != null && guidanceAnchor == null,
            locationEnabled = locationEnabled,
            locationAvailable = currentLocation != null,
            onStartPlacement = {
                pendingReattachId = null
                placementMode = true
            },
            onCancelPlacement = {
                pendingReattachId = null
                placementMode = false
                centerSurfaceDetected = false
            },
            onReattach = { target ->
                pendingReattachId = target.id
                placementMode = true
            },
            allNotes = notes,
            visibleNote = notes.firstOrNull { it.id == visibleNoteId && it.id != dismissedVisibleNoteId },
            onEdit = { note ->
                editorTarget = note
                draftTitle = note.title
                draftHtml = note.html
                editorOpen = true
            },
            onDelete = { note ->
                scope.launch { dao.deleteById(note.id) }
                activeAnchors.remove(note.id)?.detach()
                if (visibleNoteId == note.id) visibleNoteId = null
                if (dismissedVisibleNoteId == note.id) dismissedVisibleNoteId = null
            },
            onCloseVisible = { dismissedVisibleNoteId = visibleNoteId },
            onRequestLocation = onRequestLocation
        )

        if (editorOpen) {
            RichTextEditorDialog(
                initialTitle = draftTitle,
                initialHtml = draftHtml,
                onDismiss = {
                    if (editorTarget == null) pendingAnchor?.detach()
                    pendingAnchor = null
                    editorOpen = false
                    placementMode = false
                },
                onSave = { title, html ->
                    scope.launch {
                        val existing = editorTarget
                        if (existing == null) {
                            val id = UUID.randomUUID().toString()
                            val anchor = pendingAnchor
                            var created = StickyNoteEntity(
                                id = id,
                                title = title,
                                html = html,
                                latitude = currentLocation?.latitude,
                                longitude = currentLocation?.longitude,
                                altitude = currentLocation?.altitude
                            )
                            if (anchor != null) {
                                created = created.withSessionAnchor(anchor)
                                activeAnchors[id] = anchor
                            }
                            dao.upsert(created)
                        } else {
                            dao.upsert(existing.copy(
                                title = title,
                                html = html,
                                updatedAt = System.currentTimeMillis()
                            ))
                        }
                    }
                    pendingAnchor = null
                    editorOpen = false
                    placementMode = false
                }
            )
        }
    }
}

@Composable
private fun StickyNoteCard3D(
    note: StickyNoteEntity,
    onSelect: () -> Unit
) {
    Surface(
        onClick = onSelect,
        modifier = Modifier.width(280.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFFFF1A8),
        contentColor = Color(0xFF2C2A20),
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = note.title,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(7.dp))
            Text(
                text = htmlToAnnotatedString(note.html),
                fontSize = 15.sp,
                lineHeight = 19.sp,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ARHud(
    sessionReady: Boolean,
    planeDetected: Boolean,
    placementMode: Boolean,
    centerSurfaceDetected: Boolean,
    nearbyCount: Int,
    allNotes: List<StickyNoteEntity>,
    guidanceTarget: StickyNoteEntity?,
    guidanceAngle: Float?,
    guidanceDistanceMeters: Float?,
    needsReattach: Boolean,
    locationEnabled: Boolean,
    locationAvailable: Boolean,
    onStartPlacement: () -> Unit,
    onCancelPlacement: () -> Unit,
    onReattach: (StickyNoteEntity) -> Unit,
    visibleNote: StickyNoteEntity?,
    onEdit: (StickyNoteEntity) -> Unit,
    onDelete: (StickyNoteEntity) -> Unit,
    onCloseVisible: () -> Unit,
    onRequestLocation: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        Column(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = Color(0xDD101820),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    val status = when {
                        !sessionReady -> "Initializing AR session…"
                        placementMode && centerSurfaceDetected -> "Surface found — tap it to place the note"
                        placementMode -> "Move your phone slowly to find a surface"
                        !planeDetected -> "Scanning for surfaces — move your phone slowly"
                        else -> "Surface tracking ready"
                    }
                    Text(status, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                    when {
                        !locationEnabled -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Location permission is off — notes can still be placed", color = Color(0xFFFFDFA0), style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.width(8.dp))
                            TextButton(onClick = onRequestLocation) { Text("Enable") }
                        }
                        !locationAvailable -> Text("Waiting for a GPS location fix…", color = Color(0xFFFFDFA0), style = MaterialTheme.typography.bodySmall)
                        else -> Text("$nearbyCount nearby note(s) within 100 m", color = Color(0xFFD4DCE8), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (guidanceTarget != null && visibleNote == null && !placementMode) {
                Surface(
                    color = Color(0xE51A2633),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val angle = guidanceAngle
                        if (angle != null) {
                            Box(
                                modifier = Modifier.size(66.dp, 78.dp)
                                    .border(2.dp, Color(0xFF83E4D2), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "↑",
                                    modifier = Modifier.graphicsLayer(rotationZ = angle),
                                    color = Color(0xFF83E4D2),
                                    fontSize = 38.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Nearby sticky note", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(guidanceTarget.title, color = Color(0xFFDCE5F0), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                guidanceDistanceMeters?.let { "%.0f m away".format(it) }
                                    ?: "Scan the area to find its surface",
                                color = Color(0xFFB8C6D8),
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (needsReattach) {
                                TextButton(onClick = { onReattach(guidanceTarget) }) {
                                    Text("Reattach to a surface")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (placementMode) {
            Surface(
                modifier = Modifier.align(Alignment.Center),
                color = Color(0xCC101820),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(
                    if (centerSurfaceDetected) "Surface detected\nTap to place" else "Aim at a surface",
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            OutlinedButton(
                onClick = onCancelPlacement,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 78.dp)
            ) { Text("Cancel placement") }
        } else if (visibleNote != null) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                color = Color(0xF018222E),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Note found", color = Color(0xFF9FF0D9), fontWeight = FontWeight.Bold)
                    Text(visibleNote.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onEdit(visibleNote) }, modifier = Modifier.weight(1f)) { Text("Edit") }
                        OutlinedButton(onClick = { onDelete(visibleNote) }, modifier = Modifier.weight(1f)) { Text("Delete") }
                        OutlinedButton(onClick = onCloseVisible, modifier = Modifier.weight(1f)) { Text("Close") }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (guidanceTarget == null && allNotes.isNotEmpty()) {
                    Surface(
                        color = Color(0xE51A2633),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Saved notes", color = Color.White, fontWeight = FontWeight.SemiBold)
                            allNotes.take(3).forEach { note ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        note.title,
                                        modifier = Modifier.weight(1f),
                                        color = Color(0xFFDCE5F0),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    TextButton(onClick = { onReattach(note) }) { Text("Find") }
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onStartPlacement,
                        modifier = Modifier.weight(1f),
                        enabled = sessionReady
                    ) { Text("＋ Place note") }
                    OutlinedButton(
                        onClick = onRequestLocation,
                        modifier = Modifier.weight(1f),
                        enabled = !locationEnabled
                    ) { Text("GPS settings") }
                }
            }
        }
    }
}

private fun isPoseInCameraView(cameraPose: Pose, targetPose: Pose): Boolean {
    return runCatching {
        val relative = cameraPose.inverse().compose(targetPose)
        val p = relative.translation
        val depth = -p[2]
        depth > 0.25f &&
            kotlin.math.abs(p[0] / depth) < 0.78f &&
            kotlin.math.abs(p[1] / depth) < 0.92f
    }.getOrDefault(false)
}

private fun relativeBearingDegrees(cameraPose: Pose, targetPose: Pose): Float {
    return runCatching {
        val p = cameraPose.inverse().compose(targetPose).translation
        normalizeDegrees(Math.toDegrees(atan2(p[0].toDouble(), -p[2].toDouble())).toFloat())
    }.getOrDefault(0f)
}

private fun normalizeDegrees(value: Float): Float {
    var result = value % 360f
    if (result > 180f) result -= 360f
    if (result < -180f) result += 360f
    return result
}
