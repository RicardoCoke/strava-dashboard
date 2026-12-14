package app.stravadashboard.api

import app.stravadashboard.domain.model.roundOneDecimal
import app.stravadashboard.domain.model.roundTwoDecimals
import app.stravadashboard.domain.weight.WeightHistory

private const val DAYS_TO_SUNDAY = 6L

fun WeightHistory.toDto(): WeightResponse =
    WeightResponse(
        days =
            days.map {
                WeightDayDto(
                    date = it.date.toString(),
                    weightKg = it.weight?.value?.let(::roundOneDecimal),
                    trendKg = it.trendKg?.let(::roundTwoDecimals),
                    bandLowerKg = it.bandLowerKg?.let(::roundTwoDecimals),
                    bandUpperKg = it.bandUpperKg?.let(::roundTwoDecimals),
                )
            },
        weeks =
            weeks.map {
                WeightWeekDto(
                    weekStart = it.weekStart.toString(),
                    weekEnd = it.weekStart.plusDays(DAYS_TO_SUNDAY).toString(),
                    averageKg = it.averageKg,
                    changeKg = it.changeKg,
                    inProgress = it.inProgress,
                )
            },
    )
