package data.missions.swl_firing_range;

import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetGoal;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.mission.MissionDefinitionAPI;
import com.fs.starfarer.api.mission.MissionDefinitionPlugin;
import weaponlab.RangeTrial;

public class MissionDefinition implements MissionDefinitionPlugin {
    @Override
    public void defineMission(MissionDefinitionAPI mission) {
        mission.initFleet(FleetSide.PLAYER, "", FleetGoal.ATTACK, false);
        mission.initFleet(FleetSide.ENEMY, "", FleetGoal.ATTACK, true);
        mission.setFleetTagline(FleetSide.PLAYER, "Standard fire control");
        mission.setFleetTagline(FleetSide.ENEMY, "Integrated Targeting Unit (+20% range)");
        mission.addBriefingItem("Deploy your Hammerhead. The test flies both ships and ends automatically.");
        mission.addToFleet(FleetSide.PLAYER, "swl_range_ship", FleetMemberType.SHIP, "Reference", true);
        FleetMemberAPI npc = mission.addToFleet(FleetSide.ENEMY, "swl_range_ship", FleetMemberType.SHIP, "Long View", false);
        ShipVariantAPI variant = npc.getVariant().clone();
        variant.addMod("targetingunit");
        npc.setVariant(variant, false, false);
        mission.initMap(-3000f, 3000f, -3000f, 3000f);
        mission.addPlugin(new RangeTrial());
    }
}
