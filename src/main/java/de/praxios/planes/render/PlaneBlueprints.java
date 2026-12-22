package de.praxios.planes.render;

import de.praxios.planes.model.PlaneClass;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class PlaneBlueprints {
    public record Blueprint(List<BlueprintPart> parts, List<Vector3f> seats) { }
    private static final Map<PlaneClass, Blueprint> BLUEPRINTS = new EnumMap<>(PlaneClass.class);

    static {
        BLUEPRINTS.put(PlaneClass.GYROCOPTER, new Blueprint(List.of(
                p("tub", PartRole.PRIMARY_WOOD, 0,.28,.05, .75,.45,1.55),
                p("windshield", PartRole.GLASS, 0,.68,.65, .68,.42,.10, -20,0,0),
                p("lamp", PartRole.LAMP, 0,.24,.84, .22,.20,.12),
                p("engine", PartRole.ENGINE, 0,.45,-.82, .55,.50,.50),
                p("pusher", PartRole.PROPELLER, 0,.48,-1.12, 1.05,.14,.07),
                p("rotor_mast", PartRole.PRIMARY_WOOD, 0,1.05,-.25, .14,1.25,.14),
                p("main_rotor", PartRole.ROTOR, 0,1.68,-.25, 3.60,.07,.22),
                p("tail_fin", PartRole.WING_COLOR, 0,.55,-1.45, .12,.65,.55),
                p("tail_boom", PartRole.PRIMARY_WOOD, 0,.30,-1.15, .14,.14,.85),
                p("skid_right", PartRole.SKID_FLOAT, .48,-.18,0, .12,.14,1.75),
                p("skid_left", PartRole.SKID_FLOAT, -.48,-.18,0, .12,.14,1.75)
        ), seats(new Vector3f(0,.20f,.05f))));

        BLUEPRINTS.put(PlaneClass.SCOUT_BIPLANE, new Blueprint(List.of(
                p("fuselage", PartRole.PRIMARY_WOOD, 0,.35,-.4, .85,.65,2.3),
                p("tail", PartRole.PRIMARY_WOOD, 0,.42,-2, .55,.48,1.2),
                p("engine", PartRole.ENGINE, 0,.40,1.05, .75,.68,.70),
                p("lamp", PartRole.LAMP, 0,.22,1.38, .25,.25,.15),
                p("windshield", PartRole.GLASS, 0,.82,.50, .78,.35,.12, -25,0,0),
                p("lower_wing", PartRole.WING_COLOR, 0,.15,.25, 4.40,.12,.95),
                p("upper_wing", PartRole.WING_COLOR, 0,1.25,.35, 4.60,.12,1),
                p("strut_right", PartRole.PRIMARY_WOOD, 1.65,.70,.30, .10,1.05,.10),
                p("strut_left", PartRole.PRIMARY_WOOD, -1.65,.70,.30, .10,1.05,.10),
                p("horizontal_tail", PartRole.WING_COLOR, 0,.52,-2.45, 1.70,.10,.55),
                p("vertical_tail", PartRole.WING_COLOR, 0,.90,-2.45, .12,.75,.55),
                p("gear_right", PartRole.SKID_FLOAT, .55,-.22,.55, .18,.42,.42),
                p("gear_left", PartRole.SKID_FLOAT, -.55,-.22,.55, .18,.42,.42),
                p("propeller", PartRole.PROPELLER, 0,.42,1.46, 1.45,.16,.08)
        ), seats(new Vector3f(0,.25f,-.15f), new Vector3f(0,.25f,-1.05f))));

        BLUEPRINTS.put(PlaneClass.FLOATPLANE, new Blueprint(List.of(
                p("cabin", PartRole.PRIMARY_WOOD, 0,.50,-.35, 1.15,.85,2.50),
                p("tail", PartRole.PRIMARY_WOOD, 0,.58,-2.10, .65,.55,1.30),
                p("engine", PartRole.ENGINE, 0,.52,1.20, .95,.75,.75),
                p("lamp", PartRole.LAMP, 0,.88,1.52, .28,.22,.15),
                p("windshield", PartRole.GLASS, 0,1.05,.68, 1.08,.42,.15, -22,0,0),
                p("shoulder_wing", PartRole.WING_COLOR, 0,1.22,.20, 5.20,.14,1.15),
                p("horizontal_tail", PartRole.WING_COLOR, 0,.70,-2.60, 1.95,.12,.60),
                p("vertical_tail", PartRole.WING_COLOR, 0,1.12,-2.60, .14,.85,.65),
                p("float_right", PartRole.SKID_FLOAT, .75,-.25,.05, .38,.36,2.90),
                p("float_left", PartRole.SKID_FLOAT, -.75,-.25,.05, .38,.36,2.90),
                p("strut_right", PartRole.PRIMARY_WOOD, .65,.12,.10, .12,.55,1.20, 0,0,-12),
                p("strut_left", PartRole.PRIMARY_WOOD, -.65,.12,.10, .12,.55,1.20, 0,0,12),
                p("propeller", PartRole.PROPELLER, 0,.54,1.63, 1.60,.18,.08)
        ), seats(new Vector3f(.28f,.52f,.15f), new Vector3f(-.28f,.52f,-.45f))));

        BLUEPRINTS.put(PlaneClass.CARGO_TWIN, new Blueprint(List.of(
                p("cargo_fuselage", PartRole.PRIMARY_WOOD, 0,.55,-.30, 1.55,1.15,3.60),
                p("nose", PartRole.PRIMARY_WOOD, 0,.36,1.88, 1.30,.68,.85),
                p("cockpit", PartRole.GLASS, 0,1.18,1.68, 1.28,.50,.16, -18,0,0),
                p("lamp", PartRole.LAMP, 0,.25,2.28, .35,.22,.14),
                p("tail_cone", PartRole.PRIMARY_WOOD, 0,.68,-2.65, 1.05,.85,1.30),
                p("main_wing", PartRole.WING_COLOR, 0,.95,.35, 6.80,.18,1.40),
                p("engine_right", PartRole.ENGINE, 1.85,.78,.85, .58,.58,1.15),
                p("engine_left", PartRole.ENGINE, -1.85,.78,.85, .58,.58,1.15),
                p("propeller_right", PartRole.PROPELLER, 1.85,.78,1.46, 1.45,.16,.08),
                p("propeller_left", PartRole.PROPELLER, -1.85,.78,1.46, 1.45,.16,.08),
                p("horizontal_tail", PartRole.WING_COLOR, 0,.88,-3.15, 2.60,.14,.75),
                p("vertical_tail", PartRole.WING_COLOR, 0,1.45,-3.10, .16,1.10,.85),
                p("nose_gear", PartRole.SKID_FLOAT, 0,-.25,1.65, .24,.50,.45),
                p("gear_right", PartRole.SKID_FLOAT, .85,-.25,.10, .28,.50,.55),
                p("gear_left", PartRole.SKID_FLOAT, -.85,-.25,.10, .28,.50,.55),
                p("cargo_hatch", PartRole.WOOD_SLAB, 0,.55,-1.60, 1.60,.80,.90)
        ), seats(new Vector3f(.42f,.88f,1.25f), new Vector3f(-.42f,.88f,1.25f),
                new Vector3f(.42f,.78f,-.20f), new Vector3f(-.42f,.78f,-.20f))));
    }

    private PlaneBlueprints() { }

    public static Blueprint get(PlaneClass type) { return BLUEPRINTS.get(type); }

    private static List<Vector3f> seats(Vector3f... values) { return List.of(values); }

    private static BlueprintPart p(String id, PartRole role, double x, double y, double z, double sx, double sy, double sz) {
        return p(id, role, x,y,z,sx,sy,sz,0,0,0);
    }

    private static BlueprintPart p(String id, PartRole role, double x, double y, double z, double sx, double sy, double sz,
                                   double ex, double ey, double ez) {
        return new BlueprintPart(id, role, new Vector3f((float)x,(float)y,(float)z), new Vector3f((float)sx,(float)sy,(float)sz), new Vector3f((float)ex,(float)ey,(float)ez));
    }
}
