package com.restroomfinder.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.restroomfinder.app.R

/**
 * Maps every restroom category (both Android categories and migrated Web RTDB categories)
 * to its custom Flat Badge vector drawable and accent color.
 */
enum class CategoryIconSpec(
    @param:DrawableRes val drawableRes: Int,
    val accentHex: Long,
    val tintHex: Long
) {
    PUBLIC(
        drawableRes = R.drawable.ic_cat_public,
        accentHex = 0xFF1D4ED8,
        tintHex = 0xFFE8EFFE
    ),
    RESTAURANT(
        drawableRes = R.drawable.ic_cat_restaurant,
        accentHex = 0xFFEA580C,
        tintHex = 0xFFFFF1E6
    ),
    SHOPPING_MALL(
        drawableRes = R.drawable.ic_cat_mall,
        accentHex = 0xFF7C3AED,
        tintHex = 0xFFF3ECFF
    ),
    PARK(
        drawableRes = R.drawable.ic_cat_park,
        accentHex = 0xFF16A34A,
        tintHex = 0xFFE8F9EE
    ),
    MOSQUE(
        drawableRes = R.drawable.ic_cat_mosque,
        accentHex = 0xFF0D9488,
        tintHex = 0xFFE6F7F5
    ),
    HOSPITAL(
        drawableRes = R.drawable.ic_cat_hospital,
        accentHex = 0xFFDC2626,
        tintHex = 0xFFFDECEC
    ),
    STATION(
        drawableRes = R.drawable.ic_cat_station,
        accentHex = 0xFF0284C7,
        tintHex = 0xFFE6F5FD
    ),
    FUEL_STATION(
        drawableRes = R.drawable.ic_cat_fuel,
        accentHex = 0xFFD97706,
        tintHex = 0xFFFEF5E5
    ),
    OFFICE_UNIVERSITY(
        drawableRes = R.drawable.ic_cat_office,
        accentHex = 0xFF4F46E5,
        tintHex = 0xFFEEEDFD
    ),
    HOTEL(
        drawableRes = R.drawable.ic_cat_hotel,
        accentHex = 0xFFBE185D,
        tintHex = 0xFFFCE8F1
    );

    val accentColor: Color get() = Color(accentHex)

    companion object {
        fun fromCategory(rawCategory: String?): CategoryIconSpec {
            val normalized = rawCategory?.trim()?.lowercase().orEmpty()
            return when {
                normalized.contains("restaurant") || normalized.contains("cafe") || normalized.contains("food") -> RESTAURANT
                normalized.contains("mall") || normalized.contains("shop") || normalized.contains("market") -> SHOPPING_MALL
                normalized.contains("park") || normalized.contains("garden") -> PARK
                normalized.contains("mosque") || normalized.contains("masjid") -> MOSQUE
                normalized.contains("hospital") || normalized.contains("clinic") || normalized.contains("medical") -> HOSPITAL
                normalized.contains("bus") || normalized.contains("rail") || normalized.contains("metro") || normalized.contains("station") && !normalized.contains("fuel") -> STATION
                normalized.contains("fuel") || normalized.contains("gas") || normalized.contains("petrol") || normalized.contains("cng") -> FUEL_STATION
                normalized.contains("office") || normalized.contains("university") || normalized.contains("corporate") || normalized.contains("campus") || normalized.contains("school") -> OFFICE_UNIVERSITY
                normalized.contains("hotel") || normalized.contains("resort") -> HOTEL
                else -> PUBLIC
            }
        }
    }
}

/**
 * Reusable Flat Badge icon for restroom categories (Detail Sheet, Filter Chips, Review Queue, Profile).
 */
@Composable
fun CategoryFlatBadge(
    category: String?,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 20.dp
) {
    val spec = CategoryIconSpec.fromCategory(category)
    val accent = spec.accentColor
    val cornerRadius = (size * 0.28f)

    Surface(
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.25.dp, accent),
        shape = RoundedCornerShape(cornerRadius),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(id = spec.drawableRes),
                contentDescription = category,
                tint = accent,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}
