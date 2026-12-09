package pony.tothemoon.core.alarm

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

object ReservationAlarmSafety {
    suspend fun runWithReschedule(
        isOneTime: Boolean,
        action: suspend () -> Unit,
        disableOneTime: suspend () -> Unit,
        reschedule: suspend () -> Unit,
        onFailure: (Exception) -> Unit,
    ) {
        var cancellation: CancellationException? = null
        try {
            action()
        } catch (error: CancellationException) {
            cancellation = error
        } catch (error: Exception) {
            onFailure(error)
        } finally {
            withContext(NonCancellable) {
                try {
                    if (isOneTime) disableOneTime() else reschedule()
                } catch (error: CancellationException) {
                    cancellation = error
                } catch (error: Exception) {
                    onFailure(error)
                }
            }
        }
        cancellation?.let { throw it }
    }
}
