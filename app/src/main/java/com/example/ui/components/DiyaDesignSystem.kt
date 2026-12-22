package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.DiyaBackground
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaBorderStrong
import com.example.ui.theme.DiyaDividerColor
import com.example.ui.theme.DiyaError
import com.example.ui.theme.DiyaErrorTint
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBorder
import com.example.ui.theme.DiyaGoldBright
import com.example.ui.theme.DiyaGoldDeep
import com.example.ui.theme.DiyaGoldTint
import com.example.ui.theme.DiyaObsidian
import com.example.ui.theme.DiyaOnGold
import com.example.ui.theme.DiyaOnObsidian
import com.example.ui.theme.DiyaShadowWarm
import com.example.ui.theme.DiyaSuccess
import com.example.ui.theme.DiyaSuccessTint
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaSurfaceGlass
import com.example.ui.theme.DiyaSurfacePressed
import com.example.ui.theme.DiyaSurfaceRaised
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTokens

/**
 * Ambient luxury backdrop with real generated frosted white & champagne gold bubble artwork
 * plus delicate soft translucent bubbles for dimensional depth across primary screens.
 */
@Composable
fun DiyaLuxuryBackdrop(
    modifier: Modifier = Modifier,
    imageAlpha: Float = 0.72f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DiyaBackground),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_diya_luxury_bg_1797741775806),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(imageAlpha),
        )
        // Soft pearl radial wash cached so text & cards stay ultra crisp with zero frame allocs
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val topCenter = Offset(size.width * 0.88f, size.height * 0.10f)
                    val topRadius = size.minDimension * 0.55f
                    val topWash = Brush.radialGradient(
                        colors = listOf(DiyaGoldBright.copy(alpha = 0.14f), Color.Transparent),
                        center = topCenter,
                        radius = topRadius,
                    )
                    val bottomCenter = Offset(size.width * 0.12f, size.height * 0.84f)
                    val bottomRadius = size.minDimension * 0.50f
                    val bottomWash = Brush.radialGradient(
                        colors = listOf(DiyaGoldBright.copy(alpha = 0.12f), Color.Transparent),
                        center = bottomCenter,
                        radius = bottomRadius,
                    )
                    onDrawBehind {
                        drawCircle(brush = topWash, radius = topRadius, center = topCenter)
                        drawCircle(brush = bottomWash, radius = bottomRadius, center = bottomCenter)
                    }
                },
        )
        content()
    }
}

/**
 * Luxury hero overlay banner card displaying real generated marble/gold or glass-studio artwork
 * with crisp frosted left-to-right scrim so typography always reads effortlessly.
 */
@Composable
fun DiyaHeroBannerCard(
    @DrawableRes imageRes: Int,
    eyebrow: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(DiyaTokens.CardRadius),
        color = DiyaSurface,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, DiyaGoldBorder.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(DiyaTokens.CardRadius))
                        .clickable(onClick = onClick)
                } else Modifier,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 104.dp),
        ) {
            Image(
                painter = painterResource(id = imageRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            // Frosted pearl left scrim ensuring AA contrast over sculpted gold wave artwork
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to DiyaSurface.copy(alpha = 0.94f),
                            0.55f to DiyaSurface.copy(alpha = 0.78f),
                            1f to DiyaSurface.copy(alpha = 0.16f),
                        ),
                    ),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(DiyaTokens.PillRadius),
                        color = DiyaObsidian,
                    ) {
                        Text(
                            text = eyebrow.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = DiyaGoldBright,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = DiyaTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = DiyaTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (trailing != null) {
                    Spacer(Modifier.width(12.dp))
                    trailing()
                }
            }
        }
    }
}

/**
 * Refined 3D pearl & brushed 24K gold emblem avatar.
 */
@Composable
fun DiyaPearlAvatar(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = DiyaSurface,
        shadowElevation = 4.dp,
        border = BorderStroke(1.2.dp, DiyaGoldBorder),
        modifier = modifier.size(size),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_diya_pearl_emblem_1797741776454),
            contentDescription = "Diya Pearl Emblem",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape),
        )
    }
}

