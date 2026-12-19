package com.paisasync.android.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;
import com.paisasync.android.domain.model.CategoryExpense;
import java.util.ArrayList;
import java.util.List;

/** Custom Canvas donut chart matching Web SpendingBreakdown categorical palette. */
public class SpendingDonutView extends View {

    /** Matches web/src/styles/theme.css chart categorical tokens verbatim. */
    public static final int[] SLICE_COLORS = {
            Color.parseColor("#E8B15C"), // chart-gold
            Color.parseColor("#34B58D"), // chart-teal
            Color.parseColor("#8B96F5"), // chart-periwinkle
            Color.parseColor("#E06B5A"), // chart-coral
            Color.parseColor("#B98AE6"), // chart-lilac
            Color.parseColor("#6FB7C9"), // chart-sky
            Color.parseColor("#525A66")  // chart-muted
    };

    private final List<CategoryExpense> slices = new ArrayList<>();
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float strokeWidthPx;

    public SpendingDonutView(Context context) {
        super(context);
        init(context);
    }

    public SpendingDonutView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public SpendingDonutView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        strokeWidthPx = 22f * context.getResources().getDisplayMetrics().density;
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(strokeWidthPx);
        arcPaint.setStrokeCap(Paint.Cap.BUTT);
    }

    public void setData(@Nullable List<CategoryExpense> categories) {
        slices.clear();
        if (categories != null) {
            slices.addAll(categories);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (slices.isEmpty()) {
            return;
        }
        long totalPaise = 0L;
        for (CategoryExpense c : slices) {
            if (c.getAmountPaise() > 0L) {
                totalPaise += c.getAmountPaise();
            }
        }
        if (totalPaise <= 0L) {
            return;
        }

        float size = Math.min(getWidth(), getHeight()) - strokeWidthPx - 8f;
        if (size <= 0f) {
            return;
        }
        float left = (getWidth() - size) / 2f;
        float top = (getHeight() - size) / 2f;
        oval.set(left, top, left + size, top + size);

        float gapDeg = slices.size() > 1 ? 2.5f : 0f;
        float startAngle = -90f;
        for (int i = 0; i < slices.size(); i++) {
            CategoryExpense item = slices.get(i);
            if (item.getAmountPaise() <= 0L) {
                continue;
            }
            float sweep = (float) ((item.getAmountPaise() / (double) totalPaise) * 360.0);
            float drawSweep = Math.max(1f, sweep - gapDeg);
            arcPaint.setColor(SLICE_COLORS[i % SLICE_COLORS.length]);
            canvas.drawArc(oval, startAngle, drawSweep, false, arcPaint);
            startAngle += sweep;
        }
    }
}
