package com.bainamigo.compass;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * BLOCK 4 - DRAWING.
 *
 * Input : a heading in degrees, the direction name, and "sighting or dial?".
 * Output: pixels.
 *
 * Dial mode     (phone flat)   : a round dial that turns under a fixed arrow.
 * Sighting mode (phone upright): a horizontal ruler that slides past a fixed arrow.
 *
 * Everything is drawn with plain Canvas calls, so you can read onDraw() top to bottom.
 */
public class CompassView extends View {

    private float heading = 0f;
    private String directionName = "";
    private boolean sighting = false;

    private final int colorFg, colorNorth, colorArrow;
    private final Paint minorTick, majorTick, northTick;
    private final Paint label, northLabel, cardinal, northCardinal;
    private final Paint degreeText, nameText;
    private final Paint arrowFill, arrowStem, baseLine;
    private final Path arrowHead = new Path();

    public CompassView(Context context, AttributeSet attrs) {
        super(context, attrs);

        // Colours come from the current theme, so light/dark just works.
        colorFg = themeColor(context, R.attr.compassFg);
        colorNorth = themeColor(context, R.attr.compassNorth);
        colorArrow = themeColor(context, R.attr.compassArrow);

        minorTick = stroke(colorFg, 1f);
        majorTick = stroke(colorFg, 3f);
        northTick = stroke(colorNorth, 3.5f);
        baseLine = stroke(colorFg, 1f);

        label = text(colorFg, 14f, false);
        northLabel = text(colorNorth, 14f, false);
        cardinal = text(colorFg, 24f, true);
        northCardinal = text(colorNorth, 24f, true);

        degreeText = text(colorFg, 46f, false);
        degreeText.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        nameText = text(colorFg, 24f, false);

        arrowFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        arrowFill.setColor(colorArrow);
        arrowStem = stroke(colorArrow, 5f);
    }

    /** Called by MainActivity every time there is a new heading to show. */
    public void setReading(float headingDegrees, String name, boolean sightingMode) {
        heading = headingDegrees;
        directionName = name;
        sighting = sightingMode;
        invalidate();   // "please call onDraw again"
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (sighting) drawRuler(canvas);
        else drawDial(canvas);
    }

    // ------------------------------------------------------------------
    // Dial mode
    // ------------------------------------------------------------------
    private void drawDial(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w / 2f - dp(56), h / 2f - dp(56));   // radius of the tick ring

        // Ticks every 2 degrees. We rotate the canvas, draw one tick pointing
        // "up", then rotate back. The dial turns by -heading so the current
        // heading ends up under the fixed arrow at the top.
        for (int a = 0; a < 360; a += 2) {
            boolean isNorth = (a == 0);
            boolean major = (a % 30 == 0);
            canvas.save();
            canvas.rotate(a - heading, cx, cy);
            if (major) {
                canvas.drawLine(cx, cy - r - dp(4), cx, cy - r + dp(22), isNorth ? northTick : majorTick);
            } else {
                canvas.drawLine(cx, cy - r, cx, cy - r + dp(13), minorTick);
            }
            canvas.restore();
        }

        // Numbers (0, 30, 60 ...) just outside the ring. They stay upright.
        float labelOffset = label.getTextSize() * 0.35f;
        for (int a = 0; a < 360; a += 30) {
            float[] p = polar(cx, cy, r + dp(26), a - heading);
            canvas.drawText(String.valueOf(a), p[0], p[1] + labelOffset, a == 0 ? northLabel : label);
        }

        // N, E, S, W just inside the ring.
        String[] letters = {"N", "E", "S", "W"};
        float letterOffset = cardinal.getTextSize() * 0.35f;
        for (int i = 0; i < 4; i++) {
            float[] p = polar(cx, cy, r - dp(40), i * 90 - heading);
            canvas.drawText(letters[i], p[0], p[1] + letterOffset, i == 0 ? northCardinal : cardinal);
        }

        // Fixed arrow at the top: a triangle on a short stem.
        float tipY = cy - r - dp(34);
        drawArrow(canvas, cx, tipY, tipY + dp(28), cy - r + dp(16), dp(11), dp(5));

