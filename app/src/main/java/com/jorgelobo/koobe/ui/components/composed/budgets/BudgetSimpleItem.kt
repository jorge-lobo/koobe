package com.jorgelobo.koobe.ui.components.composed.budgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.jorgelobo.koobe.domain.model.budget.Budget
import com.jorgelobo.koobe.domain.model.category.Category
import com.jorgelobo.koobe.domain.model.subcategory.Subcategory
import com.jorgelobo.koobe.domain.model.constants.enums.CurrencyType
import com.jorgelobo.koobe.domain.model.constants.enums.PeriodType
import com.jorgelobo.koobe.domain.model.constants.enums.ThemeOption
import com.jorgelobo.koobe.domain.model.constants.enums.TransactionType
import com.jorgelobo.koobe.ui.components.base.avatar.Avatar
import com.jorgelobo.koobe.ui.components.base.background.Background
import com.jorgelobo.koobe.ui.components.base.dividers.AppHorizontalDivider
import com.jorgelobo.koobe.ui.components.base.progressBar.AppProgressBar
import com.jorgelobo.koobe.ui.components.base.progressBar.ProgressBarConfig
import com.jorgelobo.koobe.ui.components.common.MoneyText
import com.jorgelobo.koobe.ui.components.common.StatusIndicator
import com.jorgelobo.koobe.ui.components.model.budget.BudgetUiModel
import com.jorgelobo.koobe.ui.components.model.enums.AvatarType
import com.jorgelobo.koobe.ui.components.model.enums.BackgroundType
import com.jorgelobo.koobe.ui.components.model.icons.IconPack
import com.jorgelobo.koobe.ui.mappers.localizedName
import com.jorgelobo.koobe.ui.theme.AppTheme
import com.jorgelobo.koobe.ui.theme.KoobeTheme
import com.jorgelobo.koobe.ui.theme.color.AccentCoral
import com.jorgelobo.koobe.ui.theme.dimens.AvatarSize
import com.jorgelobo.koobe.ui.theme.dimens.BudgetItemSize
import com.jorgelobo.koobe.ui.theme.dimens.Spacing
import com.jorgelobo.koobe.utils.date.DateUtils
import com.jorgelobo.koobe.utils.resolvedColor

@Composable
fun BudgetSimpleItem(
    modifier: Modifier = Modifier,
    config: BudgetItemConfig
) {
    val colors = AppTheme.colors
    val typography = AppTheme.typography
    val categoryColor = config.model.category.resolvedColor()
    val currencyType = config.currencyType

    val spent = config.model.budget.spentAmount
    val limit = config.model.budget.limitAmount
    val projected = config.model.budget.projectedAmount
    val projectedPercentage = if (limit > 0) (projected / limit) else 0.0
    val spentPercentage = if (limit > 0) (spent / limit) else 0.0
    val showWarning = projectedPercentage > 0.8

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(BudgetItemSize.BudgetSimple)
            .clickable(enabled = config.onClick != null) { config.onClick?.invoke() },
        verticalArrangement = Arrangement.spacedBy(Spacing.Small)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.Small)
        ) {
            Avatar(
                type = AvatarType.LARGE,
                icon = config.model.subcategory?.icon ?: IconPack.EXTRA,
                color = categoryColor,
                isSelected = false
            )

            Column(
                modifier = Modifier.height(AvatarSize.Large),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = config.model.subcategory?.localizedName() ?: "",
                        style = typography.text.titleSmall,
                        color = colors.textColors.textPrimary
                    )

                    if (showWarning) {
                        StatusIndicator(
                            percentage = projectedPercentage
                        )
                    }
                }

                Row(
                    modifier = Modifier.wrapContentWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    MoneyText(
                        amount = spent,
                        currencyType = currencyType,
                        wholeFontSize = typography.numbers.labelMedium.fontSize,
                        decimalFontSize = typography.numbers.labelSmall.fontSize,
                        textColor = if (spent > limit) AccentCoral else colors.textColors.textSecondary,
                        textAlign = TextAlign.End,
                        isEnabled = true
                    )

                    Text(
                        text = "/",
                        style = typography.numbers.labelMedium,
                        color = colors.textColors.textSecondary
                    )

                    MoneyText(
                        amount = limit,
                        currencyType = currencyType,
                        wholeFontSize = typography.numbers.labelMedium.fontSize,
                        decimalFontSize = typography.numbers.labelSmall.fontSize,
                        textColor = colors.textColors.textSecondary,
                        textAlign = TextAlign.End,
                        isEnabled = true
                    )
                }

                AppProgressBar(
                    config = ProgressBarConfig(
                        progress = spentPercentage.toFloat().coerceIn(0f, 1f),
                        projection = projectedPercentage.toFloat().coerceIn(0f, 1f),
                        percentageLabel = "${(spentPercentage * 100).toInt()}%"
                    )
                )
            }
        }

        AppHorizontalDivider()
    }
}

@Preview(apiLevel = 34, showBackground = true)
@Composable
fun PreviewBudgetSimpleItem() {
    KoobeTheme(
        themeOption = ThemeOption.LIGHT
    ) {
        Background(BackgroundType.SCREEN)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Spacing.Medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.Medium)
        ) {
            val currentDate = DateUtils.currentDate

            val budget = Budget(
                id = 1,
                categoryId = 1,
                subcategoryId = 1,
                period = PeriodType.MONTHLY,
                periodStartDate = currentDate,
                currentPeriodStartDate = currentDate,
                isActive = true,
                repeat = false,
                limitAmount = 200.0,
                spentAmount = 150.0,
                projectedAmount = 190.0,
                dailyAverage = 0.0
            )

            val subcategory = Subcategory(
                id = 1,
                categoryId = 1,
                name = "Water",
                icon = IconPack.WATER
            )

            val category = Category(
                id = 1,
                name = "Home",
                icon = IconPack.HOME,
                color = "#FF5722",
                type = TransactionType.EXPENSE
            )

            val model = BudgetUiModel(
                budget = budget,
                category = category,
                subcategory = subcategory
            )

            BudgetSimpleItem(
                config = BudgetItemConfig(
                    model = model,
                    currencyType = CurrencyType.EUR,
                    onClick = {}
                )
            )
        }
    }
}