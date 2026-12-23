package com.sirelon.marsroverphotos.presentation.ui

import androidx.compose.runtime.Composable
import com.sirelon.marsroverphotos.domain.models.CURIOSITY_ID
import com.sirelon.marsroverphotos.domain.models.INGENUITY_ID
import com.sirelon.marsroverphotos.domain.models.INSIGHT_ID
import com.sirelon.marsroverphotos.domain.models.OPPORTUNITY_ID
import com.sirelon.marsroverphotos.domain.models.PATHFINDER_ID
import com.sirelon.marsroverphotos.domain.models.PERSEVERANCE_ID
import com.sirelon.marsroverphotos.domain.models.PHOENIX_ID
import com.sirelon.marsroverphotos.domain.models.Rover
import com.sirelon.marsroverphotos.domain.models.SOJOURNER_ID
import com.sirelon.marsroverphotos.domain.models.SPIRIT_ID
import com.sirelon.marsroverphotos.domain.models.VIKING_1_ID
import com.sirelon.marsroverphotos.domain.models.VIKING_2_ID
import com.sirelon.marsroverphotos.shared.resources.Res
import com.sirelon.marsroverphotos.shared.resources.rover_blurb_curiosity
import com.sirelon.marsroverphotos.shared.resources.rover_blurb_ingenuity
import com.sirelon.marsroverphotos.shared.resources.rover_blurb_insight
import com.sirelon.marsroverphotos.shared.resources.rover_blurb_opportunity
import com.sirelon.marsroverphotos.shared.resources.rover_blurb_pathfinder
import com.sirelon.marsroverphotos.shared.resources.rover_blurb_perseverance
import com.sirelon.marsroverphotos.shared.resources.rover_blurb_phoenix
import com.sirelon.marsroverphotos.shared.resources.rover_blurb_sojourner
import com.sirelon.marsroverphotos.shared.resources.rover_blurb_spirit
import com.sirelon.marsroverphotos.shared.resources.rover_blurb_viking1
import com.sirelon.marsroverphotos.shared.resources.rover_blurb_viking2
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Returns the localized mission blurb string for this rover, or empty for unknown ids. */
@Composable
fun Rover.blurb(): String = blurbResource()?.let { stringResource(it) } ?: ""

fun Rover.blurbResource(): StringResource? = when (id) {
    CURIOSITY_ID -> Res.string.rover_blurb_curiosity
    OPPORTUNITY_ID -> Res.string.rover_blurb_opportunity
    SPIRIT_ID -> Res.string.rover_blurb_spirit
    INSIGHT_ID -> Res.string.rover_blurb_insight
    PERSEVERANCE_ID -> Res.string.rover_blurb_perseverance
    VIKING_1_ID -> Res.string.rover_blurb_viking1
    VIKING_2_ID -> Res.string.rover_blurb_viking2
    INGENUITY_ID -> Res.string.rover_blurb_ingenuity
    PHOENIX_ID -> Res.string.rover_blurb_phoenix
    PATHFINDER_ID -> Res.string.rover_blurb_pathfinder
    SOJOURNER_ID -> Res.string.rover_blurb_sojourner
    else -> null
}
