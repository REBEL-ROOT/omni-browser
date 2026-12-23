/*
 * Omni Browser - A premium, private, and secure web browser.
 * Copyright (C) 2026 RebelRoot Ltd
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.rebelroot.omni.browser

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rebelroot.omni.browser.adblock.AdBlockProvider
import com.rebelroot.omni.ui.adaptive.rememberAdaptiveUiMetrics
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Clean, quiet, Safari-inspired Omni Shield sheet.
 * Typography and whitespace carry the hierarchy — no heavy borders,
 * no colored icon boxes, no dashboard clutter.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmniShieldSheet(
    viewModel: BrowserViewModel,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current
    val isDark = viewModel.isDarkThemeEnabled || viewModel.isIncognitoMode
    val isAmoled = viewModel.isAmoledMode && !viewModel.isIncognitoMode
    val adBlockReady = viewModel.isAdBlockReady()

    val emptyProvidersFlow = remember { MutableStateFlow<List<AdBlockProvider>>(emptyList()) }
    val emptySyncingFlow = remember { MutableStateFlow(false) }

    val providers by (if (adBlockReady) viewModel.adBlockManager.providers else emptyProvidersFlow).collectAsState()
    val isSyncing by (if (adBlockReady) viewModel.adBlockManager.isSyncing else emptySyncingFlow).collectAsState()

    val adBlockOn = if (adBlockReady) viewModel.adBlockMasterEnabled else false
    val httpsOn = viewModel.httpsOnlyMode
    val fingerprintOn = viewModel.isFingerprintProtection
    val cookieIsolationOn = viewModel.cookieBehavior == 5

    val activeShields = listOf(adBlockOn, httpsOn, fingerprintOn, cookieIsolationOn).count { it }
    val totalBlocked = maxOf(
        viewModel.trackersBlockedCount.toLong(),
        if (adBlockReady) viewModel.adBlockManager.totalBlockedCount else 0L
    )
    val enabledFilterCount = providers.count { it.isEnabled }
    val totalRules = providers.filter { it.isEnabled }.sumOf { it.ruleCount }

    // Restrained native surfaces — Safari / iOS Settings visual grammar.
    val sheetBg = when {
        isAmoled -> Color(0xFF000000)
        isDark -> Color(0xFF111113)
        else -> Color(0xFFF2F2F7)
    }
    val groupBg = when {
        isAmoled -> Color(0xFF121214)
        isDark -> Color(0xFF1C1C1E)
        else -> Color(0xFFFFFFFF)
    }
    val dividerColor = if (isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    val labelPrimary = if (isDark) Color(0xFFFFFFFF) else Color(0xFF000000)
    val labelSecondary = if (isDark) Color(0xFF8E8E93) else Color(0xFF6C6C70)
    val labelTertiary = if (isDark) Color(0xFF636366) else Color(0xFF8E8E93)
    val accent = MaterialTheme.colorScheme.primary

    var showFilters by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = sheetBg,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 8.dp, bottom = 4.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color(0xFF48484A) else Color(0xFFC7C7CC))
            )
        }
    ) {
        val sheetCap = rememberAdaptiveUiMetrics().sheetMaxWidth
        Column(
            modifier = Modifier
                .widthIn(max = sheetCap)
                .align(Alignment.CenterHorizontally)
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            // ── Top Bar (Safari sheet rhythm) ─────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Omni Shield",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp,
                    color = labelPrimary
                )
                Text(
                    text = "Done",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismissRequest
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }

            // ── Open Hero Metric (NO card, NO ring, pure typography) ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                fontSize = 46.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-1.8).sp,
                                color = labelPrimary
                            )
                        ) {
                            append(formatCompactCount(totalBlocked))
                        }
                        withStyle(
                            SpanStyle(
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = (-0.2).sp,
                                color = labelSecondary
                            )
                        ) {
                            append(if (totalBlocked == 1L) "  tracker prevented" else "  trackers prevented")
                        }
                    },
                    lineHeight = 50.sp
                )
                Text(
                    text = if (totalBlocked == 0L) {
                        "Tracking prevention is standing by. Blocked ads and trackers will appear here as you browse."
                    } else {
                        "About ${formatEstDataSaved(totalBlocked)} saved · ${formatEstTimeSaved(totalBlocked)} faster page loads."
                    },
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = labelSecondary
                )

                // Whisper-quiet 4-segment protection level bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(4) { index ->
                        val active = index < activeShields
                        val segColor by animateColorAsState(
                            targetValue = if (active) accent
                            else if (isDark) Color(0xFF2C2C2E) else Color(0xFFDCDCE1),
                            label = "seg_$index"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(segColor)
                        )
                    }
                }
                Text(
                    text = when (activeShields) {
                        4 -> "Full protection enabled"
                        0 -> "All protections paused"
                        else -> "$activeShields of 4 protections enabled"
                    },
                    fontSize = 12.sp,
                    color = labelTertiary,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            Spacer(Modifier.height(26.dp))

            // ── Grouped Controls (borderless iOS/Safari list) ─────────
            Text(
                text = "PROTECTIONS",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp,
                color = labelSecondary,
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(groupBg)
            ) {
                ShieldListRow(
                    icon = Icons.Rounded.Block,
                    title = "Block Ads & Trackers",
                    subtitle = if (enabledFilterCount > 0) {
                        "$enabledFilterCount lists · ${formatCompactCount(totalRules.toLong())} rules"
                    } else {
                        "EasyList & tracker protection"
                    },
                    checked = adBlockOn,
                    onCheckedChange = { viewModel.updateAdBlockMasterEnabled(it) },
                    isDark = isDark,
                    titleColor = labelPrimary,
                    subColor = labelSecondary,
                    accent = accent
                )
                InsetRowDivider(dividerColor)
                ShieldListRow(
                    icon = Icons.Rounded.Lock,
                    title = "HTTPS-Only Mode",
                    subtitle = "Upgrade connections when available",
                    checked = httpsOn,
                    onCheckedChange = { viewModel.saveHttpsOnlyMode(context, it) },
                    isDark = isDark,
                    titleColor = labelPrimary,
                    subColor = labelSecondary,
                    accent = accent
                )
                InsetRowDivider(dividerColor)
                ShieldListRow(
                    icon = Icons.Rounded.Fingerprint,
                    title = "Hide Fingerprint",
                    subtitle = "Reduce cross-site browser profiling",
                    checked = fingerprintOn,
                    onCheckedChange = { viewModel.saveFingerprintProtection(context, it) },
                    isDark = isDark,
                    titleColor = labelPrimary,
                    subColor = labelSecondary,
                    accent = accent
                )
                InsetRowDivider(dividerColor)
                ShieldListRow(
                    icon = Icons.Rounded.Cookie,
                    title = "Isolate Cookies",
                    subtitle = "Keep third-party cookies contained",
                    checked = cookieIsolationOn,
                    onCheckedChange = { viewModel.saveCookieBehavior(context, if (it) 5 else 0) },
                    isDark = isDark,
                    titleColor = labelPrimary,
                    subColor = labelSecondary,
                    accent = accent
                )
            }

            // ── Filter Lists Disclosure Group ─────────────────────────
            if (adBlockReady && providers.isNotEmpty()) {
                Spacer(Modifier.height(22.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(groupBg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showFilters = !showFilters }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Filter Lists",
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Normal,
                            color = labelPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "$enabledFilterCount active",
                                fontSize = 14.5.sp,
                                color = labelSecondary
                            )
                            Icon(
                                imageVector = if (showFilters) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = labelTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showFilters,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column {
                            providers.forEach { provider ->
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 16.dp),
                                    thickness = 0.5.dp,
                                    color = dividerColor
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.adBlockManager.toggleProvider(provider.id, !provider.isEnabled)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp)
                                    ) {
                                        Text(
                                            text = provider.name,
                                            fontSize = 14.5.sp,
                                            color = labelPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (provider.ruleCount > 0) {
                                            Text(
                                                text = "${formatCompactCount(provider.ruleCount.toLong())} rules",
                                                fontSize = 12.sp,
                                                color = labelSecondary
                                            )
                                        }
                                    }
                                    AppleToggle(
                                        checked = provider.isEnabled,
                                        onCheckedChange = { enabled ->
                                            viewModel.adBlockManager.toggleProvider(provider.id, enabled)
                                        },
                                        isDark = isDark,
                                        accent = accent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ── Quiet Footer Actions (inline links, no clunky pill boxes) ──
            if (adBlockReady) {
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isSyncing) {
                                viewModel.adBlockManager.syncAllProviders()
                                Toast.makeText(context, "Updating filter lists…", Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.6.dp,
                                color = accent
                            )
                        }
                        Text(
                            text = if (isSyncing) "Updating lists…" else "Update Filter Lists",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isSyncing) labelSecondary else accent
                        )
                    }

                    Text(
                        text = "Clear Stats",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        color = if (totalBlocked > 0L) labelSecondary else labelTertiary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = totalBlocked > 0L) {
                                viewModel.resetTrackersBlocked(context)
                                Toast.makeText(context, "Privacy stats cleared", Toast.LENGTH_SHORT).show()
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InsetRowDivider(color: Color) {
    HorizontalDivider(
        modifier = Modifier.padding(start = 50.dp),
        thickness = 0.5.dp,
        color = color
    )
}

@Composable
private fun ShieldListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isDark: Boolean,
    titleColor: Color,
    subColor: Color,
    accent: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) titleColor else subColor,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Normal,
                color = titleColor
            )
            Text(
                text = subtitle,
                fontSize = 12.5.sp,
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        AppleToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            isDark = isDark,
            accent = accent
        )
    }
}

/**
 * Refined, compact iOS/Safari-proportioned toggle switch (44×26dp).
 * Clean white thumb with soft elevation — far calmer than oversized M3 pill switches.
 */
@Composable
private fun AppleToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isDark: Boolean,
    accent: Color
) {
    val onTrack = if (accent.luminance() > 0.45f) lerp(accent, Color.Black, 0.36f) else accent
    val trackColor by animateColorAsState(
        targetValue = if (checked) onTrack
        else if (isDark) Color(0xFF39393D) else Color(0xFFE9E9EB),
        label = "apple_toggle_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "apple_toggle_thumb"
    )

    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .shadow(elevation = 1.5.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}
