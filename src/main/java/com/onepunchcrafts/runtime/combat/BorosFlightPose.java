package com.onepunchcrafts.runtime.combat;

/** Flight poses in model radians, also exported to the visual preview. */
public final class BorosFlightPose {
    private BorosFlightPose() {}
    public static double[] rotation(String bone,double speed,double pitch,double bank,double time) {
        double fast=Math.max(0,Math.min(1,speed/6));
        double lean=fast*(82+Math.max(-85,Math.min(85,pitch)));
        double pulse=Math.sin(time*.17)*2*(1-fast);
        double[] degrees=switch(bone) {
            case "body"->new double[]{lean,0,bank};
            case "head"->new double[]{-fast*65,0,-bank*.4};
            case "torso"->new double[]{3+3*(1-fast),0,0};
            case "rightArm"->new double[]{-18-fast*143+pulse,0,8*(1-fast)};
            case "leftArm"->new double[]{-18+fast*38-pulse,0,-12+fast*8};
            case "rightLeg"->new double[]{8*(1-fast)-pulse*.4,0,3+fast*3};
            case "leftLeg"->new double[]{-12*(1-fast)+pulse*.4,0,-3};
            default->new double[]{0,0,0};
        };
        // PlayerAnimator's global body transform uses the opposite pitch convention to model-space preview axes.
        degrees[0]=-degrees[0];
        for(int i=0;i<3;i++)degrees[i]=Math.toRadians(degrees[i]);
        return degrees;
    }
}
