package com.jorgelobo.koobe.domain.usecase.app

import com.jorgelobo.koobe.domain.usecase.budget.SynchronizeBudgetsUseCase
import com.jorgelobo.koobe.domain.usecase.shortcut.ExecuteScheduledShortcutsUseCase
import javax.inject.Inject

/**
 * Executes all currently due scheduled shortcuts.
 *
 * @return The number of shortcuts that were executed.
 */
class AppStartUseCase @Inject constructor(
    private val ensureDefaultData: EnsureDefaultDataUseCase,
    private val synchronizeBudgets: SynchronizeBudgetsUseCase,
    private val executeScheduledShortcuts: ExecuteScheduledShortcutsUseCase
) {

    /**
     * Performs the application's startup tasks.
     *
     * Ensures default data exists, synchronizes budgets and executes scheduled shortcuts
     * that are due.
     *
     * @return The number of scheduled shortcuts executed during startup.
     */
    suspend operator fun invoke(): Int {
        ensureDefaultData()
        synchronizeBudgets()
        return executeScheduledShortcuts()
    }
}