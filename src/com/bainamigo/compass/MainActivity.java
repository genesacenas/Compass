package com.bainamigo.compass;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.Toast;

/**
 * BLOCK 3 - THE CONDUCTOR.
 *
 * This class connects the blocks together:
 *
 *   CompassSensor  --heading-->  MainActivity  --heading + text-->  CompassView
 *                                   |  adds declination (DeclinationProvider)
 *                                   |  smooths the number
 *                                   |  fires haptic ticks
 *                                   |  handles buttons, dialogs and settings
 */
public class MainActivity extends Activity implements CompassSensor.Listener {

    private static final int REQUEST_LOCATION = 1;
    private static final float SMOOTHING = 0.15f;   // 0 = never moves, 1 = no smoothing

    private CompassSensor sensor;
    private DeclinationProvider declination;
    private CompassView compassView;
    private Button northButton;
    private ImageButton statusButton;

    private boolean trueNorth;
    private int mode;                    // Prefs.MODE_AUTO / MODE_DIAL / MODE_SIGHTING
    private float shownHeading = 0f;
    private boolean haveHeading = false;
    private int lastTick = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // The theme must be chosen BEFORE super.onCreate().
        setTheme(Prefs.isDark(this) ? R.style.AppDark : R.style.AppLight);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        compassView = findViewById(R.id.compass);
        northButton = findViewById(R.id.btnNorth);
        statusButton = findViewById(R.id.btnStatus);

        findViewById(R.id.btnMode).setOnClickListener(v -> cycleMode());
        statusButton.setOnClickListener(v -> showStatus());
        findViewById(R.id.btnSettings).setOnClickListener(v -> showSettings());
        northButton.setOnClickListener(v -> onNorthButtonClicked());

        sensor = new CompassSensor(this, this);
        declination = new DeclinationProvider(this);
        mode = Prefs.mode(this);
        trueNorth = Prefs.trueNorth(this) && declination.hasPermission();

        updateNorthButton();
        paintStatusIcon(CompassSensor.ACCURACY_UNKNOWN);

