package com.paisasync.android.ui.overview;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.paisasync.android.R;
import com.paisasync.android.domain.model.MonthlyComparison;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Custom Canvas grouped bar chart rendering monthly Income vs Expenses. */
public class CashFlowChartView extends View {

    private final List<MonthlyComparison> items = new ArrayList<>();
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint incomePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint expensePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF barRect = new RectF();
    private final Path barPath = new Path();
    private final float[] topRadii = new float[8];

    private float density;

    public CashFlowChartView(Context context) {
        super(context);
        init(context);
    }

    public CashFlowChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public CashFlowChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;

        gridPaint.setColor(ContextCompat.getColor(context, R.color.ps_border));
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * density);
        gridPaint.setPathEffect(new DashPathEffect(new float[]{4f * density, 4f * density}, 0f));

        axisPaint.setColor(ContextCompat.getColor(context, R.color.ps_faint));
        axisPaint.setTextSize(11f * context.getResources().getDisplayMetrics().scaledDensity);
        axisPaint.setTextAlign(Paint.Align.RIGHT);

        incomePaint.setColor(ContextCompat.getColor(context, R.color.ps_pos));
        incomePaint.setStyle(Paint.Style.FILL);

        expensePaint.setColor(ContextCompat.getColor(context, R.color.ps_neg));
        expensePaint.setStyle(Paint.Style.FILL);

        float r = 4f * density;
        topRadii[0] = r;
        topRadii[1] = r;
        topRadii[2] = r;
        topRadii[3] = r;
    }

    public void setData(@Nullable List<MonthlyComparison> data) {
        setData(data, 6);
    }

    public void setData(@Nullable List<MonthlyComparison> data, int maxBars) {
        items.clear();
        if (data != null && !data.isEmpty()) {
            int limit = maxBars > 0 ? maxBars : data.size();
            int start = Math.max(0, data.size() - limit);
            items.addAll(data.subList(start, data.size()));
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (items.isEmpty()) {
            return;
        }

        int width = getWidth();
        int height = getHeight();
        float padLeft = 48f * density;
        float padRight = 10f * density;
        float padTop = 12f * density;
        float padBottom = 28f * density;

        float plotWidth = Math.max(1f, width - padLeft - padRight);
        float plotHeight = Math.max(1f, height - padTop - padBottom);

        long maxPaise = 0L;
        for (MonthlyComparison m : items) {
            maxPaise = Math.max(maxPaise, Math.max(m.getIncomePaise(), m.getExpensesPaise()));
        }
        if (maxPaise <= 0L) {
            maxPaise = 100L;
        }

        // 3 horizontal dashed gridlines (0%, 50%, 100%)
        axisPaint.setTextAlign(Paint.Align.RIGHT);
        for (int i = 0; i <= 2; i++) {
            float fraction = i / 2f;
            float y = padTop + plotHeight * (1f - fraction);
            canvas.drawLine(padLeft, y, width - padRight, y, gridPaint);
            long tickPaise = Math.round(maxPaise * fraction);
            canvas.drawText(formatCompactInr(tickPaise), padLeft - 6f * density, y + 4f * density, axisPaint);
        }

        int count = items.size();
        float groupWidth = plotWidth / count;
        float barGap = 4f * density;
        float barWidth = Math.min(20f * density, Math.max(6f * density, (groupWidth * 0.62f - barGap) / 2f));
        float baselineY = padTop + plotHeight;

        axisPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < count; i++) {
            MonthlyComparison m = items.get(i);
            float centerX = padLeft + groupWidth * (i + 0.5f);

            float incomeHeight = (float) ((m.getIncomePaise() / (double) maxPaise) * plotHeight);
            float expenseHeight = (float) ((m.getExpensesPaise() / (double) maxPaise) * plotHeight);

            float incLeft = centerX - barGap / 2f - barWidth;
            float expLeft = centerX + barGap / 2f;

            drawRoundedTopBar(canvas, incLeft, baselineY - Math.max(incomeHeight, m.getIncomePaise() > 0 ? 2f * density : 0f),
                    incLeft + barWidth, baselineY, incomePaint);
            drawRoundedTopBar(canvas, expLeft, baselineY - Math.max(expenseHeight, m.getExpensesPaise() > 0 ? 2f * density : 0f),
                    expLeft + barWidth, baselineY, expensePaint);

            String label = shortenLabel(m.getLabel());
            canvas.drawText(label, centerX, height - 6f * density, axisPaint);
        }
    }

    private void drawRoundedTopBar(Canvas canvas, float left, float top, float right, float bottom, Paint paint) {
        if (bottom <= top) {
            return;
        }
        barRect.set(left, top, right, bottom);
        barPath.reset();
        barPath.addRoundRect(barRect, topRadii, Path.Direction.CW);
        canvas.drawPath(barPath, paint);
    }

    private static String shortenLabel(String label) {
        if (label == null) {
            return "";
        }
        String trimmed = label.trim();
        return trimmed.length() > 6 ? trimmed.substring(0, 6) : trimmed;
    }

    static String formatCompactInr(long paise) {
        if (paise == 0L) {
            return "₹0";
        }
        double rupees = paise / 100.0;
        if (rupees >= 100000.0) {
            return String.format(Locale.ROOT, "₹%.1fL", rupees / 100000.0);
        }
        if (rupees >= 1000.0) {
            return String.format(Locale.ROOT, "₹%.0fk", rupees / 1000.0);
        }
        return String.format(Locale.ROOT, "₹%.0f", rupees);
    }
}
