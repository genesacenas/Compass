package com.bainamigo.compass;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.GeomagneticField;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;

/**
 * BLOCK 2 - TRUE NORTH.
 *
 * Input : an approximate location (last known, or one network fix).
 * Output: the magnetic declination in degrees.
 *
 * Magnetic north and true (geographic) north are not the same place.
 * The difference depends on where you are on Earth. Android can calculate it
 * for us with GeomagneticField:   true heading = magnetic heading + declination
 */
final class DeclinationProvider implements LocationListener {

    private final Context context;
    private final LocationManager manager;
    private float declination = 0f;
    private boolean hasFix = false;
    private boolean listening = false;

    DeclinationProvider(Context context) {
        this.context = context;
        manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
    }

    boolean hasPermission() {
        return context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    float get() { return declination; }
    boolean hasFix() { return hasFix; }

    /** Try the last known location first; if there is none, ask for one fix. */
    void refresh() {
        if (manager == null || !hasPermission()) return;

        Location best = null;
        for (String provider : manager.getProviders(true)) {
            try {
                Location l = manager.getLastKnownLocation(provider);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException ignored) {
                // e.g. the GPS provider needs the "fine" permission; just skip it
            }
        }
        if (best != null) {
            update(best);
            return;
        }

        try {
            if (!listening && manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                manager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0L, 0f, this);
                listening = true;
            }
        } catch (SecurityException ignored) { }
    }

    void stop() {
        if (manager != null && listening) manager.removeUpdates(this);
        listening = false;
    }

    private void update(Location l) {
        GeomagneticField field = new GeomagneticField(
                (float) l.getLatitude(), (float) l.getLongitude(),
                (float) l.getAltitude(), System.currentTimeMillis());
        declination = field.getDeclination();
        hasFix = true;
    }

    // ---- LocationListener (all four methods are written out so it also works on older Android) ----

    @Override public void onLocationChanged(Location location) {
        update(location);
        stop();
    }

    @Override public void onProviderEnabled(String provider) { }
    @Override public void onProviderDisabled(String provider) { }
    @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
}