        if (!sensor.isAvailable()) {
            Toast.makeText(this, R.string.no_sensor, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        sensor.start();                       // start listening only while visible
        if (trueNorth) declination.refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensor.stop();                        // save battery
        declination.stop();
    }

    // ------------------------------------------------------------------
    // Sensor callbacks
    // ------------------------------------------------------------------

    @Override
    public void onReading(float flatHeading, float sightHeading, boolean upright) {
        // 1. Which mode are we in?
        boolean sighting = mode == Prefs.MODE_SIGHTING
                || (mode == Prefs.MODE_AUTO && upright);

        // 2. Pick the matching heading and (optionally) convert to true north.
        float target = sighting ? sightHeading : flatHeading;
        if (trueNorth) target += declination.get();
        target = Direction.normalize(target);

        // 3. Smooth it. Moving only a fraction of the way each time
        //    removes jitter. Direction.difference() handles the 359 -> 0 wrap.
        if (!haveHeading) {
            shownHeading = target;
            haveHeading = true;
        } else {
            shownHeading = Direction.normalize(
                    shownHeading + Direction.difference(shownHeading, target) * SMOOTHING);
        }

        // 4. Show it.
        compassView.setReading(shownHeading, Direction.name(this, shownHeading), sighting);

        // 5. Haptic tick.
        tickHaptics(shownHeading);
    }

    @Override
    public void onAccuracyChanged(int accuracy) {
        paintStatusIcon(accuracy);
    }

    // ------------------------------------------------------------------
    // Haptic feedback
    // ------------------------------------------------------------------

    /**
     * Gives a small tick every 15 degrees, a firmer click at E/S/W and a
     * strong one at North. "lastTick" remembers which 15-degree slice we were in.
     */
    private void tickHaptics(float heading) {
        if (!Prefs.haptics(this)) return;

        float position = heading / 15f;               // 24 slices around the circle
        int slice = (int) Math.floor(position);
        if (lastTick < 0) { lastTick = slice; return; }
        if (slice == lastTick) return;

        float fraction = position - slice;
        boolean forward = slice == (lastTick + 1) % 24;
        boolean backward = slice == (lastTick + 23) % 24;

        // Ignore wobble right on a boundary (about 1.5 degrees of "dead zone").
        if (forward && fraction < 0.1f) return;
        if (backward && fraction > 0.9f) return;

        int boundary = forward ? slice : (slice + 1) % 24;   // which 15-degree line did we cross?
        lastTick = slice;

        int type;
        if (boundary == 0) {
            type = Build.VERSION.SDK_INT >= 30
                    ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.LONG_PRESS;
        } else if (boundary % 6 == 0) {
            type = HapticFeedbackConstants.CONTEXT_CLICK;
        } else {
            type = HapticFeedbackConstants.CLOCK_TICK;
        }
        compassView.performHapticFeedback(type);
    }

    // ------------------------------------------------------------------
    // Buttons
    // ------------------------------------------------------------------

    private void cycleMode() {
        mode = (mode + 1) % 3;
        Prefs.setMode(this, mode);
        Toast.makeText(this, getResources().getStringArray(R.array.mode_names)[mode],
                Toast.LENGTH_SHORT).show();
    }

    private void onNorthButtonClicked() {
        if (trueNorth) {
            setTrueNorth(false);
        } else if (declination.hasPermission()) {
            setTrueNorth(true);
        } else {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION},
                    REQUEST_LOCATION);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQUEST_LOCATION) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            setTrueNorth(true);
        } else {
            Toast.makeText(this, R.string.location_denied, Toast.LENGTH_LONG).show();
        }
    }

    private void setTrueNorth(boolean on) {
        trueNorth = on;
        Prefs.setTrueNorth(this, on);
        if (on) {
            declination.refresh();
            if (!declination.hasFix()) {
                Toast.makeText(this, R.string.location_waiting, Toast.LENGTH_LONG).show();
            }
        }
        updateNorthButton();
    }

    private void updateNorthButton() {
        northButton.setText(trueNorth ? R.string.north_true : R.string.north_magnetic);
    }

    // ------------------------------------------------------------------
    // Sensor status
    // ------------------------------------------------------------------

    private void paintStatusIcon(int accuracy) {
        int color;
        switch (accuracy) {
            case SensorManager.SENSOR_STATUS_ACCURACY_HIGH:   color = getColor(R.color.acc_high); break;
            case SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM: color = getColor(R.color.acc_medium); break;
            case SensorManager.SENSOR_STATUS_ACCURACY_LOW:    color = getColor(R.color.acc_low); break;
            case SensorManager.SENSOR_STATUS_UNRELIABLE:
            case SensorManager.SENSOR_STATUS_NO_CONTACT:      color = getColor(R.color.acc_unreliable); break;
            default:                                          color = themeColor(R.attr.compassMuted);
        }
        statusButton.setImageTintList(ColorStateList.valueOf(color));
    }

    private String accuracyLabel(int accuracy) {
        switch (accuracy) {
            case SensorManager.SENSOR_STATUS_ACCURACY_HIGH:   return getString(R.string.accuracy_high);
            case SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM: return getString(R.string.accuracy_medium);
            case SensorManager.SENSOR_STATUS_ACCURACY_LOW:    return getString(R.string.accuracy_low);
            case SensorManager.SENSOR_STATUS_UNRELIABLE:      return getString(R.string.accuracy_unreliable);
            case SensorManager.SENSOR_STATUS_NO_CONTACT:      return getString(R.string.accuracy_none);
            default:                                          return getString(R.string.accuracy_unknown);
        }
    }

    private void showStatus() {
        int accuracy = sensor.getAccuracy();
        float field = sensor.getFieldStrength();

        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.status_source, getString(sensor.usesRotationVector()
                ? R.string.source_rotation : R.string.source_legacy)));
        sb.append("\n\n").append(getString(R.string.status_accuracy, accuracyLabel(accuracy)));
        sb.append("\n\n").append(getString(R.string.status_field, field));
        if (field > 0 && (field < 25f || field > 65f)) {
            sb.append("\n").append(getString(R.string.field_warning));
        }

        sb.append("\n\n");
        if (!trueNorth) {
            sb.append(getString(R.string.status_north_magnetic));
        } else if (declination.hasFix()) {
            sb.append(getString(R.string.status_north_true, declination.get()));
        } else {
            sb.append(getString(R.string.status_north_true_nofix));
        }

        if (accuracy >= SensorManager.SENSOR_STATUS_NO_CONTACT
                && accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) {
            sb.append("\n\n").append(getString(R.string.calibrate_hint));
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.status_title)
                .setMessage(sb.toString())
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    // ------------------------------------------------------------------
    // Settings
    // ------------------------------------------------------------------

    private void showSettings() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View content = LayoutInflater.from(builder.getContext())
                .inflate(R.layout.dialog_settings, null);

        RadioGroup group = content.findViewById(R.id.themeGroup);
        Switch hapticSwitch = content.findViewById(R.id.hapticSwitch);
        final int[] ids = {R.id.themeSystem, R.id.themeLight, R.id.themeDark};
        final boolean[] themeChanged = {false};

        group.check(ids[Prefs.theme(this)]);
        hapticSwitch.setChecked(Prefs.haptics(this));

        group.setOnCheckedChangeListener((g, checkedId) -> {
            for (int i = 0; i < ids.length; i++) {
                if (ids[i] == checkedId) Prefs.setTheme(this, i);
            }
            themeChanged[0] = true;
        });
        hapticSwitch.setOnCheckedChangeListener((b, on) -> Prefs.setHaptics(this, on));

        builder.setTitle(R.string.settings)
                .setView(content)
                .setPositiveButton(android.R.string.ok, null)
                .setOnDismissListener(d -> {
                    if (themeChanged[0]) recreate();     // rebuild the screen with the new theme
                })
                .show();
    }

    private int themeColor(int attr) {
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(attr, tv, true);
        return tv.data;
    }
}