        drawReadout(canvas, cx, cy, cy + dp(35), 2 * (r - dp(62)));
    }

    // ------------------------------------------------------------------
    // Sighting mode
    // ------------------------------------------------------------------
    private void drawRuler(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float cx = w / 2f;
        float baseY = h / 2f + dp(18);
        float pxPerDegree = w / 100f;           // the screen shows about 100 degrees

        canvas.drawLine(0, baseY, w, baseY, baseLine);

        // Draw every 2nd degree from a bit left of the screen to a bit right of it.
        int first = (int) Math.floor((heading - 55f) / 2f) * 2;
        for (int a = first; a <= heading + 55f; a += 2) {
            float x = cx + (a - heading) * pxPerDegree;
            int n = (int) Direction.normalize(a);          // 0..359 version of a
            boolean major = (n % 30 == 0);

            if (major) {
                canvas.drawLine(x, baseY - dp(28), x, baseY, n == 0 ? northTick : majorTick);
                if (n % 90 == 0) {
                    String letter = n == 0 ? "N" : n == 90 ? "E" : n == 180 ? "S" : "W";
                    canvas.drawText(letter, x, baseY + dp(30), n == 0 ? northCardinal : cardinal);
                } else {
                    canvas.drawText(String.valueOf(n), x, baseY + dp(22), label);
                }
            } else {
                canvas.drawLine(x, baseY - dp(13), x, baseY, minorTick);
            }
        }

        // Fixed arrow in the middle, pointing at the current heading.
        drawArrow(canvas, cx, baseY - dp(62), baseY - dp(50), baseY, dp(7), dp(2));

        drawReadout(canvas, cx, baseY + dp(85), baseY + dp(117), w - dp(32));
    }

    // ------------------------------------------------------------------
    // Shared pieces
    // ------------------------------------------------------------------

    /** "320°" and "Northwest", centred horizontally at the given baselines. */
    private void drawReadout(Canvas canvas, float cx, float degreeBaseline, float nameBaseline, float maxNameWidth) {
        int shown = Math.round(heading) % 360;
        canvas.drawText(shown + "°", cx, degreeBaseline, degreeText);
        drawFitted(canvas, directionName, cx, nameBaseline, nameText, maxNameWidth);
    }

    private void drawArrow(Canvas canvas, float x, float tipY, float headBaseY,
                           float stemBottomY, float halfWidth, float stemWidth) {
        arrowHead.reset();
        arrowHead.moveTo(x, tipY);
        arrowHead.lineTo(x - halfWidth, headBaseY);
        arrowHead.lineTo(x + halfWidth, headBaseY);
        arrowHead.close();
        canvas.drawPath(arrowHead, arrowFill);

        arrowStem.setStrokeWidth(stemWidth);
        canvas.drawLine(x, headBaseY - dp(1), x, stemBottomY, arrowStem);
    }

    /** A point on a circle. angle 0 = straight up, increasing clockwise. */
    private static float[] polar(float cx, float cy, float radius, float angleDegrees) {
        double rad = Math.toRadians(angleDegrees);
        return new float[]{
                cx + radius * (float) Math.sin(rad),
                cy - radius * (float) Math.cos(rad)};
    }

    private float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }

    private Paint stroke(int color, float widthDp) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(widthDp));
        return p;
    }

    private Paint text(int color, float sizeSp, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp,
                getResources().getDisplayMetrics()));
        if (bold) p.setTypeface(Typeface.DEFAULT_BOLD);
        return p;
    }

    private static int themeColor(Context context, int attr) {
        TypedValue tv = new TypedValue();
        context.getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }

    /** Draws text, shrinking it if it is wider than maxWidth. */
    private void drawFitted(Canvas canvas, String s, float x, float y, Paint p, float maxWidth) {
        float original = p.getTextSize();
        float width = p.measureText(s);
        if (width > maxWidth) p.setTextSize(original * maxWidth / width);
        canvas.drawText(s, x, y, p);
        p.setTextSize(original);
    }
}
