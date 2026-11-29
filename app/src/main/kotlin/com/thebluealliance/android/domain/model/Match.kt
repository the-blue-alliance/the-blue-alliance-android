package com.thebluealliance.android.domain.model

import com.thebluealliance.android.domain.AllianceRpBonuses
import com.thebluealliance.android.domain.PLAYOFF_COMP_LEVELS
import com.thebluealliance.android.domain.parseRpBonuses

data class Match(
    val key: String,
    val eventKey: String,
    val compLevel: CompLevel,
    val matchNumber: Int,
    val setNumber: Int,
    val time: Long?,
    val predictedTime: Long?,
    val actualTime: Long?,
    val redTeamKeys: List<String>,
    val redSurrogateTeamKeys: List<String> = emptyList(),
    val redScore: Int,
    val redPlayoffAlliance: Alliance? = null,
    val blueTeamKeys: List<String>,
    val blueSurrogateTeamKeys: List<String> = emptyList(),
    val blueScore: Int,
    val bluePlayoffAlliance: Alliance? = null,
    val winningAlliance: String?,
    val scoreBreakdown: String? = null,
    val videos: String? = null,
    /**
     * RP bonuses parsed from [scoreBreakdown]. Computed when the match is built, which the
     * repository does off the main thread, so match rows never parse JSON while composing.
     */
    val rpBonuses: AllianceRpBonuses? =
        parseRpBonuses(eventKey, compLevel, redScore, scoreBreakdown),
)

fun Match.isSurrogateFor(teamKey: String): Boolean =
    teamKey in redSurrogateTeamKeys || teamKey in blueSurrogateTeamKeys

/**
 * Helper function to calculates which Playoff Alliance on a side in a Match
 * @param alliances All Playoff Alliances (1-8) in the given Event
 * @param teamKeys Keys for a given Alliance (Red/Blue) in a Match
 * @return The Playoff Alliance or null if not found
 */
private fun calculateAlliance(
    alliances: List<Alliance>,
    teamKeys: List<String>,
): Alliance? {
    // Each team cannot belong to more than one alliance, and there can only be one backup team.
    // That is, at least two teams must be "picks"

    return alliances.firstOrNull { alliance -> teamKeys.any { it in alliance.picks } }
}

/**
 * Calculates and returns a new object with the Playoff Alliances for Red and Blue of this Match
 * @param alliances All Playoff Alliances (1-8) in the given Event
 * @return A new Match object with updated Playoff Alliances
 */
fun Match.withPlayoffAlliances(alliances: List<Alliance>?): Match {
    if (compLevel !in PLAYOFF_COMP_LEVELS || alliances == null) {
        // Only Playoff matches have Alliances || We don't know what alliances exist
        return this
    }
    return this.copy(
        redPlayoffAlliance = calculateAlliance(alliances, this.redTeamKeys),
        bluePlayoffAlliance = calculateAlliance(alliances, this.blueTeamKeys),
    )
}

/**
 * Competition level
 * @param code CompLevel code in the TBA API
 * @param order Order for sorting matches. Lower is earlier in the competition.
 */
enum class CompLevel(
    val code: String,
    val order: Int,
) {
    QUAL("qm", 0),
    OCTOFINAL("ef", 1),
    QUARTERFINAL("qf", 2),
    SEMIFINAL("sf", 3),
    FINAL("f", 4),
    OTHER("", Int.MAX_VALUE),
    ;

    companion object {
        private val codeMap = entries.associateBy(CompLevel::code)

        fun fromCode(code: String) = codeMap[code] ?: OTHER
    }
}

sealed interface MatchGroup {
    abstract val label: String

    data class CompetitionLevel(
        val compLevel: CompLevel,
    ) : MatchGroup {
        override val label =
            when (compLevel) {
                CompLevel.QUAL -> "Qualifications"
                CompLevel.OCTOFINAL -> "Octofinals"
                CompLevel.QUARTERFINAL -> "Quarterfinals"
                CompLevel.SEMIFINAL -> "Semifinals"
                CompLevel.FINAL -> "Finals"
                CompLevel.OTHER -> compLevel.code
            }
    }

    sealed class DoubleEliminationRound : MatchGroup {
        object Unknown : DoubleEliminationRound() {
            override val label = "Round ?"
        }

        object Finals : DoubleEliminationRound() {
            override val label = "Finals"
        }

        data class Round(
            val number: Int,
        ) : DoubleEliminationRound() {
            override val label = "Round $number"
        }
    }
}
