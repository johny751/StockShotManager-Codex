package com.stockshot.manager.data

import com.stockshot.manager.data.entity.StockRecord

/** One row as shown by the date list, with that stock/date's star status. */
data class StockListEntry(
    val record: StockRecord,
    val isMarked: Boolean,
)

fun List<StockListEntry>.filterMarkCategories(
    includeMarked: Boolean,
    includeUnmarked: Boolean,
): List<StockListEntry> = filter { entry ->
    (includeMarked && entry.isMarked) || (includeUnmarked && !entry.isMarked)
}
