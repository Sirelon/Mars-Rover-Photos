package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sirelon.marsroverphotos.domain.models.Rover
import com.sirelon.marsroverphotos.domain.models.mission.CameraSpec
import com.sirelon.marsroverphotos.domain.models.mission.RoverMissionData
import com.sirelon.marsroverphotos.domain.models.mission.RoverMissionFacts
import com.sirelon.marsroverphotos.domain.repositories.MissionRepository
import com.sirelon.marsroverphotos.domain.repositories.RoversRepository
import com.sirelon.marsroverphotos.platform.Tracker
import com.sirelon.marsroverphotos.utils.Logger
import com.sirelon.marsroverphotos.utils.buildTimelineMilestones
import com.sirelon.marsroverphotos.utils.calculateEarthDaysActive
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel for the Rover Mission Info screen. One instance serves one rover: the screen hands over
 * its id through [setRoverId] and the mission facts are fetched once for it.
 */
class RoverMissionInfoViewModel(
    private val roversRepository: RoversRepository,
    private val missionRepository: MissionRepository,
    private val tracker: Tracker,
) : ViewModel() {

    private val roverIdFlow = MutableStateFlow<Long?>(null)
    private val missionFactsStatus = MutableStateFlow<MissionFactsStatus>(MissionFactsStatus.Loading)

    val stateFlow: StateFlow<MissionInfoState?> = combine(
        roverIdFlow,
        roversRepository.getRovers(),
        missionFactsStatus,
    ) { roverId, rovers, factsStatus ->
        if (roverId == null) return@combine null

        val rover = rovers.find { it.id == roverId } ?: return@combine null

        // Calculate statistics
        val daysActive = rover.maxSol - RoverMissionData.getLandingSol(roverId) + 1
        val earthDaysActive = calculateEarthDaysActive(
            landingDate = rover.landingDate,
            maxDate = rover.maxDate
        )

        // Get cameras + static mission metadata
        val cameras = RoverMissionData.getCamerasForRover(roverId)
        val landingLocation = RoverMissionData.getLandingLocation(roverId)
        val missionDescription = RoverMissionData.getMissionDescription(roverId)

        // Build timeline milestones
        val milestones = buildTimelineMilestones(rover, landingLocation)

        val factsUiState = MissionFactsUiState.fromStatus(factsStatus)

        MissionInfoState(
            rover = rover,
            daysActive = daysActive,
            earthDaysActive = earthDaysActive,
            cameras = cameras.toImmutableList(),
            missionFacts = factsUiState.facts,
            factsLoading = factsUiState.loading,
            factsError = factsUiState.error,
            timelineMilestones = milestones.toImmutableList(),
            landingLocation = landingLocation,
            missionDescription = missionDescription,
        )
    }
        .catch { e -> Logger.e("RoverMissionInfoViewModel", e) { "Error building mission info" } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    init {
        viewModelScope.launch {
            roverIdFlow
                .filterNotNull()
                .distinctUntilChanged()
                .collectLatest { roverId ->
                    loadMissionFacts(roverId)
                }
        }
    }

    fun setRoverId(id: Long) {
        roverIdFlow.value = id
    }

    private suspend fun loadMissionFacts(roverId: Long) {
        missionFactsStatus.value = MissionFactsStatus.Loading
        missionFactsStatus.value = try {
            val facts = missionRepository.getRoverMissionFacts(roverId)
            if (facts == null) {
                MissionFactsStatus.Empty
            } else {
                MissionFactsStatus.Success(facts)
            }
        } catch (e: Exception) {
            Logger.e("RoverMissionInfoViewModel", e) { "Error fetching mission facts" }
            MissionFactsStatus.Error("Failed to load mission facts")
        }
    }

    fun trackEvent(event: String, params: Map<String, String> = emptyMap()) {
        tracker.trackEvent(event, params)
    }
}

private data class MissionFactsUiState(
    val facts: RoverMissionFacts?,
    val loading: Boolean,
    val error: String?
) {
    companion object {
        fun fromStatus(status: MissionFactsStatus): MissionFactsUiState {
            return when (status) {
                is MissionFactsStatus.Success -> MissionFactsUiState(
                    facts = status.facts,
                    loading = false,
                    error = null
                )
                MissionFactsStatus.Empty -> MissionFactsUiState(
                    facts = null,
                    loading = false,
                    error = "No mission facts available"
                )
                is MissionFactsStatus.Error -> MissionFactsUiState(
                    facts = null,
                    loading = false,
                    error = status.message
                )
                MissionFactsStatus.Loading -> MissionFactsUiState(
                    facts = null,
                    loading = true,
                    error = null
                )
            }
        }
    }
}

private sealed interface MissionFactsStatus {
    data object Loading : MissionFactsStatus
    data object Empty : MissionFactsStatus
    data class Success(val facts: RoverMissionFacts) : MissionFactsStatus
    data class Error(val message: String) : MissionFactsStatus
}

/**
 * State for the mission info screen.
 */
@Immutable
data class MissionInfoState(
    val rover: Rover,
    val daysActive: Long,
    val earthDaysActive: Long,
    val cameras: ImmutableList<CameraSpec>,
    val missionFacts: RoverMissionFacts?,
    val factsLoading: Boolean,
    val factsError: String?,
    val timelineMilestones: ImmutableList<TimelineMilestone>,
    /** Static landing site, e.g. "Jezero Crater, Mars". Always non-empty. */
    val landingLocation: String,
    /** One-sentence mission overview shown below the hero image. */
    val missionDescription: String,
)

/**
 * Represents a milestone in the mission timeline.
 */
@Immutable
data class TimelineMilestone(
    val label: String,
    val date: String,
    val sol: Long?,
    val type: MilestoneType,
    /** Optional place name shown alongside the sol number, e.g. "Jezero Crater". */
    val location: String? = null,
)

/**
 * Types of milestones in the mission timeline.
 */
enum class MilestoneType {
    LAUNCH,
    LANDING,
    CURRENT,
    END
}
