package com.bainamigo.compass;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

import java.util.Arrays;

/**
 * BLOCK 1 - SENSORS.
 *
 * Input : raw phone sensors.
 * Output: two headings (in degrees, relative to MAGNETIC north) and an
 *         "is the phone upright?" flag.
 *
 *   flatHeading  = where the TOP EDGE of the phone points (phone lying flat)
 *   sightHeading = where the BACK of the phone points   (phone held upright)
 */
final class CompassSensor implements SensorEventListener {

    interface Listener {
        void onReading(float flatHeading, float sightHeading, boolean upright);
        void onAccuracyChanged(int accuracy);
    }

    static final int ACCURACY_UNKNOWN = -2;

    private final SensorManager sensorManager;
    private final Sensor rotationSensor;   // best choice: Android has already fused the sensors
    private final Sensor accelSensor;      // fallback if there is no rotation sensor
    private final Sensor magnetSensor;     // also used to report accuracy + field strength
    private final Listener listener;

    private final float[] matrix = new float[9];       // rotation matrix (device -> world)
    private final float[] gravity = new float[3];
    private final float[] geomagnetic = new float[3];
    private boolean haveGravity, haveMagnet;
    private boolean upright;
    private int accuracy = ACCURACY_UNKNOWN;
    private float fieldStrength;

    CompassSensor(Context context, Listener listener) {
        this.listener = listener;
        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magnetSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
    }

    boolean isAvailable() {
        return magnetSensor != null && (rotationSensor != null || accelSensor != null);
    }

    boolean usesRotationVector() { return rotationSensor != null; }
    int getAccuracy() { return accuracy; }
    float getFieldStrength() { return fieldStrength; }

    void start() {
        if (rotationSensor != null) {
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME);
        } else if (accelSensor != null) {
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME);
        }
        if (magnetSensor != null) {
            sensorManager.registerListener(this, magnetSensor, SensorManager.SENSOR_DELAY_GAME);
        }
    }

    void stop() {
        sensorManager.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        switch (event.sensor.getType()) {

            case Sensor.TYPE_ROTATION_VECTOR: {
                float[] v = event.values.length > 4 ? Arrays.copyOf(event.values, 4) : event.values;
                SensorManager.getRotationMatrixFromVector(matrix, v);
                publish();
                break;
            }

            case Sensor.TYPE_ACCELEROMETER:
                lowPass(event.values, gravity, !haveGravity);
                haveGravity = true;
                if (rotationSensor == null) updateFromRawSensors();
                break;

            case Sensor.TYPE_MAGNETIC_FIELD:
                lowPass(event.values, geomagnetic, !haveMagnet);
                haveMagnet = true;
                float x = event.values[0], y = event.values[1], z = event.values[2];
                fieldStrength = (float) Math.sqrt(x * x + y * y + z * z);
                if (event.accuracy != accuracy) {
                    accuracy = event.accuracy;
                    listener.onAccuracyChanged(accuracy);
                }
                if (rotationSensor == null) updateFromRawSensors();
                break;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int newAccuracy) {
        if (sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD && newAccuracy != accuracy) {
            accuracy = newAccuracy;
            listener.onAccuracyChanged(accuracy);
        }
    }

    /** Fallback path: build the rotation matrix from gravity + magnetic field. */
    private void updateFromRawSensors() {
        if (haveGravity && haveMagnet
                && SensorManager.getRotationMatrix(matrix, null, gravity, geomagnetic)) {
            publish();
        }
    }

    /**
     * Turns the rotation matrix into headings.
     *
     * The matrix maps device axes to world axes (X = east, Y = north, Z = up).
     * Column 1 of the matrix is the phone's Y axis (its top edge) in world
     * coordinates, column 2 is the phone's Z axis (out of the screen).
     * atan2(east, north) turns a direction into a compass heading.
     */
    private void publish() {
        // Top edge of the phone (phone lying flat).
        float flat = (float) Math.toDegrees(Math.atan2(matrix[1], matrix[4]));
        // Back of the phone = the OPPOSITE of the screen's Z axis (phone upright).
        float sight = (float) Math.toDegrees(Math.atan2(-matrix[2], -matrix[5]));

        // matrix[8] is how much the screen faces the sky: 1 = flat, 0 = upright.
        // Two different limits (0.5 and 0.6) stop the view flickering
        // between the two modes when the phone sits right on the boundary.
        float flatness = Math.abs(matrix[8]);
        if (upright && flatness > 0.6f) upright = false;
        else if (!upright && flatness < 0.5f) upright = true;

        listener.onReading(Direction.normalize(flat), Direction.normalize(sight), upright);
    }

    /** Smooths noisy sensor values a little (legacy path only). */
    private static void lowPass(float[] in, float[] out, boolean first) {
        for (int i = 0; i < 3; i++) {
            out[i] = first ? in[i] : out[i] + 0.1f * (in[i] - out[i]);
        }
    }
}
