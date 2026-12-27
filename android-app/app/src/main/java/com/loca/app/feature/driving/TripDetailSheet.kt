package com.loca.app.feature.driving

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loca.app.core.design.*
import com.loca.app.data.model.Trip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailSheet(
    trip: Trip,
    onDismiss: () -> Unit,
    onViewRoute: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocaColors.GlassSurfaceSheet,
        contentColor = LocaColors.TextPrimary,
        shape = SheetShape
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = trip.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = LocaColors.TextPrimary
                    )
                    Text(
                        text = "${trip.date} · ${trip.startTime}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocaColors.TextSecondary
                    )
                }

                GlassIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    size = 36.dp,
                    iconSize = 18.dp
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Metrics Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(label = "DISTANCE", value = trip.distance, modifier = Modifier.weight(1f))
                MetricCard(label = "DURATION", value = trip.duration, modifier = Modifier.weight(1f))
                MetricCard(label = "SAFETY", value = "${trip.safetyScore}", valueColor = LocaColors.SafetyGreenLight, modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(label = "AVG SPEED", value = "${trip.avgSpeedKmh} km/h", modifier = Modifier.weight(1f))
                MetricCard(label = "MAX SPEED", value = "${trip.maxSpeedKmh} km/h", valueColor = LocaColors.WarningAmberLight, modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "ROUTE WAYPOINTS & EVENTS",
                style = MaterialTheme.typography.labelSmall,
                color = LocaColors.TextTertiary
            )

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(trip.routePoints) { pt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = pt.eventLabel ?: "GPS Telemetry Sample",
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                                color = LocaColors.TextPrimary
                            )
                            Text(
                                text = pt.timeText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                                color = LocaColors.TextTertiary
                            )
                        }
                        Text(
                            text = "${pt.speedKmh} km/h",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = if (pt.speedKmh > 70) LocaColors.WarningAmberLight else LocaColors.TextSecondary,
                                fontSize = 13.sp
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            GlassPrimaryButton(
                onClick = onViewRoute,
                modifier = Modifier.fillMaxWidth(),
                text = "View Route on Map"
            )
        }
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    valueColor: Color = LocaColors.TextPrimary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = LocaColors.ObsidianElevated,
        border = androidx.compose.foundation.BorderStroke(1.dp, LocaColors.HairlineSubtle)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = LocaColors.TextTertiary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = valueColor,
                    fontSize = 18.sp
                )
            )
        }
    }
}