@Composable
fun DiyaBubblePill(
    modifier: Modifier = Modifier,
    containerColor: Color = DiyaSurfaceGlass,
    borderColor: Color = DiyaBorder,
    shadowElevation: Dp = 3.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(DiyaTokens.PillRadius),
        color = containerColor,
        shadowElevation = shadowElevation,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier,
    ) {
        Box(contentAlignment = Alignment.Center, content = content)
    }
}

@Composable
fun DiyaScreenTitleBlock(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = DiyaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = DiyaTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun DiyaSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.padding(start = 6.dp, bottom = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(DiyaGold),
        )
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = DiyaGoldDeep,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun DiyaGroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(DiyaTokens.CardRadius),
        color = DiyaSurface.copy(alpha = 0.96f),
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, DiyaBorder),
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(DiyaTokens.CardRadius),
                ambientColor = DiyaShadowWarm,
                spotColor = DiyaShadowWarm,
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun DiyaInsetDivider(insetStart: Boolean = true) {
    HorizontalDivider(
        color = DiyaDividerColor,
        thickness = 1.dp,
        modifier = Modifier.padding(start = if (insetStart) 66.dp else 16.dp, end = 16.dp),
    )
}

@Composable
fun DiyaIconBadge(
    icon: ImageVector,
    active: Boolean = false,
    statusTint: Color? = null,
    contentDescription: String? = null,
) {
    val iconColor = when {
        statusTint != null -> statusTint
        active -> DiyaGoldDeep
        else -> DiyaObsidian
    }
    val containerColor = when {
        statusTint != null -> statusTint.copy(alpha = 0.12f)
        active -> DiyaGoldTint
        else -> DiyaSurfaceRaised
    }
    val borderColor = when {
        statusTint != null -> statusTint.copy(alpha = 0.25f)
        active -> DiyaGoldBorder
        else -> DiyaBorder
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(DiyaTokens.IconContainerSize)
            .clip(RoundedCornerShape(DiyaTokens.IconContainerRadius))
            .background(containerColor)
            .border(1.dp, borderColor, RoundedCornerShape(DiyaTokens.IconContainerRadius)),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(DiyaTokens.IconSize),
        )
    }
}

@Composable
fun DiyaRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    active: Boolean = false,
    statusTint: Color? = null,
    showChevron: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = if (pressed) DiyaSurfaceRaised else Color.Transparent,
        animationSpec = tween(DiyaTokens.MotionDurationMs),
        label = "diyaRowBg",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DiyaTokens.RowMinHeight)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = DiyaGold.copy(alpha = 0.14f)),
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DiyaIconBadge(icon = icon, active = active, statusTint = statusTint)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = DiyaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusTint ?: DiyaTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else if (showChevron) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(DiyaSurfaceRaised),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = DiyaGoldDeep,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun DiyaSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = DiyaSurface,
            checkedTrackColor = DiyaGold,
            checkedBorderColor = DiyaGold,
            uncheckedThumbColor = DiyaSurface,
            uncheckedTrackColor = Color(0xFFDCD5C7),
            uncheckedBorderColor = DiyaBorderStrong,
        ),
        modifier = modifier,
    )
}

