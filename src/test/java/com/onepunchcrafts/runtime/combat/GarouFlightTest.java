package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.runtime.combat.GarouMovementMath.FlightForm;
import com.onepunchcrafts.runtime.combat.GarouMovementMath.Vector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How each form flies: a winged body carries momentum, the cosmic one moves almost at will. */
class GarouFlightTest {
    private static final Vector REST = new Vector(0, 0, 0);

    private static double speed(Vector v) {
        return Math.sqrt(v.x() * v.x() + v.y() * v.y() + v.z() * v.z());
    }

    private static Vector fly(FlightForm form, float pitch, float forward, float strafe, float vertical,
                              boolean boost, boolean precision, Vector from, int ticks) {
        Vector v = from;
        for (int i = 0; i < ticks; i++) v = GarouMovementMath.flight(form, 0, pitch, forward, strafe, vertical, v, boost, precision);
        return v;
    }

    /** Ticks for the form to reach 90% of the given speed flying straight ahead. */
    private static int ticksToReach(FlightForm form, boolean boost, double target) {
        Vector v = REST;
        for (int t = 1; t <= 200; t++) {
            v = GarouMovementMath.flight(form, 0, 0, 1, 0, 0, v, boost, false);
            if (speed(v) >= 0.9 * target) return t;
        }
        return Integer.MAX_VALUE;
    }

    /** Ticks for the form to come to a full hover after letting go of every key. */
    private static int ticksToHover(FlightForm form, Vector from) {
        Vector v = from;
        for (int t = 1; t <= 200; t++) {
            v = GarouMovementMath.flight(form, 0, 0, 0, 0, 0, v, false, false);
            if (speed(v) == 0) return t;
        }
        return Integer.MAX_VALUE;
    }

    @Test
    void eachFormSettlesAtItsCruiseSpeed() {
        for (FlightForm form : new FlightForm[]{FlightForm.WINGED, FlightForm.COSMIC})
            assertEquals(form.cruiseSpeed, speed(fly(form, 0, 1, 0, 0, false, false, REST, 60)), 1e-3, form.name());
    }

    @Test
    void theCosmicFormIsFasterAndAnswersSooner() {
        assertTrue(FlightForm.COSMIC.cruiseSpeed > FlightForm.WINGED.cruiseSpeed);
        assertTrue(FlightForm.COSMIC.boostSpeed > FlightForm.WINGED.boostSpeed);
        assertTrue(ticksToReach(FlightForm.COSMIC, false, FlightForm.COSMIC.cruiseSpeed)
                < ticksToReach(FlightForm.WINGED, false, FlightForm.WINGED.cruiseSpeed));
        Vector cosmic = fly(FlightForm.COSMIC, 0, 1, 0, 0, false, false, REST, 60);
        Vector winged = fly(FlightForm.WINGED, 0, 1, 0, 0, false, false, REST, 60);
        assertTrue(ticksToHover(FlightForm.COSMIC, cosmic) < ticksToHover(FlightForm.WINGED, winged));
    }

    @Test
    void lettingGoEndsInAStillHover() {
        for (FlightForm form : new FlightForm[]{FlightForm.WINGED, FlightForm.COSMIC}) {
            Vector cruising = fly(form, 0, 1, 0, 0, true, false, REST, 60);
            assertTrue(ticksToHover(form, cruising) <= 20, form + " should hover within a second");
        }
    }

    @Test
    void combiningDirectionsIsNotFaster() {
        for (FlightForm form : new FlightForm[]{FlightForm.WINGED, FlightForm.COSMIC})
            assertTrue(speed(fly(form, 0, 1, 1, 1, false, false, REST, 60)) <= form.cruiseSpeed + 1e-6, form.name());
    }

    @Test
    void boostFollowsTheCameraWhileCruiseKeepsItsAltitude() {
        Vector boostUp = fly(FlightForm.COSMIC, -90, 1, 0, 0, true, false, REST, 60);
        assertEquals(FlightForm.COSMIC.boostSpeed, boostUp.y(), 1e-3);
        Vector cruiseLookingUp = fly(FlightForm.COSMIC, -90, 1, 0, 0, false, false, REST, 60);
        assertEquals(0, cruiseLookingUp.y(), 1e-9);
    }

    @Test
    void boostNeedsADirectionAndPrecisionSlowsDown() {
        assertEquals(0, speed(fly(FlightForm.COSMIC, 0, 0, 0, 0, true, false, REST, 20)), 1e-9);
        double precise = speed(fly(FlightForm.WINGED, 0, 1, 0, 0, true, true, REST, 60));
        assertTrue(precise < FlightForm.WINGED.cruiseSpeed * 0.5, "precision: " + precise);
    }

    @Test
    void knockbackIsBrakedNotDeleted() {
        Vector hit = new Vector(2, 0, 0);
        Vector next = GarouMovementMath.flight(FlightForm.WINGED, 0, 0, 0, 0, 0, hit, false, false);
        assertTrue(next.x() > 0 && next.x() < hit.x(), "knockback " + next.x());
    }

    @Test
    void noFlightFormLeavesMotionAloneAndBadInputIsHarmless() {
        Vector moving = new Vector(0.3, -0.5, 0.1);
        assertEquals(moving, GarouMovementMath.flight(FlightForm.NONE, 0, 0, 1, 0, 0, moving, true, false));
        Vector v = GarouMovementMath.flight(FlightForm.COSMIC, Float.NaN, Float.POSITIVE_INFINITY, Float.NaN, 1, 0,
                new Vector(Double.NaN, 0, 0), true, false);
        assertTrue(Double.isFinite(v.x()) && Double.isFinite(v.y()) && Double.isFinite(v.z()));
    }
}
