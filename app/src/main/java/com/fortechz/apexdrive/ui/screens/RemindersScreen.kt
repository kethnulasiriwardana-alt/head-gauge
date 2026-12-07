package com.fortechz.apexdrive.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fortechz.apexdrive.data.ReminderCategory
import com.fortechz.apexdrive.data.ReminderEntity
import com.fortechz.apexdrive.logic.fmt0
import com.fortechz.apexdrive.logic.reminderStatus
import com.fortechz.apexdrive.ui.components.AppField
import com.fortechz.apexdrive.ui.components.Bar
import com.fortechz.apexdrive.ui.components.Big
import com.fortechz.apexdrive.ui.components.Body
import com.fortechz.apexdrive.ui.components.Label
import com.fortechz.apexdrive.ui.components.NumberField
import com.fortechz.apexdrive.ui.components.Pill
import com.fortechz.apexdrive.ui.components.Section
import com.fortechz.apexdrive.ui.components.Tile
import com.fortechz.apexdrive.ui.components.toDoubleOrNullSafe
import com.fortechz.apexdrive.ui.theme.LocalPalette

private data class Preset(val title: String, val km: Int?, val days: Int?)

private val servicePresets = listOf(
    Preset("Oil change", 5000, 180),
    Preset("Tyre rotation", 10000, null),
    Preset("Air filter", 15000, null),
    Preset("Brake check", 20000, 365),
)
private val documentPresets = listOf(
    Preset("Insurance", null, 365),
    Preset("Revenue licence", null, 365),
    Preset("Emission test", null, 365),
)

/** Service items (distance or date based) and document renewals (date based). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemindersScreen(
    category: String,
    reminders: List<ReminderEntity>,
    odometerKm: Double,
    now: Long,
    onAdd: (ReminderEntity) -> Unit,
    onDone: (ReminderEntity) -> Unit,
    onDelete: (ReminderEntity) -> Unit,
) {
    val p = LocalPalette.current
    val isService = category == ReminderCategory.SERVICE
    val presets = if (isService) servicePresets else documentPresets

    var title by remember(category) { mutableStateOf("") }
    var dueInKm by remember(category) { mutableStateOf("") }
    var dueInDays by remember(category) { mutableStateOf("") }
    var repeat by remember(category) { mutableStateOf(true) }
    var error by remember(category) { mutableStateOf<String?>(null) }

    val list = reminders.filter { it.category == category }
        .map { reminderStatus(it, odometerKm, now) }
        .sortedBy { it.sortKey }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section(if (isService) "ADD SERVICE ITEM" else "ADD DOCUMENT") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { pr ->
                        Pill(pr.title.uppercase()) {
                            title = pr.title
                            dueInKm = pr.km?.toString() ?: ""
                            dueInDays = pr.days?.toString() ?: ""
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                AppField("Name", title, { title = it }, Modifier.fillMaxWidth())
                if (isService) NumberField("Due in (km)", dueInKm, { dueInKm = it }, Modifier.fillMaxWidth(), decimal = false)
                NumberField("Due in (days)", dueInDays, { dueInDays = it }, Modifier.fillMaxWidth(), decimal = false)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("REPEAT", on = repeat) { repeat = true }
                    Pill("ONE-OFF", on = !repeat) { repeat = false }
                }
                Spacer(Modifier.height(10.dp))
                error?.let { Body(it, p.red, 12.sp) }
                Pill("SAVE", on = true) {
                    val km = dueInKm.toDoubleOrNullSafe()
                    val days = dueInDays.toDoubleOrNullSafe()?.toInt()
                    error = when {
                        title.isBlank() -> "Give it a name."
                        km == null && days == null -> "Set a distance or a number of days."
                        else -> null
                    }
                    if (error == null) {
                        onAdd(
                            ReminderEntity(
                                title = title.trim(),
                                category = category,
                                dueKm = km?.let { odometerKm + it },
                                dueDate = days?.let { now + it * 86_400_000L },
                                intervalKm = if (repeat) km else null,
                                intervalDays = if (repeat) days else null,
                            )
                        )
                        title = ""; dueInKm = ""; dueInDays = ""
                    }
                }
            }
        }

        Tile(Modifier.weight(1f).fillMaxHeight()) {
            if (list.isEmpty()) {
                Body(
                    if (isService) "Nothing scheduled. Add oil changes, tyre rotation and more."
                    else "Add your insurance, revenue licence and emission test dates.",
                    p.muted, modifier = Modifier.padding(20.dp),
                )
            } else {
                LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(list, key = { it.reminder.id }) { st ->
                        val color = when (st.urgency) {
                            2 -> p.red
                            1 -> p.yellow
                            else -> p.green
                        }
                        // How much of the interval is used up, for the bar.
                        val r = st.reminder
                        val used = when {
                            r.intervalKm != null && st.kmLeft != null ->
                                1f - (st.kmLeft / r.intervalKm).toFloat()
                            r.intervalDays != null && st.daysLeft != null ->
                                1f - (st.daysLeft.toFloat() / r.intervalDays)
                            else -> if (st.urgency == 2) 1f else 0.5f
                        }
                        Tile(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Body(r.title)
                                    Spacer(Modifier.height(6.dp))
                                    Bar(used, color, Modifier.fillMaxWidth())
                                    Spacer(Modifier.height(4.dp))
                                    Label(
                                        listOfNotNull(
                                            st.kmLeft?.let { if (it > 0) "${fmt0(it)} km left" else "km overdue" },
                                            st.daysLeft?.let { if (it > 0) "$it days left" else "date overdue" },
                                        ).joinToString(" · ").uppercase(),
                                        size = 10.sp,
                                    )
                                }
                                Spacer(Modifier.width(16.dp))
                                Big(st.shortText, color, 20.sp)
                                Spacer(Modifier.width(16.dp))
                                Pill("DONE", on = true, color = p.green) { onDone(r) }
                                Spacer(Modifier.width(8.dp))
                                Pill("✕") { onDelete(r) }
                            }
                        }
                    }
                }
            }
        }
    }
}
