package com.sirelon.marsroverphotos.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sirelon.marsroverphotos.domain.models.mission.RoverMissionData
import com.sirelon.marsroverphotos.domain.repositories.RoversRepository
import com.sirelon.marsroverphotos.utils.Logger
import com.sirelon.marsroverphotos.utils.RoverDateUtil
import com.sirelon.marsroverphotos.utils.formatDisplayDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlin.time.Clock

/**
 * The rover's sol range and the sol ↔ Earth-date conversion for the date-jump picker. The sol the
 * picker opens at comes from its nav key; the chosen sol goes back to the feed as a result.
 */
class DateJumpPickerViewModel(roversRepository: RoversRepository) : ViewModel() {

    private val roverIdEmitter = MutableStateFlow<Long?>(null)

    private var dateUtil: RoverDateUtil? = null

    /** Both bounds arrive in one value, so the slider never sees a new min against an old max. */
    val uiState: StateFlow<DateJumpPickerUiState> = combine(
        roverIdEmitter.filterNotNull(),
        roversRepository.getRovers(),
    ) { roverId, rovers -> rovers.firstOrNull { it.id == roverId } }
        .filterNotNull()
        .map { rover ->
            val util = RoverDateUtil(rover)
            dateUtil = util
            val minSol = RoverMissionData.getMinSol(rover.id)
            DateJumpPickerUiState(
                minSol = minSol,
                maxSol = rover.maxSol.coerceAtLeast(minSol + 1),
                // The mission's first photographed sol: landing day for every rover but Ingenuity.
                minDateMillis = util.dateFromSol(minSol),
                maxDateMillis = util.roverLastDate,
            )
        }
        .catch { e -> Logger.e("DateJumpPickerViewModel", e) { "Error loading rover" } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DateJumpPickerUiState(),
        )

    fun setRoverId(roverId: Long) {
        roverIdEmitter.value = roverId
    }

    /** Display form of [sol]'s Earth date; empty until the rover has loaded. */
    fun earthDateStr(sol: Long): String {
        val util = dateUtil ?: return ""
        return formatDisplayDate(util.parseTime(util.dateFromSol(sol)))
    }

    fun earthTime(sol: Long): Long =
        dateUtil?.dateFromSol(sol) ?: Clock.System.now().toEpochMilliseconds()

    /** The sol of an Earth date (epoch millis); 0 until the rover has loaded. */
    fun solFromDate(timeMillis: Long): Long = dateUtil?.solFromDate(timeMillis) ?: 0L
}

data class DateJumpPickerUiState(
    val minSol: Long = 0L,
    val maxSol: Long = 1L,
    val minDateMillis: Long = 0L,
    val maxDateMillis: Long = 0L,
)
