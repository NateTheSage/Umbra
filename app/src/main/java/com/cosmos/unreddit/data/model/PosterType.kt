package com.cosmos.unreddit.data.model

import android.content.Context
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import com.cosmos.unreddit.R
import com.cosmos.unreddit.util.PostUtil

enum class PosterType(val value: Int, @ColorRes val color: Int) {
    REGULAR(0, R.color.colorPrimary),
    ADMIN(1, R.color.admin_color),
    MODERATOR(2, R.color.moderator_color);

    companion object {
        /**
         * The author name color: regular authors use the theme's primary color, so it
         * follows dynamic color; admins and moderators keep their fixed colors.
         */
        fun authorColor(context: Context, posterType: PosterType): Int =
            if (posterType == REGULAR) {
                MaterialColors.getColor(
                    context,
                    androidx.appcompat.R.attr.colorPrimary,
                    ContextCompat.getColor(context, posterType.color)
                )
            } else {
                ContextCompat.getColor(context, posterType.color)
            }

        fun toType(type: Int): PosterType {
            return when (type) {
                REGULAR.value -> REGULAR
                ADMIN.value -> ADMIN
                MODERATOR.value -> MODERATOR
                else -> REGULAR
            }
        }

        fun fromDistinguished(distinguished: String?): PosterType {
            return when (distinguished) {
                "admin" -> ADMIN
                "moderator" -> MODERATOR
                else -> REGULAR
            }
        }

        fun getGradientColors(context: Context, posterType: PosterType): IntArray {
            return when (posterType) {
                REGULAR -> PostUtil.getAuthorGradientColor(
                    context,
                    R.color.regular_gradient_start,
                    R.color.regular_gradient_end
                )
                ADMIN -> PostUtil.getAuthorGradientColor(
                    context,
                    R.color.admin_gradient_start,
                    R.color.admin_gradient_end
                )
                MODERATOR -> PostUtil.getAuthorGradientColor(
                    context,
                    R.color.moderator_gradient_start,
                    R.color.moderator_gradient_end
                )
            }
        }
    }
}
