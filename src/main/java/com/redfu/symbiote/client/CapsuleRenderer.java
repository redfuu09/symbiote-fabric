package com.redfu.symbiote.client;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.instance.InstancedAnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.constant.DataTickets;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoObjectRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.redfu.symbiote.block.CapsuleBlock;
import com.redfu.symbiote.entity.MeteorCapsuleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * fabric.74 (ordem do Davi): pedra do meteoro e cápsula são os modelos
 * Blockbench v004 aprovados, não mais a cápsula procedural antiga.
 * O mesmo bloco guarda os dois estados: `unchosen` é a pedra assentada
 * (o Preto ainda vai pular no hospedeiro); sem `unchosen` é a cápsula
 * de guardar/trocar. O meteoro caindo usa a pedra.
 */
public class CapsuleRenderer implements BlockEntityRenderer<CapsuleBlock.CapsuleBlockEntity, CapsuleRenderer.State> {

    public static class State extends BlockEntityRenderState {
        CapsuleBlock.CapsuleBlockEntity be;
        int strain = -1;
        boolean unchosen;
        float age;
        double playerDistSqr = Double.MAX_VALUE;
    }

    public CapsuleRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public State createRenderState() { return new State(); }

    @Override
    public void extractRenderState(CapsuleBlock.CapsuleBlockEntity be, State state, float partial,
                                   Vec3 cameraPos,
                                   net.minecraft.client.renderer.feature.ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderState.extractBase(be, state, overlay);
        state.be = be;
        state.strain = be.strain;
        state.unchosen = be.unchosen;
        Minecraft mc = Minecraft.getInstance();
        state.age = mc.level != null ? mc.level.getGameTime() + partial : partial;
        state.playerDistSqr = mc.player != null
                ? mc.player.distanceToSqr(Vec3.atCenterOf(be.getBlockPos()))
                : Double.MAX_VALUE;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        BlockPos pos = state.be.getBlockPos();
        Anim anim = BLOCK_ANIMS.computeIfAbsent(pos.asLong(), k -> new Anim());
        pose.pushPose();
        pose.translate(0, 0, 0); // fabric.84: pose BER ja centrada; 0.5 deslocava visual do contorno
        if (state.unchosen) {
            boolean jumping = anim.updateJump(state.age, state.playerDistSqr);
            anim.clip = jumping
                    ? "animation.simbionte_meteoro.olho_pulo_hospedeiro_v004"
                    : "animation.simbionte_meteoro.pedra_assentada_v004";
            anim.loop = !jumping;
            pose.scale(0.5f, 0.5f, 0.5f);
            render(anim, state.be, pose, collector, camera, state.lightCoords, state.age, false);
        } else {
            anim.updateCapsule(state.age, state.strain);
            boolean opening = anim.opening(state.age);
            anim.clip = opening
                    ? "animation.simbionte_capsula.abrindo_v004"
                    : "animation.simbionte_capsula.fechada_viva_v004";
            anim.loop = !opening;
            pose.scale(0.42f, 0.42f, 0.42f);
            render(anim, state.be, pose, collector, camera, state.lightCoords, state.age,
                    state.strain < 0);
        }
        pose.popPose();
    }

    /** Meteoro caindo: pedra v004 com o clipe de queda/impacto. */
    public static class MeteorRenderer extends EntityRenderer<MeteorCapsuleEntity, MeteorRenderer.MState> {
        public static class MState extends EntityRenderState {
            MeteorCapsuleEntity entity;
        }

        public MeteorRenderer(EntityRendererProvider.Context context) {
            super(context);
            this.shadowRadius = 0.5f;
        }

        @Override public MState createRenderState() { return new MState(); }

        @Override public void extractRenderState(MeteorCapsuleEntity e, MState s, float partial) {
            super.extractRenderState(e, s, partial);
            s.entity = e;
        }

