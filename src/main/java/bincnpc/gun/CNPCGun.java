package bincnpc.gun;

import bincnpc.gun.common.adapter.AdapterRegistry;
import bincnpc.gun.common.combat.CombatService;
import bincnpc.gun.common.network.GunNetwork;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.server.level.ServerPlayer;
import bincnpc.gun.common.combat.CombatContext;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;
import noppes.npcs.entity.EntityNPCInterface;

@Mod(CNPCGun.MOD_ID)
public final class CNPCGun {
    public static final String MOD_ID = "cnpcgun";
    public static final String VERSION = "1.2.5hotfix2";
    public static final String API_VERSION = "1";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CNPCGun(net.neoforged.bus.api.IEventBus modBus) {
        modBus.addListener(GunNetwork::register);
        modBus.addListener(this::npcAttributes);
        bincnpc.gun.common.persistence.GunPersistence.init();
        NeoForge.EVENT_BUS.addListener(this::serverStarted);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::hurt);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, this::death);
        NeoForge.EVENT_BUS.addListener(this::serverStopping);
        NeoForge.EVENT_BUS.addListener(this::logout);
        NeoForge.EVENT_BUS.addListener(this::tracking);
        NeoForge.EVENT_BUS.addListener(this::serverTick);
        NeoForge.EVENT_BUS.addListener(this::serverTickStart);
    }

    private void npcAttributes(net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent event) {
        // Native SlashBlade damage reads these attributes for NPC owners as well as players.
        for (var type : java.util.List.of(noppes.npcs.CustomEntities.entityCustomNpc, noppes.npcs.CustomEntities.entityNPC64x32,
                noppes.npcs.CustomEntities.entityNpcAlex, noppes.npcs.CustomEntities.entityNpcClassicPlayer,
                noppes.npcs.CustomEntities.entityNpcPony, noppes.npcs.CustomEntities.entityNpcCrystal,
                noppes.npcs.CustomEntities.entityNpcSlime, noppes.npcs.CustomEntities.entityNpcDragon, noppes.npcs.CustomEntities.entityNPCGolem)) {
            for (var attribute : java.util.List.of(net.minecraft.world.entity.ai.attributes.Attributes.SWEEPING_DAMAGE_RATIO,
                    net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_KNOCKBACK))
                if (!event.has(type, attribute)) event.add(type, attribute);
        }
    }

    private void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) GunNetwork.forget(player);
    }
    private void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof EntityNPCInterface npc && CombatService.validNpc(npc)) {
            CombatContext ctx = new CombatContext(npc);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new GunNetwork.Animation(npc.getId(), npc.getUUID(), ctx.runtime.domain, GunNetwork.statePose(ctx), "", 25, ctx.runtime.aiming));
        }
    }
    private void serverStarted(ServerStartedEvent event) {
        AdapterRegistry.initialize();
        GunNetwork.startWorker();
        bincnpc.gun.common.combat.CombatDecisions.start();
        bincnpc.gun.common.combat.LongRangeTargets.clear();
        bincnpc.gun.throwing.ThrowPlanner.start();
        LOGGER.info("CNPC Gun {} initialized; adapters: {}", VERSION, AdapterRegistry.ids());
    }

    private void serverStopping(ServerStoppingEvent event) {
        for (var level : event.getServer().getAllLevels()) for (var entity : level.getAllEntities()) if (entity instanceof EntityNPCInterface npc) {
            CombatService.data(npc).throwing.cancel(); bincnpc.gun.common.combat.CombatMovement.release(new CombatContext(npc));
        }
        bincnpc.gun.throwing.ThrowFlights.stop(event.getServer());
        bincnpc.gun.throwing.ThrowPlanner.stop();
        bincnpc.gun.common.combat.CombatDecisions.stop();
        bincnpc.gun.common.combat.LongRangeTargets.clear();
        GunNetwork.stopWorker();
        AdapterRegistry.clear();
    }

    private void tick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof EntityNPCInterface npc && !npc.level().isClientSide) {
            CombatService.tick(npc);
            if (AdapterRegistry.ready() && CombatService.serverThread(npc) && CombatService.validNpc(npc))
                GunNetwork.summary(new CombatContext(npc));
        }
    }
    private void serverTickStart(net.neoforged.neoforge.event.tick.ServerTickEvent.Pre event) {
        bincnpc.gun.throwing.CollisionSnapshot.beginTick();
    }
    private void serverTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        bincnpc.gun.throwing.ThrowFlights.tick(event.getServer());
    }

    private void hurt(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof EntityNPCInterface npc && !npc.level().isClientSide) {
            CombatService.data(npc).runtime.lastHurt = npc.level().getGameTime();
        }
    }
    private void death(LivingDeathEvent event) {
        if (event.isCanceled() || event.getEntity().level().isClientSide) return;
        if (event.getEntity() instanceof EntityNPCInterface npc) {
            var data = CombatService.data(npc); data.runtime.restoreSupplies = true; data.throwing.cancel(); data.throwItems.died();
        }
        if (event.getSource().getEntity() instanceof EntityNPCInterface owner) CombatService.rewardKill(owner, event.getEntity());
    }
}
