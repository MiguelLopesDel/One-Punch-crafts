package com.onepunchcrafts.runtime.combat;

/** Camera-relative movement math shared by client prediction and server validation. */
public final class GarouMovementMath {
    public static final double BASE_DASH_SPEED = 2.2;
    /** Above the cosmic boost: a dash is a burst past even full flight. */
    public static final double COSMIC_DASH_SPEED = 6.0;

    public static final double COSMIC_FLIGHT_SPEED = 0.8;
    private static final double FLIGHT_RESPONSE = 0.45;

    /** Different handling, not just different top speeds; all values are per simulation tick. */
    public enum FlightForm {
        NONE(0,0,0,0,0,0),
        WINGED(.72,1.45,.14,.24,.20,.30),
        COSMIC(1.8,5.0,.9,.7,1.4,.75);

        public final double cruiseSpeed, boostSpeed, acceleration, steering, brakeAcceleration, braking;
        FlightForm(double cruiseSpeed,double boostSpeed,double acceleration,double steering,double brakeAcceleration,double braking) {
            this.cruiseSpeed=cruiseSpeed;this.boostSpeed=boostSpeed;this.acceleration=acceleration;
            this.steering=steering;this.brakeAcceleration=brakeAcceleration;this.braking=braking;
        }
    }

    public static FlightForm flightForm(boolean cosmic, boolean winged) {
        return cosmic ? FlightForm.COSMIC : winged ? FlightForm.WINGED : FlightForm.NONE;
    }

    /** Cruise preserves independent altitude; forward boost follows the camera in full 3D. */
    public static Vector flight(FlightForm form, float yaw, float pitch, float forward, float strafe, float vertical,
                                Vector current, boolean boost, boolean precision) {
        if(form==FlightForm.NONE) return current;
        double f=finiteInput(forward),s=finiteInput(strafe),v=finiteInput(vertical);
        double y=Math.toRadians(Float.isFinite(yaw)?yaw:0);
        boolean moving=f!=0 || s!=0 || v!=0;
        boolean boosting=boost && moving && !precision;
        double p=Math.toRadians(boosting && f>0 && Float.isFinite(pitch)?Math.max(-90,Math.min(90,pitch)):0);
        double x=-Math.sin(y)*Math.cos(p)*f-Math.cos(y)*s;
        double z=Math.cos(y)*Math.cos(p)*f-Math.sin(y)*s;
        double up=-Math.sin(p)*f+v;
        double length=Math.sqrt(x*x+up*up+z*z);
        double speed=(boosting?form.boostSpeed:form.cruiseSpeed)*(precision?.32:1);
        double scale=length>1e-8?speed/Math.max(1,length):0;
        Vector desired=new Vector(x*scale,up*scale,z*scale);
        double cx=Double.isFinite(current.x)?current.x:0,cy=Double.isFinite(current.y)?current.y:0,cz=Double.isFinite(current.z)?current.z:0;
        boolean braking=!moving || precision;
        double response=braking?form.braking:form.steering;
        double maxChange=braking?form.brakeAcceleration:form.acceleration;
        double dx=(desired.x-cx)*response,dy=(desired.y-cy)*response,dz=(desired.z-cz)*response;
        double change=Math.sqrt(dx*dx+dy*dy+dz*dz);
        if(change>maxChange) { double limited=maxChange/change;dx*=limited;dy*=limited;dz*=limited; }
        Vector next=new Vector(cx+dx,cy+dy,cz+dz);
        // Preserve external momentum and brake it over time instead of deleting knockback.
        return !moving && next.x*next.x+next.y*next.y+next.z*next.z<.000225 ? new Vector(0,0,0):next;
    }

    private GarouMovementMath() {}

    /** Horizontal camera-relative steering and independent altitude, with bounded diagonal speed. */
    public static Vector flight(float yaw, float forward, float strafe, float vertical, Vector current) {
        return flight(yaw, forward, strafe, vertical, current, COSMIC_FLIGHT_SPEED);
    }

    public static Vector flight(float yaw, float forward, float strafe, float vertical, Vector current, double speed) {
        double angle = Math.toRadians(Float.isFinite(yaw) ? yaw : 0);
        double f = finiteInput(forward), s = finiteInput(strafe), v = finiteInput(vertical);
        double length = Math.sqrt(f * f + s * s + v * v);
        double scale = length > 0 ? speed / Math.max(1, length) : 0;
        double x = (-Math.sin(angle) * f - Math.cos(angle) * s) * scale;
        double z = (Math.cos(angle) * f - Math.sin(angle) * s) * scale;
        return new Vector(approach(current.x, x), approach(current.y, v * scale), approach(current.z, z));
    }

    private static double finiteInput(float value) {
        return Float.isFinite(value) ? Math.max(-1, Math.min(1, value)) : 0;
    }

    private static double approach(double current, double desired) {
        double next = (Double.isFinite(current) ? current : 0) * (1 - FLIGHT_RESPONSE) + desired * FLIGHT_RESPONSE;
        return Math.abs(next) < 0.005 && desired == 0 ? 0 : next;
    }

    public static Vector dash(float yaw, float pitch, float forward, float strafe, float vertical, boolean cosmic) {
        double y = Math.toRadians(Float.isFinite(yaw) ? yaw : 0);
        double p = Math.toRadians(cosmic && Float.isFinite(pitch) ? pitch : 0);
        double f = Float.isFinite(forward) ? Math.max(-1, Math.min(1, forward)) : 0;
        double s = Float.isFinite(strafe) ? Math.max(-1, Math.min(1, strafe)) : 0;
        double v = cosmic && Float.isFinite(vertical) ? Math.max(-1, Math.min(1, vertical)) : 0;
        if (f == 0 && s == 0 && v == 0) f = 1;
        double x = -Math.sin(y) * Math.cos(p) * f - Math.cos(y) * s;
        double z = Math.cos(y) * Math.cos(p) * f - Math.sin(y) * s;
        double up = -Math.sin(p) * f + v;
        double length = Math.sqrt(x * x + up * up + z * z);
        double speed = cosmic ? COSMIC_DASH_SPEED : BASE_DASH_SPEED;
        return length > 1e-8 ? new Vector(x / length * speed, up / length * speed, z / length * speed)
                : new Vector(0, 0, 0);
    }

    /** A committed burst along the crosshair, independent of walking inputs. */
    public static Vector aimedDash(float yaw, float pitch, boolean cosmic) {
        double y=Math.toRadians(Float.isFinite(yaw)?yaw:0);
        double p=Math.toRadians(Float.isFinite(pitch)?Math.max(-90,Math.min(90,pitch)):0);
        double speed=cosmic?COSMIC_DASH_SPEED:BASE_DASH_SPEED;
        return new Vector(-Math.sin(y)*Math.cos(p)*speed,-Math.sin(p)*speed,Math.cos(y)*Math.cos(p)*speed);
    }

    public record Vector(double x, double y, double z) {}
}