        @Override public void submit(MState s, PoseStack pose, SubmitNodeCollector collector,
                                     CameraRenderState camera) {
            Anim anim = ENTITY_ANIMS.computeIfAbsent(s.entity.getId(), k -> {
                Anim a = new Anim();
                a.clip = "animation.simbionte_meteoro.queda_impacto_v004";
                a.loop = false;
                return a;
            });
            pose.pushPose();
            pose.translate(0, -0.1, 0);
            pose.scale(0.5f, 0.5f, 0.5f);
            render(anim, s.entity, pose, collector, camera, s.lightCoords, s.ageInTicks, false);
            pose.popPose();
            super.submit(s, pose, collector, camera);
        }
    }

    private static final Map<Long, Anim> BLOCK_ANIMS = new HashMap<>();
    private static final Map<Integer, Anim> ENTITY_ANIMS = new HashMap<>();

    private static final class Anim implements GeoAnimatable {
        private final AnimatableInstanceCache cache = new InstancedAnimatableInstanceCache(this);
        String clip = "animation.simbionte_capsula.fechada_viva_v004";
        boolean loop = true;
        float age;
        private float jumpStart = -1;
        private int lastStrain = Integer.MIN_VALUE;
        private float openUntil = -1;

        boolean updateJump(float age, double distSqr) {
            if (distSqr <= 12.96) {
                if (jumpStart < 0) jumpStart = age;
            } else if (distSqr > 36) {
                jumpStart = -1;
            }
            return jumpStart >= 0;
        }

        void updateCapsule(float age, int strain) {
            if (lastStrain != Integer.MIN_VALUE && strain != lastStrain)
                openUntil = age + 80f;
            lastStrain = strain;
        }

        boolean opening(float age) { return age < openUntil; }

        @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>("main", 3, test ->
                    test.setAndContinue(loop
                            ? RawAnimation.begin().thenLoop(clip)
                            : RawAnimation.begin().thenPlayAndHold(clip))));
        }

        @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    }

    private static GeoModel<Anim> model(String ident, String texture) {
        return new GeoModel<>() {
            @Override public Identifier getModelResource(GeoRenderState s) {
                return Identifier.fromNamespaceAndPath("symbiote", ident);
            }
            @Override public Identifier getTextureResource(GeoRenderState s) {
                return Identifier.fromNamespaceAndPath("symbiote", texture);
            }
            @Override public Identifier getAnimationResource(Anim a) {
                return Identifier.fromNamespaceAndPath("symbiote", ident);
            }
        };
    }

    private static final class ObjRenderer extends GeoObjectRenderer<Anim, Object, GeoRenderState> {
        ObjRenderer(String ident, String texture) { super(model(ident, texture)); }

        @Override public RenderType getRenderType(GeoRenderState state, Identifier texture) {
            return RenderTypes.entityTranslucent(texture);
        }

        @Override public void addRenderData(Anim animatable, Object related,
                                            GeoRenderState state, float partialTick) {
            state.addGeckolibData(DataTickets.TICK, (double) animatable.age);
        }
    }

    private static ObjRenderer meteorRenderer;
    private static ObjRenderer capsuleRenderer;

    private static void render(Anim anim, Object related, PoseStack pose,
                               SubmitNodeCollector collector, CameraRenderState camera,
                               int light, float age, boolean hideGoo) {
        boolean meteor = anim.clip.contains("simbionte_meteoro");
        if (meteor && meteorRenderer == null)
            meteorRenderer = new ObjRenderer("meteoro_pedra",
                    "textures/block/meteoro_pedra_v004.png");
        if (!meteor && capsuleRenderer == null)
            capsuleRenderer = new ObjRenderer("capsula_simbionte",
                    "textures/block/capsula_simbionte_v004.png");
        anim.age = age;
        (meteor ? meteorRenderer : capsuleRenderer).performRenderPass(
                anim, related, pose, collector, camera, light, 1f,
                (info, snapshots) -> {
                    if (!hideGoo) return;
                    for (String bone : new String[]{"simbionte_dentro",
                            "capsula_tentaculo_0_seg0", "capsula_tentaculo_1_seg0",
                            "capsula_tentaculo_2_seg0", "capsula_tentaculo_3_seg0"})
                        snapshots.ifPresent(bone, s -> s.skipRender(true).skipChildrenRender(true));
                });
    }
}
