package pony.tothemoon.core.usage

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import pony.tothemoon.core.datastore.UsageGoalsStore
import javax.inject.Inject
import javax.inject.Singleton

/** Joins today's usage with the goals into the character's [EmotionState] (the UI collects [state]). */
@Singleton
class EmotionRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val usage: UsageRepository,
    private val goals: UsageGoalsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val state: StateFlow<EmotionState> = combine(usage.snapshot, goals.goalsFlow, ::compute)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), EmotionState.CALM)

    /** Refreshes the usage cache if it is a minute old, then evaluates. */
    suspend fun current(force: Boolean = false): EmotionState = compute(usage.refresh(force), goals.goals())

    private fun compute(snapshot: UsageSnapshot, goals: UsageGoals): EmotionState {
        if (!snapshot.accessGranted) return EmotionState.CALM
        val praise = EmotionEngine.keptYesterday(snapshot.yesterdayTotalMs, snapshot.yesterdayPerAppMs, goals)
        return EmotionEngine.evaluate(
            totalMs = snapshot.totalMs,
            perAppMs = snapshot.perAppMs,
            goals = goals,
            labelOf = { snapshot.appLabels[it] ?: it },
            praise = praise,
        )
    }
}
