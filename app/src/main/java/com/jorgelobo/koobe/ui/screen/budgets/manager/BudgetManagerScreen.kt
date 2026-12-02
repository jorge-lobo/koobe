package com.jorgelobo.koobe.ui.screen.budgets.manager

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.jorgelobo.koobe.ui.components.composed.appBar.AppBarConfig
import com.jorgelobo.koobe.ui.components.composed.appBar.CommonAppBar
import com.jorgelobo.koobe.R
import com.jorgelobo.koobe.ui.components.composed.appBar.AppBarAction
import com.jorgelobo.koobe.ui.components.composed.navigation.AppBottomNavigation
import com.jorgelobo.koobe.ui.components.composed.navigation.BottomNavigationDefaults
import com.jorgelobo.koobe.ui.components.model.icons.IconPack
import com.jorgelobo.koobe.ui.theme.AppTheme

/**
 * Displays the Budget Manager screen, providing budget overview and management actions.
 *
 * Collects the UI state from [BudgetManagerViewModel] and delegates navigation events and
 * user interactions to the ViewModel. It also configures the app bar and bottom navigation bar.
 *
 * @param navController Navigation controller used to handle screen navigation effects.
 * @param config Configuration providing the current route and bottom navigation callback.
 * @param viewModel ViewModel responsible for managing the screen state and user interactions.
 */
@Composable
fun BudgetManagerScreen(
    navController: NavController,
    config: BudgetManagerConfig,
    viewModel: BudgetManagerViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    BudgetManagerEffects(
        navController = navController,
        viewModel = viewModel
    )

    Scaffold(
        topBar = {
            CommonAppBar(
                config = AppBarConfig(
                    headline = stringResource(R.string.headline_budget_manager),
                    leadingAction = AppBarAction(
                        icon = IconPack.BACK,
                        onClick = viewModel::onBackClick
                    ),
                    trailingActions = if (uiState.periodicBudgets.isNotEmpty()) {
                        listOf(
                            AppBarAction(
                                icon = IconPack.ADD,
                                onClick = viewModel::onAddBudgetClick
                            )
                        )
                    } else {
                        emptyList()
                    }
                )
            )
        },
        bottomBar = {
            AppBottomNavigation(
                currentRoute = config.currentRoute,
                items = BottomNavigationDefaults.items,
                onItemSelected = { item -> config.onRouteSelected(item.route) }
            )
        },
        containerColor = AppTheme.colors.backgroundColors.screenBackground
    ) { padding ->
        BudgetManagerScreenUI(
            modifier = Modifier.padding(padding),
            state = uiState,
            onExpandToggle = viewModel::onPeriodExpandToggle,
            onBudgetClick = viewModel::onBudgetItemClick,
            onAddBudgetClick = viewModel::onAddBudgetClick
        )
    }
}