package com.paisasync.android.ui.transactions;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import com.paisasync.android.R;

/** Maps backend category iconKey and accentClass tokens to Android vector drawables and chip styles. */
public final class CategoryIconResolver {

    private CategoryIconResolver() {
    }

    @DrawableRes
    public static int resolveIcon(@Nullable String iconKey) {
        if (iconKey == null) {
            return R.drawable.ic_tag;
        }
        switch (iconKey) {
            case "landmark":
            case "building":
                return R.drawable.ic_landmark;
            case "wallet":
            case "briefcase":
                return R.drawable.ic_wallet;
            case "banknote":
            case "circle_dollar":
            case "receipt":
            case "receipt_text":
                return R.drawable.ic_banknote;
            case "repeat":
            case "rotate_ccw":
                return R.drawable.ic_arrow_left_right;
            case "trending_up":
                return R.drawable.ic_arrow_down_to_line;
            default:
                return R.drawable.ic_tag;
        }
    }

    @DrawableRes
    public static int resolveChipBackground(@Nullable String accentClass) {
        if (accentClass == null) {
            return R.drawable.bg_chip_muted;
        }
        if (accentClass.contains("pos") || accentClass.contains("teal")) {
            return R.drawable.bg_chip_pos;
        }
        if (accentClass.contains("neg") || accentClass.contains("coral")) {
            return R.drawable.bg_chip_neg;
        }
        if (accentClass.contains("info") || accentClass.contains("periwinkle") || accentClass.contains("sky")) {
            return R.drawable.bg_chip_info;
        }
        if (accentClass.contains("accent") || accentClass.contains("warn") || accentClass.contains("gold")) {
            return R.drawable.bg_chip_accent;
        }
        return R.drawable.bg_chip_muted;
    }

    @ColorRes
    public static int resolveIconTint(@Nullable String accentClass) {
        if (accentClass == null) {
            return R.color.ps_muted;
        }
        if (accentClass.contains("pos") || accentClass.contains("teal")) {
            return R.color.ps_pos;
        }
        if (accentClass.contains("neg") || accentClass.contains("coral")) {
            return R.color.ps_neg;
        }
        if (accentClass.contains("info") || accentClass.contains("periwinkle") || accentClass.contains("sky")) {
            return R.color.ps_info;
        }
        if (accentClass.contains("warn")) {
            return R.color.ps_warn;
        }
        if (accentClass.contains("accent") || accentClass.contains("gold")) {
            return R.color.ps_accent;
        }
        return R.color.ps_muted;
    }
}
