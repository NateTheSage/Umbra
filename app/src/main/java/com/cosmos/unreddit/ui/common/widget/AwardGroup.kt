package com.cosmos.unreddit.ui.common.widget

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import coil3.imageLoader
import coil3.request.ImageRequest
import com.cosmos.unreddit.R
import com.cosmos.unreddit.data.model.Award
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import coil3.request.allowHardware
import coil3.request.target
import coil3.asDrawable
import com.google.android.material.color.MaterialColors

class AwardGroup
@JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ChipGroup(context, attrs, defStyleAttr) {

    private val awardImageSize = context.resources.getDimension(R.dimen.award_image_size)
    private val textColor = ContextCompat.getColor(context, R.color.text_color)
    private val chipColor = MaterialColors.getColor(this, R.attr.appColorChip)

    fun setAwards(awards: List<Award>) {
        removeAllViews()

        for (award in awards) {
            val chip = Chip(context).apply {
                context.imageLoader.enqueue(ImageRequest.Builder(context).apply {
                    data(award.icon)
                    allowHardware(false)
                    target { image ->
                        chipIcon = image.asDrawable(resources)
                    }
                }.build())
                chipIconSize = awardImageSize
                chipEndPadding = 0F
                textSize = 12F
                text = context.getString(R.string.award_count, award.count)
                setTextColor(textColor)
                chipBackgroundColor = ColorStateList.valueOf(chipColor)
            }
            addView(chip as View)
        }
    }
}
