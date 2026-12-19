package com.paisasync.android.ui.analytics;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import com.paisasync.android.R;
import com.paisasync.android.domain.model.SpendingTrend;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Custom Canvas area/line chart rendering adaptive daily or monthly spending trends. */
public class SpendingTrendChartView extends View {

    private final List<SpendingTrend.Point> points = new ArrayList<>();
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint xLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();

    private float density;
    private int lastGradientHeight = -1;

    public SpendingTrendChartView(Context context) {
        super(context);
        init(context);
    }

    public SpendingTrendChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public SpendingTrendChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        float sp = context.getResources().getDisplayMetrics().scaledDensity;

        gridPaint.setColor(ContextCompat.getColor(context, R.color.ps_border));
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * density);
        gridPaint.setPathEffect(new DashPathEffect(new float[]{4f * density, 4f * density}, 0f));

        axisPaint.setColor(ContextCompat.getColor(context, R.color.ps_faint));
        axisPaint.setTextSize(11f * sp);
        axisPaint.setTextAlign(Paint.Align.RIGHT);

        xLabelPaint.setColor(ContextCompat.getColor(context, R.color.ps_faint));
        xLabelPaint.setTextSize(10.5f * sp);
        xLabelPaint.setTextAlign(Paint.Align.CENTER);

        int accent = ContextCompat.getColor(context, R.color.ps_accent);
        linePaint.setColor(accent);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.2f * density);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        dotPaint.setColor(accent);
        dotPaint.setStyle(Paint.Style.FILL);

        fillPaint.setStyle(Paint.Style.FILL);
    }

    public void setData(@Nullable List<SpendingTrend.Point> data) {
        points.clear();
        if (data != null) {
            points.addAll(data);
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (points.isEmpty()) {
            return;
        }

        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        float leftPad = 48f * density;
        float rightPad = 12f * density;
        float topPad = 12f * density;
        float bottomPad = 26f * density;

        float chartW = Math.max(1f, width - leftPad - rightPad);
        float chartH = Math.max(1f, height - topPad - bottomPad);
        float bottomY = topPad + chartH;

        long maxPaise = 0L;
        for (SpendingTrend.Point p : points) {
            if (p.getExpensesPaise() > maxPaise) {
                maxPaise = p.getExpensesPaise();
            }
        }
        double effectiveMax = maxPaise > 0L ? (double) maxPaise : 100.0;

        for (int i = 0; i <= 3; i++) {
            float fraction = i / 3f;
            float y = bottomY - fraction * chartH;
            canvas.drawLine(leftPad, y, width - rightPad, y, gridPaint);
            long tickPaise = Math.round(effectiveMax * fraction);
            canvas.drawText(formatCompactInr(tickPaise), leftPad - 6f * density, y + 4f * density, axisPaint);
        }

        int count = points.size();
        float[] xs = new float[count];
        float[] ys = new float[count];
        for (int i = 0; i < count; i++) {
            float x = count == 1
                    ? leftPad + chartW / 2f
                    : leftPad + (i / (float) (count - 1)) * chartW;
            double ratio = Math.max(0.0, Math.min(1.0, points.get(i).getExpensesPaise() / effectiveMax));
            float y = (float) (bottomY - ratio * chartH);
            xs[i] = x;
            ys[i] = y;
        }

        if (count >= 2) {
            if (lastGradientHeight != height) {
                lastGradientHeight = height;
                int accent = ContextCompat.getColor(getContext(), R.color.ps_accent);
                int startColor = Color.argb(64, Color.red(accent), Color.green(accent), Color.blue(accent));
                int endColor = Color.argb(0, Color.red(accent), Color.green(accent), Color.blue(accent));
                fillPaint.setShader(new LinearGradient(
                        0f, topPad, 0f, bottomY, startColor, endColor, Shader.TileMode.CLAMP
                ));
            }
            linePath.reset();
            fillPath.reset();
            linePath.moveTo(xs[0], ys[0]);
            fillPath.moveTo(xs[0], bottomY);
            fillPath.lineTo(xs[0], ys[0]);
            for (int i = 1; i < count; i++) {
                linePath.lineTo(xs[i], ys[i]);
                fillPath.lineTo(xs[i], ys[i]);
            }
            fillPath.lineTo(xs[count - 1], bottomY);
            fillPath.close();

            canvas.drawPath(fillPath, fillPaint);
            canvas.drawPath(linePath, linePaint);
        }

        float dotRadius = count > 16 ? 2.5f * density : 3.5f * density;
        for (int i = 0; i < count; i++) {
            canvas.drawCircle(xs[i], ys[i], dotRadius, dotPaint);
        }

        int labelStep = Math.max(1, (int) Math.ceil(count / 5.0));
        for (int i = 0; i < count; i++) {
            if (i == 0 || i == count - 1 || i % labelStep == 0) {
                String label = points.get(i).getLabel();
                if (label != null) {
                    canvas.drawText(label, xs[i], height - 6f * density, xLabelPaint);
                }
            }
        }
    }

    private static String formatCompactInr(long paise) {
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
