package com.bainamigo.compass;

import android.content.Context;

/** Small helpers for working with compass angles (degrees). */
final class Direction {

    private Direction() { }

    /** Wraps any angle into the range 0 (inclusive) to 360 (exclusive). */
    static float normalize(float degrees) {
        degrees %= 360f;
        if (degrees < 0f) degrees += 360f;
        return degrees;
    }

    /** Shortest signed turn from one angle to another, in the range -180..180. */
    static float difference(float from, float to) {
        return ((to - from + 540f) % 360f) - 180f;
    }

    /** Turns 320 into "Northwest" using the 16-point list in strings.xml. */
    static String name(Context context, float degrees) {
        String[] names = context.getResources().getStringArray(R.array.directions);
        // 360 / 16 = 22.5 degrees per point. Adding half of that (11.25)
        // makes each point cover 11.25 degrees either side of its centre.
        int index = (int) ((normalize(degrees) + 11.25f) / 22.5f) % 16;
        return names[index];
    }
}