@Composable
fun DiyaToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = if (pressed) DiyaSurfaceRaised else Color.Transparent,
        animationSpec = tween(DiyaTokens.MotionDurationMs),
        label = "diyaToggleBg",
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = DiyaTokens.RowMinHeight)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = DiyaGold.copy(alpha = 0.14f)),
                onClick = { onCheckedChange(!checked) },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DiyaIconBadge(icon = icon, active = checked)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = DiyaTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = DiyaTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        DiyaSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun DiyaPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
) {
    val active = enabled && !loading
    Button(
        onClick = onClick,
        enabled = active,
        shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = DiyaOnGold,
            disabledContainerColor = DiyaSurfacePressed,
            disabledContentColor = DiyaTextTertiary,
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .heightIn(min = DiyaTokens.ButtonHeight)
            .then(
                if (active) {
                    Modifier.shadow(
                        elevation = 6.dp,
                        shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
                        ambientColor = DiyaGold.copy(alpha = 0.45f),
                        spotColor = DiyaGold.copy(alpha = 0.40f),
                    )
                } else Modifier,
            ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .heightIn(min = DiyaTokens.ButtonHeight)
                .then(
                    if (active) {
                        Modifier.background(
                            Brush.horizontalGradient(
                                listOf(DiyaGoldDeep, DiyaGold, DiyaGoldBright),
                            ),
                            RoundedCornerShape(DiyaTokens.ButtonRadius),
                        )
                    } else {
                        Modifier.background(DiyaSurfacePressed, RoundedCornerShape(DiyaTokens.ButtonRadius))
                    },
                )
                .padding(horizontal = 20.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = DiyaOnGold,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (icon != null) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = if (active) DiyaOnGold else DiyaTextTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) DiyaOnGold else DiyaTextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun DiyaSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentColor: Color = DiyaTextPrimary,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(DiyaTokens.ButtonRadius),
        border = BorderStroke(1.dp, if (enabled) DiyaGoldBorder else DiyaDividerColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = DiyaSurface,
            contentColor = contentColor,
            disabledContentColor = DiyaTextTertiary,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        modifier = modifier.heightIn(min = DiyaTokens.ButtonHeight),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun DiyaChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) DiyaObsidian else DiyaSurface,
        animationSpec = tween(DiyaTokens.MotionDurationMs),
        label = "chipBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) DiyaGoldBright else DiyaBorder,
        animationSpec = tween(DiyaTokens.MotionDurationMs),
        label = "chipBorder",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) DiyaGoldBright else DiyaTextPrimary,
        animationSpec = tween(DiyaTokens.MotionDurationMs),
        label = "chipText",
    )
    Surface(
        shape = RoundedCornerShape(DiyaTokens.ChipRadius),
        color = bg,
        shadowElevation = if (selected) 3.dp else 1.dp,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(DiyaTokens.ChipRadius))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(16.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                color = textColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun DiyaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = label?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
        placeholder = placeholder?.let { { Text(it, style = MaterialTheme.typography.bodyMedium, color = DiyaTextTertiary) } },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        leadingIcon = leadingIcon,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = DiyaTextPrimary),
        shape = RoundedCornerShape(DiyaTokens.InputRadius),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = DiyaGold,
            unfocusedBorderColor = DiyaBorder,
            focusedContainerColor = DiyaSurface,
            unfocusedContainerColor = DiyaSurface,
            focusedTextColor = DiyaTextPrimary,
            unfocusedTextColor = DiyaTextPrimary,
            focusedLabelColor = DiyaGoldDeep,
            unfocusedLabelColor = DiyaTextSecondary,
            cursorColor = DiyaGold,
        ),
        modifier = modifier,
    )
}

@Composable
fun DiyaStatusBanner(
    text: String,
    isError: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val bg = if (isError) DiyaErrorTint else DiyaSuccessTint
    val fg = if (isError) DiyaError else DiyaSuccess
    val icon = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle

    Surface(
        shape = RoundedCornerShape(DiyaTokens.BubbleRadius),
        color = bg,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = fg,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun DiyaEmptyState(
    title: String,
    subtitle: String? = null,
    icon: ImageVector = Icons.Rounded.Inbox,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(DiyaTokens.BubbleRadius),
        color = DiyaSurface.copy(alpha = 0.92f),
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, DiyaBorder),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(DiyaGoldTint)
                    .border(1.dp, DiyaGoldBorder, CircleShape),
            ) {
                Icon(icon, contentDescription = null, tint = DiyaGoldDeep, modifier = Modifier.size(26.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = DiyaTextPrimary,
                textAlign = TextAlign.Center,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = DiyaTextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun DiyaLoadingState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(
            strokeWidth = 2.5.dp,
            color = DiyaGold,
            trackColor = DiyaGoldTint,
            modifier = Modifier.size(30.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = DiyaTextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun DiyaErrorState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(DiyaErrorTint),
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = DiyaError, modifier = Modifier.size(24.dp))
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = DiyaError,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun DiyaSheetHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(listOf(DiyaGoldBright, DiyaGoldDeep)),
                    ),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = DiyaTextPrimary,
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = DiyaTextSecondary,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}
