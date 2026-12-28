package dev.buildgate.app.pages.triageboard.missions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.buildgate.app.entities.applisting.model.AppListing
import dev.buildgate.app.entities.testmission.model.TestMission
import dev.buildgate.app.features.managemissions.ManageMissionsViewModel
import dev.buildgate.app.features.managemissions.MissionUiState
import dev.buildgate.app.pages.triageboard.issues.InlineTranslateBlock
import dev.buildgate.app.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
internal fun QaMissionsStudio(
    isWide: Boolean,
    app: AppListing,
    missionState: MissionUiState,
    missionsViewModel: ManageMissionsViewModel
) {
    val appListingRepo: dev.buildgate.app.entities.applisting.repository.AppListingRepository = koinInject()
    val scope = rememberCoroutineScope()
    var aiFocusNotes by remember(app.id) { mutableStateOf("") }
    var isGeneratingMissions by remember(app.id) { mutableStateOf(false) }
    var aiSuggestions by remember(app.id) {
        mutableStateOf<List<dev.buildgate.app.entities.applisting.repository.AiMissionSuggestion>>(emptyList())
    }
    var addedSuggestionTitles by remember(app.id) { mutableStateOf<Set<String>>(emptySet()) }
    var aiError by remember(app.id) { mutableStateOf<String?>(null) }

    val aiGeneratorCard: @Composable () -> Unit = {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(Res.string.missions_ai_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(Res.string.missions_ai_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = aiFocusNotes,
                    onValueChange = { aiFocusNotes = it.take(400) },
                    label = { Text(stringResource(Res.string.missions_ai_focus_label)) },
                    placeholder = { Text(stringResource(Res.string.missions_ai_focus_placeholder)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Button(
                    onClick = {
                        if (isGeneratingMissions) return@Button
                        isGeneratingMissions = true
                        aiError = null
                        scope.launch {
                            appListingRepo.generateQaMissionsWithAi(
                                appId = app.id,
                                appTitle = app.title,
                                category = app.category,
                                shortSummary = app.shortSummary,
                                buildVersion = app.currentBuildVersion,
                                releaseNotes = aiFocusNotes.trim(),
                                existingMissionTitles = missionState.missions.map { it.title },
                                count = 4
                            ).fold(
                                onSuccess = { res ->
                                    isGeneratingMissions = false
                                    aiSuggestions = res.missions
                                    addedSuggestionTitles = emptySet()
                                },
                                onFailure = { err ->
                                    isGeneratingMissions = false
                                    aiError = err.message ?: "Couldn't generate missions right now."
                                }
                            )
                        }
                    },
                    enabled = !isGeneratingMissions,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (isGeneratingMissions) stringResource(Res.string.missions_ai_btn_generating)
                        else stringResource(Res.string.missions_ai_btn_generate),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (!aiError.isNullOrBlank()) {
                    Text(
                        text = aiError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (aiSuggestions.isNotEmpty()) {
                    aiSuggestions.forEach { suggestion ->
                        val alreadyAdded = addedSuggestionTitles.contains(suggestion.title)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = (if (suggestion.isRequired) "⭐ " else "• ") + suggestion.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            if (alreadyAdded) return@OutlinedButton
                                            addedSuggestionTitles = addedSuggestionTitles + suggestion.title
                                            scope.launch {
                                                appListingRepo.createMission(
                                                    TestMission(
                                                        id = "",
                                                        appId = app.id,
                                                        buildVersion = app.currentBuildVersion,
                                                        title = suggestion.title,
                                                        instructions = suggestion.instructions,
                                                        isRequired = suggestion.isRequired
                                                    )
                                                )
                                            }
                                        },
                                        enabled = !alreadyAdded,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = if (alreadyAdded) stringResource(Res.string.missions_ai_btn_added)
                                            else stringResource(Res.string.missions_ai_btn_add),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Text(
                                    text = suggestion.instructions,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    val remainingToAdd = aiSuggestions.filterNot { addedSuggestionTitles.contains(it.title) }
                    if (remainingToAdd.size > 1) {
                        OutlinedButton(
                            onClick = {
                                addedSuggestionTitles = addedSuggestionTitles + remainingToAdd.map { it.title }
                                scope.launch {
                                    remainingToAdd.forEach { s ->
                                        appListingRepo.createMission(
                                            TestMission(
                                                id = "",
                                                appId = app.id,
                                                buildVersion = app.currentBuildVersion,
                                                title = s.title,
                                                instructions = s.instructions,
                                                isRequired = s.isRequired
                                            )
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(stringResource(Res.string.missions_ai_btn_add_all), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }

    if (isWide) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Left: Active Missions List
            Column(
                modifier = Modifier
                    .weight(1.15f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Active QA Missions for ${app.title} (${missionState.missions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (missionState.missions.isEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No QA missions yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Use the Mission Editor on the right to add concrete test scenarios. Testers see these right inside the Floating QA Overlay.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    missionState.missions.forEach { m ->
                        MissionStudioCard(
                            mission = m,
                            isBeingEdited = missionState.editingMissionId == m.id,
                            onEdit = { missionsViewModel.startEditing(m) },
                            onToggleRequired = { missionsViewModel.toggleMissionRequired(m) },
                            onDelete = { missionsViewModel.deleteMission(m.id) }
                        )
                    }
                }
            }

            // Right: AI Generator + Create / Edit Mission Editor
            Column(
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                aiGeneratorCard()
                MissionEditorCard(
                    state = missionState,
                    onTitleChange = { missionsViewModel.onTitleChanged(it) },
                    onBuildVersionChange = { missionsViewModel.onBuildVersionChanged(it) },
                    onInstructionsChange = { missionsViewModel.onInstructionsChanged(it) },
                    onRequiredChange = { missionsViewModel.onRequiredChanged(it) },
                    onSave = { missionsViewModel.saveMission() },
                    onCancelEdit = { missionsViewModel.cancelEditing() }
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            aiGeneratorCard()
            MissionEditorCard(
                state = missionState,
                onTitleChange = { missionsViewModel.onTitleChanged(it) },
                onBuildVersionChange = { missionsViewModel.onBuildVersionChanged(it) },
                onInstructionsChange = { missionsViewModel.onInstructionsChanged(it) },
                onRequiredChange = { missionsViewModel.onRequiredChanged(it) },
                onSave = { missionsViewModel.saveMission() },
                onCancelEdit = { missionsViewModel.cancelEditing() }
            )
            missionState.missions.forEach { m ->
                MissionStudioCard(
                    mission = m,
                    isBeingEdited = missionState.editingMissionId == m.id,
                    onEdit = { missionsViewModel.startEditing(m) },
                    onToggleRequired = { missionsViewModel.toggleMissionRequired(m) },
                    onDelete = { missionsViewModel.deleteMission(m.id) }
                )
            }
        }
    }
}

@Composable
internal fun MissionStudioCard(
    mission: TestMission,
    isBeingEdited: Boolean,
    onEdit: () -> Unit,
    onToggleRequired: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isBeingEdited) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isBeingEdited) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = mission.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = mission.buildVersion,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (mission.isRequired) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable(onClick = onToggleRequired)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (mission.isRequired) "Required" else "Optional",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (mission.isRequired) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = mission.instructions,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            InlineTranslateBlock(
                sourceText = if (mission.instructions.isNotBlank()) "${mission.title}\n${mission.instructions}" else mission.title,
                appId = mission.appId
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onToggleRequired) {
                    Text(if (mission.isRequired) "Set Optional" else "Set Required")
                }
                TextButton(onClick = onEdit) {
                    Text(if (isBeingEdited) "Editing..." else "✏️ Edit")
                }
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("🗑️ Delete")
                }
            }
        }
    }
}

@Composable
internal fun MissionEditorCard(
    state: MissionUiState,
    onTitleChange: (String) -> Unit,
    onBuildVersionChange: (String) -> Unit,
    onInstructionsChange: (String) -> Unit,
    onRequiredChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onCancelEdit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.isEditing) "✏️ Edit QA Mission" else "🎯 New QA Mission",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (state.isEditing) {
                    TextButton(onClick = onCancelEdit) {
                        Text("Cancel Edit")
                    }
                }
            }

            OutlinedTextField(
                value = state.newTitle,
                onValueChange = onTitleChange,
                label = { Text("Mission Title (min 3 chars)") },
                placeholder = { Text("e.g. Complete Tutorial & Test Pause Recovery") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = state.newBuildVersion,
                onValueChange = onBuildVersionChange,
                label = { Text("Target Build Version") },
                placeholder = { Text("e.g. v1.3.0") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = state.newInstructions,
                onValueChange = onInstructionsChange,
                label = { Text("Step-by-Step Instructions for Testers") },
                placeholder = { Text("Describe exactly what testers should tap, play, or verify...") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Required Mission",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Highlight as priority inside the Floating QA Overlay",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.newIsRequired,
                    onCheckedChange = onRequiredChange
                )
            }

            Button(
                onClick = onSave,
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    when {
                        state.isSaving -> "Saving..."
                        state.isEditing -> "Save Mission Changes"
                        else -> "+ Publish QA Mission"
                    }
                )
            }
        }
    }
}
